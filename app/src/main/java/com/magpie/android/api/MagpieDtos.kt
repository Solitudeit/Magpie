package com.magpie.android.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class GatewayStateDto(
    val version: String = "",
    val gatewayMode: Boolean = false,
    val gateway: String = "",
    val served: Int = 0,
)

@Serializable
data class CheckinResultDto(
    val user: String = "",
    val name: String = "",
    val day: String = "",
    val at: String = "",
    val outcome: String = "",
    val credit: Double = 0.0,
    val streak: Int = 0,
    val msg: String = "",
    val by: String = "",
    val vendor: String = "",
)

@Serializable
data class CheckinAccountDto(
    val key: String = "",
    val by: String = "",
    val user: String = "",
    val name: String = "",
    val on: Boolean = true,
)

@Serializable
data class DynamicCheckinProviderDto(
    val id: String = "",
    val name: String = "",
    val on: Boolean = false,
    val checkins: List<CheckinResultDto> = emptyList(),
)

@Serializable
data class ProxyTestResultDto(
    val ok: Boolean = false,
    val ms: Long = 0L,
    val ip: String = "",
    val loc: String = "",
    val error: String = "",
    val why: String = "",
    val direct: Boolean = false,
)

@Serializable
data class SavedProxyDto(
    val id: String = "",
    val name: String = "",
    val url: String = "",
    val user: String = "",
    val hasPass: Boolean = false,
    val check: ProxyTestResultDto? = null,
)

@Serializable
data class ProxySaveRequest(
    val id: String = "",
    val name: String,
    val url: String,
    val user: String = "",
    val pass: String = "",
)

@Serializable
data class ProxyDeleteRequest(
    val id: String,
)

@Serializable
data class ProxyTestRequest(
    val id: String = "",
    val url: String = "",
    val user: String = "",
    val pass: String = "",
)

@Serializable
data class BackupExportRequest(
    val pass: String = "",
    val keys: Boolean = true,
    val signIns: Boolean = true,
    val usage: Boolean = true,
    val library: Boolean = true,
    val memory: Boolean = true,
)

@Serializable
data class BackupExportResponseDto(
    val path: String = "",
    val providers: Int = 0,
    val signIns: Int = 0,
    val usage: Int = 0,
)

@Serializable
data class BackupImportRequest(
    val data: String,
    val pass: String = "",
    val agents: Boolean = false,
    val signIns: Boolean = true,
    val usage: Boolean = true,
)

@Serializable
data class BareIdsRequest(
    val on: Boolean,
    val only: Boolean = false,
)

@Serializable
data class AllowIpsRequest(
    val ips: List<String>,
)

@Serializable
data class CorsOriginsRequest(
    val origins: List<String>,
)

@Serializable
data class BusyLoadRequest(
    val at: Int,
)

@Serializable
data class CheckinAtRequest(
    val by: String = "",
    val at: String,
    val zone: String = "",
)

@Serializable
data class BarkSettingsRequest(
    val server: String? = null,
    val key: String? = null,
    val daily: String? = null,
    val zone: String = "",
)

@Serializable
data class RedactSettingsPatchRequest(
    val redact: Boolean,
    val redactPersonal: Boolean = false,
    val redactWords: List<String> = emptyList(),
)

@Serializable
data class AccountRestDto(
    val key: String = "",
    val why: String = "",
    val status: Int = 0,
    val until: String = "",
    val error: String = "",
    val vendor: String = "",
    val rate: Boolean = false,
)

@Serializable
data class LoginActionRequest(
    val agent: String,
    val user: String,
)

@Serializable
data class UnrestRequest(
    val key: String,
)

@Serializable
data class GithubTaggedPluginDto(
    val spec: String = "",
    val repo: String = "",
    val url: String = "",
    val owner: String = "",
    val description: String = "",
    val stars: Int = 0,
    @SerialName("package")
    val pkg: String = "",
    val version: String = "",
    val kind: String = "",
    val icon: String = "",
)

@Serializable
data class GithubPluginsResponseDto(
    val repos: List<GithubTaggedPluginDto> = emptyList(),
    val stale: Boolean = false,
    val error: String = "",
)

@Serializable
data class NpmPluginHitDto(
    @SerialName("package")
    val pkg: String = "",
    val version: String = "",
    val description: String = "",
    val publisher: String = "",
    val weekly: Int = 0,
)

