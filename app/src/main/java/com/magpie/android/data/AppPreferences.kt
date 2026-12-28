package com.magpie.android.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.magpie.android.core.CoreEnvironment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Locale

private val Context.magpieDataStore by preferencesDataStore(name = "magpie_settings")

enum class AppLanguage(val key: String) {
    ZH_HANT("zh-hant"),
    ZH_HANS("zh-hans"),
    SYSTEM("system"),
    ;

    companion object {
        fun fromKey(raw: String?): AppLanguage =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: ZH_HANT
    }
}

enum class ResolvedLanguage(val locale: Locale) {
    ZH_HANT(Locale.TRADITIONAL_CHINESE),
    ZH_HANS(Locale.SIMPLIFIED_CHINESE),
}

fun resolveAppLanguage(
    preference: AppLanguage,
    systemLocale: Locale = Locale.getDefault(),
): ResolvedLanguage = when (preference) {
    AppLanguage.ZH_HANT -> ResolvedLanguage.ZH_HANT
    AppLanguage.ZH_HANS -> ResolvedLanguage.ZH_HANS
    AppLanguage.SYSTEM -> {
        val script = systemLocale.script
        when {
            script.equals("Hans", ignoreCase = true) -> ResolvedLanguage.ZH_HANS
            script.equals("Hant", ignoreCase = true) -> ResolvedLanguage.ZH_HANT
            systemLocale.language.equals("zh", ignoreCase = true) &&
                systemLocale.country.uppercase(Locale.ROOT) in setOf("CN", "SG", "MY") ->
                ResolvedLanguage.ZH_HANS
            else -> ResolvedLanguage.ZH_HANT
        }
    }
}

enum class KeepAlivePowerMode(val key: String) {
    /** Charging = full WakeLock + Low-Latency WifiLock; on battery = WakeLock + smart WifiLock. */
    SMART("smart"),

    /** 24/7 full WakeLock + Low-Latency WifiLock regardless of battery or LAN mode. */
    PERFORMANCE("performance"),

    /** Foreground service only; no extra WakeLock / WifiLock. */
    ECO("eco"),
    ;

    companion object {
        fun fromKey(raw: String?, legacyKeepAliveLock: Boolean?): KeepAlivePowerMode {
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) }?.let { return it }
            return if (legacyKeepAliveLock == false) ECO else SMART
        }
    }
}

data class UserSettings(
    val gatewayPort: Int = CoreEnvironment.DEFAULT_GATEWAY_PORT,
    val lanEnabled: Boolean = false,
    val bootAutoStart: Boolean = false,
    val lanKeepAliveLock: Boolean = true,
    val keepAlivePowerMode: KeepAlivePowerMode = KeepAlivePowerMode.SMART,
    val userExplicitlyStopped: Boolean = false,
    val floatingNavBar: Boolean = false,
    val showNonChatModels: Boolean = false,
    val appLanguage: AppLanguage = AppLanguage.ZH_HANT,
    val autoCheckUpdates: Boolean = true,
    val lastUpdateCheckMs: Long = 0L,
    val ignoredUpdateVersion: String = "",
    val frpcEnabled: Boolean = false,
    val frpcAutoStartWithGateway: Boolean = false,
    val mochiLiquidGlass: Boolean = true,
    val mochiPureBlackDark: Boolean = true,
)

class AppPreferences(private val context: Context) {
    private val keyGatewayPort = intPreferencesKey("gateway_port")
    private val keyLanEnabled = booleanPreferencesKey("lan_enabled")
    private val keyBootAutoStart = booleanPreferencesKey("boot_auto_start")
    private val keyLanKeepAliveLock = booleanPreferencesKey("lan_keep_alive_lock")
    private val keyKeepAlivePowerMode = stringPreferencesKey("keep_alive_power_mode")
    private val keyUserExplicitlyStopped = booleanPreferencesKey("user_explicitly_stopped")
    private val keyFloatingNavBar = booleanPreferencesKey("floating_nav_bar")
    private val keyShowNonChatModels = booleanPreferencesKey("show_non_chat_models")
    private val keyAppLanguage = stringPreferencesKey("app_language")
    private val keyAutoCheckUpdates = booleanPreferencesKey("auto_check_updates")
    private val keyLastUpdateCheckMs = longPreferencesKey("last_update_check_ms")
    private val keyIgnoredUpdateVersion = stringPreferencesKey("ignored_update_version")
    private val keyFrpcEnabled = booleanPreferencesKey("frpc_enabled")
    private val keyFrpcAutoStartWithGateway = booleanPreferencesKey("frpc_auto_start_with_gateway")
    private val keyMochiLiquidGlass = booleanPreferencesKey("mochi_liquid_glass")
    private val keyMochiPureBlackDark = booleanPreferencesKey("mochi_pure_black_dark")

