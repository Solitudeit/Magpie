package com.magpie.android.ui.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magpie.android.api.CheckinResultDto
import com.magpie.android.api.MagpieApiClient
import com.magpie.android.api.ProviderFilter
import com.magpie.android.api.ProviderItemDto
import com.magpie.android.api.QuotaItemDto
import com.magpie.android.api.RequestLogItemDto
import com.magpie.android.api.SettingsResponseDto
import com.magpie.android.api.UsageSummaryDto
import com.magpie.android.core.GatewayRuntimeState
import com.magpie.android.core.GatewayStatus
import com.magpie.android.ui.common.MagpieMessageLocalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CheckinChannelKind {
    WORKBUDDY,
    TRAE,
    MINIMAX,
    QODER,
    PLUGIN,
    RELAY,
}

data class CheckinChannelItem(
    val key: String,
    val kind: CheckinChannelKind,
    val providerId: String,
    val displayName: String,
    val iconHint: String,
    val autoEnabled: Boolean,
    val records: List<CheckinResultDto> = emptyList(),
)

data class ActivityUiState(
    val isRunning: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshingQuotas: Boolean = false,
    val refreshingQuotaKey: String? = null,
    val selectedPeriod: String = "last:24h",
    val searchQuery: String = "",
    val failedOnly: Boolean = false,
    val usage: UsageSummaryDto? = null,
    val quotas: List<QuotaItemDto> = emptyList(),
    val providerIcons: Map<String, String> = emptyMap(),
    val checkinChannels: List<CheckinChannelItem> = emptyList(),
    val checkingInKey: String? = null,
    val isCheckingInAll: Boolean = false,
    val requests: List<RequestLogItemDto> = emptyList(),
    val expandedRowIds: Set<String> = emptySet(),
    val hasMore: Boolean = false,
    val actionMessage: String? = null,
    val errorMessage: String? = null,
)

