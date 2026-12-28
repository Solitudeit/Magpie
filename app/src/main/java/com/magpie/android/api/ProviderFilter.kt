package com.magpie.android.api

object ProviderFilter {
    val DEFERRED_CLOUD_IDS: Set<String> = setOf("vertex", "bedrock", "azure")

    fun visiblePresets(response: ProvidersResponseDto): List<PresetItemDto> {
        val pluginOwned = (response.onPlugins + response.movable).map { it.lowercase() }.toSet()
        return response.presets.filter { preset ->
            val id = preset.id.lowercase()
            !preset.vertex &&
                id !in DEFERRED_CLOUD_IDS &&
                id !in pluginOwned
        }
    }

    fun visibleProviders(response: ProvidersResponseDto): List<ProviderItemDto> {
        val onPlugins = response.onPlugins.map { it.lowercase() }.toSet()
        val movable = response.movable.map { it.lowercase() }.toSet()
        return response.providers.filter { provider ->
            val id = provider.id.lowercase()
            if (id in DEFERRED_CLOUD_IDS) return@filter false
            // With embedded libbun.so, active plugin-served providers stay visible;
            // only empty unmoved retired shells are hidden.
            if (id in onPlugins && provider.effectiveAccounts().isEmpty() && !provider.hasConfiguredKey()) {
                return@filter false
            }
            if (id in movable && provider.effectiveAccounts().isEmpty() && !provider.hasConfiguredKey()) {
                return@filter false
            }
            true
        }
    }
}