@Serializable
data class PluginSearchResponseDto(
    val hits: List<NpmPluginHitDto> = emptyList(),
)

@Serializable
data class SettingsResponseDto(
    val version: String = "",
    val dir: String = "",
    val gateway: String = "",
    val port: Int = 3425,
    val lan: Boolean = false,
    val lanURLs: List<String> = emptyList(),
    val proxy: String = "",
    val proxies: List<SavedProxyDto> = emptyList(),
    val bareModelIDs: Boolean = false,
    val bareModelIDsOnly: Boolean = false,
    val allowIPs: List<String> = emptyList(),
    val corsOrigins: List<String> = emptyList(),
    val tunnels: Boolean = false,
    val localKey: Boolean = false,
    val redact: Boolean = false,
    val redactPersonal: Boolean = false,
    val redactWords: List<String> = emptyList(),
    val barkServer: String = "",
    val barkKeySet: Boolean = false,
    val barkDaily: String = "",
    val disabledModels: List<String> = emptyList(),
    val workbuddy: Boolean = false,
    val workbuddyCheckin: Boolean = false,
    val workbuddyCheckins: List<CheckinResultDto> = emptyList(),
    val trae: Boolean = false,
    val traeCheckin: Boolean = false,
    val traeCheckins: List<CheckinResultDto> = emptyList(),
    val minimax: Boolean = false,
    val minimaxCheckin: Boolean = false,
    val minimaxCheckins: List<CheckinResultDto> = emptyList(),
    val qoder: Boolean = false,
    val qoderCheckin: Boolean = false,
    val qoderCheckins: List<CheckinResultDto> = emptyList(),
    val checkinPlugins: List<DynamicCheckinProviderDto> = emptyList(),
    val checkinRelays: List<DynamicCheckinProviderDto> = emptyList(),
    val checkinAccounts: List<CheckinAccountDto> = emptyList(),
    val checkinAt: String = "",
    val busyLoad: Int = 0,
)

@Serializable
data class CheckinToggleRequest(
    val on: Boolean,
)

@Serializable
data class ProviderCheckinToggleRequest(
    val provider: String,
    val on: Boolean,
)

@Serializable
data class ProviderCheckinTriggerRequest(
    val provider: String,
)

@Serializable
data class CheckinAccountTriggerRequest(
    val by: String,
    val key: String,
)

@Serializable
data class CheckinAccountToggleRequest(
    val key: String,
    val on: Boolean,
)

@Serializable
data class DisabledModelsRequest(
    val models: List<String>,
)

@Serializable
data class LanToggleRequest(
    val on: Boolean,
    val newKey: Boolean = false,
)

@Serializable
data class PortUpdateRequest(
    val port: Int,
)

@Serializable
data class GatewayInfoDto(
    val url: String = "",
    val lan: Boolean = false,
    val lanURLs: List<String> = emptyList(),
    val running: Boolean = true,
)

@Serializable
data class ProviderModelDto(
    val id: String = "",
    val name: String = "",
    val on: Boolean = false,
    val kind: String = "",
    val noAPI: Boolean = false,
    val efforts: List<String> = emptyList(),
    val kept: List<String> = emptyList(),
    val given: Boolean = false,
    val reasonless: Boolean = false,
    val same: String = "",
) {
    /** Effective reasoning levels currently active for this model. */
    fun activeEfforts(): List<String> = when {
        reasonless -> emptyList()
        kept.isNotEmpty() -> kept
        !given && efforts.isNotEmpty() -> efforts
        else -> emptyList()
    }
}

@Serializable
data class CatalogModelDto(
    val id: String = "",
    val name: String = "",
    val maker: String = "",
    val context: Int = 0,
    val output: Int = 0,
    val images: Boolean = false,
)

@Serializable
data class GatewayModelEntryDto(
    val id: String = "",
    @SerialName("display_name")
    val displayName: String = "",
    @SerialName("owned_by")
    val ownedBy: String = "",
    val kind: String = "",
)

@Serializable
data class GatewayModelsResponseDto(
    val data: List<GatewayModelEntryDto> = emptyList(),
)

@Serializable
data class ProviderKeyDto(
    val set: Boolean = false,
    val masked: String = "",
    val optional: Boolean = false,
)

