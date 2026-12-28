package com.magpie.android

import android.app.Application
import com.magpie.android.data.AppContainer
import com.magpie.android.ui.common.AppLanguageRuntime
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MagpieApplication : Application() {
    val container: AppContainer by lazy { AppContainer.getInstance(this) }

    @Volatile
    var userExplicitlyStoppedService: Boolean = false

    override fun onCreate() {
        super.onCreate()
        container.appScope.launch {
            container.preferences.settings
                .map { it.appLanguage }
                .distinctUntilChanged()
                .collect { AppLanguageRuntime.applyPreference(it) }
        }
    }
}