class ActivityViewModel(
    private val runtimeState: StateFlow<GatewayRuntimeState>,
    private val api: MagpieApiClient,
    private val autoRefreshOnStart: Boolean = true,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ActivityUiState())
    val uiState: StateFlow<ActivityUiState> = _uiState.asStateFlow()

    private var nextOffset = 0
    private var searchJob: Job? = null
    private var refreshJob: Job? = null
    private var providersSnapshot: List<ProviderItemDto>? = null

    init {
        viewModelScope.launch {
            var wasRunning = false
            runtimeState.collect { runtime ->
                val running = runtime.status == GatewayStatus.RUNNING
                val becameRunning = running && !wasRunning
                wasRunning = running
                _uiState.update { it.copy(isRunning = running) }
                if (becameRunning && autoRefreshOnStart) {
                    refresh(preservePagination = false)
                }
            }
        }
    }

    fun refresh(preservePagination: Boolean = false) {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        val period = _uiState.value.selectedPeriod
        val query = _uiState.value.searchQuery
        val failedOnly = _uiState.value.failedOnly
        val keepExistingPages = preservePagination && nextOffset > PAGE_SIZE
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                coroutineScope {
                    val usageDef = async { runCatching { api.getUsage(period) }.getOrNull() }
                    val quotasDef = async { runCatching { api.getQuotas(refresh = false) }.getOrDefault(emptyList()) }
                    val settingsDef = async { runCatching { api.getSettings() }.getOrNull() }
                    val providersDef = async {
                        runCatching { api.getProviders(wait = false) }.getOrNull()
                    }
                    val reqsDef = if (keepExistingPages) {
                        null
                    } else {
                        async {
                            api.getRequests(
                                period = period,
                                offset = 0,
                                limit = PAGE_SIZE,
                                query = query,
                                failedOnly = failedOnly,
                            )
                        }
                    }

                    val usage = usageDef.await()
                    val quotas = quotasDef.await()
                    val settings = settingsDef.await()
                    providersSnapshot = providersDef.await()?.let(ProviderFilter::visibleProviders)
                    val providerIconsMap = providersSnapshot
                        ?.associate { it.id to it.icon }
                        .orEmpty()
                    val page = reqsDef?.await()
                    val channels = settings?.let { buildCheckinChannels(it, providersSnapshot) }

                    if (page != null) {
                        val rows = page.effectiveRows()
                        nextOffset = PAGE_SIZE
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                usage = usage,
                                quotas = quotas,
                                providerIcons = if (providersSnapshot != null) providerIconsMap else it.providerIcons,
                                checkinChannels = channels ?: it.checkinChannels,
                                requests = rows,
                                hasMore = page.hasMorePages(rows.size),
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                usage = usage,
                                quotas = quotas,
                                providerIcons = if (providersSnapshot != null) providerIconsMap else it.providerIcons,
                                checkinChannels = channels ?: it.checkinChannels,
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法載入用量與日誌"),
                    )
                }
            }
        }
    }

    fun toggleAutoCheckin(channel: CheckinChannelItem, enabled: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val updatedSettings = when (channel.kind) {
                    CheckinChannelKind.WORKBUDDY -> api.setWorkBuddyCheckin(enabled)
                    CheckinChannelKind.TRAE -> api.setTraeCheckin(enabled)
                    CheckinChannelKind.MINIMAX -> api.setMiniMaxCheckin(enabled)
                    CheckinChannelKind.QODER -> api.setQoderCheckin(enabled)
                    CheckinChannelKind.PLUGIN -> api.setPluginCheckin(channel.providerId, enabled)
                    CheckinChannelKind.RELAY -> api.setRelayCheckin(channel.providerId, enabled)
                }
                _uiState.update {
                    it.copy(
                        checkinChannels = buildCheckinChannels(updatedSettings, providersSnapshot),
                        actionMessage = if (enabled) {
                            "已開啟 ${channel.displayName} 每日自動簽到"
                        } else {
                            "已關閉 ${channel.displayName} 每日自動簽到"
                        },
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新自動簽到開關失敗")) }
            }
        }
    }

    fun triggerCheckin(channel: CheckinChannelItem) {
        if (_uiState.value.checkingInKey != null || _uiState.value.isCheckingInAll) return
        viewModelScope.launch {
            _uiState.update { it.copy(checkingInKey = channel.key, errorMessage = null, actionMessage = null) }
            try {
                val results = runCheckinCall(channel)
                val summary = formatCheckinOutcomeSummary(channel.displayName, results)
                _uiState.update { it.copy(checkingInKey = null, actionMessage = summary) }
                refresh(preservePagination = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        checkingInKey = null,
                        errorMessage = "${channel.displayName} 簽到失敗：${MagpieMessageLocalizer.localizeErrorOrHint(e.message, "請稍後重試")}",
                    )
                }
            }
        }
    }

    fun triggerAllCheckins() {
        val channels = _uiState.value.checkinChannels
        if (channels.isEmpty() || _uiState.value.checkingInKey != null || _uiState.value.isCheckingInAll) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingInAll = true, errorMessage = null, actionMessage = null) }
            try {
                val summaries = coroutineScope {
                    channels.map { ch ->
                        async {
                            runCatching { runCheckinCall(ch) }
                                .map { formatCheckinOutcomeSummary(ch.displayName, it) }
                                .getOrElse { "${ch.displayName} 失敗" }
                        }
                    }.awaitAll()
                }
                _uiState.update {
                    it.copy(
                        isCheckingInAll = false,
                        actionMessage = summaries.joinToString(" · "),
                    )
                }
                refresh(preservePagination = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isCheckingInAll = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "一鍵簽到失敗"),
                    )
                }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(actionMessage = null, errorMessage = null) }
    }

    private suspend fun runCheckinCall(channel: CheckinChannelItem): List<CheckinResultDto> =
        when (channel.kind) {
            CheckinChannelKind.WORKBUDDY -> api.triggerWorkBuddyCheckin()
            CheckinChannelKind.TRAE -> api.triggerTraeCheckin()
            CheckinChannelKind.MINIMAX -> api.triggerMiniMaxCheckin()
            CheckinChannelKind.QODER -> api.triggerQoderCheckin()
            CheckinChannelKind.PLUGIN -> api.triggerPluginCheckin(channel.providerId)
            CheckinChannelKind.RELAY -> api.triggerRelayCheckin(channel.providerId)
        }

    fun selectPeriod(period: String) {
        if (period == _uiState.value.selectedPeriod) return
        nextOffset = 0
        _uiState.update { it.copy(selectedPeriod = period, requests = emptyList(), hasMore = false) }
        refresh(preservePagination = false)
    }

    fun toggleFailedOnly() {
        val nextFailed = !_uiState.value.failedOnly
        nextOffset = 0
        _uiState.update { it.copy(failedOnly = nextFailed, requests = emptyList(), hasMore = false) }
        refresh(preservePagination = false)
    }

    fun updateSearchQuery(query: String) {
        if (query == _uiState.value.searchQuery) return
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(280L)
            nextOffset = 0
            if (runtimeState.value.status != GatewayStatus.RUNNING) return@launch
            try {
                val page = api.getRequests(
                    period = _uiState.value.selectedPeriod,
                    offset = 0,
                    limit = PAGE_SIZE,
                    query = query,
                    failedOnly = _uiState.value.failedOnly,
                )
                val rows = page.effectiveRows()
                nextOffset = PAGE_SIZE
                _uiState.update {
                    it.copy(
                        requests = rows,
                        hasMore = page.hasMorePages(rows.size),
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "搜尋日誌失敗"))
                }
            }
        }
    }

    fun forceRefreshQuotas() {
        if (runtimeState.value.status != GatewayStatus.RUNNING || _uiState.value.isRefreshingQuotas) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingQuotas = true, errorMessage = null, actionMessage = null) }
            try {
                val quotas = api.getQuotas(refresh = true)
                _uiState.update {
                    it.copy(
                        isRefreshingQuotas = false,
                        quotas = quotas,
                        actionMessage = "已強制刷新所有帳號額度",
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isRefreshingQuotas = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "刷新額度失敗"),
                    )
                }
            }
        }
    }

    fun refreshSingleQuota(quota: QuotaItemDto) {
        val key = "${quota.provider}:${quota.user}"
        if (runtimeState.value.status != GatewayStatus.RUNNING || _uiState.value.refreshingQuotaKey != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(refreshingQuotaKey = key, errorMessage = null, actionMessage = null) }
            try {
                val updated = api.refreshQuota(quota.provider, quota.user)
                _uiState.update {
                    it.copy(
                        refreshingQuotaKey = null,
                        quotas = if (updated.isNotEmpty()) updated else it.quotas,
                        actionMessage = "已刷新 ${quota.name.ifBlank { quota.provider }} 額度",
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        refreshingQuotaKey = null,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "刷新額度失敗"),
                    )
                }
            }
        }
    }

    fun clearUsageHistory() {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                api.clearUsage()
                nextOffset = 0
                _uiState.update {
                    it.copy(
                        requests = emptyList(),
                        hasMore = false,
                        actionMessage = "已清除介面顯示的用量與請求紀錄",
                    )
                }
                refresh(preservePagination = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "清除紀錄失敗"))
                }
            }
        }
    }

    fun loadNextPage() {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        if (_uiState.value.isLoadingMore || !_uiState.value.hasMore) return
        val period = _uiState.value.selectedPeriod
        val query = _uiState.value.searchQuery
        val failedOnly = _uiState.value.failedOnly
        val offset = nextOffset
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, errorMessage = null) }
            try {
                val page = api.getRequests(
                    period = period,
                    offset = offset,
                    limit = PAGE_SIZE,
                    query = query,
                    failedOnly = failedOnly,
                )
                val incoming = page.effectiveRows()
                nextOffset = offset + PAGE_SIZE
                _uiState.update { prev ->
                    val existingKeys = prev.requests.mapTo(HashSet()) { dedupKey(it) }
                    val unique = incoming.filter { dedupKey(it) !in existingKeys }
                    prev.copy(
                        isLoadingMore = false,
                        requests = prev.requests + unique,
                        hasMore = page.hasMorePages(incoming.size) && incoming.isNotEmpty(),
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isLoadingMore = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "載入更多日誌失敗"),
                    )
                }
            }
        }
    }

    fun toggleExpandRow(rowId: String) {
        _uiState.update { prev ->
            val next = if (rowId in prev.expandedRowIds) {
                prev.expandedRowIds - rowId
            } else {
                prev.expandedRowIds + rowId
            }
            prev.copy(expandedRowIds = next)
        }
    }

    private fun dedupKey(row: RequestLogItemDto): String =
        row.id.ifBlank { "${row.time}|${row.model}|${row.provider}|${row.status}|${row.durationMs}|${row.inputTokens}|${row.outputTokens}" }

    companion object {
        const val PAGE_SIZE = 50

        fun buildCheckinChannels(
            settings: SettingsResponseDto,
            providers: List<ProviderItemDto>? = null,
        ): List<CheckinChannelItem> {
            val byId = providers?.associateBy { it.id }
            // providers == null (a failed read) keeps the old list rather than hiding everything.
            fun hasAccounts(id: String): Boolean =
                byId == null || byId[id]?.effectiveAccounts()?.isNotEmpty() == true
            fun hasKeyOrAccounts(id: String): Boolean =
                byId == null || byId[id]?.let {
                    it.effectiveAccounts().isNotEmpty() || it.hasConfiguredKey()
                } == true

            val qoderCN = hasAccounts("qoder-cn")
            val qoderIntl = hasAccounts("qoder")
            val qoderName = when {
                qoderCN && qoderIntl -> "Qoder / Qoder CN"
                qoderCN -> "Qoder CN"
                qoderIntl -> "Qoder"
                else -> "Qoder / Qoder CN"
            }
            val minimaxCN = hasAccounts("minimax-code")
            val minimaxGlobal = hasAccounts("minimax-code-global")
            val minimaxName = when {
                minimaxCN && minimaxGlobal -> "MiniMax Code"
                minimaxCN -> "MiniMax Code（國內）"
                minimaxGlobal -> "MiniMax Code（國際）"
                else -> "MiniMax Code"
            }
            val out = mutableListOf<CheckinChannelItem>()
            if (settings.workbuddy) {
                out.add(
                    CheckinChannelItem(
                        key = "workbuddy",
                        kind = CheckinChannelKind.WORKBUDDY,
                        providerId = "workbuddy",
                        displayName = "WorkBuddy（國內版）",
                        iconHint = "workbuddy-color",
                        autoEnabled = settings.workbuddyCheckin,
                        records = settings.workbuddyCheckins,
                    ),
                )
            }
            if (settings.trae) {
                out.add(
                    CheckinChannelItem(
                        key = "trae",
                        kind = CheckinChannelKind.TRAE,
                        providerId = "trae",
                        displayName = "Trae CN",
                        iconHint = "trae",
                        autoEnabled = settings.traeCheckin,
                        records = settings.traeCheckins,
                    ),
                )
            }
            if (settings.minimax) {
                out.add(
                    CheckinChannelItem(
                        key = "minimax",
                        kind = CheckinChannelKind.MINIMAX,
                        providerId = "minimax",
                        displayName = minimaxName,
                        iconHint = "minimax-color",
                        autoEnabled = settings.minimaxCheckin,
                        records = settings.minimaxCheckins,
                    ),
                )
            }
            if (settings.qoder) {
                out.add(
                    CheckinChannelItem(
                        key = "qoder",
                        kind = CheckinChannelKind.QODER,
                        providerId = "qoder",
                        displayName = qoderName,
                        iconHint = "qoder",
                        autoEnabled = settings.qoderCheckin,
                        records = settings.qoderCheckins,
                    ),
                )
            }
            settings.checkinPlugins.filter { hasAccounts(it.id) }.forEach { p ->
                out.add(
                    CheckinChannelItem(
                        key = "plugin:${p.id}",
                        kind = CheckinChannelKind.PLUGIN,
                        providerId = p.id,
                        displayName = p.name.ifBlank { p.id },
                        iconHint = byId?.get(p.id)?.icon.orEmpty().ifBlank { p.id },
                        autoEnabled = p.on,
                        records = p.checkins,
                    ),
                )
            }
            settings.checkinRelays.filter { hasKeyOrAccounts(it.id) }.forEach { r ->
                out.add(
                    CheckinChannelItem(
                        key = "relay:${r.id}",
                        kind = CheckinChannelKind.RELAY,
                        providerId = r.id,
                        displayName = r.name.ifBlank { r.id },
                        iconHint = byId?.get(r.id)?.icon.orEmpty().ifBlank { r.id },
                        autoEnabled = r.on,
                        records = r.checkins,
                    ),
                )
            }
            return out
        }

        fun formatCheckinOutcomeSummary(vendorName: String, results: List<CheckinResultDto>): String {
            if (results.isEmpty()) return "$vendorName：今日無待簽到帳號"
            val claimed = results.filter { it.outcome.equals("claimed", ignoreCase = true) || it.outcome.equals("ok", ignoreCase = true) || it.outcome.equals("checked", ignoreCase = true) }
            val already = results.filter { it.outcome.equals("done", ignoreCase = true) || it.outcome.equals("already", ignoreCase = true) }
            val failed = results.filter { !MagpieMessageLocalizer.isCheckinSucceeded(it.outcome) }
            return when {
                claimed.isNotEmpty() -> {
                    val totalCredit = claimed.sumOf { it.credit }
                    val maxStreak = claimed.maxOfOrNull { it.streak } ?: 0
                    val extras = buildList {
                        if (totalCredit > 0) add("+${formatCredit(totalCredit)} 積分")
                        if (maxStreak > 0) add("連簽 $maxStreak 天")
                    }
                    val suffix = if (extras.isNotEmpty()) "（${extras.joinToString(" · ")}）" else ""
                    "$vendorName 簽到成功$suffix"
                }
                already.isNotEmpty() && failed.isEmpty() -> {
                    val totalCredit = already.sumOf { it.credit }
                    val suffix = if (totalCredit > 0) "（+${formatCredit(totalCredit)} 積分）" else ""
                    "$vendorName 今日已簽到$suffix"
                }
                failed.isNotEmpty() -> {
                    val first = failed.first()
                    val reason = when (first.outcome.trim().lowercase()) {
                        "captcha" -> "需要圖形驗證碼，請至原 App 簽到"
                        "own-app" -> "此平台限制僅能在官方 App 內簽到"
                        "ineligible" -> "目前帳號不符合簽到條件"
                        "inactive" -> "目前沒有進行中的簽到活動"
                        else -> MagpieMessageLocalizer.localizeErrorOrHint(first.msg.ifBlank { first.outcome }, "簽到未成功")
                    }
                    "$vendorName：$reason"
                }
                else -> "$vendorName 簽到完成"
            }
        }

        private fun formatCredit(value: Double): String =
            if (value % 1.0 == 0.0) value.toLong().toString() else String.format("%.2f", value)
    }
}