@Serializable
data class ProviderKeyListItemDto(
    val id: String = "",
    val name: String = "",
    val masked: String = "",
    val active: Boolean = false,
    val on: Boolean = true,
    val off: Boolean = false,
) {
    fun isDisabled(): Boolean = off || !on
}

@Serializable
data class ProviderAccountDto(
    val id: String = "",
    val user: String = "",
    val name: String = "",
    val plan: String = "",
    val off: Boolean = false,
    val error: String = "",
)

@Serializable
data class ProviderLoginDto(
    val agent: String = "",
    val user: String = "",
    val plan: String = "",
    val active: Boolean = false,
    val on: Boolean = false,
    val lapsed: String = "",
)

@Serializable
data class ProviderAccountBlockDto(
    val agent: String = "",
    val user: String = "",
    val plan: String = "",
    val logins: List<ProviderLoginDto> = emptyList(),
)

@Serializable
data class ProviderItemDto(
    val id: String = "",
    val name: String = "",
    val icon: String = "",
    val preset: String = "",
    val host: String = "",
    val chat: String = "",
    val responses: String = "",
    val anthropic: String = "",
    val gemini: String = "",
    val baseAPI: String = "",
    val off: Boolean = false,
    val hasKey: Boolean = false,
    val key: ProviderKeyDto? = null,
    val keyList: List<ProviderKeyListItemDto> = emptyList(),
    val keyHint: String = "",
    val account: ProviderAccountBlockDto? = null,
    val accounts: List<ProviderAccountDto> = emptyList(),
    val accountRests: Map<String, List<AccountRestDto>> = emptyMap(),
    val accountNames: Map<String, String> = emptyMap(),
    val accountCaps: Map<String, Int> = emptyMap(),
    val accountConcurrency: Map<String, Int> = emptyMap(),
    val accountWeights: Map<String, Int> = emptyMap(),
    val maxConcurrency: Int? = null,
    val capStop: Boolean = false,
    val capCareful: Boolean = false,
    val autoSwitch: Boolean = false,
    val routing: String = "",
    val affinity: String = "",
    val sink: Boolean = false,
    val fallback: List<String> = emptyList(),
    val models: List<ProviderModelDto> = emptyList(),
    val status: String = "",
) {
    fun isQuotaFirstRouting(): Boolean =
        routing.lowercase() in setOf("", "usage", "pace", "pace-drain")
    fun accountAliasFor(user: String): String =
        accountNames[user.lowercase()] ?: accountNames[user].orEmpty()

    fun accountCapFor(user: String): Int =
        accountCaps[user.lowercase()] ?: accountCaps[user] ?: 0

    fun accountConcurrencyFor(user: String): Int? =
        accountConcurrency[user.lowercase()] ?: accountConcurrency[user]

    fun accountWeightFor(user: String): Int =
        (accountWeights[user.lowercase()] ?: accountWeights[user] ?: 1).coerceAtLeast(1)

    fun effectiveAccounts(): List<ProviderAccountDto> {
        val fromLogins = account?.logins.orEmpty().map { login ->
            ProviderAccountDto(
                id = "${login.agent}:${login.user}",
                user = login.user,
                name = login.user,
                plan = login.plan,
                off = !login.on,
                error = login.lapsed,
            )
        }
        if (fromLogins.isNotEmpty()) return fromLogins
        val single = account?.takeIf { it.user.isNotBlank() }?.let {
            listOf(
                ProviderAccountDto(
                    id = "${it.agent}:${it.user}",
                    user = it.user,
                    name = it.user,
                    plan = it.plan,
                ),
            )
        }
        if (!single.isNullOrEmpty()) return single
        return accounts
    }

    fun isOAuthAccount(): Boolean = account != null || accounts.isNotEmpty()

    fun hasConfiguredKey(): Boolean = hasKey || (key?.set == true) || keyList.isNotEmpty()
}

@Serializable
data class PresetItemDto(
    val id: String = "",
    val name: String = "",
    val icon: String = "",
    val kind: String = "",
    val note: String = "",
    val chat: String = "",
    val anthropic: String = "",
    val keysUrl: String = "",
    val noKey: Boolean = false,
    val added: Boolean = false,
    val vertex: Boolean = false,
)