    val settings: Flow<UserSettings> = context.magpieDataStore.data.map { prefs ->
        val legacyLock = prefs[keyLanKeepAliveLock]
        val powerMode = KeepAlivePowerMode.fromKey(prefs[keyKeepAlivePowerMode], legacyLock)
        UserSettings(
            gatewayPort = prefs[keyGatewayPort] ?: CoreEnvironment.DEFAULT_GATEWAY_PORT,
            lanEnabled = prefs[keyLanEnabled] ?: false,
            bootAutoStart = prefs[keyBootAutoStart] ?: false,
            lanKeepAliveLock = powerMode != KeepAlivePowerMode.ECO,
            keepAlivePowerMode = powerMode,
            userExplicitlyStopped = prefs[keyUserExplicitlyStopped] ?: false,
            floatingNavBar = prefs[keyFloatingNavBar] ?: false,
            showNonChatModels = prefs[keyShowNonChatModels] ?: false,
            appLanguage = AppLanguage.fromKey(prefs[keyAppLanguage]),
            autoCheckUpdates = prefs[keyAutoCheckUpdates] ?: true,
            lastUpdateCheckMs = prefs[keyLastUpdateCheckMs] ?: 0L,
            ignoredUpdateVersion = prefs[keyIgnoredUpdateVersion] ?: "",
            frpcEnabled = prefs[keyFrpcEnabled] ?: false,
            frpcAutoStartWithGateway = prefs[keyFrpcAutoStartWithGateway] ?: false,
            mochiLiquidGlass = prefs[keyMochiLiquidGlass] ?: true,
            mochiPureBlackDark = prefs[keyMochiPureBlackDark] ?: true,
        )
    }

    suspend fun current(): UserSettings = settings.first()

    suspend fun setGatewayPort(port: Int) {
        context.magpieDataStore.edit { it[keyGatewayPort] = port }
    }

    suspend fun setLanEnabled(enabled: Boolean) {
        context.magpieDataStore.edit { it[keyLanEnabled] = enabled }
    }

    suspend fun setBootAutoStart(enabled: Boolean) {
        context.magpieDataStore.edit { it[keyBootAutoStart] = enabled }
    }

    suspend fun setLanKeepAliveLock(enabled: Boolean) {
        setKeepAlivePowerMode(if (enabled) KeepAlivePowerMode.SMART else KeepAlivePowerMode.ECO)
    }

    suspend fun setKeepAlivePowerMode(mode: KeepAlivePowerMode) {
        context.magpieDataStore.edit {
            it[keyKeepAlivePowerMode] = mode.key
            it[keyLanKeepAliveLock] = mode != KeepAlivePowerMode.ECO
        }
    }

    suspend fun setUserExplicitlyStopped(stopped: Boolean) {
        context.magpieDataStore.edit { it[keyUserExplicitlyStopped] = stopped }
    }

    suspend fun setFloatingNavBar(enabled: Boolean) {
        context.magpieDataStore.edit { it[keyFloatingNavBar] = enabled }
    }

    suspend fun setShowNonChatModels(enabled: Boolean) {
        context.magpieDataStore.edit { it[keyShowNonChatModels] = enabled }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.magpieDataStore.edit { it[keyAppLanguage] = language.key }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.magpieDataStore.edit { it[keyAutoCheckUpdates] = enabled }
    }

    suspend fun setLastUpdateCheckMs(epochMs: Long) {
        context.magpieDataStore.edit { it[keyLastUpdateCheckMs] = epochMs }
    }

    suspend fun setIgnoredUpdateVersion(version: String) {
        context.magpieDataStore.edit { it[keyIgnoredUpdateVersion] = version }
    }

    suspend fun setFrpcEnabled(enabled: Boolean) {
        context.magpieDataStore.edit { it[keyFrpcEnabled] = enabled }
    }

    suspend fun setFrpcAutoStartWithGateway(enabled: Boolean) {
        context.magpieDataStore.edit { it[keyFrpcAutoStartWithGateway] = enabled }
    }

    suspend fun setMochiLiquidGlass(enabled: Boolean) {
        context.magpieDataStore.edit { it[keyMochiLiquidGlass] = enabled }
    }

    suspend fun setMochiPureBlackDark(enabled: Boolean) {
        context.magpieDataStore.edit { it[keyMochiPureBlackDark] = enabled }
    }
}
