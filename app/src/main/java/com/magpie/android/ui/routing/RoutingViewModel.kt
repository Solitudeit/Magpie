package com.magpie.android.ui.routing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magpie.android.api.CallerKeyChangeRequest
import com.magpie.android.api.GroupsResponseDto
import com.magpie.android.api.MagpieApiClient
import com.magpie.android.api.ModelRefDto
import com.magpie.android.api.ModelSpeedDto
import com.magpie.android.api.ProviderAccountDto
import com.magpie.android.api.ProviderItemDto
import com.magpie.android.api.QuotaItemDto
import com.magpie.android.api.RoutingDefaultsDto
import com.magpie.android.api.RoutingGroupDto
import com.magpie.android.api.RoutingRuleDto
import com.magpie.android.core.GatewayRuntimeState
import com.magpie.android.core.GatewayStatus
import com.magpie.android.ui.common.MagpieMessageLocalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class AiRoutingProposal(
    val id: String,
    val name: String,
    val strategy: String,
    val members: List<String>,
)

data class RoutingUiState(
    val isRunning: Boolean = false,
    val isLoading: Boolean = false,
    val groups: List<RoutingGroupDto> = emptyList(),
    val hiddenAutoGroups: List<RoutingGroupDto> = emptyList(),
    val autoFoundEnabled: Boolean = true,
    val defaults: RoutingDefaultsDto = RoutingDefaultsDto(),
    val busyLoad: Int = 0,
    val availableModels: List<ModelRefDto> = emptyList(),
    val isGeneratingAi: Boolean = false,
    val aiModelUsed: String? = null,
    val aiCreatedGroups: List<AiRoutingProposal> = emptyList(),
    val aiErrors: List<String> = emptyList(),
    val actionMessage: String? = null,
    val errorMessage: String? = null,
)

