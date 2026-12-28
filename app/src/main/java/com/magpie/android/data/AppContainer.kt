package com.magpie.android.data

import android.content.Context
import android.net.ConnectivityManager
import android.os.PowerManager
import com.magpie.android.api.MagpieApiClient
import com.magpie.android.core.AppUpdateChecker
import com.magpie.android.core.CoreEnvironment
import com.magpie.android.core.CoreProcessSupervisor
import com.magpie.android.core.FrpcConfigStore
import com.magpie.android.core.FrpcProcessSupervisor
import com.magpie.android.core.LanAddressMonitor
import com.magpie.android.core.LanGuard
import com.magpie.android.core.PluginTranslator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val preferences = AppPreferences(appContext)
    val lanAddressMonitor = LanAddressMonitor(appContext)
    val frpcConfigStore = FrpcConfigStore(appContext.filesDir)
    val pluginTranslator = PluginTranslator(appContext)

    lateinit var supervisor: CoreProcessSupervisor
        private set

    val frpcSupervisor: FrpcProcessSupervisor = FrpcProcessSupervisor(
        scope = appScope,
        nativeLibDir = File(appContext.applicationInfo.nativeLibraryDir),
        configStore = frpcConfigStore,
        dnsServersProvider = { resolveActiveDnsServers() },
    )

    val apiClient: MagpieApiClient = MagpieApiClient(
        baseUrlProvider = {
            val port = supervisor.state.value.managementPort ?: CoreEnvironment.DEFAULT_MANAGEMENT_PORT
            "http://127.0.0.1:$port"
        },
        cookieHeaderProvider = {
            val state = supervisor.state.value
            val port = state.managementPort ?: CoreEnvironment.DEFAULT_MANAGEMENT_PORT
            val key = state.webKey.orEmpty()
            if (key.isBlank()) "" else "magpie_web_$port=$key"
        },
        gatewayBaseUrlProvider = {
            val port = supervisor.state.value.gatewayPort
            "http://127.0.0.1:$port"
        },
    )

    val lanGuard: LanGuard = LanGuard(apiClient)
    val updateChecker: AppUpdateChecker = AppUpdateChecker()

    init {
        supervisor = CoreProcessSupervisor(
            scope = appScope,
            configFactory = {
                val settings = preferences.current()
                CoreEnvironment.buildLaunchConfig(
                    nativeLibDir = File(appContext.applicationInfo.nativeLibraryDir),
                    filesDir = appContext.filesDir,
                    cacheDir = appContext.cacheDir,
                    gatewayPort = settings.gatewayPort,
                    systemHttpProxy = resolveSystemHttpProxy(),
                )
            },
            readinessProbe = {
                apiClient.checkReady()
            },
            onReady = { config ->
                val settings = preferences.current()
                runCatching { apiClient.setPort(config.gatewayPort) }
                // Android manages updates via APK + website manifest; keep core auto-updater quiet.
                runCatching { apiClient.disableCoreAutoUpdate() }
                val persistedLan = settings.lanEnabled
                val result = lanGuard.ensureSafeLanOnStartup(persistedLan)
                if (persistedLan && !result.lanActive) {
                    preferences.setLanEnabled(false)
                }
                result
            },
            healthCheckIntervalMs = 25_000L,
            healthCheckTimeoutMs = 3_000L,
            healthFailureThreshold = 3,
            healthProbe = {
                apiClient.checkGatewayHealth()
            },
            healthCheckIntervalProvider = {
                if (isScreenInteractive()) 25_000L else 90_000L
            },
        )
    }

    private fun isScreenInteractive(): Boolean = runCatching {
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isInteractive ?: true
    }.getOrDefault(true)

    private fun resolveSystemHttpProxy(): String? {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val proxyInfo = cm?.defaultProxy ?: return null
        val host = proxyInfo.host?.takeIf { it.isNotBlank() } ?: return null
        val port = proxyInfo.port.takeIf { it > 0 } ?: return null
        return "http://$host:$port"
    }

    private fun resolveActiveDnsServers(): List<String> = runCatching {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return emptyList()
        val activeNetwork = cm.activeNetwork ?: return emptyList()
        val linkProps = cm.getLinkProperties(activeNetwork) ?: return emptyList()
        linkProps.dnsServers
            .mapNotNull { it.hostAddress?.takeIf { addr -> addr.isNotBlank() && !addr.startsWith("127.") && addr != "::1" } }
            .distinct()
    }.getOrDefault(emptyList())

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        fun getInstance(context: Context): AppContainer =
            instance ?: synchronized(this) {
                instance ?: AppContainer(context.applicationContext).also { instance = it }
            }
    }
}
