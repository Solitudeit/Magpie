package com.magpie.android.ui.providers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magpie.android.api.GithubTaggedPluginDto
import com.magpie.android.api.MagpieApiClient
import com.magpie.android.api.NpmPluginHitDto
import com.magpie.android.api.PluginEntryDto
import com.magpie.android.api.PluginListingDto
import com.magpie.android.api.PluginPromptDto
import com.magpie.android.api.PluginPromptRequest
import com.magpie.android.api.PluginSubDto
import com.magpie.android.api.PresetItemDto
import com.magpie.android.api.ProviderFilter
import com.magpie.android.api.ProviderItemDto
import com.magpie.android.api.QuotaItemDto
import com.magpie.android.api.SignInStateDto
import com.magpie.android.core.GatewayRuntimeState
import com.magpie.android.core.GatewayStatus
import com.magpie.android.ui.common.MagpieMessageLocalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class SignInTransport {
    STANDARD,
    MISTRAL,
    OPENCODE,
}

data class BuiltInOAuthOption(
    val id: String,
    val name: String,
    val subtitle: String,
    val site: String = "",
    val transport: SignInTransport = SignInTransport.STANDARD,
)

data class OAuthFlowState(
    val id: String,
    val agent: String,
    val url: String,
    val code: String = "",
    val state: String = "waiting",
    val pasteCallback: Boolean = false,
    val pasteCode: Boolean = false,
    val pasteKey: Boolean = false,
    val keysURL: String = "",
    val instructions: String = "",
    val user: String = "",
    val plan: String = "",
    val error: String = "",
    val isSubmittingCallback: Boolean = false,
    val transport: SignInTransport = SignInTransport.STANDARD,
    val isAddingExtraAccount: Boolean = false,
    val canRetry: Boolean = false,
    val pluginSub: PluginSubDto? = null,
    val pluginMethodIndex: Int? = null,
)

data class PluginSignInWizardState(
    val provider: PluginSubDto,
    val selectedMethodIndex: Int? = null,
    val inputs: Map<String, String> = emptyMap(),
    val currentPrompt: PluginPromptDto? = null,
    val needsApiKey: Boolean = false,
    val isBusy: Boolean = false,
    val error: String = "",
)

data class ProvidersUiState(
    val isRunning: Boolean = false,
    val isLoading: Boolean = false,
    val providers: List<ProviderItemDto> = emptyList(),
    val accountQuotas: List<QuotaItemDto> = emptyList(),
    val oauthPresets: List<PresetItemDto> = emptyList(),
    val builtInOAuthOptions: List<BuiltInOAuthOption> = ProvidersViewModel.BUILTIN_OAUTH_OPTIONS,
    val pluginSubs: List<PluginSubDto> = emptyList(),
    val installedPlugins: List<PluginEntryDto> = emptyList(),
    val pluginListings: List<PluginListingDto> = emptyList(),
    val githubPlugins: List<GithubTaggedPluginDto> = emptyList(),
    val npmSearchHits: List<NpmPluginHitDto> = emptyList(),
    val isRefreshingListings: Boolean = false,
    val isSearchingRemotePlugins: Boolean = false,
    val installingPluginSpec: String? = null,
    val busyPluginSpec: String? = null,
    val bunAvailable: Boolean = true,
    val bunVersion: String = "",
    val pluginMirrorEnabled: Boolean = false,
    val apiKeyPresets: List<PresetItemDto> = emptyList(),
    val actionMessage: String? = null,
    val errorMessage: String? = null,
)

