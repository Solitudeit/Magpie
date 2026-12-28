package com.magpie.android.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.magpie.android.data.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val isBoot = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        val isPackageReplaced = action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (!isBoot && !isPackageReplaced) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val container = AppContainer.getInstance(appContext)
                val prefs = container.preferences.current()
                val shouldStart = when {
                    isPackageReplaced -> !prefs.userExplicitlyStopped
                    isBoot -> prefs.bootAutoStart && !prefs.userExplicitlyStopped
                    else -> false
                }
                if (shouldStart) {
                    MagpieGatewayService.startSafely(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