@Serializable
data class PluginMethodDto(
    val type: String = "",
    val label: String = "",
    val labels: Map<String, String> = emptyMap(),
    val keyless: Boolean = false,
    val keyAsked: Boolean = false,
    val placeholder: String = "",
) {
    fun localizedLabel(): String =
        labels["zh-TW"] ?: labels["zh"] ?: label.ifBlank { type }

    fun skipsApiKeyPrompt(): Boolean = keyless || keyAsked
}

@Serializable
data class PluginSubDto(
    val id: String = "",
    val pid: String = "",
    val name: String = "",
    val icon: String = "",
    val spec: String = "",
    val methods: List<PluginMethodDto> = emptyList(),
    val signedIn: Boolean = false,
    val single: Boolean = false,
    val keys: Boolean = false,
    val models: Int = 0,
    val keysUrl: String = "",
)

@Serializable
data class PluginNpmMetaDto(
    val version: String = "",
    val icon: String = "",
    val homepage: String = "",
    val repository: String = "",
)

@Serializable
data class PluginListingDto(
    @SerialName("package")
    val pkg: String = "",
    val name: String = "",
    val icon: String = "",
    val providers: List<String> = emptyList(),
    val community: Boolean = false,
    val replaces: String = "",
    val kind: String = "",
    val summary: Map<String, String> = emptyMap(),
    val npm: PluginNpmMetaDto? = null,
) {
    fun localizedSummary(): String =
        summary["zh-TW"] ?: summary["zh"] ?: summary["en"] ?: ""

    fun effectiveIcon(): String =
        icon.ifBlank { npm?.icon.orEmpty() }
}

@Serializable
data class PluginListingsResponseDto(
    val listings: List<PluginListingDto> = emptyList(),
    val stale: Boolean = false,
)

@Serializable
data class PluginEntryDto(
    val spec: String = "",
    val off: Boolean = false,
    val version: String = "",
    val latest: String = "",
    val providers: List<String> = emptyList(),
    val error: String = "",
    val ownName: String = "",
    val icon: String = "",
)

@Serializable
data class PluginsResponseDto(
    val plugins: List<PluginEntryDto> = emptyList(),
    val bun: Boolean = false,
    val bunVersion: String = "",
    val mirror: Boolean = false,
    val error: String = "",
)

@Serializable
data class ProvidersResponseDto(
    val providers: List<ProviderItemDto> = emptyList(),
    val presets: List<PresetItemDto> = emptyList(),
    val plugins: List<PluginSubDto> = emptyList(),
    val gateway: GatewayInfoDto? = null,
    val onPlugins: List<String> = emptyList(),
    val movable: List<String> = emptyList(),
)

@Serializable
data class PluginOpRequest(
    val spec: String = "",
    val off: Boolean = false,
)

@Serializable
data class PluginMirrorRequest(
    val on: Boolean,
)

@Serializable
data class PluginPromptOptionDto(
    val label: String = "",
    val value: String = "",
    val hint: String = "",
    val labels: Map<String, String> = emptyMap(),
    val hints: Map<String, String> = emptyMap(),
) {
    fun localizedLabel(): String =
        labels["zh-TW"] ?: labels["zh"] ?: label.ifBlank { value }

    fun localizedHint(): String =
        hints["zh-TW"] ?: hints["zh"] ?: hint
}

@Serializable
data class PluginPromptDto(
    val type: String = "text",
    val key: String = "",
    val message: String = "",
    val messages: Map<String, String> = emptyMap(),
    val placeholder: String = "",
    val options: List<PluginPromptOptionDto> = emptyList(),
) {
    fun localizedMessage(): String =
        messages["zh-TW"] ?: messages["zh"] ?: message.ifBlank { key }
}

@Serializable
data class PluginPromptRequest(
    val provider: String,
    val method: Int = 0,
    val inputs: Map<String, String> = emptyMap(),
    val key: String = "",
    val value: String = "",
)

@Serializable
data class PluginPromptResponseDto(
    val prompt: PluginPromptDto? = null,
    val inputs: Map<String, String> = emptyMap(),
    val error: String = "",
)

@Serializable
data class PluginSignInRequest(
    val provider: String,
    val method: Int = 0,
    val inputs: Map<String, String> = emptyMap(),
    val key: String = "",
)

@Serializable
data class MistralSignInStartDto(
    val id: String = "",
    val url: String = "",
)

