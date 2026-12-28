package com.magpie.android.ui.common

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.magpie.android.data.AppLanguage
import com.magpie.android.data.ResolvedLanguage
import com.magpie.android.data.resolveAppLanguage

val LocalResolvedLanguage = staticCompositionLocalOf { ResolvedLanguage.ZH_HANT }

object AppLanguageRuntime {
    @Volatile
    var current: ResolvedLanguage = ResolvedLanguage.ZH_HANT

    fun applyPreference(preference: AppLanguage): ResolvedLanguage {
        val resolved = resolveAppLanguage(preference)
        current = resolved
        return resolved
    }

    fun tr(text: String): String = ZhHansConverter.convert(text, current)

    fun localizedContext(base: Context): Context {
        val config = Configuration(base.resources.configuration)
        config.setLocale(current.locale)
        return base.createConfigurationContext(config)
    }
}

@Composable
fun L(text: String): String = ZhHansConverter.convert(text, LocalResolvedLanguage.current)

@Composable
fun LList(items: List<String>): List<String> {
    val lang = LocalResolvedLanguage.current
    return if (lang == ResolvedLanguage.ZH_HANT) items else items.map { ZhHansConverter.convert(it, lang) }
}