class RoutingViewModel(
    private val runtimeState: StateFlow<GatewayRuntimeState>,
    private val api: MagpieApiClient,
    private val autoRefreshOnStart: Boolean = true,
) : ViewModel() {
    private val _uiState = MutableStateFlow(RoutingUiState())
    val uiState: StateFlow<RoutingUiState> = _uiState.asStateFlow()
    private var refreshJob: Job? = null
    private var rawGroupsById: Map<String, JsonObject> = emptyMap()

    init {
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

    fun refresh() {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val (resp, rawMap) = api.getGroupsWithRaw()
                rawGroupsById = rawMap
                val settings = runCatching { api.getSettings() }.getOrNull()
                val visible = resp.groups.filterNot { it.hidden }
                val hiddenAuto = resp.groups.filter { it.hidden && it.auto }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        groups = visible,
                        hiddenAutoGroups = hiddenAuto,
                        autoFoundEnabled = resp.found,
                        defaults = resp.defaults,
                        busyLoad = settings?.busyLoad ?: it.busyLoad,
                        availableModels = resp.models,
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法載入路由組"),
                    )
                }
            }
        }
    }

    fun setAutoFoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                api.groupAction("found", buildJsonObject { put("on", enabled) })
                _uiState.update {
                    it.copy(
                        autoFoundEnabled = enabled,
                        actionMessage = if (enabled) "已開啟自動發現路由組" else "已關閉自動發現路由組",
                    )
                }
                refresh()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新自動路由組設定失敗")) }
            }
        }
    }

    fun updateRoutingDefaults(
        firstToken: Int,
        patience: Int,
        sink: Boolean,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val payload = buildJsonObject {
                    put("sink", sink)
                    put("firstToken", firstToken.coerceIn(0, 600))
                    put("patience", patience)
                }
                api.groupAction("defaults", payload)
                _uiState.update {
                    it.copy(
                        defaults = RoutingDefaultsDto(
                            sink = sink,
                            firstToken = firstToken.coerceIn(0, 600),
                            patience = patience,
                        ),
                        actionMessage = "已更新全域路由防卡頓預設",
                    )
                }
                refresh()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新全域路由預設失敗"))
                }
            }
        }
    }

    fun setBusyLoad(atPercent: Int) {
        val clamped = atPercent.coerceIn(0, 9999)
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val updated = api.setBusyLoad(clamped)
                _uiState.update {
                    it.copy(
                        busyLoad = updated.busyLoad,
                        actionMessage = if (clamped > 0) "已開啟繁忙模型後置（門檻 $clamped%）" else "已關閉繁忙模型後置",
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新繁忙模型後置失敗"))
                }
            }
        }
    }

    fun saveGroup(
        id: String,
        name: String,
        strategy: String,
        members: List<String>,
        fromId: String?,
        firstToken: Int = 0,
        patience: Int = 0,
        sinkMode: String = "def",
        effort: String = "",
        rules: List<RoutingRuleDto> = emptyList(),
    ) {
        val cleanId = id.trim()
        if (cleanId.isEmpty() || members.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val upstreamStrategy = if (strategy.equals("smart", ignoreCase = true)) "" else strategy
                val existingRaw = rawGroupsById[fromId?.takeIf { it.isNotBlank() } ?: cleanId]
                val managedKeys = setOf(
                    "id", "name", "from", "routing", "members",
                    "firstToken", "patience", "sink", "noSink", "effort", "rules",
                    // Read-only response metadata that should never be echoed back to /api/groups/save
                    "ref", "auto", "hidden", "disabled", "matched", "placed", "providers",
                )
                val memberSet = members.toSet()
                val cleanedRules = rules.mapNotNull { rule ->
                    if (rule.use.isBlank() || rule.use !in memberSet) return@mapNotNull null
                    rule.copy(more = rule.more.filter { it in memberSet })
                }
                val normalizedEffort = effort.trim().lowercase().takeIf { it == "auto" }.orEmpty()
                val payload = buildJsonObject {
                    // Preserve any desktop/CLI-only fields (classifier, match, affinity, weights, etc.)
                    existingRaw?.forEach { (k, v) ->
                        if (k !in managedKeys) put(k, v)
                    }
                    put("id", cleanId)
                    put("name", name.ifBlank { cleanId })
                    put("routing", upstreamStrategy)
                    put("members", buildJsonArray { members.forEach { add(it) } })
                    if (!fromId.isNullOrBlank()) {
                        put("from", fromId)
                    }
                    if (firstToken != 0) {
                        put("firstToken", firstToken.coerceIn(-1, 600))
                    }
                    if (patience != 0) {
                        put("patience", patience)
                    }
                    when (sinkMode) {
                        "sink" -> put("sink", true)
                        "nosink" -> put("noSink", true)
                    }
                    if (normalizedEffort.isNotBlank()) {
                        put("effort", normalizedEffort)
                    }
                    if (cleanedRules.isNotEmpty()) {
                        put(
                            "rules",
                            buildJsonArray {
                                cleanedRules.forEach { rule ->
                                    add(
                                        buildJsonObject {
                                            put("use", rule.use)
                                            if (rule.more.isNotEmpty()) {
                                                put("more", buildJsonArray { rule.more.forEach { add(it) } })
                                            }
                                            if (rule.images) put("images", true)
                                            if (rule.compact) put("compact", true)
                                            if (rule.tokens > 0) put("tokens", rule.tokens)
                                            if (rule.effort.isNotBlank()) put("effort", rule.effort)
                                            if (rule.useEffort.isNotBlank()) put("useEffort", rule.useEffort)
                                            if (rule.intent.isNotBlank()) put("intent", rule.intent)
                                            if (rule.agents.isNotEmpty()) {
                                                put("agents", buildJsonArray { rule.agents.forEach { add(it) } })
                                            }
                                            if (rule.pause) put("pause", true)
                                            if (rule.time != null) put("time", rule.time)
                                            if (rule.folders.isNotEmpty()) {
                                                put("folders", buildJsonArray { rule.folders.forEach { add(it) } })
                                            }
                                            if (rule.exceptFolders.isNotEmpty()) {
                                                put("exceptFolders", buildJsonArray { rule.exceptFolders.forEach { add(it) } })
                                            }
                                            if (rule.where != null) put("where", rule.where)
                                        },
                                    )
                                }
                            },
                        )
                    }
                }
                api.groupAction("save", payload)
                _uiState.update { it.copy(actionMessage = "已儲存路由組 group/$cleanId") }
                refresh()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "儲存路由組失敗")) }
            }
        }
    }

    fun toggleGroup(id: String, enabled: Boolean) {
        val target = _uiState.value.groups.firstOrNull { it.id == id }
            ?: _uiState.value.hiddenAutoGroups.firstOrNull { it.id == id }
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                if (target?.auto == true) {
                    if (!enabled) {
                        // Upstream refuses /api/groups/switch on auto-found groups; deleting marks them Hidden.
                        api.groupAction("delete", buildJsonObject { put("id", id) })
                        _uiState.update { it.copy(actionMessage = "已停用並隱藏自動路由組 ${target.name.ifBlank { id }}") }
                    } else {
                        api.groupAction("show", buildJsonObject { put("id", id) })
                        _uiState.update { it.copy(actionMessage = "已恢復自動路由組 ${target.name.ifBlank { id }}") }
                    }
                } else {
                    val payload = buildJsonObject {
                        put("id", id)
                        put("on", enabled)
                    }
                    api.groupAction("switch", payload)
                }
                refresh()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "切換路由組狀態失敗")) }
            }
        }
    }

    fun deleteGroup(id: String) {
        val target = _uiState.value.groups.firstOrNull { it.id == id }
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                api.groupAction("delete", buildJsonObject { put("id", id) })
                val msg = if (target?.auto == true) {
                    "已移除自動路由組 ${target.name.ifBlank { id }}"
                } else {
                    "已刪除路由組 group/$id"
                }
                _uiState.update { it.copy(actionMessage = msg) }
                refresh()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "刪除路由組失敗")) }
            }
        }
    }

    fun restoreAutoGroup(id: String) {
        toggleGroup(id, enabled = true)
    }

    fun reorderMember(members: List<String>, fromIndex: Int, toIndex: Int): List<String> {
        if (fromIndex !in members.indices || toIndex !in members.indices || fromIndex == toIndex) {
            return members
        }
        val copy = members.toMutableList()
        val item = copy.removeAt(fromIndex)
        copy.add(toIndex, item)
        return copy
    }

    fun clearMessage() {
        _uiState.update { it.copy(actionMessage = null, errorMessage = null) }
    }

    /**
     * The Routing page's standalone AI button: reads every signed-in
     * platform's callable models and remaining quota, then creates one
     * `order` group per platform with the best models and the highest-quota
     * account first. It writes the groups itself; the sheet only reports.
     */
    fun startAiGeneration() {
        if (_uiState.value.isGeneratingAi) return
        _uiState.update {
            it.copy(
                isGeneratingAi = true,
                aiModelUsed = null,
                aiCreatedGroups = emptyList(),
                aiErrors = emptyList(),
                errorMessage = null,
                actionMessage = null,
            )
        }
        viewModelScope.launch {
            try {
                val groups = api.getGroups()
                val providers = api.getProviders(wait = false).providers
                val quotas = api.getQuotas(refresh = false)
                val speeds = runCatching { api.getModelSpeeds() }.getOrDefault(emptyMap())

                val aiModel = pickAiModel(groups.models)
                if (aiModel == null) {
                    _uiState.update {
                        it.copy(
                            isGeneratingAi = false,
                            aiErrors = listOf("找不到可用於分析的對話模型，請先登入平台。"),
                        )
                    }
                    return@launch
                }
                val apiKey = resolveGatewayKey()
                if (apiKey == null) {
                    _uiState.update {
                        it.copy(
                            isGeneratingAi = false,
                            aiModelUsed = aiModel,
                            aiErrors = listOf("請先在設定建立閘道 API Key，AI 才能透過閘道呼叫模型。"),
                        )
                    }
                    return@launch
                }

                val prompt = buildAiPrompt(providers, quotas, groups.models, speeds)
                val reply = api.aiChatCompletion(aiModel, apiKey, prompt, maxTokens = 2_200)
                if (!reply.ok) {
                    _uiState.update {
                        it.copy(
                            isGeneratingAi = false,
                            aiModelUsed = aiModel,
                            aiErrors = listOf(
                                MagpieMessageLocalizer.localizeErrorOrHint(
                                    reply.errorMessage,
                                    "AI 模型呼叫失敗",
                                ),
                            ),
                        )
                    }
                    return@launch
                }

                val proposals = parseAiGroups(reply.replyText, groups, providers, quotas, speeds)
                if (proposals.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isGeneratingAi = false,
                            aiModelUsed = aiModel,
                            aiErrors = listOf("AI 沒有回傳有效的路由組；請確認模型能輸出 JSON。"),
                        )
                    }
                    return@launch
                }

                val created = mutableListOf<AiRoutingProposal>()
                val errors = mutableListOf<String>()

                // Remove the -2, -3 duplicates earlier runs made, and AI groups
                // for platforms that no longer qualify. The current id is kept
                // and overwritten by the save below.
                val keepIds = proposals.mapTo(mutableSetOf()) { it.id }
                staleAiGroupIds(groups.groups.map { it.id }, providers, keepIds).forEach { staleId ->
                    runCatching {
                        api.groupAction("delete", buildJsonObject { put("id", staleId) })
                    }.onFailure { e ->
                        errors.add(
                            "清理 $staleId: " +
                                MagpieMessageLocalizer.localizeErrorOrHint(e.message, "刪除失敗"),
                        )
                    }
                }

                proposals.forEach { proposal ->
                    try {
                        val payload = buildJsonObject {
                            put("id", proposal.id)
                            put("name", proposal.name)
                            put("routing", proposal.strategy)
                            put("members", buildJsonArray { proposal.members.forEach { add(it) } })
                        }
                        api.groupAction("save", payload)
                        created.add(proposal)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        errors.add(
                            "${proposal.name}: " +
                                MagpieMessageLocalizer.localizeErrorOrHint(e.message, "建立失敗"),
                        )
                    }
                }

                _uiState.update {
                    it.copy(
                        isGeneratingAi = false,
                        aiModelUsed = aiModel,
                        aiCreatedGroups = created,
                        aiErrors = errors,
                        actionMessage = if (created.isNotEmpty()) {
                            "AI 已建立或更新 ${created.size} 個路由組"
                        } else {
                            null
                        },
                    )
                }
                refresh()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isGeneratingAi = false,
                        aiErrors = listOf(
                            MagpieMessageLocalizer.localizeErrorOrHint(e.message, "AI 路由分析失敗"),
                        ),
                    )
                }
            }
        }
    }

    private suspend fun resolveGatewayKey(): String? {
        val keys = runCatching { api.getCallerKeys().keys }.getOrDefault(emptyList())
        val primary = keys.firstOrNull { !it.off && !it.browser && !it.readOnly }
            ?: keys.firstOrNull()
            ?: return null
        return runCatching {
            api.callerKeyAction(
                "copy-key",
                CallerKeyChangeRequest(key = primary.id),
            ).secret.ifBlank { null }
        }.getOrNull()
    }

    /**
     * Expands each selected model into account-pinned members, highest remaining
     * quota/credits first, so an order group tries the best account per model.
     */
    suspend fun optimizeMembersByQuota(members: List<String>): List<String> {
        if (members.isEmpty()) return members
        val providers = api.getProviders(wait = false).providers
        val quotas = api.getQuotas(refresh = false)
        return buildQuotaOrderedMembers(members, providers, quotas)
    }

    companion object {
        fun buildQuotaOrderedMembers(
            members: List<String>,
            providers: List<ProviderItemDto>,
            quotas: List<QuotaItemDto>,
        ): List<String> {
            if (members.isEmpty()) return members
            val byId = providers.associateBy { it.id.lowercase() }
            val quotaByUser = quotas.associateBy {
                it.provider.lowercase() to it.user.lowercase()
            }
            val out = LinkedHashSet<String>()

            members.forEach { member ->
                val base = member.substringBeforeLast('#', member)
                if (base.startsWith("group/") || !base.contains('/')) {
                    out.add(base)
                    return@forEach
                }
                val providerId = base.substringBefore('/').lowercase()
                val provider = byId[providerId]
                val accounts = provider?.effectiveAccounts()
                    ?.filter { !it.off && it.error.isBlank() }
                    .orEmpty()
                if (accounts.isEmpty()) {
                    out.add(base)
                    return@forEach
                }
                if (accounts.size == 1) {
                    // One account needs no pin: an unpinned member follows the
                    // platform's sole account and survives a re-login.
                    out.add(base)
                    return@forEach
                }

                val rests = provider?.accountRests?.keys.orEmpty()
                fun resting(account: ProviderAccountDto): Boolean =
                    rests.any {
                        it.equals(account.id, ignoreCase = true) ||
                            (account.user.isNotBlank() && it.contains(account.user, ignoreCase = true))
                    }

                accounts.sortedWith(
                    compareBy<ProviderAccountDto> { resting(it) }
                        .thenByDescending {
                            quotaScore(quotaByUser[providerId to it.user.lowercase()])
                        }
                        .thenByDescending { it.user.lowercase() },
                ).forEach { account ->
                    val ref = account.user.ifBlank { account.id }
                    if (ref.isBlank()) return@forEach
                    out.add("$base#$ref")
                }
            }
            return out.toList()
        }

        private val aiJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun pickAiModel(models: List<ModelRefDto>): String? =
            models
                .filterNot { isNonChatModelId(it.id) }
                .distinctBy { it.id }
                .maxByOrNull { modelScore(it.id) }
                ?.id

        fun buildAiPrompt(
            providers: List<ProviderItemDto>,
            quotas: List<QuotaItemDto>,
            models: List<ModelRefDto>,
            speeds: Map<String, ModelSpeedDto> = emptyMap(),
        ): String {
            val modelsByProvider = models.groupBy { it.provider.lowercase() }
            val quotaByUser = quotas.associateBy {
                it.provider.lowercase() to it.user.lowercase()
            }
            val snapshot = buildJsonArray {
                providers.forEach { provider ->
                    val accounts = provider.effectiveAccounts()
                        .filter { !it.off && it.error.isBlank() }
                    if (accounts.isEmpty()) return@forEach
                    val providerModels = modelsByProvider[provider.id.lowercase()].orEmpty()
                        .filterNot { isNonChatModelId(it.id) }
                        .distinctBy { it.id }
                        .sortedWith(
                            compareByDescending<ModelRefDto> { modelScore(it.id) }
                                .thenBy { speeds[it.id]?.estimated200TokenSeconds() ?: Double.POSITIVE_INFINITY },
                        )
                        .take(10)
                    if (providerModels.isEmpty()) return@forEach

                    add(
                        buildJsonObject {
                            put("platform", provider.id)
                            put("name", provider.name)
                            put(
                                "accounts",
                                buildJsonArray {
                                    accounts.forEach { account ->
                                        val score = quotaScore(
                                            quotaByUser[provider.id.lowercase() to account.user.lowercase()],
                                        )
                                        add(
                                            buildJsonObject {
                                                put("user", account.user)
                                                if (score >= 1e300) {
                                                    put("quota", "unlimited")
                                                } else {
                                                    put("quota", score)
                                                }
                                            },
                                        )
                                    }
                                },
                            )
                            put(
                                "models",
                                buildJsonArray {
                                    providerModels.forEach { m ->
                                        val s = speeds[m.id]
                                        if (s != null && (s.ttft > 0.0 || s.tps > 0.0)) {
                                            add(
                                                buildJsonObject {
                                                    put("id", m.id)
                                                    if (s.ttft > 0.0) put("ttft_ms", s.ttft.toLong())
                                                    if (s.tps > 0.0) put("tps", s.tps)
                                                },
                                            )
                                        } else {
                                            add(m.id)
                                        }
                                    }
                                },
                            )
                        },
                    )
                }
            }

            return buildString {
                appendLine("你是 Magpie 的路由策略助手。只輸出 JSON，不要 markdown，不要解釋。")
                appendLine("請為資料中每個已登入平台建立一個路由組：")
                appendLine("- id：\"ai-<platform>\"")
                appendLine("- name：\"<平台名稱> 智能路由\"")
                appendLine("- routing：\"order\"")
                appendLine("- members：只能使用 models 中列出的 model id，格式為 \"modelId#accountUser\"")
                appendLine("- 每個平台選 1 到 2 個最適合的對話模型（若有 ttft_ms / tps 測速，在能力接近時優先選首字延遲較低、速度較快的模型）；同一模型的多個帳號按 quota 從高到低排列，unlimited 最高")
                appendLine("- 不要使用未列出的 model id 或 account user；不要建立重複平台")
                appendLine("輸出格式：{\"groups\":[{\"id\":\"...\",\"name\":\"...\",\"routing\":\"order\",\"members\":[\"...\"]}]}")
                appendLine("資料：")
                append(snapshot.toString())
            }
        }

        fun parseAiGroups(
            reply: String,
            groups: GroupsResponseDto,
            providers: List<ProviderItemDto>,
            quotas: List<QuotaItemDto>,
            speeds: Map<String, ModelSpeedDto> = emptyMap(),
        ): List<AiRoutingProposal> {
            val text = reply.trim()
            val start = text.indexOf('{')
            val end = text.lastIndexOf('}')
            if (start < 0 || end <= start) return emptyList()
            val root = runCatching {
                aiJson.parseToJsonElement(text.substring(start, end + 1)).jsonObject
            }.getOrNull() ?: return emptyList()
            val groupArray = root["groups"]?.jsonArray ?: return emptyList()

            val allowedModels = groups.models.associateBy { it.id }
            val providersById = providers.associateBy { it.id.lowercase() }
            // One entry per platform, whatever grouping the model returned.
            val byPlatform = LinkedHashMap<String, LinkedHashSet<String>>()

            groupLoop@ for (element in groupArray) {
                val obj = element.jsonObject
                val membersEl = obj["members"]?.jsonArray ?: continue@groupLoop

                memberLoop@ for (memberEl in membersEl) {
                    val member = memberEl.jsonPrimitive.contentOrNull?.trim().orEmpty()
                    if (member.isBlank()) continue@memberLoop
                    val base = member.substringBeforeLast('#', member)
                    val model = allowedModels[base] ?: continue@memberLoop
                    if (isNonChatModelId(model.id)) continue@memberLoop
                    val provider = providersById[model.provider.lowercase()] ?: continue@memberLoop
                    val account = member.substringAfterLast('#', "")
                    if (account.isNotBlank() &&
                        provider.effectiveAccounts().none { it.user.equals(account, ignoreCase = true) }
                    ) {
                        continue@memberLoop
                    }
                    byPlatform.getOrPut(provider.id.lowercase()) { LinkedHashSet() }.add(member)
                }
            }

            return providers.mapNotNull { provider ->
                val members = byPlatform[provider.id.lowercase()] ?: return@mapNotNull null
                val ordered = orderAiMembers(members.toList(), providers, quotas, speeds)
                if (ordered.isEmpty()) return@mapNotNull null
                val id = "ai-" + provider.id.lowercase()
                    .filter { it.isLetterOrDigit() || it == '-' || it == '_' }
                    .take(40)
                if (id == "ai-") return@mapNotNull null
                AiRoutingProposal(
                    id = id,
                    name = "${provider.name.ifBlank { provider.id }} AI 路由",
                    strategy = "order",
                    members = ordered,
                )
            }
        }

        /** Existing AI groups that this run did not propose: old -2, -3 duplicates and stale platforms. */
        fun staleAiGroupIds(
            existingIds: List<String>,
            providers: List<ProviderItemDto>,
            keepIds: Set<String>,
        ): List<String> {
            val keep = keepIds.mapTo(mutableSetOf()) { it.lowercase() }
            val providerIds = providers.map { it.id.lowercase() }
            return existingIds.filter { id ->
                val lower = id.lowercase()
                if (lower in keep) return@filter false
                providerIds.any { providerId ->
                    lower == "ai-$providerId" ||
                        (lower.startsWith("ai-$providerId-") &&
                            lower.removePrefix("ai-$providerId-").all { it.isDigit() })
                }
            }
        }

        private fun orderAiMembers(
            members: List<String>,
            providers: List<ProviderItemDto>,
            quotas: List<QuotaItemDto>,
            speeds: Map<String, ModelSpeedDto> = emptyMap(),
        ): List<String> {
            val providersById = providers.associateBy { it.id.lowercase() }
            val quotaByUser = quotas.associateBy {
                it.provider.lowercase() to it.user.lowercase()
            }
            val out = mutableListOf<String>()
            val groupedEntries = members.groupBy { it.substringBeforeLast('#', it) }.entries.let { entries ->
                if (speeds.isEmpty()) {
                    entries
                } else {
                    entries.sortedBy { (base, _) ->
                        speeds[base]?.estimated200TokenSeconds() ?: Double.POSITIVE_INFINITY
                    }
                }
            }
            groupedEntries.forEach { (base, group) ->
                val providerId = base.substringBefore('/').lowercase()
                val rests = providersById[providerId]?.accountRests?.keys.orEmpty()
                group.sortedWith(
                    compareBy<String> { member ->
                        val account = member.substringAfterLast('#', "")
                        rests.any { account.isNotBlank() && it.contains(account, ignoreCase = true) }
                    }.thenByDescending { member ->
                        val account = member.substringAfterLast('#', "").lowercase()
                        quotaScore(quotaByUser[providerId to account])
                    }.thenByDescending { it },
                ).forEach { out.add(it) }
            }
            return out
        }


        private fun isNonChatModelId(id: String): Boolean {
            val lower = id.lowercase()
            return listOf(
                "image", "dall-e", "imagen", "flux", "seedream", "midjourney",
                "stable-diffusion", "ideogram", "recraft", "cogview", "embed",
                "rerank", "tts", "whisper", "audio", "video", "sora", "veo-",
                "moderation",
            ).any { lower.contains(it) }
        }

        private fun modelScore(id: String): Int {
            val lower = id.lowercase()
            var score = 0
            listOf(
                "opus" to 100,
                "gpt-5" to 95,
                "sonnet" to 90,
                "pro" to 80,
                "max" to 70,
                "ultra" to 60,
                "reasoner" to 50,
                "thinking" to 40,
                "v4" to 30,
                "m3" to 20,
                "chat" to 10,
                "mini" to -30,
                "flash" to -25,
                "lite" to -25,
                "small" to -20,
                "fast" to -10,
            ).forEach { (token, weight) ->
                if (lower.contains(token)) score += weight
            }
            return score
        }

        private fun quotaScore(quota: QuotaItemDto?): Double {
            if (quota == null || quota.windows.isEmpty()) return -1.0
            if (quota.windows.any { it.unlimited }) return Double.MAX_VALUE
            val numeric = quota.windows.filter { !it.text }
            if (numeric.isEmpty()) return -1.0
            val remaining = numeric.sumOf { it.remaining.coerceAtLeast(0.0) }
            val ratio = numeric.map { window ->
                val total = window.used + window.remaining
                if (total > 0.0) (window.remaining / total).coerceIn(0.0, 1.0) else 0.0
            }.average()
            return remaining + ratio * 0.001
        }
    }
}