@Serializable
data class OpenCodeSignInStartDto(
    val url: String = "",
    val code: String = "",
)

@Serializable
data class SimpleSignInPollDto(
    val state: String = "",
    val error: String = "",
    val key: String = "",
)

@Serializable
data class StartSignInRequest(
    val agent: String,
    val site: String = "",
    val user: String = "",
    val linkOnly: Boolean = true,
)

@Serializable
data class SignInStateDto(
    val id: String = "",
    val agent: String = "",
    val url: String = "",
    val code: String = "",
    val state: String = "",
    val pasteCallback: Boolean = false,
    val pasteCode: Boolean = false,
    val pasteKey: Boolean = false,
    val keysURL: String = "",
    val instructions: String = "",
    val user: String = "",
    val plan: String = "",
    val error: String = "",
)

@Serializable
data class SignInCallbackRequest(
    val url: String,
)

@Serializable
data class ClaudeTokenRequest(
    val token: String,
)

@Serializable
data class CallerKeyDto(
    val id: String = "",
    val name: String = "",
    val off: Boolean = false,
    val lan: Boolean = false,
    val secret: String = "",
    val masked: String = "",
    val readOnly: Boolean = false,
    val browser: Boolean = false,
    val models: List<String> = emptyList(),
    val noModels: Boolean = false,
    val kinds: Boolean = false,
    val aliases: Map<String, String> = emptyMap(),
)

@Serializable
data class CallerKeysResponseDto(
    val keys: List<CallerKeyDto> = emptyList(),
    val secret: String = "",
)

@Serializable
data class CallerKeyChangeRequest(
    val key: String = "",
    val name: String = "",
    val models: List<String>? = null,
    val noModels: Boolean? = null,
    val kinds: Boolean? = null,
    val aliases: Map<String, String>? = null,
)

@Serializable
data class CallerKeyModelDto(
    val id: String = "",
    val name: String = "",
    val provider: String = "",
    val providerName: String = "",
    val icon: String = "",
    val group: Boolean = false,
)

@Serializable
data class CallerKeyModelsResponseDto(
    val models: List<CallerKeyModelDto> = emptyList(),
)

@Serializable
data class ModelRefDto(
    val id: String = "",
    val name: String = "",
    val provider: String = "",
    val providerName: String = "",
    val icon: String = "",
)

@Serializable
data class ModelSpeedDto(
    val ttft: Double = 0.0,
    val tps: Double = 0.0,
) {
    /** Estimated seconds for a 200-token reply (matches upstream Magpie speedRank). */
    fun estimated200TokenSeconds(): Double {
        if (ttft <= 0.0 && tps <= 0.0) return Double.POSITIVE_INFINITY
        return (ttft.coerceAtLeast(0.0) / 1000.0) + if (tps > 0.0) 200.0 / tps else 0.0
    }
}

@Serializable
data class RoutingDefaultsDto(
    val sink: Boolean = false,
    val firstToken: Int = 0,
    val patience: Int = 0,
)

@Serializable
data class RoutingRuleDto(
    val use: String = "",
    val more: List<String> = emptyList(),
    val images: Boolean = false,
    val compact: Boolean = false,
    val tokens: Int = 0,
    val effort: String = "",
    val useEffort: String = "",
    val intent: String = "",
    val agents: List<String> = emptyList(),
    val pause: Boolean = false,
    val time: JsonElement? = null,
    val folders: List<String> = emptyList(),
    val exceptFolders: List<String> = emptyList(),
    val where: JsonElement? = null,
)

@Serializable
data class RoutingGroupDto(
    val id: String = "",
    val name: String = "",
    val ref: String = "",
    val auto: Boolean = false,
    val hidden: Boolean = false,
    val disabled: Boolean = false,
    val off: List<String> = emptyList(),
    val routing: String = "",
    val members: List<String> = emptyList(),
    val matched: List<String> = emptyList(),
    val placed: List<String> = emptyList(),
    val affinity: String = "",
    val sink: Boolean = false,
    val noSink: Boolean = false,
    val firstToken: Int = 0,
    val patience: Int = 0,
    val effort: String = "",
    val rules: List<RoutingRuleDto> = emptyList(),
)

@Serializable
data class GroupsResponseDto(
    val groups: List<RoutingGroupDto> = emptyList(),
    val models: List<ModelRefDto> = emptyList(),
    val found: Boolean = true,
    val defaults: RoutingDefaultsDto = RoutingDefaultsDto(),
)

