package com.magpie.android.ui.models

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magpie.android.api.CallerKeyChangeRequest
import com.magpie.android.api.CallerKeyDto
import com.magpie.android.api.CatalogModelDto
import com.magpie.android.api.GatewayModelEntryDto
import com.magpie.android.api.MagpieApiClient
import com.magpie.android.api.ProviderFilter
import com.magpie.android.api.ProviderItemDto
import com.magpie.android.api.ProviderModelDto
import com.magpie.android.api.QuickTestResult
import com.magpie.android.core.GatewayRuntimeState
import com.magpie.android.core.GatewayStatus
import com.magpie.android.data.UserSettings
import com.magpie.android.ui.common.MagpieMessageLocalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

data class ModelsUiState(
    val isRunning: Boolean = false,
    val isLoading: Boolean = false,
    val providers: List<ProviderItemDto> = emptyList(),
    val disabledRules: List<String> = emptyList(),
    val callerKeys: List<CallerKeyDto> = emptyList(),
    val showNonChatModels: Boolean = false,
    val bareModelIdsOnly: Boolean = false,
    val isSavingAlias: Boolean = false,
    val aliasSaveError: String? = null,
    val gatewayModels: List<GatewayModelEntryDto> = emptyList(),
    val gatewayModelsSourceLabel: String = "",
    val isLoadingGatewayModels: Boolean = false,
    val gatewayModelsError: String? = null,
    val catalogModels: List<CatalogModelDto> = emptyList(),
    val isLoadingCatalogModels: Boolean = false,
    val isSavingReasoning: Boolean = false,
    val isBatchMatchingReasoning: Boolean = false,
    val isProbingReasoning: Boolean = false,
    val reasoningProbeModelRef: String? = null,
    val reasoningProbeResult: QuickTestResult? = null,
    val actionMessage: String? = null,
    val errorMessage: String? = null,
) {
    val unconfiguredReasoningCount: Int
        get() = providers.sumOf { p ->
            val models = if (showNonChatModels) p.models else p.models.filterNot { ModelsViewModel.isNonChatModel(it) }
            models.count { !it.reasonless && it.activeEfforts().isEmpty() }
        }
    val visibleModelCount: Int
        get() = providers.sumOf { p ->
            if (showNonChatModels) p.models.size else p.models.count { !ModelsViewModel.isNonChatModel(it) }
        }

    val hiddenNonChatCount: Int
        get() = if (showNonChatModels) 0 else providers.sumOf { p ->
            p.models.count { ModelsViewModel.isNonChatModel(it) }
        }

    /** Models that are actually callable with the current switches and disable rules. */
    val enabledModelCount: Int
        get() = providers.sumOf { p ->
            if (p.off) {
                0
            } else {
                p.models.count { m ->
                    val shown = showNonChatModels || !ModelsViewModel.isNonChatModel(m)
                    shown && ModelsViewModel.matchingDisableRule(p.id, m.id, disabledRules) == null
                }
            }
        }

    val disabledModelCount: Int
        get() = (visibleModelCount - enabledModelCount).coerceAtLeast(0)

    val totalModelCount: Int get() = visibleModelCount

    fun aliasFor(providerId: String, modelId: String): String? {
        val target = "$providerId/$modelId"
        for (key in callerKeys) {
            val hit = key.aliases.entries.firstOrNull { (_, v) ->
                v.equals(target, ignoreCase = true)
            }
            if (hit != null) return hit.key
        }
        return null
    }
}

