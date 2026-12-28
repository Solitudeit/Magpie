package com.magpie.android.core

import com.magpie.android.api.CallerKeyChangeRequest
import com.magpie.android.api.CallerKeyDto
import com.magpie.android.api.MagpieApiClient

data class LanStartupResult(
    val lanActive: Boolean,
    val warning: String? = null,
)

data class LanEnableResult(
    val lanActive: Boolean,
    val createdKeySecret: String? = null,
)

class LanGuard(private val api: MagpieApiClient) {
    suspend fun ensureSafeLanOnStartup(persistedLanEnabled: Boolean): LanStartupResult {
        if (!persistedLanEnabled) {
            runCatching { api.setLan(on = false, newKey = false) }
            return LanStartupResult(lanActive = false, warning = null)
        }
        val keys = api.getCallerKeys().keys
        val hasActiveModelKey = keys.any { isActiveModelCallerKey(it) }
        if (!hasActiveModelKey) {
            api.setLan(on = false, newKey = false)
            return LanStartupResult(
                lanActive = false,
                warning = "未偵測到啟用中的 API Key，已自動降級為僅本機 127.0.0.1 監聽以保護閘道安全。",
            )
        }
        api.setLan(on = true, newKey = false)
        return LanStartupResult(lanActive = true, warning = null)
    }

    suspend fun enableLanSafely(): LanEnableResult {
        val existing = api.getCallerKeys().keys
        var createdSecret: String? = null
        if (existing.none { isActiveModelCallerKey(it) }) {
            val created = api.callerKeyAction(
                action = "add-key",
                change = CallerKeyChangeRequest(name = "Android LAN Gateway"),
            )
            createdSecret = created.secret.ifBlank { null }
        }
        api.setLan(on = true, newKey = false)
        return LanEnableResult(lanActive = true, createdKeySecret = createdSecret)
    }

    fun canDisableOrRemoveKey(
        keys: List<CallerKeyDto>,
        targetKeyId: String,
        lanEnabled: Boolean,
    ): Boolean {
        if (!lanEnabled) return true
        val activeKeys = keys.filter { isActiveModelCallerKey(it) }
        if (activeKeys.none { it.id == targetKeyId }) return true
        return activeKeys.size > 1
    }

    private fun isActiveModelCallerKey(key: CallerKeyDto): Boolean =
        !key.off && !key.browser && !key.readOnly
}