@Serializable
data class GroupActionRequest(
    val id: String = "",
    val name: String = "",
    val from: String = "",
    val routing: String = "",
    val members: List<String> = emptyList(),
    val on: Boolean = true,
)

@Serializable
data class UsageGroupDto(
    val id: String = "",
    val name: String = "",
    val provider: String = "",
    val sub: String = "",
    val icon: String = "",
    val calls: Long = 0L,
    val errors: Long = 0L,
    val input: Long = 0L,
    val output: Long = 0L,
    @SerialName("cache_read")
    val cacheRead: Long = 0L,
    @SerialName("cache_write")
    val cacheWrite: Long = 0L,
    val reasoning: Long = 0L,
    val cost: Double = 0.0,
) {
    fun displayName(): String = name.ifBlank { id }
    fun totalTokens(): Long = input + output + cacheRead + cacheWrite
}

@Serializable
data class UsageSummaryDto(
    val period: String = "",
    val calls: Long = 0L,
    val requests: Long = 0L,
    val errors: Long = 0L,
    val input: Long = 0L,
    val output: Long = 0L,
    @SerialName("cache_read")
    val cacheRead: Long = 0L,
    @SerialName("cache_write")
    val cacheWrite: Long = 0L,
    val reasoning: Long = 0L,
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val totalTokens: Long = 0L,
    val cost: Double = 0.0,
    val providers: List<UsageGroupDto> = emptyList(),
    val models: List<UsageGroupDto> = emptyList(),
) {
    fun effectiveCalls(): Long = if (calls > 0L) calls else requests

    fun effectiveInputTokens(): Long = if (input > 0L) input else inputTokens

    fun effectiveOutputTokens(): Long = if (output > 0L) output else outputTokens

    fun effectiveTotalTokens(): Long {
        if (totalTokens > 0L) return totalTokens
        val upstreamSum = input + output + cacheRead + cacheWrite
        if (upstreamSum > 0L) return upstreamSum
        return inputTokens + outputTokens
    }
}

@Serializable
data class QuotaWindowDto(
    val name: String = "",
    val label: String = "",
    val used: Double = 0.0,
    val remaining: Double = 0.0,
    val amount: Double = 0.0,
    val limit: Double = 0.0,
    val unit: String = "",
    val balance: Double? = null,
    val balanceText: String = "",
    val resetsAt: String = "",
    val resetAt: String = "",
    val resetSecs: Long = 0L,
    val notReadSince: String = "",
    val display: String = "",
    val unlimited: Boolean = false,
    val text: Boolean = false,
) {
    fun displayLabel(): String = name.ifBlank { label }.ifBlank { "額度視窗" }

    fun usageFraction(): Float = when {
        unlimited || text || balance != null -> 0f
        limit > 0.0 && (amount > 0.0 || used == 0.0) -> (amount / limit).toFloat().coerceIn(0f, 1f)
        remaining > 0.0 -> (used / (used + remaining)).toFloat().coerceIn(0f, 1f)
        else -> (used / 100.0).toFloat().coerceIn(0f, 1f)
    }
}

@Serializable
data class QuotaItemDto(
    val provider: String = "",
    val name: String = "",
    val kind: String = "",
    val plan: String = "",
    val user: String = "",
    val balance: String = "",
    val error: String = "",
    val windows: List<QuotaWindowDto> = emptyList(),
    val checkinBy: String = "",
    val checkinKey: String = "",
    val checkin: CheckinResultDto? = null,
)

