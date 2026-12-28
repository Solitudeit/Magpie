package com.magpie.android.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magpie.android.api.CallerKeyChangeRequest
import com.magpie.android.api.CallerKeyDto
import com.magpie.android.api.MagpieApiClient
import com.magpie.android.api.QuickTestResult
import com.magpie.android.api.QuotaItemDto
import com.magpie.android.api.RequestLogItemDto
import com.magpie.android.api.UsageSummaryDto
import com.magpie.android.core.GatewayRuntimeState
import com.magpie.android.core.GatewayStatus
import com.magpie.android.core.LanGuard
import com.magpie.android.ui.activity.RequestLogMetricsFormatter
import com.magpie.android.ui.common.MagpieMessageLocalizer
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EndpointUrls(
    val openAiBaseUrl: String,
    val anthropicBaseUrl: String,
    val geminiBaseUrl: String,
)

fun buildEndpointUrls(lanEnabled: Boolean, lanIp: String?, gatewayPort: Int): EndpointUrls {
    val host = if (lanEnabled && !lanIp.isNullOrBlank()) lanIp else "127.0.0.1"
    val base = "http://$host:$gatewayPort"
    return EndpointUrls(
        openAiBaseUrl = "$base/v1",
        anthropicBaseUrl = base,
        geminiBaseUrl = "$base/v1beta",
    )
}

data class ActiveProviderBadge(
    val id: String,
    val name: String,
    val icon: String = "",
    val preset: String = "",
)

data class HomeUiState(
    val status: GatewayStatus = GatewayStatus.STOPPED,
    val gatewayPort: Int = 3425,
    val lanEnabled: Boolean = false,
    val lanIp: String? = null,
    val meshIp: String? = null,
    val systemProxyChanged: Boolean = false,
    val currentSystemProxy: String? = null,
    val endpoints: EndpointUrls = buildEndpointUrls(false, null, 3425),
    val primaryKey: CallerKeyDto? = null,
    val revealedKeySecret: String? = null,
    val isKeyRevealed: Boolean = false,
    val isTogglingLan: Boolean = false,
    val availableModels: List<String> = emptyList(),
    val availableModelCount: Int = 0,
    val availableGroupCount: Int = 0,
    val activeProviders: List<ActiveProviderBadge> = emptyList(),
    val quotas: List<QuotaItemDto> = emptyList(),
    val quotasUpdatedAt: String = "",
    val isRefreshing: Boolean = false,
    val isRefreshingQuotas: Boolean = false,
    val selectedPeriod: String = "last:24h",
    val todayCalls: Long = 0L,
    val todayTokens: Long = 0L,
    val todayUsage: UsageSummaryDto? = null,
    val recentRequests: List<RequestLogItemDto> = emptyList(),
    val avgTtftMs: Long? = null,
    val pulseBuckets: List<Int> = List(12) { 0 },
    val isTestingModel: Boolean = false,
    val quickTestResult: QuickTestResult? = null,
    val warningMessage: String? = null,
    val errorMessage: String? = null,
)

