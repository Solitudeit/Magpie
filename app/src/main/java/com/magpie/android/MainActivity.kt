package com.magpie.android

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import ui.feice.mochi.utils.mochiEnableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magpie.android.core.CoreEnvironment
import com.magpie.android.core.GatewayStatus
import com.magpie.android.core.MagpieGatewayService
import com.magpie.android.data.UserSettings
import com.magpie.android.ui.activity.ActivityScreen
import com.magpie.android.ui.activity.ActivityViewModel
import com.magpie.android.ui.common.AppLanguageRuntime
import com.magpie.android.ui.common.AppUpdateSheet
import com.magpie.android.ui.common.BrandIconEndpoint
import com.magpie.android.ui.common.LocalBrandIconEndpoint
import com.magpie.android.ui.common.LocalResolvedLanguage
import com.magpie.android.data.resolveAppLanguage
import com.magpie.android.ui.home.HomeViewModel
import com.magpie.android.ui.models.ModelsScreen
import com.magpie.android.ui.models.ModelsViewModel
import com.magpie.android.ui.navigation.MagpieNavHost
import com.magpie.android.ui.navigation.MagpieTab
import com.magpie.android.ui.navigation.ROUTE_FRPC_SETTINGS
import com.magpie.android.ui.navigation.ROUTE_SETTINGS
import com.magpie.android.ui.providers.ProvidersScreen
import com.magpie.android.ui.providers.ProvidersViewModel
import com.magpie.android.ui.routing.RoutingScreen
import com.magpie.android.ui.routing.RoutingViewModel
import com.magpie.android.ui.settings.FrpcSettingsScreen
import com.magpie.android.ui.settings.SettingsScreen
import com.magpie.android.ui.settings.SettingsViewModel
import com.magpie.android.ui.theme.MagpieTheme

class MainActivity : ComponentActivity() {
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Notification permission is optional; ForegroundService still runs. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        mochiEnableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val app = application as MagpieApplication
        val container = app.container

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (container.supervisor.state.value.status == GatewayStatus.STOPPED && !app.userExplicitlyStoppedService) {
            MagpieGatewayService.startSafely(this)
        }

