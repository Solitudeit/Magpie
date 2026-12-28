package com.magpie.android.core

import android.app.AlarmManager
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.magpie.android.MagpieApplication
import com.magpie.android.R
import com.magpie.android.data.AppContainer
import com.magpie.android.data.AppLanguage
import com.magpie.android.data.KeepAlivePowerMode
import com.magpie.android.ui.common.AppLanguageRuntime
import com.magpie.android.ui.common.clearBrandIconMemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

internal data class KeepAliveLockDecision(
    val holdWakeLock: Boolean,
    val holdWifiLock: Boolean,
)

internal fun resolveKeepAliveLocks(
    running: Boolean,
    mode: KeepAlivePowerMode,
    lanEnabled: Boolean,
    isCharging: Boolean,
    isScreenInteractive: Boolean,
): KeepAliveLockDecision {
    if (!running) return KeepAliveLockDecision(holdWakeLock = false, holdWifiLock = false)
    return when (mode) {
        KeepAlivePowerMode.PERFORMANCE -> KeepAliveLockDecision(
            holdWakeLock = true,
            holdWifiLock = true,
        )
        KeepAlivePowerMode.SMART -> KeepAliveLockDecision(
            // Keep CPU partial wake lock while gateway is running so long reasoning/streaming
            // tasks do not stall under Doze/OEM freezer; escalate Wi-Fi to low-latency mode
            // whenever charging, screen interactive, or LAN sharing is active.
            holdWakeLock = true,
            holdWifiLock = isCharging || isScreenInteractive || lanEnabled,
        )
        KeepAlivePowerMode.ECO -> KeepAliveLockDecision(
            holdWakeLock = false,
            holdWifiLock = false,
        )
    }
}

