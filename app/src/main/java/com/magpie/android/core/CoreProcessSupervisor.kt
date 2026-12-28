package com.magpie.android.core

import kotlinx.coroutines.CoroutineDispatcher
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
import java.io.InputStreamReader

enum class GatewayStatus {
    STOPPED,
    STARTING,
    RUNNING,
    ERROR,
}

data class GatewayRuntimeState(
    val status: GatewayStatus = GatewayStatus.STOPPED,
    val managementPort: Int? = null,
    val webKey: String? = null,
    val gatewayPort: Int = CoreEnvironment.DEFAULT_GATEWAY_PORT,
    val lanEnabled: Boolean = false,
    val lanDowngradeWarning: String? = null,
    val errorMessage: String? = null,
    val launchedSystemProxy: String? = null,
)

class CoreProcessSupervisor(
    private val scope: CoroutineScope,
    private val configFactory: suspend () -> CoreLaunchConfig,
    private val processRunner: ProcessRunner = SystemProcessRunner(),
    private val readinessProbe: suspend (CoreLaunchConfig) -> Boolean,
    private val onReady: suspend (CoreLaunchConfig) -> LanStartupResult,
    private val backoff: CrashBackoff = CrashBackoff(),
    private val logBuffer: RingLogBuffer = RingLogBuffer(capacity = 200),
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val drainTimeoutMs: Long = 5_000L,
    private val readinessIntervalMs: Long = 150L,
    private val readinessMaxAttempts: Int = 100,
    /** Set > 0L in production (e.g. 25_000L) to actively detect silent OEM freezes (e.g. ColorOS Hans). */
    private val healthCheckIntervalMs: Long = 0L,
    private val healthCheckTimeoutMs: Long = 3_000L,
    private val healthFailureThreshold: Int = 3,
    /** Optional lighter liveness probe for steady-state watchdog ticks; falls back to [readinessProbe]. */
    private val healthProbe: (suspend (CoreLaunchConfig) -> Boolean)? = null,
    /** Optional dynamic interval supplier (e.g. slower ticks when screen is off for battery efficiency). */
    private val healthCheckIntervalProvider: (() -> Long)? = null,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(GatewayRuntimeState())
    val state: StateFlow<GatewayRuntimeState> = _state.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    @Volatile
    private var stopRequested = false
    private var currentProcess: ManagedProcess? = null
    private var stderrJob: Job? = null
    private var watchdogJob: Job? = null
    private var healthWatchdogJob: Job? = null

    suspend fun start() {
        mutex.withLock {
            if (_state.value.status == GatewayStatus.RUNNING || _state.value.status == GatewayStatus.STARTING) {
                return
            }
            stopRequested = false
            backoff.reset()
            startProcessLocked()
        }
    }

    suspend fun stop() {
        mutex.withLock {
            stopRequested = true
            healthWatchdogJob?.cancel()
            healthWatchdogJob = null
            watchdogJob?.cancel()
            watchdogJob = null
            terminateCurrentLocked()
            val prev = _state.value
            _state.value = GatewayRuntimeState(
                status = GatewayStatus.STOPPED,
                gatewayPort = prev.gatewayPort,
                lanEnabled = prev.lanEnabled,
            )
        }
    }

    suspend fun restart() {
        stop()
        start()
    }

    fun updateLanState(lanEnabled: Boolean, warning: String? = null) {
        _state.update {
            it.copy(
                lanEnabled = lanEnabled,
                lanDowngradeWarning = warning,
            )
        }
    }

    fun updateGatewayPort(port: Int) {
        _state.update { it.copy(gatewayPort = port) }
    }

    private suspend fun startProcessLocked() {
        val config = configFactory()
        val startTimeMs = clockMs()
        val launchedProxy = config.env["HTTP_PROXY"]?.trim()?.takeIf { it.isNotEmpty() }
        _state.update {
            it.copy(
                status = GatewayStatus.STARTING,
                managementPort = config.managementPort,
                webKey = config.webKey,
                gatewayPort = config.gatewayPort,
                errorMessage = null,
                lanDowngradeWarning = null,
                launchedSystemProxy = launchedProxy,
            )
        }

        val process = try {
            withContext(ioDispatcher) { processRunner.launch(config) }
        } catch (e: Exception) {
            appendLog("launch failed: ${e.message ?: e::class.java.simpleName}")
            _state.update {
                it.copy(
                    status = GatewayStatus.ERROR,
                    errorMessage = e.message ?: "無法啟動 Magpie 核心",
                )
            }
            return
        }

        currentProcess = process
        stderrJob?.cancel()
        stderrJob = scope.launch(ioDispatcher) {
            try {
                BufferedReader(InputStreamReader(process.stderr)).use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        appendLog(line)
                        line = reader.readLine()
                    }
                }
            } catch (_: Exception) {
                // Stream closed on process termination.
            }
        }

        var ready = false
        var lastProbeError: String? = null
        for (attempt in 0 until readinessMaxAttempts) {
            if (stopRequested) return
            if (!process.isAlive) break
            val probeResult = runCatching { readinessProbe(config) }
            if (probeResult.getOrDefault(false)) {
                ready = true
                break
            }
            probeResult.exceptionOrNull()?.let { err ->
                lastProbeError = "${err::class.java.simpleName}: ${err.message}"
            }
            delayFn(readinessIntervalMs)
        }

        if (stopRequested) return

        if (ready) {
            val lanResult = runCatching { onReady(config) }
                .getOrElse { LanStartupResult(lanActive = false, warning = it.message) }
            _state.update {
                it.copy(
                    status = GatewayStatus.RUNNING,
                    lanEnabled = lanResult.lanActive,
                    lanDowngradeWarning = lanResult.warning,
                    errorMessage = null,
                )
            }
        } else if (process.isAlive) {
            val detail = lastProbeError?.let { " ($it)" }.orEmpty()
            appendLog("magpie core readiness probe timed out$detail; terminating hung process")
            terminateCurrentLocked()
            scheduleRestartOrError(startTimeMs, reason = "核心啟動逾時無回應$detail")
            return
        }

        watchdogJob?.cancel()
        watchdogJob = scope.launch(ioDispatcher) {
            val exitCode = process.awaitExit()
            stderrJob?.join()
            healthWatchdogJob?.cancel()
            mutex.withLock {
                if (stopRequested || currentProcess !== process) return@withLock
                currentProcess = null
                appendLog("magpie core exited unexpectedly (code=$exitCode)")
                scheduleRestartOrError(startTimeMs, reason = "核心連續異常退出（code=$exitCode）")
            }
        }

        healthWatchdogJob?.cancel()
        val watchdogEnabled = healthCheckIntervalMs > 0L || healthCheckIntervalProvider != null
        if (ready && watchdogEnabled) {
            val probeFn = healthProbe ?: readinessProbe
            healthWatchdogJob = scope.launch(ioDispatcher) {
                var consecutiveFailures = 0
                while (!stopRequested && currentProcess === process && process.isAlive) {
                    val intervalMs = (healthCheckIntervalProvider?.invoke() ?: healthCheckIntervalMs)
                    if (intervalMs <= 0L) break
                    delayFn(intervalMs)
                    if (stopRequested || currentProcess !== process || !process.isAlive) break
                    val ok = withTimeoutOrNull(healthCheckTimeoutMs) {
                        runCatching { probeFn(config) }.getOrDefault(false)
                    } == true
                    if (ok) {
                        consecutiveFailures = 0
                    } else {
                        consecutiveFailures++
                        appendLog("health watchdog probe missed ($consecutiveFailures/$healthFailureThreshold)")
                        if (consecutiveFailures >= healthFailureThreshold) {
                            appendLog("magpie core unresponsive/frozen; restarting core process")
                            mutex.withLock {
                                if (stopRequested || currentProcess !== process) return@withLock
                                watchdogJob?.cancel()
                                watchdogJob = null
                                terminateCurrentLocked()
                                scheduleRestartOrError(
                                    startTimeMs,
                                    reason = "核心疑遭系統凍結無回應（連續 $consecutiveFailures 次逾時）",
                                )
                            }
                            break
                        }
                    }
                }
            }
        }
    }

    private fun scheduleRestartOrError(startTimeMs: Long, reason: String) {
        val nextDelay = backoff.nextDelayOrNull(startTimeMs, clockMs())
        if (nextDelay == null) {
            _state.update {
                it.copy(
                    status = GatewayStatus.ERROR,
                    errorMessage = "$reason，已停止自動重啟。請檢視診斷日誌。",
                )
            }
            return
        }
        // Immediately leave RUNNING so the UI and notification never report a dead core as running.
        _state.update {
            it.copy(
                status = GatewayStatus.STARTING,
                errorMessage = null,
            )
        }
        watchdogJob = scope.launch(ioDispatcher) {
            delayFn(nextDelay)
            mutex.withLock {
                if (!stopRequested) {
                    startProcessLocked()
                }
            }
        }
    }

    private suspend fun terminateCurrentLocked() {
        healthWatchdogJob?.cancel()
        healthWatchdogJob = null
        val process = currentProcess ?: return
        currentProcess = null
        try {
            process.terminateGracefully()
            val exited = withTimeoutOrNull(drainTimeoutMs) {
                process.awaitExit()
            }
            if (exited == null && process.isAlive) {
                process.terminateForcibly()
            }
        } catch (_: Exception) {
            runCatching { process.terminateForcibly() }
        } finally {
            stderrJob?.cancel()
            stderrJob = null
        }
    }

    private fun appendLog(line: String) {
        logBuffer.append(line)
        _logs.value = logBuffer.snapshot()
    }
}
