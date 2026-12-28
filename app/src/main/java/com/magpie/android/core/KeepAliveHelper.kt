package com.magpie.android.core

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

enum class DeviceRomFamily(val displayLabel: String) {
    COLOR_OS("ColorOS / 一加"),
    LINEAGE_AOSP("LineageOS / AOSP"),
    OTHER_OEM("Android 系統"),
}

data class KeepAliveHealthSnapshot(
    val romFamily: DeviceRomFamily,
    val batteryOptimizationIgnored: Boolean,
    val backgroundDataUnrestricted: Boolean,
    val notificationsEnabled: Boolean,
) {
    val allCorePassed: Boolean
        get() = batteryOptimizationIgnored && backgroundDataUnrestricted && notificationsEnabled
}

object KeepAliveHelper {
    fun detectRomFamily(
        manufacturer: String = Build.MANUFACTURER.orEmpty(),
        brand: String = Build.BRAND.orEmpty(),
        display: String = Build.DISPLAY.orEmpty(),
        fingerprint: String = Build.FINGERPRINT.orEmpty(),
    ): DeviceRomFamily {
        val combined = "$manufacturer $brand $display $fingerprint".lowercase()
        return when {
            combined.contains("lineage") -> DeviceRomFamily.LINEAGE_AOSP
            combined.contains("oneplus") || combined.contains("oppo") ||
                combined.contains("realme") || combined.contains("oplus") ||
                combined.contains("coloros") -> DeviceRomFamily.COLOR_OS
            combined.contains("google") || combined.contains("aosp") -> DeviceRomFamily.LINEAGE_AOSP
            else -> DeviceRomFamily.OTHER_OEM
        }
    }

    fun inspectHealth(context: Context): KeepAliveHealthSnapshot {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryExempt = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val bgDataUnrestricted = runCatching {
            val status = cm?.restrictBackgroundStatus
            status == null || status != ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        }.getOrDefault(true)

        val notificationsEnabled = runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(true)

        return KeepAliveHealthSnapshot(
            romFamily = detectRomFamily(),
            batteryOptimizationIgnored = batteryExempt,
            backgroundDataUnrestricted = bgDataUnrestricted,
            notificationsEnabled = notificationsEnabled,
        )
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val direct = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(direct) }.isSuccess) return

        val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(listIntent) }.isSuccess) return

        openAppDetailsSettings(context)
    }

    fun openColorOsBackgroundSettings(context: Context) {
        val candidates = listOf(
            ComponentName("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"),
        )
        for (cn in candidates) {
            val intent = Intent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return
        }
        openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(intent) }.isFailure) {
            openAppDetailsSettings(context)
        }
    }

    fun openDeveloperOptions(context: Context) {
        val devIntent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(devIntent) }.isSuccess) return
        runCatching {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
