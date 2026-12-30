package com.magpie.android.api

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.Proxy
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class MagpieApiException(
    val statusCode: Int,
    override val message: String,
) : RuntimeException(message)

class MagpieApiClient(
    private val baseUrlProvider: () -> String,
    private val cookieHeaderProvider: () -> String,
    private val gatewayBaseUrlProvider: () -> String,
    val httpClient: OkHttpClient = defaultLoopbackClient(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val healthClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .writeTimeout(2, TimeUnit.SECONDS)
        .callTimeout(3, TimeUnit.SECONDS)
        .build()

    private val quickTestClient: OkHttpClient = httpClient.newBuilder()
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(50, TimeUnit.SECONDS)
        .build()

    private val aiClient: OkHttpClient = httpClient.newBuilder()
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .build()

    private val pluginInstallClient: OkHttpClient = httpClient.newBuilder()
        .readTimeout(5, TimeUnit.MINUTES)
        .callTimeout(5, TimeUnit.MINUTES)
        .build()

    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = true
    }

    suspend fun checkReady(): Boolean {
        executeText(buildManagementRequest("/api/settings").get().build(), healthClient)
        return true
    }

    /**
     * Lightweight gateway-port liveness probe matching upstream `magpie healthcheck` (`GET /v1`).
     * Avoids disk I/O and full settings JSON serialization on periodic background watchdog ticks.
     */
    suspend fun checkGatewayHealth(): Boolean = withContext(ioDispatcher) {
        val url = "${gatewayBaseUrlProvider().trimEnd('/')}/v1"
        val req = Request.Builder().url(url).get().build()
        val call = healthClient.newCall(req)
        val handle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        try {
            call.execute().use { resp ->
                resp.isSuccessful
            }
        } finally {
            handle?.dispose()
        }
    }

    suspend fun getState(): GatewayStateDto = get("/api/state")

    suspend fun getModelSpeeds(): Map<String, ModelSpeedDto> =
        runCatching { get<Map<String, ModelSpeedDto>>("/api/model-speeds") }
            .getOrDefault(emptyMap())

    suspend fun getSettings(): SettingsResponseDto = get("/api/settings")

    suspend fun setLan(on: Boolean, newKey: Boolean = false): SettingsResponseDto =
        post("/api/settings/lan", LanToggleRequest(on = on, newKey = newKey))

    suspend fun setPort(port: Int): JsonObject =
        post("/api/settings/port", PortUpdateRequest(port = port))

    suspend fun setDisabledModels(models: List<String>): SettingsResponseDto =
        post("/api/settings/disabled-models", DisabledModelsRequest(models = models))

    suspend fun setWorkBuddyCheckin(on: Boolean): SettingsResponseDto =
        post("/api/settings/workbuddy-checkin", CheckinToggleRequest(on = on))

    suspend fun setTraeCheckin(on: Boolean): SettingsResponseDto =
        post("/api/settings/trae-checkin", CheckinToggleRequest(on = on))

    suspend fun setMiniMaxCheckin(on: Boolean): SettingsResponseDto =
        post("/api/settings/minimax-checkin", CheckinToggleRequest(on = on))

    suspend fun setQoderCheckin(on: Boolean): SettingsResponseDto =
        post("/api/settings/qoder-checkin", CheckinToggleRequest(on = on))

    suspend fun setPluginCheckin(provider: String, on: Boolean): SettingsResponseDto =
        post("/api/settings/plugin-checkin", ProviderCheckinToggleRequest(provider = provider, on = on))

    suspend fun setRelayCheckin(provider: String, on: Boolean): SettingsResponseDto =
        post("/api/settings/relay-checkin", ProviderCheckinToggleRequest(provider = provider, on = on))

    suspend fun setAccountCheckin(key: String, on: Boolean): SettingsResponseDto =
        post("/api/settings/checkin-account", CheckinAccountToggleRequest(key = key, on = on))

    suspend fun triggerWorkBuddyCheckin(): List<CheckinResultDto> =
        postWithCheckinTimeout("/api/usage/workbuddy-checkin", JsonObject(emptyMap()))

    suspend fun triggerTraeCheckin(): List<CheckinResultDto> =
        postWithCheckinTimeout("/api/usage/trae-checkin", JsonObject(emptyMap()))

    suspend fun triggerMiniMaxCheckin(): List<CheckinResultDto> =
        postWithCheckinTimeout("/api/usage/minimax-checkin", JsonObject(emptyMap()))

    suspend fun triggerQoderCheckin(): List<CheckinResultDto> =
        postWithCheckinTimeout("/api/usage/qoder-checkin", JsonObject(emptyMap()))

    suspend fun triggerPluginCheckin(provider: String): List<CheckinResultDto> =
        postWithCheckinTimeout("/api/usage/plugin-checkin", ProviderCheckinTriggerRequest(provider = provider))

    suspend fun triggerRelayCheckin(provider: String): List<CheckinResultDto> =
        postWithCheckinTimeout("/api/usage/relay-checkin", ProviderCheckinTriggerRequest(provider = provider))

    suspend fun triggerAccountCheckin(by: String, key: String): CheckinResultDto =
        postWithCheckinTimeout("/api/usage/checkin-account", CheckinAccountTriggerRequest(by = by, key = key))

    suspend fun getProviders(wait: Boolean = false): ProvidersResponseDto {
        val path = if (wait) "/api/providers?wait=1" else "/api/providers"
        return get(path)
    }

    suspend fun providerAction(action: String, payload: JsonObject): JsonElement =
        postRaw("/api/provider/${encodeSegment(action)}", payload.toString())

    suspend fun startSignIn(agent: String, site: String = "", user: String = ""): SignInStateDto =
        post(
            "/api/signin",
            StartSignInRequest(agent = agent, site = site, user = user, linkOnly = true),
        )

    suspend fun getSignIn(id: String): SignInStateDto =
        get("/api/signin/${encodeSegment(id)}")

    suspend fun submitSignInCallback(id: String, callbackUrl: String) {
        postNoContent("/api/signin/${encodeSegment(id)}/callback", SignInCallbackRequest(url = callbackUrl))
    }

    suspend fun cancelSignIn(id: String) {
        postNoContent("/api/signin/${encodeSegment(id)}/cancel", JsonObject(emptyMap()))
    }

    suspend fun submitClaudeSetupToken(token: String) {
        postNoContent("/api/signin/claude-token", ClaudeTokenRequest(token = token.trim()))
    }

    suspend fun getPlugins(): PluginsResponseDto = get("/api/plugins")

    suspend fun getPluginListings(wait: Boolean = false): PluginListingsResponseDto {
        val path = if (wait) "/api/plugins/listings?wait=1" else "/api/plugins/listings"
        val req = buildManagementRequest(path).get().build()
        val text = executeText(req, if (wait) quickTestClient else httpClient)
        return json.decodeFromString(text)
    }

    suspend fun getGithubPlugins(wait: Boolean = false, again: Boolean = false): GithubPluginsResponseDto {
        val params = buildList {
            if (wait) add("wait=1")
            if (again) add("again=1")
        }
        val path = if (params.isEmpty()) "/api/plugins/github" else "/api/plugins/github?${params.joinToString("&")}"
        val req = buildManagementRequest(path).get().build()
        val text = executeText(req, quickTestClient)
        return json.decodeFromString(text)
    }

    suspend fun searchNpmPlugins(query: String): PluginSearchResponseDto {
        val path = "/api/plugins/search?q=${encodeSegment(query.trim())}"
        val req = buildManagementRequest(path).get().build()
        val text = executeText(req, quickTestClient)
        return json.decodeFromString(text)
    }

    suspend fun addPlugin(spec: String): PluginsResponseDto {
        val payload = json.encodeToString(PluginOpRequest(spec = spec.trim()))
        val req = buildManagementRequest("/api/plugins/add")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val text = executeText(req, pluginInstallClient)
        return json.decodeFromString(text)
    }

    suspend fun removePlugin(spec: String): PluginsResponseDto {
        val payload = json.encodeToString(PluginOpRequest(spec = spec))
        val req = buildManagementRequest("/api/plugins/remove")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val text = executeText(req, quickTestClient)
        return json.decodeFromString(text)
    }

    suspend fun upgradePlugin(spec: String): PluginsResponseDto {
        val payload = json.encodeToString(PluginOpRequest(spec = spec))
        val req = buildManagementRequest("/api/plugins/upgrade")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val text = executeText(req, pluginInstallClient)
        return json.decodeFromString(text)
    }

    suspend fun togglePlugin(spec: String, off: Boolean): PluginsResponseDto =
        post("/api/plugins/off", PluginOpRequest(spec = spec, off = off))

    suspend fun setPluginMirror(on: Boolean) {
        postNoContent("/api/plugins/mirror", PluginMirrorRequest(on = on))
    }

    suspend fun nextPluginPrompt(request: PluginPromptRequest): PluginPromptResponseDto {
        val payload = json.encodeToString(request)
        val req = buildManagementRequest("/api/plugin-signin/prompt")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val text = executeText(req, quickTestClient)
        return json.decodeFromString(text)
    }

    suspend fun startPluginSignIn(
        providerPid: String,
        methodIndex: Int = 0,
        inputs: Map<String, String> = emptyMap(),
        apiKey: String = "",
    ): SignInStateDto {
        val payload = json.encodeToString(
            PluginSignInRequest(
                provider = providerPid,
                method = methodIndex,
                inputs = inputs,
                key = apiKey,
            ),
        )
        val req = buildManagementRequest("/api/plugin-signin")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val text = executeText(req, quickTestClient)
        return json.decodeFromString(text)
    }

    suspend fun startMistralSignIn(): MistralSignInStartDto =
        post("/api/mistral/signin", JsonObject(emptyMap()))

    suspend fun getMistralSignIn(id: String): SimpleSignInPollDto =
        get("/api/mistral/signin/${encodeSegment(id)}")

    suspend fun cancelMistralSignIn(id: String) {
        postNoContent("/api/mistral/signin/${encodeSegment(id)}/cancel", JsonObject(emptyMap()))
    }

    suspend fun startOpenCodeSignIn(): OpenCodeSignInStartDto =
        post("/api/opencode/signin", JsonObject(emptyMap()))

    suspend fun getOpenCodeSignIn(): SimpleSignInPollDto =
        get("/api/opencode/signin")

    suspend fun cancelOpenCodeSignIn() {
        postNoContent("/api/opencode/signin/cancel", JsonObject(emptyMap()))
    }

    suspend fun getCallerKeys(): CallerKeysResponseDto = get("/api/caller-keys")

    suspend fun getCallerKeyModels(): CallerKeyModelsResponseDto = get("/api/caller-keys/models")

    suspend fun callerKeyAction(action: String, change: CallerKeyChangeRequest): CallerKeysResponseDto =
        post("/api/caller-keys/${encodeSegment(action)}", change)

    suspend fun saveProxy(request: ProxySaveRequest): SettingsResponseDto =
        post("/api/proxies/save", request)

    suspend fun deleteProxy(id: String): SettingsResponseDto =
        post("/api/proxies/delete", ProxyDeleteRequest(id = id))

    suspend fun testProxy(request: ProxyTestRequest): ProxyTestResultDto =
        postWithLongTimeout("/api/proxies/test", request)

    suspend fun patchSettings(updates: Map<String, JsonElement>): SettingsResponseDto {
        val currentRaw = executeText(buildManagementRequest("/api/settings").get().build(), httpClient)
        val merged = mergeSettingsJson(currentRaw, updates)
        return postRawJson("/api/settings", merged)
    }

    suspend fun setGlobalProxy(proxyRef: String): SettingsResponseDto =
        patchSettings(mapOf("proxy" to JsonPrimitive(proxyRef)))

    suspend fun disableCoreAutoUpdate(): SettingsResponseDto =
        patchSettings(
            mapOf(
                "noAutoUpdate" to JsonPrimitive(true),
                "noAutoDownload" to JsonPrimitive(true),
                "autoRestart" to JsonPrimitive(false),
            ),
        )

    suspend fun setBareIds(on: Boolean, only: Boolean = false): SettingsResponseDto =
        post("/api/settings/bare-ids", BareIdsRequest(on = on, only = only))

    suspend fun setAllowIps(ips: List<String>): SettingsResponseDto =
        post("/api/settings/allowips", AllowIpsRequest(ips = ips))

    suspend fun setCorsOrigins(origins: List<String>): SettingsResponseDto =
        post("/api/settings/cors", CorsOriginsRequest(origins = origins))

    suspend fun setTunnels(on: Boolean): SettingsResponseDto =
        post("/api/settings/tunnels", CheckinToggleRequest(on = on))

    suspend fun setLocalKey(on: Boolean): SettingsResponseDto =
        post("/api/settings/localkey", CheckinToggleRequest(on = on))

    suspend fun setBusyLoad(at: Int): SettingsResponseDto =
        post("/api/settings/busy-load", BusyLoadRequest(at = at.coerceIn(0, 9999)))

    suspend fun setCheckinAt(at: String, zone: String = ""): SettingsResponseDto =
        post("/api/settings/checkin-at", CheckinAtRequest(at = at, zone = zone))

    suspend fun setRedactSettings(redact: Boolean, redactPersonal: Boolean, redactWords: List<String>): SettingsResponseDto =
        patchSettings(
            mapOf(
                "redact" to JsonPrimitive(redact),
                "redactPersonal" to JsonPrimitive(redactPersonal),
                "redactWords" to JsonArray(redactWords.map { JsonPrimitive(it) }),
            ),
        )

    suspend fun getGatewayModels(apiKey: String = "", includeAllKinds: Boolean = false): GatewayModelsResponseDto {
        val base = gatewayBaseUrlProvider().trimEnd('/')
        val url = if (includeAllKinds) "$base/v1/models?kind=all" else "$base/v1/models"
        val builder = Request.Builder().url(url).get()
        if (apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }
        val text = executeText(builder.build(), httpClient)
        return json.decodeFromString(text)
    }

    suspend fun setBarkSettings(server: String?, key: String?, daily: String?, zone: String = ""): SettingsResponseDto =
        post("/api/settings/bark", BarkSettingsRequest(server = server, key = key, daily = daily, zone = zone))

    suspend fun testBark(): JsonObject =
        postWithLongTimeout("/api/bark/test", JsonObject(emptyMap()))

    suspend fun loginAction(action: String, agent: String, user: String): JsonObject =
        post("/api/login/${encodeSegment(action)}", LoginActionRequest(agent = agent, user = user))

    suspend fun unrestAccount(restKey: String): JsonObject =
        post("/api/gateway/unrest", UnrestRequest(key = restKey))

    suspend fun setProviderModelName(providerId: String, modelId: String, displayName: String) {
        val payload = """{"id":${json.encodeToString(providerId)},"model":${json.encodeToString(modelId)},"modelName":${json.encodeToString(displayName)}}"""
        postRaw("/api/provider/name", payload)
    }

    suspend fun setProviderModelEfforts(providerId: String, modelId: String, efforts: List<String>) {
        val payload = """{"id":${json.encodeToString(providerId)},"model":${json.encodeToString(modelId)},"efforts":${json.encodeToString(efforts)}}"""
        postRaw("/api/provider/efforts", payload)
    }

    suspend fun setProviderModelReasonless(providerId: String, modelId: String, reasonless: Boolean) {
        val payload = """{"id":${json.encodeToString(providerId)},"model":${json.encodeToString(modelId)},"reasonless":$reasonless}"""
        postRaw("/api/provider/reasonless", payload)
    }

    suspend fun setProviderModelSameAs(providerId: String, modelId: String, sameAs: String) {
        val payload = """{"id":${json.encodeToString(providerId)},"model":${json.encodeToString(modelId)},"same":${json.encodeToString(sameAs)}}"""
        postRaw("/api/provider/same", payload)
    }

    suspend fun getCatalogModels(): List<CatalogModelDto> = get("/api/catalog/models")

    suspend fun exportBackup(request: BackupExportRequest): BackupExportResponseDto =
        postWithLongTimeout("/api/backup/export", request)

    suspend fun importBackup(request: BackupImportRequest): JsonObject =
        postWithLongTimeout("/api/backup/import", request)

    suspend fun getGroups(): GroupsResponseDto = get("/api/groups")

    suspend fun getGroupsWithRaw(): Pair<GroupsResponseDto, Map<String, JsonObject>> {
        val body = executeText(buildManagementRequest("/api/groups").get().build(), httpClient)
        val parsed = json.decodeFromString<GroupsResponseDto>(body)
        val rawById = buildMap {
            val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
            val arr = root?.get("groups") as? JsonArray
            arr?.forEach { elem ->
                val obj = elem as? JsonObject ?: return@forEach
                val id = (obj["id"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() } ?: return@forEach
                put(id, obj)
            }
        }
        return parsed to rawById
    }

    suspend fun groupAction(action: String, payload: JsonObject): JsonElement =
        postRaw("/api/groups/${encodeSegment(action)}", payload.toString())

    suspend fun getUsage(
        period: String = "last:24h",
        timeZoneId: String = java.util.TimeZone.getDefault().id,
    ): UsageSummaryDto {
        val normalized = normalizeUsagePeriod(period)
        val path = buildString {
            append("/api/usage?period=")
            append(encodeSegment(normalized))
            if (timeZoneId.isNotBlank()) {
                append("&tz=")
                append(encodeSegment(timeZoneId))
            }
        }
        return get(path)
    }

    data class QuotasFetchResult(
        val items: List<QuotaItemDto>,
        val readingInProgress: Boolean = false,
    )

    suspend fun getQuotasWithStatus(
        refresh: Boolean = false,
        all: Boolean = false,
    ): QuotasFetchResult {
        val path = when {
            refresh && all -> "/api/usage/quotas?asked=1&all=1"
            refresh -> "/api/usage/quotas?asked=1"
            else -> "/api/usage/quotas"
        }
        val request = buildManagementRequest(path).get().build()
        return withContext(ioDispatcher) {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = extractApiErrorMessage(body, response.code, response.message)
                    throw MagpieApiException(message = detail, statusCode = response.code)
                }
                val reading = response.header("X-Magpie-Reading") == "1"
                if (body.isBlank()) {
                    QuotasFetchResult(emptyList(), reading)
                } else {
                    val parsed = json.parseToJsonElement(body)
                    val quotasElement = (parsed as? JsonObject)?.get("quotas")
                    val items = if (quotasElement != null) {
                        json.decodeFromJsonElement<List<QuotaItemDto>>(quotasElement)
                    } else {
                        json.decodeFromJsonElement(parsed)
                    }
                    QuotasFetchResult(items, reading)
                }
            }
        }
    }

    suspend fun getQuotas(refresh: Boolean = false): List<QuotaItemDto> =
        getQuotasWithStatus(refresh = refresh, all = refresh).items

    suspend fun refreshQuota(provider: String, user: String = ""): List<QuotaItemDto> {
        val q = buildString {
            append("/api/usage/quotas/refresh?provider=")
            append(encodeSegment(provider))
            if (user.isNotBlank()) {
                append("&user=")
                append(encodeSegment(user))
            }
        }
        val req = buildManagementRequest(q)
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val body = executeText(req, quickTestClient)
        if (body.isBlank()) return emptyList()
        val parsed = json.parseToJsonElement(body)
        val quotasElement = (parsed as? JsonObject)?.get("quotas")
        return if (quotasElement != null) {
            json.decodeFromJsonElement<List<QuotaItemDto>>(quotasElement)
        } else {
            json.decodeFromJsonElement(parsed)
        }
    }

    suspend fun getRequests(
        period: String = "last:24h",
        offset: Int = 0,
        limit: Int = 50,
        query: String = "",
        failedOnly: Boolean = false,
        timeZoneId: String = java.util.TimeZone.getDefault().id,
    ): RequestLogPageDto {
        val normalized = normalizeUsagePeriod(period)
        val path = buildString {
            append("/api/usage/requests?period=")
            append(encodeSegment(normalized))
            append("&offset=")
            append(offset)
            append("&limit=")
            append(limit)
            if (timeZoneId.isNotBlank()) {
                append("&tz=")
                append(encodeSegment(timeZoneId))
            }
            if (failedOnly) {
                append("&failed=1")
            }
            if (query.isNotBlank()) {
                append("&q=")
                append(encodeSegment(query.trim()))
            }
        }
        return get(path)
    }

    suspend fun clearUsage() {
        postNoContent("/api/usage/clear", JsonObject(emptyMap()))
    }

    suspend fun quickTestModel(
        modelId: String,
        apiKey: String,
        prompt: String = "Reply with OK",
        reasoningEffort: String? = null,
        maxTokens: Int = if (reasoningEffort.isNullOrBlank()) 32 else 256,
    ): QuickTestResult = chatCompletion(
        modelId = modelId,
        apiKey = apiKey,
        prompt = prompt,
        maxTokens = maxTokens,
        client = quickTestClient,
        reasoningEffort = reasoningEffort,
    )

    /** A longer, slower chat call used to let an AI model plan routing groups. */
    suspend fun aiChatCompletion(
        modelId: String,
        apiKey: String,
        prompt: String,
        maxTokens: Int = 2_000,
    ): QuickTestResult = chatCompletion(modelId, apiKey, prompt, maxTokens, aiClient)

    private suspend fun chatCompletion(
        modelId: String,
        apiKey: String,
        prompt: String,
        maxTokens: Int,
        client: OkHttpClient,
        reasoningEffort: String? = null,
    ): QuickTestResult = withContext(ioDispatcher) {
        val startedNs = System.nanoTime()
        val effort = reasoningEffort?.trim()?.takeIf { it.isNotEmpty() }
        val payload = json.encodeToString(
            ChatCompletionsRequest(
                model = modelId,
                messages = listOf(ChatMessage(role = "user", content = prompt)),
                maxTokens = maxTokens,
                reasoningEffort = effort,
            ),
        )
        val url = "${gatewayBaseUrlProvider().trimEnd('/')}/v1/chat/completions"
        val reqBuilder = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $apiKey")
        }
        val call = client.newCall(reqBuilder.build())
        val handle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        try {
            call.execute().use { resp ->
                val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNs)
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext QuickTestResult(
                        ok = false,
                        replyText = "",
                        latencyMs = elapsedMs,
                        errorMessage = "HTTP ${resp.code}: ${bodyStr.take(240)}",
                        requestedEffort = effort.orEmpty(),
                    )
                }
                val parsed = json.decodeFromString<ChatCompletionsResponse>(bodyStr)
                val msg = parsed.choices.firstOrNull()?.message
                val reply = msg?.content.orEmpty().trim()
                val reasoningText = msg?.reasoningContent?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: msg?.reasoning?.trim().orEmpty()
                val reasoningTokens = parsed.usage?.effectiveReasoningTokens() ?: 0L
                QuickTestResult(
                    ok = true,
                    replyText = reply,
                    latencyMs = elapsedMs,
                    reasoningText = reasoningText,
                    reasoningTokens = reasoningTokens,
                    requestedEffort = effort.orEmpty(),
                )
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNs)
            QuickTestResult(
                ok = false,
                replyText = "",
                latencyMs = elapsedMs,
                errorMessage = e.message ?: e::class.java.simpleName,
                requestedEffort = effort.orEmpty(),
            )
        } finally {
            handle?.dispose()
        }
    }

    private suspend inline fun <reified T> get(path: String): T {
        val text = executeText(buildManagementRequest(path).get().build(), httpClient)
        return json.decodeFromString(text)
    }

    private suspend inline fun <reified Req, reified Resp> post(path: String, body: Req): Resp {
        val payload = json.encodeToString(body)
        val req = buildManagementRequest(path)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val text = executeText(req, httpClient)
        return json.decodeFromString(text)
    }

    private suspend inline fun <reified Resp> postRawJson(path: String, rawJson: String): Resp {
        val req = buildManagementRequest(path)
            .post(rawJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val text = executeText(req, httpClient)
        return json.decodeFromString(text)
    }

    private suspend inline fun <reified Req, reified Resp> postWithLongTimeout(path: String, body: Req): Resp {
        val payload = json.encodeToString(body)
        val req = buildManagementRequest(path)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val text = executeText(req, quickTestClient)
        return json.decodeFromString(text)
    }

    private suspend inline fun <reified Req, reified Resp> postWithCheckinTimeout(path: String, body: Req): Resp {
        val payload = json.encodeToString(body)
        val req = buildManagementRequest(path)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val text = executeText(req, aiClient)
        return json.decodeFromString(text)
    }

    private suspend inline fun <reified Req> postNoContent(path: String, body: Req) {
        val payload = json.encodeToString(body)
        val req = buildManagementRequest(path)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeText(req, httpClient)
    }

    private suspend fun postRaw(path: String, rawJson: String): JsonElement {
        val req = buildManagementRequest(path)
            .post(rawJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val text = executeText(req, httpClient)
        return if (text.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(text)
    }

    private fun buildManagementRequest(path: String): Request.Builder {
        val base = baseUrlProvider().trimEnd('/')
        val cookie = cookieHeaderProvider()
        return Request.Builder()
            .url("$base$path")
            .apply {
                if (cookie.isNotBlank()) {
                    header("Cookie", cookie)
                }
            }
    }

    private suspend fun executeText(request: Request, client: OkHttpClient): String =
        withContext(ioDispatcher) {
            val call = client.newCall(request)
            val handle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                if (cause != null) call.cancel()
            }
            try {
                call.execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw MagpieApiException(
                            statusCode = resp.code,
                            message = extractApiErrorMessage(text, resp.code, resp.message),
                        )
                    }
                    text
                }
            } finally {
                handle?.dispose()
            }
        }

    private fun encodeSegment(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val mergeJson = Json { ignoreUnknownKeys = true }

        /**
         * Normalizes shorthand periods to Magpie core's strict usage.Period vocabulary:
         * core does not recognize bare "24h" (silently falling back to 30d/Month), whereas
         * "last:24h" is a valid rolling 24-hour window alongside "today", "7d", "30d", "all".
         */
        fun normalizeUsagePeriod(period: String): String = when (period.trim().lowercase()) {
            "24h", "1d" -> "last:24h"
            "" -> "last:24h"
            else -> period.trim()
        }

        /**
         * Merges selective setting updates into the full GET /api/settings JSON object so
         * POST /api/settings never resets unrelated settings (proxies, check-ins, redact).
         */
        internal fun mergeSettingsJson(currentJson: String, updates: Map<String, JsonElement>): String {
            val existing = runCatching {
                mergeJson.parseToJsonElement(currentJson) as? JsonObject
            }.getOrNull() ?: JsonObject(emptyMap())
            val merged = LinkedHashMap<String, JsonElement>(existing.size + updates.size)
            merged.putAll(existing)
            merged.putAll(updates)
            return JsonObject(merged).toString()
        }

        /**
         * Unpacks structured JSON error responses (`{"error":"..."}`, `{"error":{"message":"..."}}`,
         * `{"message":"..."}`, `{"detail":"..."}`) into clean human-readable text so raw JSON braces
         * never leak into UI error banners.
         */
        internal fun extractApiErrorMessage(raw: String, statusCode: Int, statusMessage: String = ""): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                return "HTTP $statusCode ${statusMessage.trim()}".trim()
            }
            if (trimmed.startsWith("{")) {
                val parsed = runCatching { mergeJson.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
                if (parsed != null) {
                    val directError = (parsed["error"] as? JsonPrimitive)?.content?.trim()
                    if (!directError.isNullOrEmpty()) return directError
                    val nestedErrorObj = parsed["error"] as? JsonObject
                    val nestedMessage = (nestedErrorObj?.get("message") as? JsonPrimitive)?.content?.trim()
                        ?: (nestedErrorObj?.get("error") as? JsonPrimitive)?.content?.trim()
                    if (!nestedMessage.isNullOrEmpty()) return nestedMessage
                    for (key in listOf("message", "detail", "errmsg", "msg")) {
                        val value = (parsed[key] as? JsonPrimitive)?.content?.trim()
                        if (!value.isNullOrEmpty()) return value
                    }
                }
            }
            return trimmed
        }

        fun defaultLoopbackClient(): OkHttpClient = OkHttpClient.Builder()
            .proxy(Proxy.NO_PROXY)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