        val homeViewModel = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(
                        runtimeState = container.supervisor.state,
                        lanIpFlow = container.lanAddressMonitor.ipv4Address,
                        api = container.apiClient,
                        lanGuard = container.lanGuard,
                        onStartService = {
                            app.userExplicitlyStoppedService = false
                            MagpieGatewayService.start(this@MainActivity)
                        },
                        onStopService = {
                            app.userExplicitlyStoppedService = true
                            MagpieGatewayService.stop(this@MainActivity)
                        },
                        onPersistLan = { enabled -> container.preferences.setLanEnabled(enabled) },
                        onUpdateRuntimeLan = { enabled, warning ->
                            container.supervisor.updateLanState(enabled, warning)
                        },
                        meshIpFlow = container.lanAddressMonitor.meshIpv4Address,
                        systemProxyFlow = container.lanAddressMonitor.systemProxyUrl,
                        onRestartService = {
                            app.userExplicitlyStoppedService = false
                            MagpieGatewayService.restart(this@MainActivity)
                        },
                    ) as T
                }
            },
        )[HomeViewModel::class.java]

        val providersViewModel = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ProvidersViewModel(
                        runtimeState = container.supervisor.state,
                        api = container.apiClient,
                        cleanupScope = container.appScope,
                        autoRefreshOnStart = false,
                    ) as T
            },
        )[ProvidersViewModel::class.java]

        val modelsViewModel = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ModelsViewModel(
                        runtimeState = container.supervisor.state,
                        api = container.apiClient,
                        userSettingsFlow = container.preferences.settings,
                        autoRefreshOnStart = false,
                    ) as T
            },
        )[ModelsViewModel::class.java]

        val routingViewModel = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    RoutingViewModel(
                        runtimeState = container.supervisor.state,
                        api = container.apiClient,
                        autoRefreshOnStart = false,
                    ) as T
            },
        )[RoutingViewModel::class.java]

        val activityViewModel = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ActivityViewModel(
                        runtimeState = container.supervisor.state,
                        api = container.apiClient,
                        autoRefreshOnStart = false,
                    ) as T
            },
        )[ActivityViewModel::class.java]

        val settingsViewModel = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SettingsViewModel(
                        runtimeState = container.supervisor.state,
                        logsFlow = container.supervisor.logs,
                        userSettingsFlow = container.preferences.settings,
                        api = container.apiClient,
                        lanGuard = container.lanGuard,
                        onSavePort = { port -> container.preferences.setGatewayPort(port) },
                        onUpdateRuntimePort = { port -> container.supervisor.updateGatewayPort(port) },
                        onSaveBootAutoStart = { enabled -> container.preferences.setBootAutoStart(enabled) },
                        onSaveLanKeepAliveLock = { enabled -> container.preferences.setLanKeepAliveLock(enabled) },
                        onSaveKeepAlivePowerMode = { mode -> container.preferences.setKeepAlivePowerMode(mode) },
                        onSaveFloatingNavBar = { enabled -> container.preferences.setFloatingNavBar(enabled) },
                        onSaveShowNonChatModels = { enabled -> container.preferences.setShowNonChatModels(enabled) },
                        onSaveMochiLiquidGlass = { enabled -> container.preferences.setMochiLiquidGlass(enabled) },
                        onSaveMochiPureBlackDark = { enabled -> container.preferences.setMochiPureBlackDark(enabled) },
                        onSaveAppLanguage = { language ->
                            container.preferences.setAppLanguage(language)
                            AppLanguageRuntime.applyPreference(language)
                        },
                        updateChecker = container.updateChecker,
                        onSaveAutoCheckUpdates = { enabled -> container.preferences.setAutoCheckUpdates(enabled) },
                        onSaveLastUpdateCheckMs = { epochMs -> container.preferences.setLastUpdateCheckMs(epochMs) },
                        onSaveIgnoredUpdateVersion = { version -> container.preferences.setIgnoredUpdateVersion(version) },
                        noticesLoader = {
                            assets.open("THIRD_PARTY_NOTICES").bufferedReader().use { it.readText() }
                        },
                        noticeSummaryLoader = {
                            assets.open("NOTICE.txt").bufferedReader().use { it.readText() }
                        },
                        shellLicenseLoader = {
                            assets.open("LICENSE-Magpie-Shell.txt").bufferedReader().use { it.readText() }
                        },
                        coreVersionLoader = {
                            assets.open("MAGPIE_CORE_VERSION").bufferedReader().use { it.readText().trim() }
                        },
                        frpcVersionLoader = {
                            assets.open("FRPC_VERSION").bufferedReader().use { it.readText().trim() }
                        },
                        frpcConfigStore = container.frpcConfigStore,
                        frpcRuntimeFlow = container.frpcSupervisor.state,
                        frpcLogsFlow = container.frpcSupervisor.logs,
                        onSaveFrpcEnabled = { enabled -> container.preferences.setFrpcEnabled(enabled) },
                        onSaveFrpcAutoStart = { enabled -> container.preferences.setFrpcAutoStartWithGateway(enabled) },
                        onStartFrpc = { container.frpcSupervisor.start() },
                        onStopFrpc = { container.frpcSupervisor.stop() },
                        onRestartFrpc = { container.frpcSupervisor.restart() },
                        onClearFrpcLogs = { container.frpcSupervisor.clearLogs() },
                        magpieHomeDir = java.io.File(filesDir, "magpie/home"),
                        autoRefreshOnStart = false,
                    ) as T
            },
        )[SettingsViewModel::class.java]

        val startService: () -> Unit = {
            app.userExplicitlyStoppedService = false
            MagpieGatewayService.startSafely(this@MainActivity)
        }

        setContent {
            val userSettings by container.preferences.settings.collectAsStateWithLifecycle(
                initialValue = UserSettings(),
            )
            val resolvedLanguage = remember(userSettings.appLanguage) {
                AppLanguageRuntime.applyPreference(userSettings.appLanguage)
            }
            val runtimeState by container.supervisor.state.collectAsStateWithLifecycle()
            val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) {
                settingsViewModel.checkForUpdates(manual = false)
            }
            val iconEndpoint = remember(runtimeState.managementPort, runtimeState.webKey) {
                val port = runtimeState.managementPort ?: CoreEnvironment.DEFAULT_MANAGEMENT_PORT
                val key = runtimeState.webKey.orEmpty()
                BrandIconEndpoint(
                    managementBaseUrl = "http://127.0.0.1:$port",
                    cookieHeader = if (key.isBlank()) "" else "magpie_web_$port=$key",
                )
            }
            MagpieTheme(
                liquidGlass = userSettings.mochiLiquidGlass,
                pureBlackDark = userSettings.mochiPureBlackDark,
            ) {
                CompositionLocalProvider(
                    LocalBrandIconEndpoint provides iconEndpoint,
                    LocalResolvedLanguage provides resolvedLanguage,
                ) {
                    MagpieNavHost(
                    homeViewModel = homeViewModel,
                    floatingNavBar = userSettings.floatingNavBar,
                    liquidGlass = userSettings.mochiLiquidGlass,
                    isGatewayRunning = runtimeState.status == com.magpie.android.core.GatewayStatus.RUNNING,
                    onForegroundRefresh = { route ->
                        when (route) {
                            MagpieTab.Home.route -> homeViewModel.refreshIfStale()
                            MagpieTab.Providers.route -> providersViewModel.refresh()
                            MagpieTab.Models.route -> modelsViewModel.refresh()
                            MagpieTab.Routing.route -> routingViewModel.refresh()
                            MagpieTab.Activity.route -> activityViewModel.refresh(preservePagination = true)
                            ROUTE_SETTINGS, ROUTE_FRPC_SETTINGS -> settingsViewModel.refreshKeys()
                        }
                    },
                    providersContent = { snackbar ->
                        ProvidersScreen(
                            viewModel = providersViewModel,
                            snackbarHostState = snackbar,
                            onStartService = startService,
                            pluginTranslator = container.pluginTranslator,
                        )
                    },
                    modelsContent = { snackbar ->
                        ModelsScreen(
                            viewModel = modelsViewModel,
                            snackbarHostState = snackbar,
                            onStartService = startService,
                        )
                    },
                    routingContent = { snackbar ->
                        RoutingScreen(
                            viewModel = routingViewModel,
                            snackbarHostState = snackbar,
                            onStartService = startService,
                        )
                    },
                    activityContent = { snackbar ->
                        ActivityScreen(
                            viewModel = activityViewModel,
                            snackbarHostState = snackbar,
                            onStartService = startService,
                        )
                    },
                    settingsContent = { snackbar, onOpenFrpc ->
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            snackbarHostState = snackbar,
                            onOpenFrpcSettings = onOpenFrpc,
                        )
                    },
                    frpcSettingsContent = { snackbar ->
                        FrpcSettingsScreen(
                            viewModel = settingsViewModel,
                            snackbarHostState = snackbar,
                        )
                    },
                )
                    val updateInfo = settingsState.availableUpdate
                    if (settingsState.showUpdateSheet && updateInfo != null) {
                        AppUpdateSheet(
                            info = updateInfo,
                            currentVersion = BuildConfig.VERSION_NAME,
                            onDismiss = { settingsViewModel.dismissUpdateSheet() },
                            onIgnoreVersion = { ver -> settingsViewModel.ignoreUpdateVersion(ver) },
                        )
                    }
                }
            }
        }
    }
}