class ModelsViewModel(
    private val runtimeState: StateFlow<GatewayRuntimeState>,
    private val api: MagpieApiClient,
    private val userSettingsFlow: Flow<UserSettings> = emptyFlow(),
    private val autoRefreshOnStart: Boolean = true,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ModelsUiState())
    val uiState: StateFlow<ModelsUiState> = _uiState.asStateFlow()
    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            userSettingsFlow.collect { prefs ->
                _uiState.update { it.copy(showNonChatModels = prefs.showNonChatModels) }
            }
        }
        viewModelScope.launch {
            var wasRunning = false
            runtimeState.collect { runtime ->
                val running = runtime.status == GatewayStatus.RUNNING
                val becameRunning = running && !wasRunning
                wasRunning = running
                _uiState.update { it.copy(isRunning = running) }
                if (becameRunning && autoRefreshOnStart) {
                    refresh()
                }
            }
        }
    }

    fun refresh(clearError: Boolean = true) {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = if (clearError) null else it.errorMessage,
                )
            }
            try {
                coroutineScope {
                    val providersDef = async { api.getProviders(wait = false) }
                    val settingsDef = async { runCatching { api.getSettings() }.getOrNull() }
                    val keysDef = async { runCatching { api.getCallerKeys() }.getOrNull() }
                    val providersResp = providersDef.await()
                    val settingsResp = settingsDef.await()
                    val keysResp = keysDef.await()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            providers = ProviderFilter.visibleProviders(providersResp),
                            disabledRules = settingsResp?.disabledModels ?: it.disabledRules,
                            bareModelIdsOnly = settingsResp?.bareModelIDsOnly ?: it.bareModelIdsOnly,
                            callerKeys = keysResp?.keys ?: it.callerKeys,
                        )
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法載入模型列表"),
                    )
                }
            }
        }
    }

    fun loadCatalogModels() {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        if (_uiState.value.catalogModels.isNotEmpty() || _uiState.value.isLoadingCatalogModels) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCatalogModels = true) }
            try {
                val list = api.getCatalogModels()
                _uiState.update { it.copy(isLoadingCatalogModels = false, catalogModels = list) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(isLoadingCatalogModels = false) }
            }
        }
    }

    fun saveModelEfforts(
        providerId: String,
        modelId: String,
        efforts: List<String>,
        onSuccess: () -> Unit = {},
    ) {
        if (_uiState.value.isSavingReasoning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingReasoning = true, errorMessage = null, actionMessage = null) }
            try {
                api.setProviderModelEfforts(providerId = providerId, modelId = modelId, efforts = efforts)
                _uiState.update {
                    it.copy(
                        isSavingReasoning = false,
                        actionMessage = if (efforts.isEmpty()) {
                            "已還原 $modelId 全部官方思考檔位"
                        } else {
                            "已更新 $modelId 思考檔位（${efforts.joinToString(" / ")}）"
                        },
                    )
                }
                refresh(clearError = false)
                onSuccess()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isSavingReasoning = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新思考檔位失敗"),
                    )
                }
            }
        }
    }

    fun setModelReasonless(
        providerId: String,
        modelId: String,
        reasonless: Boolean,
        onSuccess: () -> Unit = {},
    ) {
        if (_uiState.value.isSavingReasoning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingReasoning = true, errorMessage = null, actionMessage = null) }
            try {
                api.setProviderModelReasonless(providerId = providerId, modelId = modelId, reasonless = reasonless)
                _uiState.update {
                    it.copy(
                        isSavingReasoning = false,
                        actionMessage = if (reasonless) "已關閉 $modelId 的思考請求" else "已重新啟用 $modelId 的思考檔位",
                    )
                }
                refresh(clearError = false)
                onSuccess()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isSavingReasoning = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "切換思考開關失敗"),
                    )
                }
            }
        }
    }

    fun saveModelSameAs(
        providerId: String,
        modelId: String,
        sameAs: String,
        onSuccess: () -> Unit = {},
    ) {
        if (_uiState.value.isSavingReasoning) return
        val clean = sameAs.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingReasoning = true, errorMessage = null, actionMessage = null) }
            try {
                api.setProviderModelSameAs(providerId = providerId, modelId = modelId, sameAs = clean)
                _uiState.update {
                    it.copy(
                        isSavingReasoning = false,
                        actionMessage = if (clean.isEmpty()) {
                            "已解除 $modelId 的官方模型關聯"
                        } else {
                            "已將 $modelId 關聯至官方規格 $clean"
                        },
                    )
                }
                refresh(clearError = false)
                onSuccess()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isSavingReasoning = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "關聯官方模型失敗"),
                    )
                }
            }
        }
    }

    /**
     * One-tap batch auto-match for all models missing reasoning tiers across one provider
     * (or all visible providers when providerId == null). Uses universal official catalog
     * matching (Same As) so users never have to configure dozens of models one by one.
     */
    fun batchAutoMatchOfficialReasoning(providerId: String? = null) {
        if (runtimeState.value.status != GatewayStatus.RUNNING || _uiState.value.isBatchMatchingReasoning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBatchMatchingReasoning = true, errorMessage = null, actionMessage = null) }
            try {
                val catalog = _uiState.value.catalogModels.ifEmpty {
                    runCatching { api.getCatalogModels() }.getOrDefault(emptyList()).also { loaded ->
                        if (loaded.isNotEmpty()) {
                            _uiState.update { it.copy(catalogModels = loaded) }
                        }
                    }
                }
                if (catalog.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isBatchMatchingReasoning = false,
                            errorMessage = "無法取得官方模型目錄，請確認網路連通後重試",
                        )
                    }
                    return@launch
                }

                val showNonChat = _uiState.value.showNonChatModels
                val targetProviders = _uiState.value.providers.filter { providerId == null || it.id == providerId }
                var matchedCount = 0
                var skippedCount = 0
                for (provider in targetProviders) {
                    val candidates = provider.models
                        .filter { showNonChat || !isNonChatModel(it) }
                        .filter { !it.reasonless && it.activeEfforts().isEmpty() && it.same.isBlank() }
                    for (model in candidates) {
                        val best = suggestOfficialModels(model.id, catalog, limit = 1).firstOrNull()
                        if (best != null && isConfidentOfficialMatch(model.id, best.id)) {
                            val ok = runCatching {
                                api.setProviderModelSameAs(provider.id, model.id, best.id)
                            }.isSuccess
                            if (ok) matchedCount++ else skippedCount++
                        } else {
                            skippedCount++
                        }
                    }
                }

                _uiState.update {
                    it.copy(
                        isBatchMatchingReasoning = false,
                        actionMessage = when {
                            matchedCount > 0 -> "已為 $matchedCount 個模型批次關聯官方規格並補齊思考檔位" +
                                (if (skippedCount > 0) "（另有 $skippedCount 個無法自動識別）" else "")
                            skippedCount > 0 -> "未找到可高信心匹配的官方規格（$skippedCount 個模型需手動關聯）"
                            else -> "目前所有可見模型均已具備思考檔位設定"
                        },
                    )
                }
                if (matchedCount > 0) {
                    refresh(clearError = false)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isBatchMatchingReasoning = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "批次補齊思考檔位失敗"),
                    )
                }
            }
        }
    }

    /**
     * Sends a tiny real probe request through the local gateway with the chosen reasoning effort
     * so the user can immediately verify whether the upstream model accepts and actually produces
     * reasoning/thinking output.
     */
    fun probeModelReasoning(providerId: String, modelId: String, effort: String) {
        if (runtimeState.value.status != GatewayStatus.RUNNING || _uiState.value.isProbingReasoning) return
        val fullRef = "$providerId/$modelId"
        val cleanEffort = effort.trim().ifBlank { "high" }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProbingReasoning = true,
                    reasoningProbeModelRef = fullRef,
                    reasoningProbeResult = null,
                    errorMessage = null,
                )
            }
            try {
                val keys = _uiState.value.callerKeys.ifEmpty {
                    runCatching { api.getCallerKeys().keys }.getOrDefault(emptyList())
                }
                val activeKey = keys.firstOrNull { !it.off }
                val secret = if (activeKey != null) {
                    runCatching {
                        api.callerKeyAction("copy-key", CallerKeyChangeRequest(key = activeKey.id)).secret
                    }.getOrDefault("")
                } else {
                    ""
                }
                val raw = api.quickTestModel(
                    modelId = fullRef,
                    apiKey = secret,
                    prompt = "Think step by step briefly: what is 19 * 7? Reply with the final number.",
                    reasoningEffort = cleanEffort,
                    maxTokens = 320,
                )
                val localized = if (!raw.ok && !raw.errorMessage.isNullOrBlank()) {
                    raw.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(raw.errorMessage))
                } else {
                    raw
                }
                _uiState.update {
                    it.copy(
                        isProbingReasoning = false,
                        reasoningProbeModelRef = fullRef,
                        reasoningProbeResult = localized,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isProbingReasoning = false,
                        reasoningProbeModelRef = fullRef,
                        reasoningProbeResult = QuickTestResult(
                            ok = false,
                            replyText = "",
                            latencyMs = 0L,
                            errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "思考實測失敗"),
                            requestedEffort = cleanEffort,
                        ),
                    )
                }
            }
        }
    }

    fun clearReasoningProbe() {
        _uiState.update {
            it.copy(
                isProbingReasoning = false,
                reasoningProbeModelRef = null,
                reasoningProbeResult = null,
            )
        }
    }

    fun prepareAliasEditor() {
        _uiState.update { it.copy(aliasSaveError = null, isSavingAlias = false) }
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        viewModelScope.launch {
            runCatching {
                coroutineScope {
                    val keysDef = async { runCatching { api.getCallerKeys() }.getOrNull() }
                    val settingsDef = async { runCatching { api.getSettings() }.getOrNull() }
                    val keys = keysDef.await()?.keys
                    val settings = settingsDef.await()
                    _uiState.update {
                        it.copy(
                            callerKeys = keys ?: it.callerKeys,
                            bareModelIdsOnly = settings?.bareModelIDsOnly ?: it.bareModelIdsOnly,
                        )
                    }
                }
            }
        }
    }

    fun disableBareIdsOnly() {
        viewModelScope.launch {
            runCatching { api.setBareIds(on = true, only = false) }
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            bareModelIdsOnly = updated.bareModelIDsOnly,
                            actionMessage = "已改為同時保留「平台/模型 ID」與裸模型名，別名現可正常匹配",
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(aliasSaveError = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新裸模型設定失敗"))
                    }
                }
        }
    }

    fun loadGatewayModelsPreview(includeAllKinds: Boolean = false) {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingGatewayModels = true, gatewayModelsError = null) }
            try {
                val keysResp = runCatching { api.getCallerKeys() }.getOrNull()
                val keys = keysResp?.keys ?: _uiState.value.callerKeys
                if (keysResp != null) {
                    _uiState.update { it.copy(callerKeys = keys) }
                }
                val activeKey = keys.firstOrNull { !it.off }
                var secret = ""
                var sourceLabel = "本機直連（未帶 API Key）"
                if (activeKey != null) {
                    val copied = runCatching {
                        api.callerKeyAction("copy-key", CallerKeyChangeRequest(key = activeKey.id))
                    }.getOrNull()
                    if (copied != null && copied.secret.isNotBlank()) {
                        secret = copied.secret
                        sourceLabel = "使用金鑰：${activeKey.name.ifBlank { activeKey.id }}"
                    }
                }
                val resp = api.getGatewayModels(apiKey = secret, includeAllKinds = includeAllKinds)
                _uiState.update {
                    it.copy(
                        isLoadingGatewayModels = false,
                        gatewayModels = resp.data,
                        gatewayModelsSourceLabel = sourceLabel,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isLoadingGatewayModels = false,
                        gatewayModelsError = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法讀取閘道 /v1/models 清單"),
                    )
                }
            }
        }
    }

    fun toggleModelEnabled(providerId: String, modelId: String, enabled: Boolean) {
        val currentRules = _uiState.value.disabledRules
        val scopedId = "$providerId/$modelId"
        val updated = if (enabled) {
            currentRules.filterNot { rule ->
                rule.equals(scopedId, ignoreCase = true) ||
                    rule.equals(modelId, ignoreCase = true)
            }
        } else {
            if (currentRules.any { it.equals(scopedId, ignoreCase = true) || it.equals(modelId, ignoreCase = true) }) {
                currentRules
            } else {
                currentRules + scopedId
            }
        }
        saveDisabledRules(
            rules = updated,
            successMessage = if (enabled) "已啟用 $modelId" else "已停用 $modelId",
        )
    }

    fun addDisabledRule(pattern: String) {
        val trimmed = pattern.trim()
        if (trimmed.isEmpty()) return
        val current = _uiState.value.disabledRules
        if (current.any { it.equals(trimmed, ignoreCase = true) }) {
            _uiState.update { it.copy(actionMessage = "規則 $trimmed 已存在") }
            return
        }
        saveDisabledRules(current + trimmed, "已新增停用規則：$trimmed")
    }

    fun removeDisabledRule(pattern: String) {
        val updated = _uiState.value.disabledRules.filterNot { it.equals(pattern, ignoreCase = true) }
        saveDisabledRules(updated, "已移除停用規則：$pattern")
    }

    fun addCustomModelToProvider(provider: ProviderItemDto, modelId: String) {
        val cleanModel = modelId.trim()
        if (cleanModel.isEmpty()) return
        val existingIds = provider.models.map { it.id }
        if (existingIds.any { it.equals(cleanModel, ignoreCase = true) }) {
            _uiState.update { it.copy(actionMessage = "模型 $cleanModel 已存在於 ${provider.name.ifBlank { provider.id }}") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val payload = buildJsonObject {
                    put("id", provider.id)
                    if (provider.name.isNotBlank()) put("name", provider.name)
                    if (provider.preset.isNotBlank()) put("preset", provider.preset)
                    if (provider.chat.isNotBlank()) put("chat", provider.chat)
                    if (provider.responses.isNotBlank()) put("responses", provider.responses)
                    if (provider.anthropic.isNotBlank()) put("anthropic", provider.anthropic)
                    if (provider.gemini.isNotBlank()) put("gemini", provider.gemini)
                    if (provider.baseAPI.isNotBlank()) put("baseAPI", provider.baseAPI)
                    putJsonArray("models") {
                        (existingIds + cleanModel).forEach { add(it) }
                    }
                }
                api.providerAction("save", payload)
                _uiState.update { it.copy(actionMessage = "已新增模型 $cleanModel") }
                refresh()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "新增模型失敗")) }
            }
        }
    }

    fun saveModelAgentAlias(
        providerId: String,
        modelId: String,
        agentAlias: String,
        displayName: String,
        targetKeyIds: Set<String>? = null,
        onSuccess: () -> Unit = {},
    ) {
        val cleanAlias = agentAlias.trim()
        val cleanDisplay = displayName.trim()
        val targetRef = "$providerId/$modelId"

        if (cleanAlias.isNotEmpty()) {
            val validationError = validateAgentAlias(cleanAlias, providerId, modelId)
            if (validationError != null) {
                _uiState.update { it.copy(aliasSaveError = validationError) }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingAlias = true, aliasSaveError = null, errorMessage = null, actionMessage = null) }
            try {
                // Ensure we have latest keys before mutating aliases
                val freshKeys = runCatching { api.getCallerKeys().keys }.getOrNull()
                if (freshKeys != null) {
                    _uiState.update { it.copy(callerKeys = freshKeys) }
                }

                val nameResult = runCatching { api.setProviderModelName(providerId, modelId, cleanDisplay) }

                val keys = _uiState.value.callerKeys
                val chosenKeys = if (targetKeyIds == null) {
                    keys
                } else {
                    keys.filter { it.id in targetKeyIds }
                }

                var updatedCount = 0
                var unchangedCount = 0
                var lastKeys: List<CallerKeyDto>? = null
                var firstAliasError: String? = null

                for (key in chosenKeys) {
                    val nextAliases = LinkedHashMap<String, String>()
                    key.aliases.forEach { (k, v) ->
                        val sameTarget = v.equals(targetRef, ignoreCase = true)
                        val sameAliasName = cleanAlias.isNotEmpty() && k.equals(cleanAlias, ignoreCase = true)
                        if (!sameTarget && !sameAliasName) {
                            nextAliases[k] = v
                        }
                    }
                    if (cleanAlias.isNotEmpty()) {
                        nextAliases[cleanAlias] = targetRef
                    }
                    if (nextAliases == key.aliases) {
                        unchangedCount++
                        continue
                    }
                    val res = runCatching {
                        api.callerKeyAction(
                            "aliases-key",
                            CallerKeyChangeRequest(key = key.id, aliases = nextAliases),
                        )
                    }
                    if (res.isSuccess) {
                        updatedCount++
                        lastKeys = res.getOrThrow().keys
                    } else if (firstAliasError == null) {
                        firstAliasError = res.exceptionOrNull()?.message
                    }
                }

                if (lastKeys != null) {
                    _uiState.update { it.copy(callerKeys = lastKeys) }
                }

                if (updatedCount == 0 && firstAliasError != null) {
                    val localized = MagpieMessageLocalizer.localizeErrorOrHint(firstAliasError, "更新模型別名失敗")
                    _uiState.update {
                        it.copy(
                            isSavingAlias = false,
                            aliasSaveError = localized,
                        )
                    }
                    return@launch
                }

                val msg = when {
                    cleanAlias.isEmpty() && cleanDisplay.isEmpty() -> "已還原 $modelId 預設名稱"
                    chosenKeys.isEmpty() && cleanAlias.isNotEmpty() ->
                        "尚未建立閘道 API Key，請先至「設定」建立金鑰後再套用別名"
                    updatedCount > 0 ->
                        if (cleanAlias.isEmpty()) "已移除 $modelId 的 Agent 別名" else "已將 Agent 拉取名稱設為 $cleanAlias（原 ID 不變）"
                    unchangedCount > 0 -> "名稱已是最新設定（$cleanAlias）"
                    nameResult.isFailure -> null
                    else -> "模型顯示名稱已更新"
                }

                if (msg == null) {
                    val localized = MagpieMessageLocalizer.localizeErrorOrHint(
                        nameResult.exceptionOrNull()?.message,
                        "更新模型名稱失敗",
                    )
                    _uiState.update { it.copy(isSavingAlias = false, aliasSaveError = localized) }
                    return@launch
                }

                _uiState.update {
                    it.copy(
                        isSavingAlias = false,
                        aliasSaveError = null,
                        actionMessage = msg,
                    )
                }
                refresh(clearError = false)
                onSuccess()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isSavingAlias = false,
                        aliasSaveError = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新模型名稱失敗"),
                    )
                }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(actionMessage = null, errorMessage = null) }
    }

    private fun saveDisabledRules(rules: List<String>, successMessage: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val updated = api.setDisabledModels(rules)
                _uiState.update {
                    it.copy(
                        disabledRules = updated.disabledModels,
                        actionMessage = successMessage,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新模型啟用狀態失敗")) }
            }
        }
    }

    companion object {
        private val NON_CHAT_ID_KEYWORDS = listOf(
            "gpt-image",
            "dall-e",
            "imagen",
            "flux",
            "seedream",
            "grok-imagine",
            "midjourney",
            "stable-diffusion",
            "ideogram",
            "recraft",
            "kolors",
            "cogview",
            "wanx",
            "jimeng",
            "qwen-image",
            "gemini-2.0-flash-preview-image",
            "-image-generation",
            "-image-preview",
            "sora",
            "veo-",
            "kling",
            "hailuo",
            "text-embedding",
            "embedding",
            "bge-",
            "rerank",
            "whisper",
            "tts-",
            "-tts",
            "transcribe",
            "moderation",
        )

        fun isNonChatModel(model: ProviderModelDto): Boolean {
            val k = model.kind.trim().lowercase()
            if (k.isNotEmpty() && k != "chat") return true
            val id = model.id.trim().lowercase()
            if (id.isEmpty()) return false
            return NON_CHAT_ID_KEYWORDS.any { id.contains(it) }
        }

        fun validateAgentAlias(alias: String, providerId: String, modelId: String): String? {
            val trimmed = alias.trim()
            if (trimmed.isEmpty()) return null
            if (trimmed.length > 120) return "別名長度不可超過 120 個字元"
            if (trimmed.any { it.isWhitespace() || it.isISOControl() }) {
                return "別名不可包含空白字元，請改用 - 或 _（例如 claude-sonnet）"
            }
            if (trimmed.contains('*') || trimmed.startsWith("re:", ignoreCase = true)) {
                return "別名不可包含 * 或以 re: 開頭"
            }
            if (trimmed.equals("$providerId/$modelId", ignoreCase = true)) {
                return "別名必須與原始「$providerId/$modelId」不同"
            }
            return null
        }

        fun matchingDisableRule(providerId: String, modelId: String, rules: List<String>): String? {
            val scoped = "$providerId/$modelId".lowercase()
            val plain = modelId.lowercase()
            return rules.firstOrNull { rule ->
                val r = rule.trim().lowercase()
                if (r.isEmpty()) return@firstOrNull false
                if (!r.contains('*') && !r.contains('?')) {
                    r == scoped || r == plain
                } else {
                    globMatches(r, scoped) || globMatches(r, plain)
                }
            }
        }

        private fun globMatches(pattern: String, text: String): Boolean {
            val regexStr = buildString {
                append('^')
                for (ch in pattern) {
                    when (ch) {
                        '*' -> append(".*")
                        '?' -> append('.')
                        in ".+^$()[]{}|\\" -> {
                            append('\\')
                            append(ch)
                        }
                        else -> append(ch)
                    }
                }
                append('$')
            }
            return Regex(regexStr).matches(text)
        }

        /**
         * Suggests the closest official catalog models for an arbitrary/renamed model ID
         * using token-overlap + normalized substring scoring (completely platform-agnostic).
         */
        fun suggestOfficialModels(
            rawModelId: String,
            catalog: List<CatalogModelDto>,
            limit: Int = 6,
        ): List<CatalogModelDto> {
            if (catalog.isEmpty()) return emptyList()
            val cleaned = rawModelId.substringAfterLast('/').lowercase()
                .replace('_', '-').replace('.', '-').replace(' ', '-')
            val queryTokens = cleaned.split('-').filter { it.isNotBlank() }.toSet()
            if (queryTokens.isEmpty()) return catalog.take(limit)

            return catalog.asSequence()
                .mapNotNull { entry ->
                    val target = entry.id.lowercase().replace('_', '-').replace('.', '-')
                    val targetTokens = target.split('-').filter { it.isNotBlank() }.toSet()
                    val shared = queryTokens.intersect(targetTokens)
                    var score = shared.size * 10
                    if (cleaned.contains(target) || target.contains(cleaned)) score += 25
                    val sharedDigits = shared.count { tok -> tok.any { it.isDigit() } }
                    score += sharedDigits * 8
                    if (score <= 0) null else entry to score
                }
                .sortedWith(compareByDescending<Pair<CatalogModelDto, Int>> { it.second }.thenBy { it.first.id.length })
                .take(limit)
                .map { it.first }
                .toList()
        }

        /**
         * Guards batch auto-matching against weak false positives: requires strong normalized
         * substring containment or >= 2 shared tokens including a shared version/numeric token.
         */
        fun isConfidentOfficialMatch(rawModelId: String, catalogId: String): Boolean {
            val cleaned = rawModelId.substringAfterLast('/').lowercase()
                .replace('_', '-').replace('.', '-').replace(' ', '-')
            val target = catalogId.lowercase().replace('_', '-').replace('.', '-')
            if (cleaned.isEmpty() || target.isEmpty()) return false
            if (cleaned == target) return true
            if (target.length >= 6 && cleaned.contains(target)) return true
            val qTokens = cleaned.split('-').filter { it.isNotBlank() }.toSet()
            val tTokens = target.split('-').filter { it.isNotBlank() }.toSet()
            val shared = qTokens.intersect(tTokens)
            val sharedDigits = shared.count { tok -> tok.any { it.isDigit() } }
            return shared.size >= 3 && sharedDigits >= 1
        }
    }
}