class HomeViewModel(
    private val runtimeState: StateFlow<GatewayRuntimeState>,
    private val lanIpFlow: StateFlow<String?>,
    private val api: MagpieApiClient,
    private val lanGuard: LanGuard,
    private val onStartService: () -> Unit,
    private val onStopService: () -> Unit,
    private val onPersistLan: suspend (Boolean) -> Unit,
    private val onUpdateRuntimeLan: (Boolean, String?) -> Unit,
    private val meshIpFlow: StateFlow<String?> = MutableStateFlow(null),
    private val systemProxyFlow: StateFlow<String?> = MutableStateFlow(null),
    private val onRestartService: () -> Unit = onStartService,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
    private var refreshJob: Job? = null
    private var periodJob: Job? = null
    private var lastRefreshElapsedNs: Long = 0L

    init {
        viewModelScope.launch {
            var lastStatus: GatewayStatus? = null
            combine(runtimeState, lanIpFlow, meshIpFlow, systemProxyFlow) { runtime, ip, meshIp, proxy ->
                Quad(runtime, ip, meshIp, proxy)
            }
                .collect { (runtime, ip, meshIp, proxy) ->
                    val statusChanged = runtime.status != lastStatus
                    lastStatus = runtime.status
                    val effectiveLanHost = ip ?: meshIp
                    val proxyChanged = runtime.status == GatewayStatus.RUNNING &&
                        runtime.launchedSystemProxy != proxy
                    _uiState.update { prev ->
                        val nextError = when {
                            runtime.errorMessage != null -> runtime.errorMessage
                            statusChanged && (runtime.status == GatewayStatus.STARTING || runtime.status == GatewayStatus.RUNNING) -> null
                            else -> prev.errorMessage
                        }
                        prev.copy(
                            status = runtime.status,
                            gatewayPort = runtime.gatewayPort,
                            lanEnabled = runtime.lanEnabled,
                            lanIp = ip,
                            meshIp = meshIp,
                            systemProxyChanged = proxyChanged,
                            currentSystemProxy = proxy,
                            endpoints = buildEndpointUrls(runtime.lanEnabled, effectiveLanHost, runtime.gatewayPort),
                            warningMessage = runtime.lanDowngradeWarning,
                            errorMessage = nextError,
                        )
                    }
                    if (statusChanged && runtime.status == GatewayStatus.RUNNING) {
                        refresh()
                    }
                }
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    fun toggleService() {
        when (runtimeState.value.status) {
            GatewayStatus.RUNNING, GatewayStatus.STARTING -> onStopService()
            GatewayStatus.STOPPED, GatewayStatus.ERROR -> onStartService()
        }
    }

    fun restartServiceForProxySync() {
        onRestartService()
    }

    fun toggleLan(enabled: Boolean) {
        if (runtimeState.value.status != GatewayStatus.RUNNING) {
            _uiState.update { it.copy(errorMessage = "請先啟動閘道服務再切換區網模式") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isTogglingLan = true, errorMessage = null) }
            try {
                if (enabled) {
                    val result = lanGuard.enableLanSafely()
                    onPersistLan(true)
                    onUpdateRuntimeLan(true, null)
                    _uiState.update { prev ->
                        prev.copy(
                            isTogglingLan = false,
                            lanEnabled = result.lanActive,
                            revealedKeySecret = result.createdKeySecret ?: prev.revealedKeySecret,
                            endpoints = buildEndpointUrls(result.lanActive, prev.lanIp, prev.gatewayPort),
                        )
                    }
                } else {
                    api.setLan(on = false, newKey = false)
                    onPersistLan(false)
                    onUpdateRuntimeLan(false, null)
                    _uiState.update { prev ->
                        prev.copy(
                            isTogglingLan = false,
                            lanEnabled = false,
                            endpoints = buildEndpointUrls(false, prev.lanIp, prev.gatewayPort),
                        )
                    }
                }
                refresh()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isTogglingLan = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "切換區網共用失敗"),
                    )
                }
            }
        }
    }

    fun revealOrCopyKey(onSecretReady: ((String) -> Unit)? = null) {
        val currentRevealed = _uiState.value.revealedKeySecret
        if (!currentRevealed.isNullOrBlank()) {
            _uiState.update { it.copy(isKeyRevealed = !it.isKeyRevealed) }
            onSecretReady?.invoke(currentRevealed)
            return
        }
        val keyId = _uiState.value.primaryKey?.id
        viewModelScope.launch {
            try {
                val secret = if (keyId != null) {
                    api.callerKeyAction("copy-key", CallerKeyChangeRequest(key = keyId)).secret
                } else {
                    api.callerKeyAction("add-key", CallerKeyChangeRequest(name = "Android Gateway")).secret
                }
                if (secret.isNotBlank()) {
                    _uiState.update {
                        it.copy(
                            revealedKeySecret = secret,
                            isKeyRevealed = true,
                            errorMessage = null,
                        )
                    }
                    onSecretReady?.invoke(secret)
                    refresh()
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法取得 API Key")) }
            }
        }
    }

    fun runQuickTest(modelId: String, reasoningEffort: String? = null) {
        if (modelId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingModel = true, quickTestResult = null, errorMessage = null) }
            val keyToUse = _uiState.value.revealedKeySecret
                ?: runCatching {
                    val primaryId = _uiState.value.primaryKey?.id ?: return@runCatching ""
                    api.callerKeyAction("copy-key", CallerKeyChangeRequest(key = primaryId)).secret
                }.getOrDefault("")
            val effort = reasoningEffort?.trim()?.takeIf { it.isNotEmpty() }
            val prompt = if (effort != null) {
                "Think briefly and reply with OK and the answer to 17 + 25."
            } else {
                "Reply with OK"
            }
            val rawResult = api.quickTestModel(
                modelId = modelId.trim(),
                apiKey = keyToUse,
                prompt = prompt,
                reasoningEffort = effort,
            )
            val result = if (!rawResult.ok && !rawResult.errorMessage.isNullOrBlank()) {
                rawResult.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(rawResult.errorMessage))
            } else {
                rawResult
            }
            _uiState.update { it.copy(isTestingModel = false, quickTestResult = result) }
        }
    }

    fun clearQuickTest() {
        _uiState.update { it.copy(quickTestResult = null, isTestingModel = false) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun selectPeriod(period: String) {
        if (period == _uiState.value.selectedPeriod) return
        _uiState.update { it.copy(selectedPeriod = period) }
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        periodJob?.cancel()
        periodJob = viewModelScope.launch {
            coroutineScope {
                val usageDef = async { runCatching { api.getUsage(period = period) } }
                val reqsDef = async { runCatching { api.getRequests(period = period, limit = 100) } }
                usageDef.await().onSuccess { usage ->
                    _uiState.update {
                        it.copy(
                            todayCalls = usage.effectiveCalls(),
                            todayTokens = usage.effectiveTotalTokens(),
                            todayUsage = usage,
                        )
                    }
                }
                reqsDef.await().onSuccess { page ->
                    val rows = page.effectiveRows()
                    _uiState.update {
                        it.copy(
                            pulseBuckets = RequestLogMetricsFormatter.buildHourlyPulseBuckets(rows),
                            avgTtftMs = RequestLogMetricsFormatter.averageTtftMs(rows),
                            recentRequests = rows.take(8),
                        )
                    }
                }
            }
        }
    }

    fun refreshQuotas(force: Boolean = true) {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingQuotas = true) }
            runCatching { api.getQuotas(refresh = force) }
                .onSuccess { list ->
                    val timeLabel = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
                    _uiState.update {
                        it.copy(
                            quotas = list,
                            quotasUpdatedAt = timeLabel,
                            isRefreshingQuotas = false,
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(isRefreshingQuotas = false) }
                }
        }
    }

    fun refreshIfStale(minIntervalMs: Long = 2_000L) {
        val nowNs = System.nanoTime()
        if (lastRefreshElapsedNs != 0L && (nowNs - lastRefreshElapsedNs) < minIntervalMs * 1_000_000L) {
            return
        }
        refresh()
    }

    fun refresh() {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        lastRefreshElapsedNs = System.nanoTime()
        val period = _uiState.value.selectedPeriod
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
            coroutineScope {
                val keysDef = async { runCatching { api.getCallerKeys() } }
                val groupsDef = async { runCatching { api.getGroups() } }
                val providersDef = async { runCatching { api.getProviders() } }
                val usageDef = async { runCatching { api.getUsage(period = period) } }
                val quotasDef = async { runCatching { api.getQuotas(refresh = false) } }
                val reqsDef = async { runCatching { api.getRequests(period = period, limit = 100) } }

                val keysRes = keysDef.await()
                val groupsRes = groupsDef.await()
                val providersRes = providersDef.await()
                val usageRes = usageDef.await()
                val quotasRes = quotasDef.await()
                val reqsRes = reqsDef.await()

                val timeLabel = if (quotasRes.isSuccess) {
                    LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
                } else {
                    null
                }
                _uiState.update { prev ->
                    var next = prev.copy(isRefreshing = false)
                    keysRes.onSuccess { resp ->
                        val primary = resp.keys.firstOrNull { !it.off && !it.browser && !it.readOnly }
                            ?: resp.keys.firstOrNull()
                        next = next.copy(primaryKey = primary)
                    }
                    groupsRes.onSuccess { resp ->
                        val groupIds = resp.groups.filter { !it.disabled && !it.hidden }
                            .map { it.ref.ifBlank { "group/${it.id}" } }
                        val modelIds = resp.models.map { it.id }.filter { it.isNotBlank() }.distinct()
                        next = next.copy(
                            availableModels = (groupIds + modelIds).distinct(),
                            availableModelCount = modelIds.size,
                            availableGroupCount = groupIds.size,
                        )
                    }
                    providersRes.onSuccess { resp ->
                        val active = resp.providers
                            .filter { !it.off }
                            .map { p ->
                                ActiveProviderBadge(
                                    id = p.id,
                                    name = p.name.ifBlank { p.id },
                                    icon = p.icon,
                                    preset = p.preset,
                                )
                            }
                        next = next.copy(activeProviders = active)
                    }
                    usageRes.onSuccess { usage ->
                        next = next.copy(
                            todayCalls = usage.effectiveCalls(),
                            todayTokens = usage.effectiveTotalTokens(),
                            todayUsage = usage,
                        )
                    }
                    quotasRes.onSuccess { list ->
                        next = next.copy(
                            quotas = list,
                            quotasUpdatedAt = timeLabel ?: next.quotasUpdatedAt,
                        )
                    }
                    reqsRes.onSuccess { page ->
                        val rows = page.effectiveRows()
                        next = next.copy(
                            pulseBuckets = RequestLogMetricsFormatter.buildHourlyPulseBuckets(rows),
                            avgTtftMs = RequestLogMetricsFormatter.averageTtftMs(rows),
                            recentRequests = rows.take(8),
                        )
                    }
                    next
                }
            }
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }
}