class ProvidersViewModel(
    private val runtimeState: StateFlow<GatewayRuntimeState>,
    private val api: MagpieApiClient,
    private val cleanupScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val autoRefreshOnStart: Boolean = true,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ProvidersUiState())
    val uiState: StateFlow<ProvidersUiState> = _uiState.asStateFlow()

    private val _signInState = MutableStateFlow<OAuthFlowState?>(null)
    val signInState: StateFlow<OAuthFlowState?> = _signInState.asStateFlow()

    private var lastSignInRetry: (() -> Unit)? = null

    private val _pluginWizardState = MutableStateFlow<PluginSignInWizardState?>(null)
    val pluginWizardState: StateFlow<PluginSignInWizardState?> = _pluginWizardState.asStateFlow()

    private var pollingJob: Job? = null
    private var signInLaunchJob: Job? = null
    private var refreshJob: Job? = null
    private var remoteSearchJob: Job? = null
    private var githubLoaded: Boolean = false

    init {
        viewModelScope.launch {
            var wasRunning = false
            runtimeState.collect { runtime ->
                val running = runtime.status == GatewayStatus.RUNNING
                val becameRunning = running && !wasRunning
                wasRunning = running
                _uiState.update { it.copy(isRunning = running) }
                if (becameRunning && autoRefreshOnStart) {
                    refresh(wait = false)
                }
            }
        }
    }

    fun refresh(wait: Boolean = false) {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                coroutineScope {
                    val providersDef = async { api.getProviders(wait = wait) }
                    val pluginsDef = async { runCatching { api.getPlugins() }.getOrNull() }
                    val currentListingsCount = _uiState.value.pluginListings.size
                    val needListings = currentListingsCount <= 20 || wait
                    val listingsDef = if (needListings) {
                        async { runCatching { api.getPluginListings(wait = wait || currentListingsCount in 1..20) }.getOrNull() }
                    } else {
                        null
                    }

                    val resp = providersDef.await()
                    val pluginsResp = pluginsDef.await()
                    val listingsResp = listingsDef?.await()

                    val visibleProviders = ProviderFilter.visibleProviders(resp)
                    val visiblePresets = ProviderFilter.visiblePresets(resp)
                    val apiKeyPresets = visiblePresets.filter { preset ->
                        preset.id.lowercase() !in ANDROID_OAUTH_IDS &&
                            !preset.kind.equals("subscription", ignoreCase = true)
                    }
                    val mobileListings = listingsResp?.listings?.filter(::isMobileRelevantListing)

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            providers = visibleProviders,
                            oauthPresets = ANDROID_OAUTH_PRESETS,
                            pluginSubs = resp.plugins,
                            installedPlugins = pluginsResp?.plugins.orEmpty(),
                            pluginListings = mobileListings ?: it.pluginListings,
                            bunAvailable = pluginsResp?.bun ?: it.bunAvailable,
                            bunVersion = pluginsResp?.bunVersion.orEmpty(),
                            pluginMirrorEnabled = pluginsResp?.mirror ?: it.pluginMirrorEnabled,
                            apiKeyPresets = apiKeyPresets,
                        )
                    }
                    if (listingsResp?.stale == true || (mobileListings != null && mobileListings.size <= 20)) {
                        refreshPluginMarket(silent = true)
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法載入平台列表"),
                    )
                }
            }
        }
    }

    fun startOAuth(
        agentId: String,
        site: String = "",
        user: String = "",
        isAddingExtraAccount: Boolean = false,
    ) {
        signInLaunchJob?.cancel()
        pollingJob?.cancel()
        lastSignInRetry = { startOAuth(agentId, site, user, isAddingExtraAccount) }
        signInLaunchJob = viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            try {
                val started = api.startSignIn(agent = agentId, site = site, user = user)
                _signInState.value = started.toFlowState(
                    transport = SignInTransport.STANDARD,
                    isAddingExtraAccount = isAddingExtraAccount,
                    canRetry = true,
                )
                if (!started.isTerminal()) {
                    startStandardPolling(started.id)
                } else if (started.state == "done") {
                    refresh(wait = true)
                    refreshAccountQuotas()
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法啟動 OAuth 登入")) }
            }
        }
    }

    fun startBuiltInOAuth(option: BuiltInOAuthOption) {
        when (option.transport) {
            SignInTransport.STANDARD -> startOAuth(option.id, option.site)
            SignInTransport.MISTRAL -> startMistralOAuth()
            SignInTransport.OPENCODE -> startOpenCodeOAuth()
        }
    }

    /**
     * Unified entry point for "+ 新增帳號" and per-account "重登":
     * routes community plugins through the plugin wizard and dedicated built-ins (Mistral/OpenCode)
     * through their own sign-in endpoints instead of falling into the wrong standard route.
     */
    fun startReAuthOrAddAccount(
        provider: ProviderItemDto,
        agent: String = "",
        user: String = "",
        isAddingNew: Boolean = false,
    ) {
        fun stripPluginSuffix(id: String): String =
            id.trim().lowercase().removeSuffix("-plugin")

        val candidateIds = listOf(
            provider.id,
            provider.preset,
            provider.account?.agent.orEmpty(),
            agent,
        ).map(::stripPluginSuffix).filter { it.isNotBlank() }.toSet()

        val sub = _uiState.value.pluginSubs.firstOrNull { ps ->
            stripPluginSuffix(ps.id) in candidateIds ||
                stripPluginSuffix(ps.pid) in candidateIds
        }
        if (sub != null) {
            beginPluginSignIn(sub)
            return
        }
        val effectiveAgent = agent.ifBlank { provider.account?.agent.orEmpty() }.ifBlank { provider.id }
        val addingExtra = isAddingNew && provider.effectiveAccounts().isNotEmpty()
        when (SignInFlowHelper.resolveBuiltInReAuthTransport(effectiveAgent)) {
            SignInTransport.MISTRAL -> startMistralOAuth(isAddingExtraAccount = addingExtra)
            SignInTransport.OPENCODE -> startOpenCodeOAuth(isAddingExtraAccount = addingExtra)
            SignInTransport.STANDARD -> startOAuth(
                agentId = effectiveAgent,
                user = if (isAddingNew) "" else user,
                isAddingExtraAccount = addingExtra,
            )
        }
    }

    fun retryLastSignIn() {
        lastSignInRetry?.invoke()
    }

    fun resetPluginWizardToMethodSelection() {
        _pluginWizardState.update { current ->
            if (current == null || current.provider.methods.size <= 1) {
                current
            } else {
                PluginSignInWizardState(
                    provider = current.provider,
                    selectedMethodIndex = null,
                )
            }
        }
    }

    fun switchPluginSignInMethod() {
        val sub = _signInState.value?.pluginSub ?: return
        val currentId = _signInState.value?.id.orEmpty()
        signInLaunchJob?.cancel()
        pollingJob?.cancel()
        _signInState.value = null
        if (currentId.isNotBlank()) {
            viewModelScope.launch {
                runCatching { api.cancelSignIn(currentId) }
            }
        }
        _pluginWizardState.value = PluginSignInWizardState(
            provider = sub,
            selectedMethodIndex = null,
        )
    }

    fun switchToPluginMethod(methodIndex: Int) {
        val sub = _signInState.value?.pluginSub ?: return
        val currentId = _signInState.value?.id.orEmpty()
        signInLaunchJob?.cancel()
        pollingJob?.cancel()
        _signInState.value = null
        if (currentId.isNotBlank()) {
            viewModelScope.launch {
                runCatching { api.cancelSignIn(currentId) }
            }
        }
        selectPluginMethod(sub, methodIndex)
    }

    fun beginPluginSignIn(pluginSub: PluginSubDto) {
        if (pluginSub.methods.size > 1) {
            _pluginWizardState.value = PluginSignInWizardState(
                provider = pluginSub,
                selectedMethodIndex = null,
            )
        } else {
            val idx = if (pluginSub.methods.isEmpty()) 0 else 0
            selectPluginMethod(pluginSub, idx)
        }
    }

    fun selectPluginMethod(pluginSub: PluginSubDto, methodIndex: Int) {
        _pluginWizardState.value = PluginSignInWizardState(
            provider = pluginSub,
            selectedMethodIndex = methodIndex,
            isBusy = true,
        )
        viewModelScope.launch {
            advancePluginPrompt(
                provider = pluginSub,
                methodIndex = methodIndex,
                inputs = emptyMap(),
                answeredKey = "",
                answeredValue = "",
            )
        }
    }

    fun submitPluginPromptAnswer(value: String) {
        val current = _pluginWizardState.value ?: return
        val methodIndex = current.selectedMethodIndex ?: return
        val prompt = current.currentPrompt ?: return
        _pluginWizardState.value = current.copy(isBusy = true, error = "")
        viewModelScope.launch {
            advancePluginPrompt(
                provider = current.provider,
                methodIndex = methodIndex,
                inputs = current.inputs,
                answeredKey = prompt.key,
                answeredValue = value.trim(),
            )
        }
    }

    fun submitPluginApiKey(apiKey: String) {
        val current = _pluginWizardState.value ?: return
        val methodIndex = current.selectedMethodIndex ?: return
        _pluginWizardState.value = current.copy(isBusy = true, error = "")
        viewModelScope.launch {
            try {
                api.startPluginSignIn(
                    providerPid = current.provider.pid,
                    methodIndex = methodIndex,
                    inputs = current.inputs,
                    apiKey = apiKey.trim(),
                )
                _pluginWizardState.value = null
                _uiState.update { it.copy(actionMessage = "已透過 API Key 登入 ${current.provider.name.ifBlank { current.provider.pid }}") }
                refresh(wait = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _pluginWizardState.update { it?.copy(isBusy = false, error = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "登入失敗")) }
            }
        }
    }

    fun dismissPluginWizard() {
        _pluginWizardState.value = null
    }

    private suspend fun advancePluginPrompt(
        provider: PluginSubDto,
        methodIndex: Int,
        inputs: Map<String, String>,
        answeredKey: String,
        answeredValue: String,
    ) {
        val promptResp = runCatching {
            api.nextPluginPrompt(
                PluginPromptRequest(
                    provider = provider.pid,
                    method = methodIndex,
                    inputs = inputs,
                    key = answeredKey,
                    value = answeredValue,
                ),
            )
        }
        if (promptResp.isFailure) {
            val err = promptResp.exceptionOrNull()
            // If prompt endpoint returned 404 (not applicable / legacy), fall back directly to startPluginSignIn.
            if (err is com.magpie.android.api.MagpieApiException && err.statusCode == 404) {
                _pluginWizardState.value = null
                startPluginOAuth(provider, methodIndex, inputs)
            } else {
                _pluginWizardState.update {
                    it?.copy(
                        isBusy = false,
                        error = MagpieMessageLocalizer.localizeErrorOrHint(err?.message, "無法取得插件登入步驟"),
                    )
                }
            }
            return
        }
        val resp = promptResp.getOrThrow()
        if (resp.error.isNotBlank()) {
            _pluginWizardState.update {
                it?.copy(
                    isBusy = false,
                    error = MagpieMessageLocalizer.localizeErrorOrHint(resp.error, "插件驗證失敗，請檢查輸入內容"),
                )
            }
            return
        }
        if (resp.prompt != null) {
            _pluginWizardState.value = PluginSignInWizardState(
                provider = provider,
                selectedMethodIndex = methodIndex,
                inputs = resp.inputs,
                currentPrompt = resp.prompt,
                isBusy = false,
            )
            return
        }
        // All prompts answered!
        val method = provider.methods.getOrNull(methodIndex)
        val methodType = method?.type?.lowercase().orEmpty()
        if (methodType == "api" && method?.skipsApiKeyPrompt() == true) {
            // Keyless or prompt-collected credential API method: finish sign-in directly without an API key prompt.
            try {
                api.startPluginSignIn(
                    providerPid = provider.pid,
                    methodIndex = methodIndex,
                    inputs = resp.inputs,
                    apiKey = "",
                )
                _pluginWizardState.value = null
                _uiState.update { it.copy(actionMessage = "已完成 ${provider.name.ifBlank { provider.pid }} 登入") }
                refresh(wait = true)
                refreshAccountQuotas()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _pluginWizardState.update {
                    it?.copy(isBusy = false, error = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "登入失敗"))
                }
            }
        } else if (methodType == "api") {
            _pluginWizardState.value = PluginSignInWizardState(
                provider = provider,
                selectedMethodIndex = methodIndex,
                inputs = resp.inputs,
                currentPrompt = null,
                needsApiKey = true,
                isBusy = false,
            )
        } else {
            _pluginWizardState.value = null
            startPluginOAuth(provider, methodIndex, resp.inputs)
        }
    }

    fun startPluginOAuth(
        pluginSub: PluginSubDto,
        methodIndex: Int = 0,
        inputs: Map<String, String> = emptyMap(),
    ) {
        signInLaunchJob?.cancel()
        pollingJob?.cancel()
        val existingProvider = _uiState.value.providers.firstOrNull {
            it.id.equals(pluginSub.id, ignoreCase = true) || it.id.equals(pluginSub.pid, ignoreCase = true)
        }
        val addingExtra = existingProvider != null && existingProvider.effectiveAccounts().isNotEmpty()
        lastSignInRetry = { startPluginOAuth(pluginSub, methodIndex, inputs) }
        signInLaunchJob = viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            _signInState.value = OAuthFlowState(
                id = "",
                agent = pluginSub.name.ifBlank { pluginSub.pid },
                url = "",
                state = "starting",
                instructions = "正在連線平台並發起驗證（簡訊／授權）…",
                transport = SignInTransport.STANDARD,
                isAddingExtraAccount = addingExtra,
                canRetry = true,
                pluginSub = pluginSub,
                pluginMethodIndex = methodIndex,
            )
            try {
                val started = api.startPluginSignIn(
                    providerPid = pluginSub.pid,
                    methodIndex = methodIndex,
                    inputs = inputs,
                )
                _signInState.value = started.toFlowState(
                    transport = SignInTransport.STANDARD,
                    isAddingExtraAccount = addingExtra,
                    canRetry = true,
                    pluginSub = pluginSub,
                    pluginMethodIndex = methodIndex,
                )
                if (!started.isTerminal()) {
                    startStandardPolling(started.id)
                } else if (started.state == "done") {
                    refresh(wait = true)
                    refreshAccountQuotas()
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val msg = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法啟動插件登入")
                _signInState.update { prev ->
                    prev?.copy(state = "failed", error = msg)
                }
                _uiState.update { it.copy(errorMessage = msg) }
            }
        }
    }

    fun installAndSignInPlugin(listing: PluginListingDto) {
        if (_uiState.value.installingPluginSpec != null) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    installingPluginSpec = listing.pkg,
                    errorMessage = null,
                    actionMessage = "正在安裝 ${listing.name} 插件…",
                )
            }
            try {
                api.addPlugin(listing.pkg)
                val providersResp = api.getProviders(wait = true)
                val pluginsResp = runCatching { api.getPlugins() }.getOrNull()
                _uiState.update {
                    it.copy(
                        installingPluginSpec = null,
                        providers = ProviderFilter.visibleProviders(providersResp),
                        pluginSubs = providersResp.plugins,
                        installedPlugins = pluginsResp?.plugins ?: it.installedPlugins,
                        actionMessage = "已安裝 ${listing.name} 插件，可於「已安裝社群插件」點擊登入",
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        installingPluginSpec = null,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "安裝 ${listing.name} 插件失敗（建議切換「國內鏡像」後重試）"),
                    )
                }
            }
        }
    }

    fun removePlugin(spec: String, displayName: String = spec) {
        if (spec.isBlank() || _uiState.value.busyPluginSpec != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyPluginSpec = spec, errorMessage = null, actionMessage = null) }
            try {
                api.removePlugin(spec)
                _uiState.update {
                    it.copy(
                        busyPluginSpec = null,
                        actionMessage = "已移除 $displayName 插件",
                    )
                }
                refresh(wait = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        busyPluginSpec = null,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "移除插件失敗"),
                    )
                }
            }
        }
    }

    fun togglePlugin(spec: String, off: Boolean, displayName: String = spec) {
        if (spec.isBlank() || _uiState.value.busyPluginSpec != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyPluginSpec = spec, errorMessage = null, actionMessage = null) }
            try {
                api.togglePlugin(spec, off)
                _uiState.update {
                    it.copy(
                        busyPluginSpec = null,
                        actionMessage = if (off) "已停用 $displayName 插件" else "已啟用 $displayName 插件",
                    )
                }
                refresh(wait = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        busyPluginSpec = null,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "切換插件狀態失敗"),
                    )
                }
            }
        }
    }

    fun upgradePlugin(spec: String, displayName: String = spec) {
        if (spec.isBlank() || _uiState.value.busyPluginSpec != null) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    busyPluginSpec = spec,
                    errorMessage = null,
                    actionMessage = "正在檢查並升級 $displayName…",
                )
            }
            try {
                api.upgradePlugin(spec)
                _uiState.update {
                    it.copy(
                        busyPluginSpec = null,
                        actionMessage = "$displayName 已更新至最新版本",
                    )
                }
                refresh(wait = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        busyPluginSpec = null,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "升級插件失敗"),
                    )
                }
            }
        }
    }

    fun refreshPluginMarket(silent: Boolean = false) {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isRefreshingListings = true, errorMessage = null) }
            }
            runCatching { api.getPluginListings(wait = true) }
                .onSuccess { fresh ->
                    val filtered = fresh.listings.filter(::isMobileRelevantListing)
                    _uiState.update {
                        it.copy(
                            isRefreshingListings = false,
                            pluginListings = if (filtered.isNotEmpty()) filtered else it.pluginListings,
                            actionMessage = if (!silent) "已更新社群插件清單（共 ${filtered.size} 個）" else it.actionMessage,
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isRefreshingListings = false,
                            errorMessage = if (!silent) {
                                MagpieMessageLocalizer.localizeErrorOrHint(e.message, "重新整理插件清單失敗，建議開啟「國內鏡像」後重試")
                            } else {
                                it.errorMessage
                            },
                        )
                    }
                }
        }
    }

    fun searchRemotePlugins(query: String) {
        val trimmed = query.trim()
        remoteSearchJob?.cancel()
        if (trimmed.length < 2 || runtimeState.value.status != GatewayStatus.RUNNING) {
            _uiState.update { it.copy(npmSearchHits = emptyList(), isSearchingRemotePlugins = false) }
            return
        }
        remoteSearchJob = viewModelScope.launch {
            delay(380L)
            _uiState.update { it.copy(isSearchingRemotePlugins = true) }
            coroutineScope {
                val npmDef = async { runCatching { api.searchNpmPlugins(trimmed) }.getOrNull() }
                val ghDef = if (!githubLoaded) {
                    async { runCatching { api.getGithubPlugins(wait = true) }.getOrNull() }
                } else {
                    null
                }
                val npmResp = npmDef.await()
                val ghResp = ghDef?.await()
                if (ghResp != null && ghResp.repos.isNotEmpty()) {
                    githubLoaded = true
                }
                _uiState.update { prev ->
                    prev.copy(
                        isSearchingRemotePlugins = false,
                        npmSearchHits = npmResp?.hits.orEmpty(),
                        githubPlugins = ghResp?.repos?.takeIf { it.isNotEmpty() } ?: prev.githubPlugins,
                    )
                }
            }
        }
    }

    fun installPluginBySpec(spec: String, displayName: String = spec) {
        val cleanSpec = spec.trim()
        if (cleanSpec.isBlank() || _uiState.value.installingPluginSpec != null) return
        val label = displayName.trim().ifBlank { cleanSpec }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    installingPluginSpec = cleanSpec,
                    errorMessage = null,
                    actionMessage = "正在安裝 $label…",
                )
            }
            try {
                api.addPlugin(cleanSpec)
                val providersResp = api.getProviders(wait = true)
                val pluginsResp = runCatching { api.getPlugins() }.getOrNull()
                _uiState.update {
                    it.copy(
                        installingPluginSpec = null,
                        providers = ProviderFilter.visibleProviders(providersResp),
                        pluginSubs = providersResp.plugins,
                        installedPlugins = pluginsResp?.plugins ?: it.installedPlugins,
                        actionMessage = "已安裝 $label 插件，可於「已安裝社群插件」點擊登入",
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        installingPluginSpec = null,
                        errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(
                            e.message,
                            "安裝 $label 失敗（建議開啟「國內鏡像」後重試）",
                        ),
                    )
                }
            }
        }
    }

    fun toggleLoginAccount(agent: String, user: String, enabled: Boolean) {
        if (agent.isBlank() || user.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                api.loginAction(if (enabled) "on" else "off", agent, user)
                _uiState.update {
                    it.copy(actionMessage = if (enabled) "已啟用帳號 $user" else "已停用帳號 $user")
                }
                refresh(wait = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "切換帳號狀態失敗"))
                }
            }
        }
    }

    fun switchPrimaryAccount(
        agent: String,
        user: String,
        provider: ProviderItemDto? = null,
    ) {
        if (agent.isBlank() || user.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                api.loginAction("switch", agent, user)
                val targetProvider = provider ?: _uiState.value.providers.firstOrNull {
                    it.id.equals(agent, ignoreCase = true) ||
                        it.account?.agent.equals(agent, ignoreCase = true)
                }
                if (targetProvider != null) {
                    val existingUsers = targetProvider.effectiveAccounts()
                        .map { it.user.ifBlank { it.name.ifBlank { it.id } } }
                        .filter { it.isNotBlank() }
                        .distinctBy { it.lowercase() }
                    val reordered = buildList {
                        add(user)
                        existingUsers.forEach { u ->
                            if (!u.equals(user, ignoreCase = true)) add(u)
                        }
                    }
                    var arrangeWarning: String? = null
                    if (reordered.size >= 2) {
                        val arrangeResult = runCatching {
                            api.providerAction(
                                "arrange",
                                buildJsonObject {
                                    put("id", targetProvider.id)
                                    put("accountOrder", buildJsonArray { reordered.forEach { add(it) } })
                                },
                            )
                        }
                        if (arrangeResult.isFailure) {
                            arrangeWarning = MagpieMessageLocalizer.localizeErrorOrHint(
                                arrangeResult.exceptionOrNull()?.message,
                                "置頂排序未生效",
                            )
                        }
                    }
                    val label = targetProvider.accountAliasFor(user).ifBlank { user }
                    val msg = when {
                        arrangeWarning != null -> "已切換主帳號為 $label（注意：$arrangeWarning）"
                        targetProvider.isQuotaFirstRouting() && targetProvider.effectiveAccounts().size > 1 ->
                            "已將 $label 置頂為主號（目前為額度優先模式，切至「優先用主號」才會先扣主號額度）"
                        else -> "已將 $label 設為優先主帳號"
                    }
                    _uiState.update { it.copy(actionMessage = msg) }
                } else {
                    _uiState.update { it.copy(actionMessage = "已將 $user 設為優先主帳號") }
                }
                refresh(wait = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "切換主帳號失敗"))
                }
            }
        }
    }

    fun setProviderRouting(provider: ProviderItemDto, routing: String) {
        if (provider.id.isBlank()) return
        val normalized = routing.trim().lowercase()
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val payload = buildJsonObject {
                    put("id", provider.id)
                    put("routing", normalized)
                }
                api.providerAction("route", payload)
                val modeLabel = when (normalized) {
                    "order" -> "優先用主號（按順序）"
                    "" -> "最快重置優先（核心預設）"
                    "drain" -> "榨乾單號再切"
                    "rotate" -> "輪詢均衡"
                    "usage" -> "剩餘最多優先"
                    "weight" -> "按權重分配"
                    "pace" -> "到期前先用"
                    "pace-drain" -> "到期前逐號用盡"
                    else -> normalized
                }
                _uiState.update { it.copy(actionMessage = "已切換分配模式：$modeLabel") }
                refresh(wait = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新帳號分配模式失敗"))
                }
            }
        }
    }

    fun liftAccountRest(restKey: String, userLabel: String) {
        if (restKey.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                api.unrestAccount(restKey)
                _uiState.update { it.copy(actionMessage = "已解除 $userLabel 的限流冷卻") }
                refresh(wait = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "解除限流冷卻失敗"))
                }
            }
        }
    }

    fun forgetLoginAccount(agent: String, user: String) {
        if (agent.isBlank() || user.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                api.loginAction("forget", agent, user)
                _uiState.update { it.copy(actionMessage = "已移除帳號 $user") }
                refresh(wait = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "移除帳號失敗"))
                }
            }
        }
    }

    fun reorderAccounts(providerId: String, orderedUsers: List<String>) {
        if (providerId.isBlank() || orderedUsers.size < 2) return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val payload = buildJsonObject {
                    put("id", providerId)
                    put(
                        "accountOrder",
                        buildJsonArray { orderedUsers.forEach { add(it) } },
                    )
                }
                api.providerAction("arrange", payload)
                _uiState.update { it.copy(actionMessage = "已更新帳號優先順序") }
                refresh(wait = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新帳號順序失敗"))
                }
            }
        }
    }

    fun setAccountAlias(providerId: String, account: String, alias: String) {
        if (providerId.isBlank() || account.isBlank()) return
        val cleanAlias = alias.trim().take(64)
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val payload = buildJsonObject {
                    put("id", providerId)
                    put("account", account)
                    put("alias", cleanAlias)
                }
                api.providerAction("accountname", payload)
                _uiState.update {
                    it.copy(
                        actionMessage = if (cleanAlias.isNotBlank()) "已將帳號備註為「$cleanAlias」" else "已清除帳號備註",
                    )
                }
                refresh(wait = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新帳號別名失敗"))
                }
            }
        }
    }

    fun setAccountCap(providerId: String, account: String, capPercent: Int) {
        if (providerId.isBlank() || account.isBlank()) return
        val clamped = capPercent.coerceIn(0, 99)
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val payload = buildJsonObject {
                    put("id", providerId)
                    put("account", account)
                    put("cap", clamped)
                }
                api.providerAction("accountcap", payload)
                _uiState.update {
                    it.copy(
                        actionMessage = if (clamped > 0) "已設定帳號額度上限 $clamped%" else "已取消帳號額度上限",
                    )
                }
                refresh(wait = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新帳號額度上限失敗"))
                }
            }
        }
    }

    fun setProviderCapStop(providerId: String, enabled: Boolean) {
        if (providerId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val payload = buildJsonObject {
                    put("id", providerId)
                    put("capStop", enabled)
                }
                api.providerAction("capstop", payload)
                _uiState.update {
                    it.copy(
                        actionMessage = if (enabled) "全號觸頂時將停止退避至其他平台" else "全號觸頂時允許退避至備用平台",
                    )
                }
                refresh(wait = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新觸頂退避開關失敗"))
                }
            }
        }
    }

    fun setProviderCapCareful(providerId: String, enabled: Boolean) {
        if (providerId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val payload = buildJsonObject {
                    put("id", providerId)
                    put("capCareful", enabled)
                }
                api.providerAction("capcareful", payload)
                _uiState.update {
                    it.copy(
                        actionMessage = if (enabled) "已開啟接近上限前覆查額度" else "已關閉接近上限前覆查額度",
                    )
                }
                refresh(wait = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新額度覆查開關失敗"))
                }
            }
        }
    }

    fun setAccountConcurrency(providerId: String, account: String, limit: Int?) {
        if (providerId.isBlank() || account.isBlank()) return
        val normalized = limit?.coerceIn(0, 1000)
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val payload = buildJsonObject {
                    put("id", providerId)
                    put("account", account)
                    if (normalized == null) {
                        put("limit", JsonNull)
                    } else {
                        put("limit", normalized)
                    }
                }
                api.providerAction("accountconcurrency", payload)
                _uiState.update {
                    it.copy(
                        actionMessage = when (normalized) {
                            null -> "已改為跟隨平台併發設定"
                            0 -> "已設為不限併發數"
                            else -> "已限制此帳號同時最多 $normalized 個請求"
                        },
                    )
                }
                refresh(wait = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新帳號併發限制失敗"))
                }
            }
        }
    }

    fun setAccountWeight(providerId: String, account: String, weight: Int) {
        if (providerId.isBlank() || account.isBlank()) return
        val clamped = weight.coerceIn(1, 100)
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val payload = buildJsonObject {
                    put("id", providerId)
                    put("account", account)
                    put("weight", clamped)
                }
                api.providerAction("accountweight", payload)
                _uiState.update {
                    it.copy(actionMessage = "已將此帳號分配權重設為 ×$clamped")
                }
                refresh(wait = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新帳號權重失敗"))
                }
            }
        }
    }

    fun setProviderAutoSwitch(providerId: String, enabled: Boolean) {
        if (providerId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val payload = buildJsonObject {
                    put("id", providerId)
                    put("autoSwitch", enabled)
                }
                api.providerAction("autoswitch", payload)
                _uiState.update {
                    it.copy(
                        actionMessage = if (enabled) "已開啟多帳號自動切換" else "已關閉多帳號自動切換",
                    )
                }
                refresh(wait = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "更新自動切換設定失敗"))
                }
            }
        }
    }

    fun refreshAccountQuotas() {
        if (runtimeState.value.status != GatewayStatus.RUNNING) return
        viewModelScope.launch {
            runCatching { api.getQuotas(refresh = false) }
                .onSuccess { quotas ->
                    _uiState.update { it.copy(accountQuotas = quotas) }
                }
        }
    }

    private fun isMobileRelevantListing(listing: PluginListingDto): Boolean {
        val kind = listing.kind.trim().lowercase()
        return when (kind) {
            "" -> listing.providers.isNotEmpty()
            "middleware", "tools" -> true
            else -> false
        }
    }

    fun setPluginMirror(enabled: Boolean) {
        viewModelScope.launch {
            try {
                api.setPluginMirror(enabled)
                _uiState.update {
                    it.copy(
                        pluginMirrorEnabled = enabled,
                        actionMessage = if (enabled) "已開啟國內鏡像，正在同步最新插件清單…" else "已關閉國內鏡像",
                    )
                }
                refreshPluginMarket(silent = false)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "切換國內鏡像失敗")) }
            }
        }
    }

    private fun startMistralOAuth(isAddingExtraAccount: Boolean = false) {
        signInLaunchJob?.cancel()
        pollingJob?.cancel()
        lastSignInRetry = { startMistralOAuth(isAddingExtraAccount) }
        signInLaunchJob = viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            try {
                val started = api.startMistralSignIn()
                _signInState.value = OAuthFlowState(
                    id = started.id,
                    agent = "mistral",
                    url = started.url,
                    state = "waiting",
                    transport = SignInTransport.MISTRAL,
                    isAddingExtraAccount = isAddingExtraAccount,
                    canRetry = true,
                )
                pollingJob = viewModelScope.launch {
                    var ticks = 0
                    while (isActive && ticks < MAX_OAUTH_POLL_TICKS) {
                        ticks += 1
                        delay(1_000L)
                        val pollResult = runCatching { api.getMistralSignIn(started.id) }
                        if (pollResult.isFailure) {
                            val err = pollResult.exceptionOrNull()
                            if (err is com.magpie.android.api.MagpieApiException && err.statusCode == 404) {
                                _signInState.update {
                                    it?.copy(state = "failed", error = "登入工作階段已失效或逾時，請重新發起授權")
                                }
                                break
                            }
                            continue
                        }
                        val poll = pollResult.getOrThrow()
                        if (poll.state.isBlank()) {
                            _signInState.update {
                                it?.copy(state = "failed", error = "登入工作階段已失效或逾時，請重新發起授權")
                            }
                            break
                        }
                        val st = poll.state
                        if (st == "done") {
                            if (poll.key.isNotBlank()) {
                                val saveResult = runCatching {
                                    api.providerAction(
                                        "save",
                                        buildJsonObject {
                                            put("id", "mistral")
                                            put("preset", "mistral")
                                            put("name", "Mistral")
                                            put("key", poll.key.trim())
                                        },
                                    )
                                }
                                if (saveResult.isFailure) {
                                    _signInState.update { prev ->
                                        prev?.copy(
                                            state = "failed",
                                            error = MagpieMessageLocalizer.localizeErrorOrHint(
                                                saveResult.exceptionOrNull()?.message,
                                                "Mistral 授權成功但儲存金鑰失敗，請重試",
                                            ),
                                        )
                                    }
                                    break
                                }
                            }
                            _signInState.update { prev -> prev?.copy(state = "done", error = "") }
                            refresh(wait = true)
                            refreshAccountQuotas()
                            break
                        }
                        _signInState.update { prev ->
                            prev?.copy(
                                state = st,
                                error = poll.error.ifBlank { if (st == "waiting") prev.error else "" },
                            )
                        }
                        if (st == "failed" || st == "canceled") {
                            break
                        }
                    }
                    if (ticks >= MAX_OAUTH_POLL_TICKS && _signInState.value?.isTerminal() == false) {
                        _signInState.update {
                            it?.copy(state = "failed", error = "授權等待逾時，請點擊重新發起授權")
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法啟動 Mistral OAuth")) }
            }
        }
    }

    private fun startOpenCodeOAuth(isAddingExtraAccount: Boolean = false) {
        signInLaunchJob?.cancel()
        pollingJob?.cancel()
        lastSignInRetry = { startOpenCodeOAuth(isAddingExtraAccount) }
        signInLaunchJob = viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            try {
                val started = api.startOpenCodeSignIn()
                _signInState.value = OAuthFlowState(
                    id = "opencode",
                    agent = "opencode",
                    url = started.url,
                    code = started.code,
                    state = "waiting",
                    transport = SignInTransport.OPENCODE,
                    isAddingExtraAccount = isAddingExtraAccount,
                    canRetry = true,
                )
                pollingJob = viewModelScope.launch {
                    var ticks = 0
                    while (isActive && ticks < MAX_OAUTH_POLL_TICKS) {
                        ticks += 1
                        delay(1_000L)
                        val pollResult = runCatching { api.getOpenCodeSignIn() }
                        if (pollResult.isFailure) {
                            val err = pollResult.exceptionOrNull()
                            if (err is com.magpie.android.api.MagpieApiException && err.statusCode == 404) {
                                _signInState.update {
                                    it?.copy(state = "failed", error = "登入工作階段已失效或逾時，請重新發起授權")
                                }
                                break
                            }
                            continue
                        }
                        val poll = pollResult.getOrThrow()
                        if (poll.state.isBlank()) {
                            _signInState.update {
                                it?.copy(state = "failed", error = "登入工作階段已失效或逾時，請重新發起授權")
                            }
                            break
                        }
                        val st = poll.state
                        _signInState.update { prev ->
                            prev?.copy(
                                state = st,
                                error = poll.error.ifBlank { if (st == "waiting") prev.error else "" },
                            )
                        }
                        if (st == "done" || st == "failed" || st == "canceled") {
                            if (st == "done") {
                                refresh(wait = true)
                                refreshAccountQuotas()
                            }
                            break
                        }
                    }
                    if (ticks >= MAX_OAUTH_POLL_TICKS && _signInState.value?.isTerminal() == false) {
                        _signInState.update {
                            it?.copy(state = "failed", error = "授權等待逾時，請點擊重新發起授權")
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "無法啟動 OpenCode OAuth")) }
            }
        }
    }

    fun submitClaudeSetupToken(token: String) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                api.submitClaudeSetupToken(trimmed)
                _uiState.update { it.copy(actionMessage = "已儲存 Claude Setup Token") }
                refresh(wait = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "匯入 Claude Setup Token 失敗")) }
            }
        }
    }

    fun submitManualCallback(url: String) {
        val current = _signInState.value ?: return
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _signInState.update { it?.copy(isSubmittingCallback = true, error = "") }
            try {
                api.submitSignInCallback(current.id, trimmed)
                _signInState.update { it?.copy(isSubmittingCallback = false) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _signInState.update {
                    it?.copy(
                        isSubmittingCallback = false,
                        error = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "提交回呼連結失敗"),
                    )
                }
            }
        }
    }

    fun cancelOAuth() {
        val current = _signInState.value
        signInLaunchJob?.cancel()
        signInLaunchJob = null
        pollingJob?.cancel()
        pollingJob = null
        _signInState.value = null
        if (current != null && !current.isTerminal() && (current.transport == SignInTransport.OPENCODE || current.id.isNotBlank())) {
            cleanupScope.launch {
                runCatching {
                    when (current.transport) {
                        SignInTransport.STANDARD -> api.cancelSignIn(current.id)
                        SignInTransport.MISTRAL -> api.cancelMistralSignIn(current.id)
                        SignInTransport.OPENCODE -> api.cancelOpenCodeSignIn()
                    }
                }
            }
        }
    }

    fun cancelInFlightOnDestroy() {
        cancelOAuth()
    }

    override fun onCleared() {
        cancelInFlightOnDestroy()
        super.onCleared()
    }

    fun dismissOAuthResult() {
        pollingJob?.cancel()
        pollingJob = null
        _signInState.value = null
    }

    fun saveApiKeyProvider(presetId: String, name: String, apiKey: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val payload = buildJsonObject {
                    put("id", presetId)
                    put("preset", presetId)
                    put("name", name.ifBlank { presetId })
                    put("key", apiKey.trim())
                    put("new", true)
                }
                api.providerAction("save", payload)
                _uiState.update { it.copy(actionMessage = "已儲存平台設定") }
                refresh(wait = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "儲存 API Key 失敗")) }
            }
        }
    }

    fun saveCustomProvider(
        name: String,
        baseApi: String,
        baseUrl: String,
        apiKey: String,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
            try {
                val cleanUrl = baseUrl.trim().trimEnd('/')
                val payload = buildJsonObject {
                    put("name", name.trim())
                    put("baseAPI", baseApi)
                    put("new", true)
                    when (baseApi.lowercase()) {
                        "anthropic" -> put("anthropic", cleanUrl)
                        "gemini" -> put("gemini", cleanUrl)
                        else -> put("chat", cleanUrl)
                    }
                    if (apiKey.isNotBlank()) {
                        put("key", apiKey.trim())
                    }
                }
                api.providerAction("save", payload)
                _uiState.update { it.copy(actionMessage = "已新增自訂平台") }
                refresh(wait = true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "新增自訂平台失敗")) }
            }
        }
    }

    fun toggleProvider(id: String, enabled: Boolean) {
        viewModelScope.launch {
            try {
                val action = if (enabled) "on" else "off"
                api.providerAction(action, buildJsonObject { put("id", id) })
                refresh()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "切換平台狀態失敗")) }
            }
        }
    }

    fun deleteProvider(id: String) {
        viewModelScope.launch {
            try {
                api.providerAction("delete", buildJsonObject { put("id", id) })
                _uiState.update { it.copy(actionMessage = "已刪除平台") }
                refresh()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "刪除平台失敗")) }
            }
        }
    }

    fun testProvider(id: String) {
        viewModelScope.launch {
            try {
                api.providerAction("test", buildJsonObject { put("id", id) })
                _uiState.update { it.copy(actionMessage = "已發起 $id 連通性測試") }
                refresh()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { it.copy(errorMessage = MagpieMessageLocalizer.localizeErrorOrHint(e.message, "測試平台失敗")) }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(actionMessage = null, errorMessage = null) }
    }

    private fun startStandardPolling(signInId: String) {
        pollingJob = viewModelScope.launch {
            var ticks = 0
            while (isActive && ticks < MAX_OAUTH_POLL_TICKS) {
                ticks += 1
                delay(1_000L)
                val pollResult = runCatching { api.getSignIn(signInId) }
                if (pollResult.isFailure) {
                    val err = pollResult.exceptionOrNull()
                    if (err is com.magpie.android.api.MagpieApiException && err.statusCode == 404) {
                        _signInState.update {
                            it?.copy(state = "failed", error = "登入工作階段已失效或逾時，請重新發起授權")
                        }
                        break
                    }
                    continue
                }
                val updated = pollResult.getOrThrow()
                _signInState.update { prev ->
                    val preservedError = if (updated.error.isBlank() && updated.state == "waiting") {
                        prev?.error.orEmpty()
                    } else {
                        updated.error
                    }
                    updated.toFlowState(
                        transport = SignInTransport.STANDARD,
                        isAddingExtraAccount = prev?.isAddingExtraAccount ?: false,
                        canRetry = prev?.canRetry ?: true,
                        pluginSub = prev?.pluginSub,
                        pluginMethodIndex = prev?.pluginMethodIndex,
                    ).copy(
                        isSubmittingCallback = prev?.isSubmittingCallback ?: false,
                        error = preservedError,
                    )
                }
                if (updated.isTerminal()) {
                    if (updated.state == "done") {
                        refresh(wait = true)
                        refreshAccountQuotas()
                    }
                    break
                }
            }
            if (ticks >= MAX_OAUTH_POLL_TICKS && _signInState.value?.isTerminal() == false) {
                _signInState.update {
                    it?.copy(state = "failed", error = "授權等待逾時，請點擊重新發起授權")
                }
            }
        }
    }

    private fun SignInStateDto.toFlowState(
        transport: SignInTransport,
        isAddingExtraAccount: Boolean = false,
        canRetry: Boolean = true,
        pluginSub: PluginSubDto? = null,
        pluginMethodIndex: Int? = null,
    ): OAuthFlowState = OAuthFlowState(
        id = id,
        agent = agent,
        url = url,
        code = code,
        state = state,
        pasteCallback = pasteCallback,
        pasteCode = pasteCode,
        pasteKey = pasteKey,
        keysURL = keysURL,
        instructions = instructions,
        user = user,
        plan = plan,
        error = error,
        transport = transport,
        isAddingExtraAccount = isAddingExtraAccount,
        canRetry = canRetry,
        pluginSub = pluginSub,
        pluginMethodIndex = pluginMethodIndex,
    )

    private fun SignInStateDto.isTerminal(): Boolean =
        state == "done" || state == "failed" || state == "canceled"

    private fun OAuthFlowState.isTerminal(): Boolean =
        state == "done" || state == "failed" || state == "canceled"

    companion object {
        private const val MAX_OAUTH_POLL_TICKS = 600
        val BUILTIN_OAUTH_OPTIONS: List<BuiltInOAuthOption> = listOf(
            BuiltInOAuthOption("codex", "ChatGPT / Codex", "Plus · Pro · Business · 瀏覽器 OAuth"),
            BuiltInOAuthOption("codex", "ChatGPT（裝置碼模式）", "免本機回呼 · 輸入裝置碼登入", site = "device"),
            BuiltInOAuthOption("chatgpt-api", "ChatGPT API", "Sign in with ChatGPT 官方 API"),
            BuiltInOAuthOption("copilot", "GitHub Copilot", "Free · Pro · Pro+ · Business · 裝置碼"),
            BuiltInOAuthOption("gemini", "Gemini CLI", "Google Code Assist · OAuth 登入"),
            BuiltInOAuthOption("mistral", "Mistral", "Mistral 帳號 OAuth 授權", transport = SignInTransport.MISTRAL),
            BuiltInOAuthOption("opencode", "OpenCode", "OpenCode 帳號裝置碼登入", transport = SignInTransport.OPENCODE),
        )

        val ANDROID_OAUTH_PRESETS: List<PresetItemDto> = listOf(
            PresetItemDto(id = "codex", name = "ChatGPT / Codex", kind = "oauth", note = "支援瀏覽器 OAuth 回呼"),
            PresetItemDto(id = "copilot", name = "GitHub Copilot", kind = "oauth", note = "支援裝置驗證碼（Device Flow）"),
            PresetItemDto(id = "gemini", name = "Gemini CLI", kind = "oauth", note = "支援 Google OAuth 回呼"),
        )
        private val ANDROID_OAUTH_IDS: Set<String> = setOf("codex", "chatgpt-api", "copilot", "gemini", "claude")
    }
}
