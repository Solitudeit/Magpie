package com.magpie.android.ui.settings

import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magpie.android.BuildConfig
import com.magpie.android.api.BackupExportRequest
import com.magpie.android.api.BackupImportRequest
import com.magpie.android.api.CallerKeyChangeRequest
import com.magpie.android.api.CallerKeyDto
import com.magpie.android.api.CallerKeyModelDto
import com.magpie.android.api.MagpieApiClient
import com.magpie.android.api.ProxySaveRequest
import com.magpie.android.api.ProxyTestRequest
import com.magpie.android.api.ProxyTestResultDto
import com.magpie.android.api.SavedProxyDto
import com.magpie.android.core.AppUpdateChecker
import com.magpie.android.core.AppUpdateInfo
import com.magpie.android.core.FrpcConfigStore
import com.magpie.android.core.FrpcRuntimeState
import com.magpie.android.core.FrpcStatus
import com.magpie.android.core.GatewayRuntimeState
import com.magpie.android.core.GatewayStatus
import com.magpie.android.core.LanGuard
import com.magpie.android.core.UpdateCheckResult
import com.magpie.android.data.AppLanguage
import com.magpie.android.data.KeepAlivePowerMode
import com.magpie.android.data.UserSettings
import com.magpie.android.ui.common.MagpieMessageLocalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.TimeZone

data class LicenseDocuments(
    val noticeText: String,
    val shellLicenseText: String,
    val thirdPartyNoticesText: String,
)

data class SettingsUiState(
    val isRunning: Boolean = false,
    val gatewayPort: Int = 3425,
    val lanEnabled: Boolean = false,
    val bootAutoStart: Boolean = false,
    val lanKeepAliveLock: Boolean = true,
    val keepAlivePowerMode: KeepAlivePowerMode = KeepAlivePowerMode.SMART,
    val floatingNavBar: Boolean = false,
    val showNonChatModels: Boolean = false,
    val mochiLiquidGlass: Boolean = true,
    val mochiPureBlackDark: Boolean = true,
    val appLanguage: AppLanguage = AppLanguage.ZH_HANT,
    val autoCheckUpdates: Boolean = true,
    val isCheckingUpdate: Boolean = false,
    val availableUpdate: AppUpdateInfo? = null,
    val showUpdateSheet: Boolean = false,
    val updateStatusText: String? = null,
    val callerKeys: List<CallerKeyDto> = emptyList(),
    val availableKeyModels: List<CallerKeyModelDto> = emptyList(),
    val isLoadingKeyModels: Boolean = false,
    val globalProxy: String = "",
    val savedProxies: List<SavedProxyDto> = emptyList(),
    val testingProxyId: String? = null,
    val proxyTestResults: Map<String, ProxyTestResultDto> = emptyMap(),
    val bareModelIds: Boolean = false,
    val bareModelIdsOnly: Boolean = false,
    val allowIps: List<String> = emptyList(),
    val corsOrigins: List<String> = emptyList(),
    val tunnelsEnabled: Boolean = false,
    val localKeyEnabled: Boolean = false,
    val checkinAt: String = "",
    val redactEnabled: Boolean = false,
    val redactPersonal: Boolean = false,
    val redactWords: List<String> = emptyList(),
    val barkServer: String = "",
    val barkKeySet: Boolean = false,
    val barkDaily: String = "",
    val isTestingBark: Boolean = false,
    val isBackupBusy: Boolean = false,
    val freshSecret: String? = null,
    val coreLogs: List<String> = emptyList(),
    val coreVersion: String = "",
    val frpcEnabled: Boolean = false,
    val frpcAutoStartWithGateway: Boolean = false,
    val frpcRuntime: FrpcRuntimeState = FrpcRuntimeState(),
    val frpcLogs: List<String> = emptyList(),
    val frpcConfigText: String = "",
    val frpcConfigLoaded: Boolean = false,
    val frpcVersion: String = "",
    val frpcCertsDirPath: String = "",
    val noticesText: String? = null,
    val licenseDocuments: LicenseDocuments? = null,
    val actionMessage: String? = null,
    val errorMessage: String? = null,
)

