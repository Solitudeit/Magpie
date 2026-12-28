package com.magpie.android.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

enum class FrpcStatus {
    STOPPED,
    STARTING,
    CONNECTED,
    RECONNECTING,
    ERROR,
}

data class FrpcRuntimeState(
    val status: FrpcStatus = FrpcStatus.STOPPED,
    val detailMessage: String? = null,
    val errorMessage: String? = null,
    val restartCount: Int = 0,
    val binaryAvailable: Boolean = true,
)

class FrpcProcessSupervisor(
    private val scope: CoroutineScope,
    private val nativeLibDir: File,
    private val configStore: FrpcConfigStore,
    private val dnsServersProvider: () -> List<String> = { emptyList() },
    private val processRunner: ProcessRunner = SystemProcessRunner(),
    private val backoff: CrashBackoff = CrashBackoff(
        delaysMs = listOf(2_000L, 4_000L, 8_000L, 15_000L, 30_000L, 30_000L),
        healthyResetMs = 120_000L,
    ),
    private val elapsedTimeProvider: () -> Long = { System.currentTimeMillis() },
) {
    private val _state = MutableStateFlow(
        FrpcRuntimeState(binaryAvailable = File(nativeLibDir, "libfrpc.so").exists()),
    )
    val state: StateFlow<FrpcRuntimeState> = _state.asStateFlow()

    private val logBuffer = RingLogBuffer(capacity = 300)
    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val lifecycleMutex = Mutex()
    @Volatile
    private var desiredRunning = false
    private var activeProcess: ManagedProcess? = null
    private var watcherJob: Job? = null
    private var logJob: Job? = null
    private var restartAttempt = 0
    private var lastLaunchAtMs = 0L

    fun clearLogs() {
        logBuffer.clear()
        _logs.value = emptyList()
    }

    suspend fun start() {
        lifecycleMutex.withLock {
            val current = _state.value.status
            if (desiredRunning && (current == FrpcStatus.STARTING || current == FrpcStatus.CONNECTED || current == FrpcStatus.RECONNECTING)) {
                return
            }
            desiredRunning = true
            restartAttempt = 0
            backoff.reset()
            launchLocked()
        }
    }

    suspend fun stop() {
        lifecycleMutex.withLock {
            desiredRunning = false
            restartAttempt = 0
            backoff.reset()
            stopLocked()
            _state.update {
                it.copy(
                    status = FrpcStatus.STOPPED,
                    detailMessage = null,
                    errorMessage = null,
                    restartCount = 0,
                )
            }
        }
    }

    suspend fun restart() {
        lifecycleMutex.withLock {
            desiredRunning = true
            restartAttempt = 0
            backoff.reset()
            stopLocked()
            launchLocked()
        }
    }

    suspend fun onNetworkChanged() {
        val shouldRecover = lifecycleMutex.withLock {
            desiredRunning && (_state.value.status == FrpcStatus.RECONNECTING || _state.value.status == FrpcStatus.ERROR)
        }
        if (shouldRecover) {
            appendLog("[magpie-frpc] 偵測到網路環境變更，正在重新連線…")
            restart()
        }
    }

    private suspend fun stopLocked() {
        watcherJob?.cancel()
        watcherJob = null
        val proc = activeProcess
        activeProcess = null
        if (proc != null) {
            runCatching { proc.terminateGracefully() }
            withTimeoutOrNull(2_000L) {
                runCatching { proc.awaitExit() }
            }
            if (proc.isAlive) {
                runCatching { proc.terminateForcibly() }
            }
        }
        logJob?.cancel()
        logJob = null
    }

    private fun launchLocked() {
        val frpcBinary = File(nativeLibDir, "libfrpc.so")
        if (!frpcBinary.exists()) {
            desiredRunning = false
            _state.update {
                it.copy(
                    status = FrpcStatus.ERROR,
                    binaryAvailable = false,
                    errorMessage = "找不到內建 libfrpc.so 執行檔",
                )
            }
            return
        }

        val content = configStore.readConfig()
        val validationError = FrpcConfigStore.validateConfig(content)
        if (validationError != null) {
            desiredRunning = false
            _state.update {
                it.copy(
                    status = FrpcStatus.ERROR,
                    binaryAvailable = true,
                    errorMessage = validationError,
                )
            }
            return
        }

        val dnsServers = runCatching { dnsServersProvider() }
            .getOrDefault(emptyList())
            .filter { it.isNotBlank() }
        val env = buildMap {
            put("HOME", configStore.configDir.absolutePath)
            put("TMPDIR", configStore.configDir.absolutePath)
            if (dnsServers.isNotEmpty()) {
                put("FRPC_ANDROID_DNS", dnsServers.joinToString(","))
            }
        }

        val launchConfig = CoreLaunchConfig(
            executablePath = frpcBinary.absolutePath,
            args = listOf("-c", configStore.configFile.absolutePath),
            env = env,
            gatewayPort = 0,
            managementPort = 0,
            webKey = "",
        )

        _state.update {
            it.copy(
                status = if (restartAttempt == 0) FrpcStatus.STARTING else FrpcStatus.RECONNECTING,
                binaryAvailable = true,
                detailMessage = if (restartAttempt == 0) "正在連線至 FRP 伺服器…" else "正在嘗試第 $restartAttempt 次重連…",
                errorMessage = null,
                restartCount = restartAttempt,
            )
        }
        appendLog("[magpie-frpc] 啟動 frpc -c ${configStore.configFile.name}")

        val process = try {
            processRunner.launch(launchConfig)
        } catch (e: Exception) {
            desiredRunning = false
            val msg = "啟動 FRPC 失敗：${e.message ?: e::class.java.simpleName}"
            appendLog("[magpie-frpc] $msg")
            _state.update {
                it.copy(
                    status = FrpcStatus.ERROR,
                    errorMessage = msg,
                )
            }
            return
        }
        activeProcess = process
        lastLaunchAtMs = elapsedTimeProvider()

        logJob = scope.launch(Dispatchers.IO) {
            try {
                BufferedReader(InputStreamReader(process.stderr)).use { reader ->
                    while (true) {
                        val rawLine = reader.readLine() ?: break
                        val line = FrpcConfigStore.sanitizeLogLine(rawLine)
                        appendLog(line)
                        observeFrpcOutputLine(line)
                    }
                }
            } catch (_: CancellationException) {
                // Normal stop
            } catch (_: Exception) {
                // Stream closed
            }
        }

        watcherJob = scope.launch(Dispatchers.IO) {
            val exitCode = runCatching { process.awaitExit() }.getOrDefault(-1)
            if (!desiredRunning) return@launch
            appendLog("[magpie-frpc] 進程結束（exit=$exitCode）")

            val nextAttempt = restartAttempt + 1
            val delayMs = backoff.nextDelayOrNull(lastLaunchAtMs, elapsedTimeProvider())
            if (delayMs == null) {
                lifecycleMutex.withLock {
                    if (!desiredRunning) return@withLock
                    desiredRunning = false
                    activeProcess = null
                    _state.update {
                        it.copy(
                            status = FrpcStatus.ERROR,
                            errorMessage = it.errorMessage ?: "FRPC 連續啟動失敗，請檢查 frpc.toml 設定或日誌",
                        )
                    }
                }
                return@launch
            }

            lifecycleMutex.withLock {
                if (!desiredRunning) return@withLock
                restartAttempt = nextAttempt
                activeProcess = null
                _state.update {
                    it.copy(
                        status = FrpcStatus.RECONNECTING,
                        detailMessage = "已斷開（exit=$exitCode），${delayMs / 1000} 秒後重試…",
                        restartCount = nextAttempt,
                    )
                }
            }
            delay(delayMs)
            lifecycleMutex.withLock {
                if (desiredRunning) {
                    launchLocked()
                }
            }
        }
    }

    private fun observeFrpcOutputLine(line: String) {
        val lower = line.lowercase()
        when {
            "start proxy success" in lower || "login to server success" in lower -> {
                restartAttempt = 0
                backoff.reset()
                _state.update {
                    it.copy(
                        status = FrpcStatus.CONNECTED,
                        detailMessage = if ("start proxy success" in lower) "穿透通道已建立" else "已登入 FRP 伺服器",
                        errorMessage = null,
                        restartCount = 0,
                    )
                }
            }
            "try to reconnect" in lower || "reconnect to server" in lower -> {
                _state.update {
                    it.copy(
                        status = FrpcStatus.RECONNECTING,
                        detailMessage = "連線中斷，正在自動重連…",
                    )
                }
            }
            "permission denied" in lower -> {
                _state.update {
                    it.copy(
                        errorMessage = "讀取憑證或檔案被拒（permission denied），請確認已授予「所有檔案存取權限」",
                    )
                }
            }
            "login to server failed" in lower || "connect to server error" in lower || "[e]" in lower -> {
                val cleaned = line.substringAfter("]").trim().ifBlank { line }
                _state.update {
                    it.copy(
                        errorMessage = cleaned.take(180),
                    )
                }
            }
        }
    }

    private fun appendLog(line: String) {
        logBuffer.append(line)
        _logs.value = logBuffer.snapshot()
    }
}