class MagpieGatewayService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var container: AppContainer
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private val isChargingFlow = MutableStateFlow(false)
    private val isScreenInteractiveFlow = MutableStateFlow(true)
    private var powerReceiverRegistered = false

    private var nsdManager: NsdManager? = null
    private var nsdListener: NsdManager.RegistrationListener? = null
    private var registeredMdnsPort: Int? = null
    private var foregroundPromoted = false
    private var lastChannelLanguage: AppLanguage? = null
    private var lastNotificationKey: NotificationKey? = null

    private data class NotificationKey(
        val status: GatewayStatus,
        val lanEnabled: Boolean,
        val gatewayPort: Int,
        val errorMessage: String?,
        val lanDowngradeWarning: String?,
        val lanIp: String?,
        val meshIp: String?,
        val frpcStatus: FrpcStatus,
        val appLanguage: AppLanguage,
    )

    private val powerAndScreenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_POWER_CONNECTED -> isChargingFlow.value = true
                Intent.ACTION_POWER_DISCONNECTED -> isChargingFlow.value = false
                Intent.ACTION_SCREEN_ON -> isScreenInteractiveFlow.value = true
                Intent.ACTION_SCREEN_OFF -> isScreenInteractiveFlow.value = false
            }
        }
    }

    private data class ServiceObservation(
        val runtime: GatewayRuntimeState,
        val lanIp: String?,
        val meshIp: String?,
        val mode: KeepAlivePowerMode,
        val appLanguage: AppLanguage,
        val frpcStatus: FrpcStatus,
        val isCharging: Boolean,
        val isScreenInteractive: Boolean,
    )

    override fun onCreate() {
        super.onCreate()
        container = AppContainer.getInstance(applicationContext)
        ensureNotificationChannel()
        container.lanAddressMonitor.start()

        isChargingFlow.value = queryInitialCharging()
        isScreenInteractiveFlow.value = queryInitialScreenInteractive()
        registerPowerAndScreenReceiver()

        serviceScope.launch {
            var lastNetworkKey: Pair<String?, String?>? = null
            combine(
                container.lanAddressMonitor.ipv4Address,
                container.lanAddressMonitor.meshIpv4Address,
            ) { lanIp, meshIp -> lanIp to meshIp }
                .distinctUntilChanged()
                .collect { key ->
                    if (lastNetworkKey != null && lastNetworkKey != key) {
                        container.frpcSupervisor.onNetworkChanged()
                    }
                    lastNetworkKey = key
                }
        }

        serviceScope.launch {
            val baseFlow = combine(
                container.supervisor.state,
                container.lanAddressMonitor.ipv4Address,
                container.lanAddressMonitor.meshIpv4Address,
                container.preferences.settings,
            ) { runtime, lanIp, meshIp, prefs ->
                Quad(runtime, lanIp, meshIp, prefs)
            }
            combine(
                baseFlow,
                container.frpcSupervisor.state,
                isChargingFlow,
                isScreenInteractiveFlow,
            ) { quad, frpcState, charging, interactive ->
                ServiceObservation(
                    runtime = quad.first,
                    lanIp = quad.second,
                    meshIp = quad.third,
                    mode = quad.fourth.keepAlivePowerMode,
                    appLanguage = quad.fourth.appLanguage,
                    frpcStatus = frpcState.status,
                    isCharging = charging,
                    isScreenInteractive = interactive,
                )
            }
                .distinctUntilChanged()
                .collect { obs ->
                    AppLanguageRuntime.applyPreference(obs.appLanguage)
                    if (lastChannelLanguage != obs.appLanguage) {
                        ensureNotificationChannel()
                        lastChannelLanguage = obs.appLanguage
                    }
                    val running = obs.runtime.status == GatewayStatus.RUNNING
                    val frpcActive = obs.frpcStatus == FrpcStatus.CONNECTED ||
                        obs.frpcStatus == FrpcStatus.STARTING ||
                        obs.frpcStatus == FrpcStatus.RECONNECTING
                    val locks = resolveKeepAliveLocks(
                        running = running,
                        mode = obs.mode,
                        lanEnabled = obs.runtime.lanEnabled || frpcActive,
                        isCharging = obs.isCharging,
                        isScreenInteractive = obs.isScreenInteractive,
                    )
                    updateKeepAliveLocks(
                        holdWakeLock = locks.holdWakeLock,
                        holdWifiLock = locks.holdWifiLock,
                    )
                    updateMdnsRegistration(
                        shouldAdvertise = running && obs.runtime.lanEnabled,
                        port = obs.runtime.gatewayPort,
                    )
                    if (foregroundPromoted && obs.runtime.status != GatewayStatus.STOPPED) {
                        val key = NotificationKey(
                            status = obs.runtime.status,
                            lanEnabled = obs.runtime.lanEnabled,
                            gatewayPort = obs.runtime.gatewayPort,
                            errorMessage = obs.runtime.errorMessage,
                            lanDowngradeWarning = obs.runtime.lanDowngradeWarning,
                            lanIp = obs.lanIp,
                            meshIp = obs.meshIp,
                            frpcStatus = obs.frpcStatus,
                            appLanguage = obs.appLanguage,
                        )
                        if (key != lastNotificationKey) {
                            lastNotificationKey = key
                            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                            manager.notify(
                                NOTIFICATION_ID,
                                buildNotification(obs.runtime, obs.lanIp, obs.meshIp, obs.frpcStatus),
                            )
                        }
                    }
                }
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as? MagpieApplication
        when (intent?.action) {
            ACTION_STOP -> {
                app?.userExplicitlyStoppedService = true
                foregroundPromoted = false
                lastNotificationKey = null
                KeepAliveJobService.cancel(applicationContext)
                serviceScope.launch {
                    runCatching { container.preferences.setUserExplicitlyStopped(true) }
                    unregisterMdns()
                    releaseKeepAliveLocks()
                    container.frpcSupervisor.stop()
                    container.supervisor.stop()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_RESTART -> {
                app?.userExplicitlyStoppedService = false
                promoteForeground()
                KeepAliveJobService.schedule(applicationContext)
                serviceScope.launch {
                    runCatching { container.preferences.setUserExplicitlyStopped(false) }
                    container.supervisor.restart()
                    val prefs = runCatching { container.preferences.current() }.getOrNull()
                    if (prefs != null && prefs.frpcEnabled && prefs.frpcAutoStartWithGateway) {
                        container.frpcSupervisor.restart()
                    }
                }
                return START_STICKY
            }
            else -> {
                app?.userExplicitlyStoppedService = false
                promoteForeground()
                KeepAliveJobService.schedule(applicationContext)
                serviceScope.launch {
                    runCatching { container.preferences.setUserExplicitlyStopped(false) }
                    container.supervisor.start()
                    val prefs = runCatching { container.preferences.current() }.getOrNull()
                    if (prefs != null && prefs.frpcEnabled && prefs.frpcAutoStartWithGateway) {
                        container.frpcSupervisor.start()
                    }
                }
                return START_STICKY
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val app = application as? MagpieApplication
        if (app?.userExplicitlyStoppedService != true) {
            // Schedule a lightweight self-check 2s later so OEMs (e.g. ColorOS) that swipe-kill
            // the UI task cannot silently drop the gateway when the user did not tap Stop.
            runCatching {
                val restartIntent = Intent(applicationContext, MagpieGatewayService::class.java).apply {
                    action = ACTION_START
                }
                val piFlags = PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PendingIntent.getForegroundService(applicationContext, 1009, restartIntent, piFlags)
                } else {
                    PendingIntent.getService(applicationContext, 1009, restartIntent, piFlags)
                }
                val am = getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                am?.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 2_000L, pi)
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            clearBrandIconMemoryCache()
        }
    }

    override fun onDestroy() {
        unregisterPowerAndScreenReceiver()
        unregisterMdns()
        releaseKeepAliveLocks()
        container.lanAddressMonitor.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun queryInitialCharging(): Boolean = runCatching {
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        bm?.isCharging == true
    }.getOrDefault(false)

    private fun queryInitialScreenInteractive(): Boolean = runCatching {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isInteractive ?: true
    }.getOrDefault(true)

    private fun registerPowerAndScreenReceiver() {
        if (powerReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                powerAndScreenReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            powerReceiverRegistered = true
        }
    }

    private fun unregisterPowerAndScreenReceiver() {
        if (!powerReceiverRegistered) return
        runCatching { unregisterReceiver(powerAndScreenReceiver) }
        powerReceiverRegistered = false
    }

    private fun updateMdnsRegistration(shouldAdvertise: Boolean, port: Int) {
        if (!shouldAdvertise) {
            unregisterMdns()
            return
        }
        if (registeredMdnsPort == port && nsdListener != null) return
        unregisterMdns()
        runCatching {
            val mgr = nsdManager ?: (getSystemService(Context.NSD_SERVICE) as? NsdManager)?.also { nsdManager = it }
            if (mgr == null) return
            val info = NsdServiceInfo().apply {
                serviceName = "Magpie"
                serviceType = "_http._tcp."
                this.port = port
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    registeredMdnsPort = null
                }
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            }
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
            nsdListener = listener
            registeredMdnsPort = port
        }
    }

    private fun unregisterMdns() {
        val listener = nsdListener ?: return
        nsdListener = null
        registeredMdnsPort = null
        runCatching { nsdManager?.unregisterService(listener) }
    }

    private fun promoteForeground() {
        val state = container.supervisor.state.value
        val lanIp = container.lanAddressMonitor.ipv4Address.value
        val meshIp = container.lanAddressMonitor.meshIpv4Address.value
        val frpcStatus = container.frpcSupervisor.state.value.status
        val notification = buildNotification(state, lanIp, meshIp, frpcStatus)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foregroundPromoted = true
        lastNotificationKey = NotificationKey(
            status = state.status,
            lanEnabled = state.lanEnabled,
            gatewayPort = state.gatewayPort,
            errorMessage = state.errorMessage,
            lanDowngradeWarning = state.lanDowngradeWarning,
            lanIp = lanIp,
            meshIp = meshIp,
            frpcStatus = frpcStatus,
            appLanguage = lastChannelLanguage ?: AppLanguage.ZH_HANT,
        )
    }

    private fun buildNotification(
        state: GatewayRuntimeState,
        lanIp: String?,
        meshIp: String?,
        frpcStatus: FrpcStatus = FrpcStatus.STOPPED,
    ): Notification {
        val stopIntent = Intent(this, MagpieGatewayService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1001,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentPendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                1002,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val title = AppLanguageRuntime.tr(
            when (state.status) {
                GatewayStatus.RUNNING ->
                    if (state.lanEnabled) "Magpie 區網共用運行中" else "Magpie 本機閘道運行中"
                GatewayStatus.STARTING -> "Magpie 閘道啟動中"
                GatewayStatus.ERROR -> "Magpie 閘道異常"
                GatewayStatus.STOPPED -> "Magpie 閘道已停止"
            },
        )

        val frpcSuffix = when (frpcStatus) {
            FrpcStatus.CONNECTED -> " · FRPC 已連線"
            FrpcStatus.STARTING, FrpcStatus.RECONNECTING -> " · FRPC 連線中"
            FrpcStatus.ERROR -> " · FRPC 異常"
            FrpcStatus.STOPPED -> ""
        }

        val detail = AppLanguageRuntime.tr(
            when {
                state.status == GatewayStatus.ERROR ->
                    state.errorMessage ?: "核心非預期中止"
                state.lanDowngradeWarning != null ->
                    state.lanDowngradeWarning
                state.status == GatewayStatus.RUNNING && state.lanEnabled -> {
                    val host = lanIp ?: meshIp ?: "0.0.0.0"
                    val suffix = if (lanIp != null && meshIp != null) " · 固定 $meshIp" else ""
                    "http://$host:${state.gatewayPort}/v1$suffix$frpcSuffix"
                }
                state.status == GatewayStatus.RUNNING ->
                    "http://127.0.0.1:${state.gatewayPort}/v1$frpcSuffix"
                else ->
                    "埠號 ${state.gatewayPort}$frpcSuffix"
            },
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_magpie)
            .setContentTitle(title)
            .setContentText(detail)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(state.status == GatewayStatus.RUNNING || state.status == GatewayStatus.STARTING)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPendingIntent)
            .addAction(0, AppLanguageRuntime.tr("停止服務"), stopPendingIntent)
            .build()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            AppLanguageRuntime.tr("Magpie 閘道常駐服務"),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = AppLanguageRuntime.tr("顯示本機／區網 AI 模型路由閘道的運行狀態與快速停止控制")
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun updateKeepAliveLocks(holdWakeLock: Boolean, holdWifiLock: Boolean) {
        if (holdWakeLock) {
            acquireWakeLock()
        } else {
            releaseWakeLock()
        }
        if (holdWifiLock) {
            acquireWifiLock()
        } else {
            releaseWifiLock()
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Magpie:LanGatewayWakeLock")
                .apply { setReferenceCounted(false) }
        }
        if (wakeLock?.isHeld == false) {
            runCatching { wakeLock?.acquire() }
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireWifiLock() {
        if (wifiLock == null) {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "Magpie:LanGatewayWifiLock")
                .apply { setReferenceCounted(false) }
        }
        if (wifiLock?.isHeld == false) {
            runCatching { wifiLock?.acquire() }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
    }

    private fun releaseWifiLock() {
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
    }

    private fun releaseKeepAliveLocks() {
        releaseWakeLock()
        releaseWifiLock()
    }

    companion object {
        const val CHANNEL_ID = "magpie_gateway_service"
        const val NOTIFICATION_ID = 3425
        const val RESUME_NOTIFICATION_ID = 3426
        const val ACTION_START = "com.magpie.android.action.START"
        const val ACTION_STOP = "com.magpie.android.action.STOP"
        const val ACTION_RESTART = "com.magpie.android.action.RESTART"

        fun start(context: Context) {
            val intent = Intent(context, MagpieGatewayService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        /** Safe starter for background receivers/jobs on Android 14–17 where FGS starts may be restricted. */
        fun startSafely(context: Context): Boolean {
            return try {
                start(context)
                true
            } catch (e: Exception) {
                val isRestricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    e is ForegroundServiceStartNotAllowedException
                if (isRestricted) {
                    postTapToResumeNotification(context)
                }
                false
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, MagpieGatewayService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun restart(context: Context) {
            val intent = Intent(context, MagpieGatewayService::class.java).apply {
                action = ACTION_RESTART
            }
            ContextCompat.startForegroundService(context, intent)
        }

        private fun postTapToResumeNotification(context: Context) {
            runCatching {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
                val pending = PendingIntent.getActivity(
                    context,
                    1003,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    AppLanguageRuntime.tr("Magpie 閘道常駐服務"),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { setShowBadge(false) }
                manager.createNotificationChannel(channel)
                val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_magpie)
                    .setContentTitle(AppLanguageRuntime.tr("Magpie 閘道需重新啟動"))
                    .setContentText(AppLanguageRuntime.tr("系統限制背景自動拉起前景服務，點擊此通知即可恢復運行"))
                    .setAutoCancel(true)
                    .setContentIntent(pending)
                    .build()
                manager.notify(RESUME_NOTIFICATION_ID, notif)
            }
        }
    }
}