class SettingsViewModel(
    private val runtimeState: StateFlow<GatewayRuntimeState>,
    private val logsFlow: StateFlow<List<String>>,
    private val userSettingsFlow: Flow<UserSettings>,
    private val api: MagpieApiClient,
    private val lanGuard: LanGuard,
    private val onSavePort: suspend (Int) -> Unit,
    private val onUpdateRuntimePort: (Int) -> Unit,
    private val onSaveBootAutoStart: suspend (Boolean) -> Unit,
    private val onSaveLanKeepAliveLock: suspend (Boolean) -> Unit,
    private val onSaveKeepAlivePowerMode: suspend (KeepAlivePowerMode) -> Unit = { mode ->
        onSaveLanKeepAliveLock(mode != KeepAlivePowerMode.ECO)
    },
    private val onSaveFloatingNavBar: suspend (Boolean) -> Unit = {},
    private val onSaveShowNonChatModels: suspend (Boolean) -> Unit = {},
    private val onSaveMochiLiquidGlass: suspend (Boolean) -> Unit = {},
    private val onSaveMochiPureBlackDark: suspend (Boolean) -> Unit = {},
    private val onSaveAppLanguage: suspend (AppLanguage) -> Unit = {},
    private val updateChecker: AppUpdateChecker? = null,
    private val onSaveAutoCheckUpdates: suspend (Boolean) -> Unit = {},
    private val onSaveLastUpdateCheckMs: suspend (Long) -> Unit = {},
    private val onSaveIgnoredUpdateVersion: suspend (String) -> Unit = {},
    private val currentVersionName: String = BuildConfig.VERSION_NAME,
    private val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    private val noticesLoader: () -> String,
    private val noticeSummaryLoader: () -> String = { "" },
    private val shellLicenseLoader: () -> String = { "" },
    private val coreVersionLoader: () -> String,
    private val frpcVersionLoader: () -> String = { "" },
    private val frpcConfigStore: FrpcConfigStore? = null,
    private val frpcRuntimeFlow: StateFlow<FrpcRuntimeState> = MutableStateFlow(FrpcRuntimeState()),
    private val frpcLogsFlow: StateFlow<List<String>> = MutableStateFlow(emptyList()),
    private val onSaveFrpcEnabled: suspend (Boolean) -> Unit = {},
    private val onSaveFrpcAutoStart: suspend (Boolean) -> Unit = {},
    private val onStartFrpc: suspend () -> Unit = {},
    private val onStopFrpc: suspend () -> Unit = {},
    private val onRestartFrpc: suspend () -> Unit = {},
    private val onClearFrpcLogs: () -> Unit = {},
    private val magpieHomeDir: File? = null,
    private val autoRefreshOnStart: Boolean = true,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        SettingsUiState(
            coreVersion = runCatching { coreVersionLoader() }.getOrDefault(""),
            frpcVersion = runCatching { frpcVersionLoader() }.getOrDefault(""),
            frpcCertsDirPath = frpcConfigStore?.certsDir?.absolutePath.orEmpty(),
        ),
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    private var refreshKeysJob: Job? = null

    init {
        viewModelScope.launch {
            combine(
                runtimeState,
                userSettingsFlow,
                logsFlow,
                frpcRuntimeFlow,
                frpcLogsFlow,
            ) { runtime, prefs, logs, frpcRuntime, frpcLogs ->
                SettingsObservation(runtime, prefs, logs, frpcRuntime, frpcLogs)
            }.collect { (runtime, prefs, logs, frpcRuntime, frpcLogs) ->
                val running = runtime.status == GatewayStatus.RUNNING
                val prevRunning = _uiState.value.isRunning
                _uiState.update { prev ->
                    prev.copy(
                        isRunning = running,
                        gatewayPort = prefs.gatewayPort,
                        lanEnabled = runtime.lanEnabled,
                        bootAutoStart = prefs.bootAutoStart,
                        lanKeepAliveLock = prefs.lanKeepAliveLock,
                        keepAlivePowerMode = prefs.keepAlivePowerMode,
                        floatingNavBar = prefs.floatingNavBar,
                        showNonChatModels = prefs.showNonChatModels,
                        mochiLiquidGlass = prefs.mochiLiquidGlass,
                        mochiPureBlackDark = prefs.mochiPureBlackDark,
                        appLanguage = prefs.appLanguage,
                        autoCheckUpdates = prefs.autoCheckUpdates,
                        frpcEnabled = prefs.frpcEnabled,
                        frpcAutoStartWithGateway = prefs.frpcAutoStartWithGateway,
                        frpcRuntime = frpcRuntime,
                        frpcLogs = frpcLogs,
                        coreLogs = logs,
                    )
                }
                if (running && !prevRunning && autoRefreshOnStart) {
                    refreshKeys()
                }
            }
        }
    }

    private data class SettingsObservation(
        val runtime: GatewayRuntimeState,
        val prefs: UserSettings,
        val logs: List<String>,
        val frpcRuntime: FrpcRuntimeState,
        val frpcLogs: List<String>,
    )

    fun refreshKeys() {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        refreshKeysJob?.cancel()
        refreshKeysJob = viewModelScope.launch {
            coroutineScope {
                val keysDef = async { runCatching { api.getCallerKeys() } }
                val settingsDef = async { runCatching { api.getSettings() } }
                keysDef.await()
                    .onSuccess { resp ->
                        _uiState.update { it.copy(callerKeys = resp.keys) }
                    }
                    .onFailure { e ->
                        if (e is CancellationException) throw e
                        _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法載入 API Keys")) }
                    }
                settingsDef.await()
                    .onSuccess { settings ->
                        applyRemoteSettings(settings)
                    }
            }
        }
    }

    private fun applyRemoteSettings(settings: com.magpie.android.api.SettingsResponseDto) {
        _uiState.update {
            it.copy(
                globalProxy = settings.proxy,
                savedProxies = settings.proxies,
                bareModelIds = settings.bareModelIDs,
                bareModelIdsOnly = settings.bareModelIDsOnly,
                allowIps = settings.allowIPs,
                corsOrigins = settings.corsOrigins,
                tunnelsEnabled = settings.tunnels,
                localKeyEnabled = settings.localKey,
                checkinAt = settings.checkinAt,
                redactEnabled = settings.redact,
                redactPersonal = settings.redactPersonal,
                redactWords = settings.redactWords,
                barkServer = settings.barkServer,
                barkKeySet = settings.barkKeySet,
                barkDaily = settings.barkDaily,
            )
        }
    }

    fun updateBareModelIds(on: Boolean, only: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val updated = api.setBareIds(on = on, only = if (on) only else false)
                applyRemoteSettings(updated)
                _uiState.update {
                    it.copy(actionMessage = if (on) "已開啟裸模型 ID 支援" else "已關閉裸模型 ID")
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新裸模型 ID 設定失敗"))
                }
            }
        }
    }

    fun updateAllowIps(rawInput: String) {
        val ips = rawInput
            .split(',', '\n', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val updated = api.setAllowIps(ips)
                applyRemoteSettings(updated)
                _uiState.update {
                    it.copy(
                        actionMessage = if (ips.isEmpty()) "已清除 IP 白名單（允許所有區網裝置）" else "已儲存 ${ips.size} 條 IP 白名單",
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "儲存 IP 白名單失敗"))
                }
            }
        }
    }

    fun updateCorsOrigins(rawInput: String) {
        val origins = rawInput
            .split(',', '\n', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val updated = api.setCorsOrigins(origins)
                applyRemoteSettings(updated)
                _uiState.update {
                    it.copy(
                        actionMessage = if (origins.isEmpty()) {
                            "已清除自訂 CORS 白名單（本機 WebView／Chatbox 仍預設開箱支援）"
                        } else {
                            "已儲存 ${origins.size} 條 CORS 跨來源白名單"
                        },
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "儲存 CORS 白名單失敗，請確認來源格式如 https://app.example.com"))
                }
            }
        }
    }

    fun updateCheckinAt(timeText: String) {
        val clean = timeText.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val zone = TimeZone.getDefault().id
                val updated = api.setCheckinAt(at = clean, zone = zone)
                applyRemoteSettings(updated)
                _uiState.update {
                    it.copy(
                        actionMessage = if (clean.isEmpty()) "已還原預設自動簽到時間" else "已設定每日自動簽到時間：$clean",
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "設定簽到時間失敗（格式如 08:30）"))
                }
            }
        }
    }

    fun updateRedactSettings(enabled: Boolean, personal: Boolean, words: List<String>) {
        val cleanWords = words.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val updated = api.setRedactSettings(
                    redact = enabled,
                    redactPersonal = personal,
                    redactWords = cleanWords,
                )
                applyRemoteSettings(updated)
                _uiState.update {
                    it.copy(actionMessage = if (enabled) "已套用隱私脫敏設定" else "已關閉隱私脫敏")
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新隱私脫敏設定失敗"))
                }
            }
        }
    }

    fun saveBarkSettings(server: String, key: String, daily: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val zone = TimeZone.getDefault().id
                val updated = api.setBarkSettings(
                    server = server.trim(),
                    key = key.trim().ifEmpty { null },
                    daily = daily.trim(),
                    zone = zone,
                )
                applyRemoteSettings(updated)
                _uiState.update { it.copy(actionMessage = "已儲存 Bark 推播設定") }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "儲存 Bark 設定失敗"))
                }
            }
        }
    }

    fun sendBarkTest() {
        if (_uiState.value.isTestingBark) return
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingBark = true, errorMessage = null, actionMessage = null) }
            try {
                api.testBark()
                _uiState.update { it.copy(isTestingBark = false, actionMessage = "已發送 Bark 測試通知，請留意手機推播") }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isTestingBark = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "Bark 測試推播失敗，請檢查 Device Key"),
                    )
                }
            }
        }
    }

    fun loadCallerKeyModels() {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingKeyModels = true) }
            runCatching { api.getCallerKeyModels() }
                .onSuccess { resp ->
                    _uiState.update {
                        it.copy(
                            isLoadingKeyModels = false,
                            availableKeyModels = resp.models,
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isLoadingKeyModels = false,
                            errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法載入模型權限清單"),
                        )
                    }
                }
        }
    }

    fun updateCallerKeyKinds(id: String, allowNonChatKinds: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val resp = api.callerKeyAction(
                    "kinds-key",
                    CallerKeyChangeRequest(
                        key = id,
                        kinds = allowNonChatKinds,
                    ),
                )
                _uiState.update {
                    it.copy(
                        callerKeys = resp.keys,
                        actionMessage = if (allowNonChatKinds) {
                            "已允許此金鑰拉取生圖／影片／向量等非對話模型"
                        } else {
                            "已將此金鑰改為預設僅列對話模型"
                        },
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新多媒體模型權限失敗"))
                }
            }
        }
    }

    fun setShowNonChatModels(enabled: Boolean) {
        viewModelScope.launch {
            onSaveShowNonChatModels(enabled)
            _uiState.update {
                it.copy(
                    actionMessage = if (enabled) {
                        "模型頁已開啟顯示生圖與非對話模型"
                    } else {
                        "模型頁已切換為預設過濾生圖與非對話模型"
                    },
                )
            }
        }
    }

    fun updateCallerKeyModels(id: String, selectedModels: List<String>) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val resp = api.callerKeyAction(
                    "models-key",
                    CallerKeyChangeRequest(
                        key = id,
                        models = selectedModels,
                        noModels = false,
                    ),
                )
                _uiState.update {
                    it.copy(
                        callerKeys = resp.keys,
                        actionMessage = if (selectedModels.isEmpty()) {
                            "已將此金鑰設為允許全部模型"
                        } else {
                            "已更新金鑰模型權限（限 ${selectedModels.size} 個模型）"
                        },
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新模型權限失敗"))
                }
            }
        }
    }

    fun saveProxy(name: String, url: String, user: String = "", pass: String = "") {
        val cleanName = name.trim()
        val cleanUrl = url.trim()
        if (cleanName.isBlank() || cleanUrl.isBlank()) {
            _uiState.update { it.copy(errorMessage = "請輸入代理名稱與代理位址") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val settings = api.saveProxy(
                    ProxySaveRequest(
                        name = cleanName,
                        url = cleanUrl,
                        user = user.trim(),
                        pass = pass,
                    ),
                )
                _uiState.update {
                    it.copy(
                        globalProxy = settings.proxy,
                        savedProxies = settings.proxies,
                        actionMessage = "已儲存代理：$cleanName",
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "儲存代理失敗"))
                }
            }
        }
    }

    fun deleteProxy(proxy: SavedProxyDto) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val settings = api.deleteProxy(proxy.id)
                _uiState.update {
                    it.copy(
                        globalProxy = settings.proxy,
                        savedProxies = settings.proxies,
                        actionMessage = "已刪除代理：${proxy.name}",
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法刪除此代理（可能正在被全域或平台使用）"))
                }
            }
        }
    }

    fun testProxy(proxy: SavedProxyDto) {
        if (_uiState.value.testingProxyId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(testingProxyId = proxy.id, errorMessage = null, actionMessage = null) }
            try {
                val result = api.testProxy(ProxyTestRequest(id = proxy.id))
                _uiState.update { prev ->
                    prev.copy(
                        testingProxyId = null,
                        proxyTestResults = prev.proxyTestResults + (proxy.id to result),
                        actionMessage = if (result.ok) {
                            "${proxy.name} 測試通過（${result.ms} ms${if (result.loc.isNotBlank()) " · ${result.loc}" else ""}）"
                        } else {
                            "${proxy.name} 連線失敗：${MagpieMessageLocalizer.localizeErrorOrHint(result.error.ifBlank { result.why }, "無法連線")}"
                        },
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        testingProxyId = null,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "代理測速失敗"),
                    )
                }
            }
        }
    }

    fun setGlobalProxy(proxyRef: String, displayName: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val settings = api.setGlobalProxy(proxyRef)
                _uiState.update {
                    it.copy(
                        globalProxy = settings.proxy,
                        savedProxies = settings.proxies,
                        actionMessage = if (proxyRef.isBlank()) {
                            "已切回全域直連／自動模式"
                        } else {
                            "已設為全域上游代理：${displayName.ifBlank { proxyRef }}"
                        },
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "切換全域代理失敗"))
                }
            }
        }
    }

    fun exportBackup(
        passphrase: String,
        includeKeys: Boolean,
        includeSignIns: Boolean,
        onFileReady: (bytes: ByteArray, suggestedFileName: String) -> Unit,
    ) {
        if (_uiState.value.isBackupBusy) return
        if (passphrase.isBlank()) {
            _uiState.update { it.copy(errorMessage = "請先設定備份密碼（還原時需輸入相同密碼）") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true, errorMessage = null, actionMessage = null) }
            try {
                val resp = api.exportBackup(
                    BackupExportRequest(
                        pass = passphrase,
                        keys = includeKeys,
                        signIns = includeSignIns,
                        usage = true,
                    ),
                )
                val resolvedFile = resolveBackupPath(resp.path)
                val bytes = withContext(Dispatchers.IO) {
                    if (resolvedFile == null || !resolvedFile.isFile) {
                        throw IllegalStateException("找不到核心產生的備份檔案（${resp.path}）")
                    }
                    val data = resolvedFile.readBytes()
                    runCatching { resolvedFile.delete() }
                    data
                }
                val fileName = resolvedFile?.name ?: "magpie-backup.magpie"
                _uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        actionMessage = "已產生備份（${resp.providers} 個平台 · ${resp.signIns} 個登入憑證），請選擇儲存位置",
                    )
                }
                onFileReady(bytes, fileName)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "匯出備份失敗"),
                    )
                }
            }
        }
    }

    fun importBackup(bytes: ByteArray, passphrase: String) {
        if (_uiState.value.isBackupBusy) return
        if (passphrase.isBlank()) {
            _uiState.update { it.copy(errorMessage = "請輸入這份備份的密碼（必填）") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true, errorMessage = null, actionMessage = null) }
            try {
                val b64 = withContext(Dispatchers.Default) {
                    Base64.encodeToString(bytes, Base64.NO_WRAP)
                }
                api.importBackup(
                    BackupImportRequest(
                        data = b64,
                        pass = passphrase,
                        agents = false,
                        signIns = true,
                        usage = true,
                    ),
                )
                _uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        actionMessage = "已成功還原 Magpie 備份；切換頁面後會重新整理平台與模型",
                    )
                }
                refreshKeys()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isBackupBusy = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "還原備份失敗，請確認密碼是否正確"),
                    )
                }
            }
        }
    }

    private fun resolveBackupPath(rawPath: String): File? {
        val trimmed = rawPath.trim()
        if (trimmed.isBlank()) return null
        val home = magpieHomeDir
        val isAbsoluteInput = File(trimmed).isAbsolute
        val candidate = when {
            trimmed.startsWith("~/") && home != null -> File(home, trimmed.removePrefix("~/"))
            isAbsoluteInput -> File(trimmed)
            home != null -> File(home, trimmed)
            else -> File(trimmed)
        }
        if (home != null && !isAbsoluteInput) {
            val baseCanonical = runCatching { home.canonicalFile }.getOrNull() ?: return null
            val targetCanonical = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
            if (targetCanonical != baseCanonical &&
                !targetCanonical.path.startsWith(baseCanonical.path + File.separator)
            ) {
                return null
            }
        }
        return candidate
    }

    fun updateGatewayPort(port: Int) {
        if (port !in 1024..65535) {
            _uiState.update { it.copy(errorMessage = "閘道埠號必須介於 1024 與 65535 之間") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                if (runtimeState.value.status == GatewayStatus.RUNNING) {
                    api.setPort(port)
                }
                onSavePort(port)
                onUpdateRuntimePort(port)
                _uiState.update { it.copy(gatewayPort = port, actionMessage = "閘道埠號已更新為 $port") }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新閘道埠號失敗")) }
            }
        }
    }

    fun addCallerKey(name: String) {
        val label = name.trim().ifEmpty { "API Key" }
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val resp = api.callerKeyAction("add-key", CallerKeyChangeRequest(name = label))
                _uiState.update {
                    it.copy(
                        callerKeys = resp.keys,
                        freshSecret = resp.secret.ifBlank { null },
                        actionMessage = "已建立 API Key：$label",
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "建立 API Key 失敗")) }
            }
        }
    }

    fun rotateCallerKey(id: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val resp = api.callerKeyAction("rotate-key", CallerKeyChangeRequest(key = id))
                _uiState.update {
                    it.copy(
                        callerKeys = resp.keys,
                        freshSecret = resp.secret.ifBlank { null },
                        actionMessage = "已輪換 API Key",
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "輪換 API Key 失敗")) }
            }
        }
    }

    fun copyCallerKey(id: String, onSecretReady: ((String) -> Unit)? = null) {
        viewModelScope.launch {
            try {
                val resp = api.callerKeyAction("copy-key", CallerKeyChangeRequest(key = id))
                if (resp.secret.isNotBlank()) {
                    _uiState.update { it.copy(freshSecret = resp.secret) }
                    onSecretReady?.invoke(resp.secret)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法複製 API Key")) }
            }
        }
    }

    fun toggleCallerKey(id: String, enabled: Boolean) {
        val currentState = _uiState.value
        if (!enabled && !lanGuard.canDisableOrRemoveKey(currentState.callerKeys, id, currentState.lanEnabled)) {
            _uiState.update {
                it.copy(errorMessage = "區網共用開啟時，無法停用最後一組啟用中的 API Key；請先新增其他金鑰或關閉區網共用。")
            }
            return
        }
        viewModelScope.launch {
            try {
                val action = if (enabled) "on-key" else "off-key"
                val resp = api.callerKeyAction(action, CallerKeyChangeRequest(key = id))
                _uiState.update { it.copy(callerKeys = resp.keys) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新金鑰狀態失敗")) }
            }
        }
    }

    fun deleteCallerKey(id: String) {
        val currentState = _uiState.value
        if (!lanGuard.canDisableOrRemoveKey(currentState.callerKeys, id, currentState.lanEnabled)) {
            _uiState.update {
                it.copy(errorMessage = "區網共用開啟時，無法刪除最後一組啟用中的 API Key；請先新增其他金鑰或關閉區網共用。")
            }
            return
        }
        viewModelScope.launch {
            try {
                val resp = api.callerKeyAction("remove-key", CallerKeyChangeRequest(key = id))
                _uiState.update {
                    it.copy(
                        callerKeys = resp.keys,
                        actionMessage = "已刪除 API Key",
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "刪除 API Key 失敗")) }
            }
        }
    }

    fun setBootAutoStart(enabled: Boolean) {
        viewModelScope.launch {
            onSaveBootAutoStart(enabled)
        }
    }

    fun setLanKeepAliveLock(enabled: Boolean) {
        viewModelScope.launch {
            onSaveLanKeepAliveLock(enabled)
        }
    }

    fun setKeepAlivePowerMode(mode: KeepAlivePowerMode) {
        viewModelScope.launch {
            onSaveKeepAlivePowerMode(mode)
        }
    }

    fun setFloatingNavBar(enabled: Boolean) {
        viewModelScope.launch {
            onSaveFloatingNavBar(enabled)
        }
    }

    fun setMochiLiquidGlass(enabled: Boolean) {
        viewModelScope.launch {
            onSaveMochiLiquidGlass(enabled)
            _uiState.update {
                it.copy(
                    actionMessage = if (enabled) "已開啟 iOS 液態玻璃材質" else "已切換至純實色 iOS 材質",
                )
            }
        }
    }

    fun setMochiPureBlackDark(enabled: Boolean) {
        viewModelScope.launch {
            onSaveMochiPureBlackDark(enabled)
            _uiState.update {
                it.copy(
                    actionMessage = if (enabled) "深色模式已切換為純黑 OLED 背景" else "深色模式已切換為分層深灰背景",
                )
            }
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            onSaveAppLanguage(language)
        }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            onSaveAutoCheckUpdates(enabled)
        }
    }

    fun openUpdateSheet() {
        if (_uiState.value.availableUpdate != null) {
            _uiState.update { it.copy(showUpdateSheet = true) }
        }
    }

    fun dismissUpdateSheet() {
        _uiState.update { it.copy(showUpdateSheet = false) }
    }

    fun ignoreUpdateVersion(version: String) {
        viewModelScope.launch {
            onSaveIgnoredUpdateVersion(version)
            _uiState.update {
                it.copy(
                    showUpdateSheet = false,
                    actionMessage = "已略過 $version 的自動更新提醒",
                )
            }
        }
    }

    fun checkForUpdates(manual: Boolean) {
        val checker = updateChecker ?: return
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            val prefs = runCatching { userSettingsFlow.first() }.getOrDefault(UserSettings())
            val now = System.currentTimeMillis()
            if (!manual && !AppUpdateChecker.shouldAutoCheck(prefs.autoCheckUpdates, prefs.lastUpdateCheckMs, now)) {
                return@launch
            }
            _uiState.update {
                it.copy(
                    isCheckingUpdate = true,
                    errorMessage = if (manual) null else it.errorMessage,
                    actionMessage = if (manual) null else it.actionMessage,
                )
            }
            val result = checker.check(
                currentVersionName = currentVersionName,
                currentVersionCode = currentVersionCode,
            )
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    runCatching { onSaveLastUpdateCheckMs(now) }
                    val ignored = !manual && prefs.ignoredUpdateVersion.equals(result.info.version, ignoreCase = true)
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = result.info,
                            showUpdateSheet = manual || !ignored,
                            updateStatusText = "發現新版本 ${result.info.version}",
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    runCatching { onSaveLastUpdateCheckMs(now) }
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            showUpdateSheet = false,
                            updateStatusText = "已是最新版本（v$currentVersionName）",
                            actionMessage = if (manual) "已是最新版本（v$currentVersionName）" else it.actionMessage,
                        )
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            errorMessage = if (manual) {
                                MagpieMessageLocalizer.localizeErrorOrHint(result.message, "檢查更新失敗，請稍後重試")
                            } else {
                                it.errorMessage
                            },
                        )
                    }
                }
            }
        }
    }

    fun loadNotices() {
        val thirdParty = runCatching { noticesLoader() }
            .getOrDefault("Magpie Core is licensed under the MIT License (yetone/magpie).")
        val notice = runCatching { noticeSummaryLoader() }.getOrDefault("").ifBlank { thirdParty }
        val shellLicense = runCatching { shellLicenseLoader() }.getOrDefault("").ifBlank {
            "GNU General Public License v3.0 (GPL-3.0)\n\nCopyright (c) 2026 Solitude\nhttps://github.com/Solitudeit/Magpie"
        }
        _uiState.update {
            it.copy(
                noticesText = thirdParty,
                licenseDocuments = LicenseDocuments(
                    noticeText = notice,
                    shellLicenseText = shellLicense,
                    thirdPartyNoticesText = thirdParty,
                ),
            )
        }
    }

    fun clearNotices() {
        _uiState.update { it.copy(noticesText = null, licenseDocuments = null) }
    }

    fun loadFrpcConfig() {
        val store = frpcConfigStore ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val content = runCatching { store.readConfig() }.getOrDefault("")
            _uiState.update {
                it.copy(
                    frpcConfigText = content,
                    frpcConfigLoaded = true,
                    frpcCertsDirPath = store.certsDir.absolutePath,
                )
            }
        }
    }

    fun saveFrpcConfig(content: String, restartIfRunning: Boolean = false) {
        val store = frpcConfigStore ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                withContext(Dispatchers.IO) {
                    store.writeConfig(content)
                }
                _uiState.update { it.copy(frpcConfigText = content, frpcConfigLoaded = true) }
                if (restartIfRunning) {
                    val err = FrpcConfigStore.validateConfig(content)
                    if (err != null) {
                        _uiState.update { it.copy(errorMessage = err) }
                        return@launch
                    }
                    onRestartFrpc()
                    _uiState.update { it.copy(actionMessage = "已儲存 frpc.toml 並重新啟動 FRPC") }
                } else {
                    _uiState.update { it.copy(actionMessage = "已儲存 frpc.toml 設定") }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = "儲存 frpc.toml 失敗：${e.message ?: "未知錯誤"}") }
            }
        }
    }

    fun setFrpcEnabled(enabled: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            if (enabled) {
                val store = frpcConfigStore
                val content = if (store != null) {
                    withContext(Dispatchers.IO) { store.readConfig() }
                } else {
                    _uiState.value.frpcConfigText
                }
                val err = FrpcConfigStore.validateConfig(content)
                if (err != null) {
                    onSaveFrpcEnabled(false)
                    _uiState.update { it.copy(errorMessage = err) }
                    return@launch
                }
                onSaveFrpcEnabled(true)
                onStartFrpc()
                _uiState.update { it.copy(actionMessage = "已啟動內建 FRPC") }
            } else {
                onSaveFrpcEnabled(false)
                onStopFrpc()
                _uiState.update { it.copy(actionMessage = "已關閉內建 FRPC") }
            }
        }
    }

    fun setFrpcAutoStartWithGateway(enabled: Boolean) {
        viewModelScope.launch {
            onSaveFrpcAutoStart(enabled)
            _uiState.update {
                it.copy(
                    actionMessage = if (enabled) "已開啟隨閘道自動啟動 FRPC" else "已關閉隨閘道自動啟動 FRPC",
                )
            }
        }
    }

    fun clearFrpcLogs() {
        onClearFrpcLogs()
    }

    fun enableFrpcRemoteSecurityProtection() {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                var createdSecret: String? = null
                if (_uiState.value.callerKeys.none { !it.off }) {
                    val created = api.callerKeyAction("add-key", CallerKeyChangeRequest(name = "FRPC Remote"))
                    createdSecret = created.secret.takeIf { it.isNotBlank() }
                }
                api.setTunnels(true)
                val updated = api.setLocalKey(true)
                applyRemoteSettings(updated)
                val keys = runCatching { api.getCallerKeys().keys }.getOrNull()
                _uiState.update { prev ->
                    prev.copy(
                        callerKeys = keys ?: prev.callerKeys,
                        freshSecret = createdSecret ?: prev.freshSecret,
                        actionMessage = if (createdSecret != null) {
                            "已建立異地金鑰並開啟回環／隧道金鑰防護"
                        } else {
                            "已開啟回環與隧道金鑰防護，異地請求必須攜帶 API Key"
                        },
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "開啟遠端安全防護失敗"))
                }
            }
        }
    }

    fun consumeFreshSecret() {
        _uiState.update { it.copy(freshSecret = null) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(actionMessage = null, errorMessage = null) }
    }
}
