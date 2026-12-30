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
import com.magpie.android.ui.providers.SignInFlowHelper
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

data class CheckinAccountItem(
    val key: String,
    val by: String,
    val user: String,
    val displayName: String,
    val autoEnabled: Boolean,
    val latestRecord: CheckinResultDto? = null,
    val balanceText: String = "",
)

data class CheckinChannelItem(
    val key: String,
    val by: String,
    val kind: CheckinChannelKind,
    val providerId: String,
    val displayName: String,
    val iconHint: String,
    val autoEnabled: Boolean,
    val records: List<CheckinResultDto> = emptyList(),
    val accounts: List<CheckinAccountItem> = emptyList(),
    val disabledAccountCount: Int = 0,
) {
    /** Total countable accounts (falls back to records or 1 when core omits checkinAccounts). */
    val totalAccountCount: Int
        get() = when {
            accounts.isNotEmpty() -> accounts.size
            records.isNotEmpty() -> records.size
            else -> 1
        }

    /** Number of accounts that have already succeeded today. */
    val checkedAccountCount: Int
        get() = when {
            accounts.isNotEmpty() -> accounts.count { acct ->
                MagpieMessageLocalizer.isCheckinSucceeded(acct.latestRecord?.outcome.orEmpty())
            }
            records.isNotEmpty() -> records.count { rec ->
                MagpieMessageLocalizer.isCheckinSucceeded(rec.outcome)
            }
            else -> 0
        }
}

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
    val checkingInAccountKey: String? = null,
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
    private var quotaFollowUpJob: Job? = null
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
        quotaFollowUpJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                coroutineScope {
                    val usageDef = async { runCatching { api.getUsage(period) }.getOrNull() }
                    val quotasDef = async {
                        runCatching { api.getQuotasWithStatus(refresh = true, all = false) }
                            .getOrDefault(MagpieApiClient.QuotasFetchResult(emptyList(), false))
                    }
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
                    val quotasResult = quotasDef.await()
                    val quotas = quotasResult.items
                    val settings = settingsDef.await()
                    val fetchedProviders = providersDef.await()?.let(ProviderFilter::visibleProviders)
                    if (fetchedProviders != null) {
                        providersSnapshot = fetchedProviders
                    }
                    val providerIconsMap = providersSnapshot
                        ?.associate { it.id to it.icon }
                        .orEmpty()
                    val page = reqsDef?.await()
                    val channels = settings?.let { buildCheckinChannels(it, providersSnapshot, quotas) }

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

                    // Upstream Go core signals `X-Magpie-Reading: 1` when a background quota read
                    // is still in flight (e.g. a newly signed-in single account). Re-fetch once
                    // shortly after so the landed quota appears automatically.
                    if (quotasResult.readingInProgress) {
                        scheduleQuotaFollowUp()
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
                        checkinChannels = buildCheckinChannels(updatedSettings, providersSnapshot, it.quotas),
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

    fun toggleAccountAutoCheckin(
        channel: CheckinChannelItem,
        account: CheckinAccountItem,
        enabled: Boolean,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val updatedSettings = api.setAccountCheckin(account.key, enabled)
                _uiState.update {
                    it.copy(
                        checkinChannels = buildCheckinChannels(updatedSettings, providersSnapshot, it.quotas),
                        actionMessage = if (enabled) {
                            "已開啟 ${channel.displayName}（${account.displayName}）自動簽到"
                        } else {
                            "已暫停 ${channel.displayName}（${account.displayName}）自動簽到"
                        },
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新帳號自動簽到開關失敗"))
                }
            }
        }
    }

    fun triggerAccountCheckin(channel: CheckinChannelItem, account: CheckinAccountItem) {
        if (_uiState.value.checkingInKey != null ||
            _uiState.value.checkingInAccountKey != null ||
            _uiState.value.isCheckingInAll
        ) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    checkingInAccountKey = account.key,
                    errorMessage = null,
                    actionMessage = null,
                )
            }
            try {
                val result = api.triggerAccountCheckin(account.by, account.key)
                val summary = formatCheckinOutcomeSummary("${channel.displayName}（${account.displayName}）", listOf(result))
                _uiState.update { it.copy(checkingInAccountKey = null, actionMessage = summary) }
                refresh(preservePagination = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val reason = if (SignInFlowHelper.isDesktopEnvironmentError(e.message)) {
                    "網頁簽到需桌面瀏覽器（帳號已保存，無需重導 Cookie）"
                } else {
                    MagpieMessageLocalizer.localizeErrorOrHint(e.message, "請稍後重試")
                }
                _uiState.update {
                    it.copy(
                        checkingInAccountKey = null,
                        errorMessage = "${channel.displayName}（${account.displayName}）簽到失敗：$reason",
                    )
                }
            }
        }
    }

    fun triggerCheckin(channel: CheckinChannelItem) {
        if (_uiState.value.checkingInKey != null ||
            _uiState.value.checkingInAccountKey != null ||
            _uiState.value.isCheckingInAll
        ) return
        viewModelScope.launch {
            _uiState.update { it.copy(checkingInKey = channel.key, errorMessage = null, actionMessage = null) }
            try {
                val results = runCheckinCall(channel)
                val summary = formatCheckinOutcomeSummary(channel.displayName, results)
                _uiState.update { it.copy(checkingInKey = null, actionMessage = summary) }
                refresh(preservePagination = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val reason = if (SignInFlowHelper.isDesktopEnvironmentError(e.message)) {
                    "網頁簽到需桌面瀏覽器（帳號已保存，無需重導 Cookie）"
                } else {
                    MagpieMessageLocalizer.localizeErrorOrHint(e.message, "請稍後重試")
                }
                _uiState.update {
                    it.copy(
                        checkingInKey = null,
                        errorMessage = "${channel.displayName} 簽到失敗：$reason",
                    )
                }
            }
        }
    }

    fun triggerAllCheckins() {
        val channels = _uiState.value.checkinChannels
        if (channels.isEmpty() ||
            _uiState.value.checkingInKey != null ||
            _uiState.value.checkingInAccountKey != null ||
            _uiState.value.isCheckingInAll
        ) return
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

    private suspend fun runCheckinCall(channel: CheckinChannelItem): List<CheckinResultDto> {
        if (channel.accounts.isNotEmpty()) {
            // Check in every account concurrently via `/api/usage/checkin-account` so each account
            // gets its own independent server timeout budget and no account is ever skipped or cut off.
            return coroutineScope {
                channel.accounts.map { acct ->
                    async {
                        runCatching { api.triggerAccountCheckin(acct.by, acct.key) }
                            .getOrElse { err ->
                                if (err is CancellationException) throw err
                                CheckinResultDto(
                                    user = acct.user,
                                    name = acct.displayName,
                                    outcome = "failed",
                                    msg = err.message.orEmpty(),
                                    by = acct.by,
                                )
                            }
                    }
                }.awaitAll()
            }
        }
        return when (channel.kind) {
            CheckinChannelKind.WORKBUDDY -> api.triggerWorkBuddyCheckin()
            CheckinChannelKind.TRAE -> api.triggerTraeCheckin()
            CheckinChannelKind.MINIMAX -> api.triggerMiniMaxCheckin()
            CheckinChannelKind.QODER -> api.triggerQoderCheckin()
            CheckinChannelKind.PLUGIN -> api.triggerPluginCheckin(channel.providerId)
            CheckinChannelKind.RELAY -> api.triggerRelayCheckin(channel.providerId)
        }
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

    private fun scheduleQuotaFollowUp() {
        quotaFollowUpJob?.cancel()
        quotaFollowUpJob = viewModelScope.launch {
            delay(2_500L)
            if (runtimeState.value.status != GatewayStatus.RUNNING) return@launch
            val followUp = runCatching { api.getQuotasWithStatus(refresh = false, all = false) }.getOrNull() ?: return@launch
            _uiState.update { prev ->
                prev.copy(quotas = if (followUp.items.isNotEmpty()) followUp.items else prev.quotas)
            }
        }
    }

    fun refreshSingleQuota(quota: QuotaItemDto, allAccountsForProvider: Boolean = false) {
        val targetUser = if (allAccountsForProvider) "" else quota.user
        val key = "${quota.provider}:$targetUser"
        if (runtimeState.value.status != GatewayStatus.RUNNING || _uiState.value.refreshingQuotaKey != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(refreshingQuotaKey = key, errorMessage = null, actionMessage = null) }
            try {
                val updated = api.refreshQuota(quota.provider, targetUser)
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
            quotas: List<QuotaItemDto> = emptyList(),
        ): List<CheckinChannelItem> {
            val byId = providers?.associateBy { it.id }
            val quotaByKey = quotas
                .filter { it.checkinKey.isNotBlank() }
                .associateBy { it.checkinBy to it.checkinKey }

            fun lookupProvider(id: String): ProviderItemDto? =
                byId?.get(id) ?: byId?.get("$id-plugin")

            // Strictly require at least one active, signed-in account on an enabled provider
            // so unsigned-in / signed-out / disabled platforms NEVER appear in one-click check-in.
            fun hasSignedInAccounts(vararg ids: String): Boolean {
                if (byId == null) return true
                return ids.any { id ->
                    val p = lookupProvider(id) ?: return@any false
                    !p.off && p.effectiveAccounts().any { !it.off && it.user.isNotBlank() }
                }
            }

            fun hasSignedInRelay(id: String): Boolean {
                if (byId == null) return true
                val matched = lookupProvider(id) ?: return false
                if (matched.off) return false
                return matched.effectiveAccounts().any { !it.off && it.user.isNotBlank() } ||
                    matched.hasConfiguredKey()
            }

            fun disabledCountFor(vararg ids: String): Int {
                if (byId == null) return 0
                return ids.mapNotNull(::lookupProvider)
                    .distinctBy { it.id }
                    .sumOf { p -> p.effectiveAccounts().count { it.off } }
            }

            fun resolveAccounts(by: String, records: List<CheckinResultDto>): List<CheckinAccountItem> {
                val matchedDtos = settings.checkinAccounts.filter { it.by == by && it.user.isNotBlank() }
                if (matchedDtos.isEmpty()) return emptyList()
                val usedRecordIdx = HashSet<Int>()
                return matchedDtos.map { acct ->
                    val matchedQuota = quotaByKey[acct.by to acct.key]
                    val exactFromQuota = matchedQuota?.checkin
                    val fallbackFromRecords = if (exactFromQuota == null) {
                        val idx = records.indexOfFirst { rec ->
                            val i = records.indexOf(rec)
                            i !in usedRecordIdx && (
                                (acct.user.isNotBlank() && rec.user.equals(acct.user, ignoreCase = true)) ||
                                    (acct.name.isNotBlank() && rec.name.equals(acct.name, ignoreCase = true))
                                )
                        }
                        if (idx >= 0) {
                            usedRecordIdx.add(idx)
                            records[idx]
                        } else {
                            // Positional fallback for identically named records
                            val nextFree = records.indices.firstOrNull { it !in usedRecordIdx }
                            if (nextFree != null && matchedDtos.size == records.size) {
                                usedRecordIdx.add(nextFree)
                                records[nextFree]
                            } else {
                                null
                            }
                        }
                    } else {
                        null
                    }
                    CheckinAccountItem(
                        key = acct.key,
                        by = acct.by,
                        user = acct.user,
                        displayName = acct.name.ifBlank { acct.user.ifBlank { acct.key } },
                        autoEnabled = acct.on,
                        latestRecord = exactFromQuota ?: fallbackFromRecords,
                        balanceText = matchedQuota?.balance?.trim().orEmpty(),
                    )
                }
            }

            val qoderCN = hasSignedInAccounts("qoder-cn")
            val qoderIntl = hasSignedInAccounts("qoder")
            val qoderName = when {
                qoderCN && qoderIntl -> "Qoder / Qoder CN"
                qoderCN -> "Qoder CN"
                qoderIntl -> "Qoder"
                else -> "Qoder / Qoder CN"
            }
            val minimaxCN = hasSignedInAccounts("minimax-code")
            val minimaxGlobal = hasSignedInAccounts("minimax-code-global")
            val minimaxName = when {
                minimaxCN && minimaxGlobal -> "MiniMax Code"
                minimaxCN -> "MiniMax Code（國內）"
                minimaxGlobal -> "MiniMax Code（國際）"
                else -> "MiniMax Code"
            }
            val out = mutableListOf<CheckinChannelItem>()
            if (settings.workbuddy && hasSignedInAccounts("workbuddy", "workbuddy-cn")) {
                out.add(
                    CheckinChannelItem(
                        key = "workbuddy",
                        by = "",
                        kind = CheckinChannelKind.WORKBUDDY,
                        providerId = "workbuddy",
                        displayName = "WorkBuddy（國內版）",
                        iconHint = "workbuddy-color",
                        autoEnabled = settings.workbuddyCheckin,
                        records = settings.workbuddyCheckins,
                        accounts = resolveAccounts("", settings.workbuddyCheckins),
                        disabledAccountCount = disabledCountFor("workbuddy"),
                    ),
                )
            }
            if (settings.trae && hasSignedInAccounts("trae-cn", "trae")) {
                out.add(
                    CheckinChannelItem(
                        key = "trae",
                        by = "trae",
                        kind = CheckinChannelKind.TRAE,
                        providerId = "trae",
                        displayName = "Trae CN",
                        iconHint = "trae",
                        autoEnabled = settings.traeCheckin,
                        records = settings.traeCheckins,
                        accounts = resolveAccounts("trae", settings.traeCheckins),
                        disabledAccountCount = disabledCountFor("trae-cn", "trae"),
                    ),
                )
            }
            if (settings.minimax && (minimaxCN || minimaxGlobal)) {
                out.add(
                    CheckinChannelItem(
                        key = "minimax",
                        by = "minimax",
                        kind = CheckinChannelKind.MINIMAX,
                        providerId = "minimax",
                        displayName = minimaxName,
                        iconHint = "minimax-color",
                        autoEnabled = settings.minimaxCheckin,
                        records = settings.minimaxCheckins,
                        accounts = resolveAccounts("minimax", settings.minimaxCheckins),
                        disabledAccountCount = disabledCountFor("minimax-code", "minimax-code-global"),
                    ),
                )
            }
            if (settings.qoder && (qoderCN || qoderIntl)) {
                out.add(
                    CheckinChannelItem(
                        key = "qoder",
                        by = "qoder",
                        kind = CheckinChannelKind.QODER,
                        providerId = "qoder",
                        displayName = qoderName,
                        iconHint = "qoder",
                        autoEnabled = settings.qoderCheckin,
                        records = settings.qoderCheckins,
                        accounts = resolveAccounts("qoder", settings.qoderCheckins),
                        disabledAccountCount = disabledCountFor("qoder", "qoder-cn"),
                    ),
                )
            }
            settings.checkinPlugins.filter { hasSignedInAccounts(it.id) }.forEach { p ->
                val by = "plugin:${p.id}"
                out.add(
                    CheckinChannelItem(
                        key = by,
                        by = by,
                        kind = CheckinChannelKind.PLUGIN,
                        providerId = p.id,
                        displayName = p.name.ifBlank { p.id },
                        iconHint = lookupProvider(p.id)?.icon.orEmpty().ifBlank { p.id },
                        autoEnabled = p.on,
                        records = p.checkins,
                        accounts = resolveAccounts(by, p.checkins),
                        disabledAccountCount = disabledCountFor(p.id),
                    ),
                )
            }
            settings.checkinRelays.filter { hasSignedInRelay(it.id) }.forEach { r ->
                val by = "relay:${r.id}"
                out.add(
                    CheckinChannelItem(
                        key = by,
                        by = by,
                        kind = CheckinChannelKind.RELAY,
                        providerId = r.id,
                        displayName = r.name.ifBlank { r.id },
                        iconHint = lookupProvider(r.id)?.icon.orEmpty().ifBlank { r.id },
                        autoEnabled = r.on,
                        records = r.checkins,
                        accounts = resolveAccounts(by, r.checkins),
                        disabledAccountCount = disabledCountFor(r.id),
                    ),
                )
            }
            return out
        }

        fun formatCheckinOutcomeSummary(vendorName: String, results: List<CheckinResultDto>): String {
            if (results.isEmpty()) return "$vendorName：今日無待簽到帳號"
            val claimed = results.filter {
                it.outcome.equals("claimed", ignoreCase = true) ||
                    it.outcome.equals("ok", ignoreCase = true) ||
                    it.outcome.equals("checked", ignoreCase = true)
            }
            val already = results.filter {
                it.outcome.equals("done", ignoreCase = true) ||
                    it.outcome.equals("already", ignoreCase = true)
            }
            val succeeded = claimed + already
            val failed = results.filter { !MagpieMessageLocalizer.isCheckinSucceeded(it.outcome) }
            val multi = results.size > 1
            val firstFailReason = failed.firstOrNull()?.let { first ->
                when (first.outcome.trim().lowercase()) {
                    "captcha" -> "需要圖形驗證碼，請至原 App 簽到"
                    "own-app" -> "此平台限制僅能在官方 App 內簽到"
                    "ineligible" -> "目前帳號不符合簽到條件"
                    "inactive" -> "目前沒有進行中的簽到活動"
                    else -> if (SignInFlowHelper.isDesktopEnvironmentError(first.msg)) {
                        "網頁簽到需桌面瀏覽器（帳號已保存，無需重導 Cookie）"
                    } else {
                        MagpieMessageLocalizer.localizeErrorOrHint(first.msg.ifBlank { first.outcome }, "簽到未成功")
                    }
                }
            }.orEmpty()

            return when {
                multi && succeeded.isNotEmpty() && failed.isNotEmpty() -> {
                    val totalCredit = claimed.sumOf { it.credit }
                    val creditSuffix = if (totalCredit > 0) "，+${formatCredit(totalCredit)} 積分" else ""
                    "$vendorName：${succeeded.size}/${results.size} 個帳號成功$creditSuffix，${failed.size} 個失敗（$firstFailReason）"
                }
                claimed.isNotEmpty() -> {
                    val totalCredit = claimed.sumOf { it.credit }
                    val maxStreak = claimed.maxOfOrNull { it.streak } ?: 0
                    val extras = buildList {
                        if (multi) add("${succeeded.size}/${results.size} 個帳號")
                        if (totalCredit > 0) add("+${formatCredit(totalCredit)} 積分")
                        if (maxStreak > 0) add("連簽 $maxStreak 天")
                    }
                    val suffix = if (extras.isNotEmpty()) "（${extras.joinToString(" · ")}）" else ""
                    "$vendorName 簽到成功$suffix"
                }
                already.isNotEmpty() && failed.isEmpty() -> {
                    val totalCredit = already.sumOf { it.credit }
                    val extras = buildList {
                        if (multi) add("${already.size} 個帳號")
                        if (totalCredit > 0) add("+${formatCredit(totalCredit)} 積分")
                    }
                    val suffix = if (extras.isNotEmpty()) "（${extras.joinToString(" · ")}）" else ""
                    "$vendorName 今日已簽到$suffix"
                }
                failed.isNotEmpty() -> {
                    val prefix = if (multi) "$vendorName（${failed.size}/${results.size} 個帳號失敗）" else vendorName
                    "$prefix：$firstFailReason"
                }
                else -> "$vendorName 簽到完成"
            }
        }

        private fun formatCredit(value: Double): String =
            if (value % 1.0 == 0.0) value.toLong().toString() else String.format("%.2f", value)
    }
}