@Serializable
data class RequestLogItemDto(
    val id: String = "",
    val t: String = "",
    @SerialName("time")
    val legacyTime: String = "",
    val model: String = "",
    val req: String = "",
    @SerialName("requestedModel")
    val legacyRequestedModel: String = "",
    val provider: String = "",
    val providerAccount: String = "",
    @SerialName("account")
    val legacyAccount: String = "",
    val status: Int = 0,
    val ms: Long = 0L,
    @SerialName("durationMs")
    val legacyDurationMs: Long = 0L,
    @SerialName("ttft_ms")
    val ttftMs: Long = 0L,
    @SerialName("sent_ms")
    val sentMs: Long = 0L,
    @SerialName("in")
    val inputCount: Long = 0L,
    @SerialName("out")
    val outputCount: Long = 0L,
    @SerialName("cache_read")
    val cacheReadCount: Long = 0L,
    @SerialName("cache_write")
    val cacheWriteCount: Long = 0L,
    val reasoning: Long = 0L,
    val effort: String = "",
    val wire: String = "",
    @SerialName("first_reasoning_ms")
    val firstReasoningMs: Long = 0L,
    @SerialName("reasoning_hidden")
    val reasoningHidden: Boolean = false,
    @SerialName("inputTokens")
    val legacyInputTokens: Long = 0L,
    @SerialName("outputTokens")
    val legacyOutputTokens: Long = 0L,
    val err: String = "",
    @SerialName("error")
    val legacyError: String = "",
) {
    val time: String get() = t.ifBlank { legacyTime }
    val requestedModel: String get() = req.ifBlank { legacyRequestedModel }
    val account: String get() = providerAccount.ifBlank { legacyAccount }
    val durationMs: Long get() = if (ms > 0L) ms else legacyDurationMs
    val inputTokens: Long get() = if (inputCount > 0L) inputCount else legacyInputTokens
    val outputTokens: Long get() = if (outputCount > 0L) outputCount else legacyOutputTokens
    val reasoningTokens: Long get() = reasoning
    val isFailed: Boolean get() = status >= 400 || error.isNotBlank()
    val error: String get() = err.ifBlank { legacyError }
    val vendorTtftMs: Long
        get() = if (ttftMs > 0L && sentMs > 0L) (ttftMs - sentMs).coerceAtLeast(0L) else ttftMs
    val tokensPerSecond: Double?
        get() {
            val out = outputTokens
            val total = durationMs
            if (out <= 0L || total <= 0L) return null
            val decodeMs = when {
                ttftMs > 0L && total > ttftMs + 50L -> total - ttftMs
                ttftMs <= 0L && total >= 100L -> total
                else -> return null
            }
            val tps = out * 1000.0 / decodeMs.toDouble()
            return if (tps in 0.1..5000.0) tps else null
        }
}

@Serializable
data class RequestLogPageDto(
    val rows: List<RequestLogItemDto> = emptyList(),
    val items: List<RequestLogItemDto> = emptyList(),
    val offset: Int = 0,
    val total: Int = 0,
    val hasMore: Boolean = false,
) {
    fun effectiveRows(): List<RequestLogItemDto> = if (rows.isNotEmpty()) rows else items

    fun hasMorePages(loadedOnPage: Int): Boolean =
        if (total > 0) (offset + loadedOnPage) < total else hasMore
}

data class QuickTestResult(
    val ok: Boolean,
    val replyText: String,
    val latencyMs: Long,
    val errorMessage: String? = null,
    val reasoningText: String = "",
    val reasoningTokens: Long = 0L,
    val requestedEffort: String = "",
) {
    val producedReasoning: Boolean
        get() = reasoningText.isNotBlank() || reasoningTokens > 0L
}

@Serializable
internal data class ChatCompletionsRequest(
    val model: String,
    val messages: List<ChatMessage>,
    @SerialName("max_tokens")
    val maxTokens: Int = 32,
    @SerialName("reasoning_effort")
    val reasoningEffort: String? = null,
)

@Serializable
internal data class ChatMessage(
    val role: String = "",
    val content: String? = "",
    @SerialName("reasoning_content")
    val reasoningContent: String? = null,
    val reasoning: String? = null,
)

@Serializable
internal data class ChatCompletionTokensDetail(
    @SerialName("reasoning_tokens")
    val reasoningTokens: Long = 0L,
)

@Serializable
internal data class ChatCompletionUsage(
    @SerialName("completion_tokens_details")
    val completionTokensDetails: ChatCompletionTokensDetail? = null,
    @SerialName("reasoning_tokens")
    val reasoningTokens: Long = 0L,
) {
    fun effectiveReasoningTokens(): Long =
        maxOf(reasoningTokens, completionTokensDetails?.reasoningTokens ?: 0L)
}

@Serializable
internal data class ChatCompletionsResponse(
    val choices: List<ChatChoice> = emptyList(),
    val usage: ChatCompletionUsage? = null,
    val error: JsonElement? = null,
)

@Serializable
internal data class ChatChoice(
    val message: ChatMessage? = null,
)
