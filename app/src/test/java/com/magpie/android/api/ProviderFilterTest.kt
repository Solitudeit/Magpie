package com.magpie.android.api

import org.junit.Assert.assertEquals
import org.junit.Test

class ProviderFilterTest {
    @Test
    fun hidesPluginOnlyRetiredSubscriptionsAndDeferredCloudProviders() {
        val response = ProvidersResponseDto(
            providers = listOf(
                ProviderItemDto(id = "claude", name = "Claude", accounts = listOf(ProviderAccountDto(id = "a1", user = "u@example.com"))),
                ProviderItemDto(id = "cursor", name = "Cursor", accounts = emptyList()),
                ProviderItemDto(id = "grok", name = "Grok", accounts = emptyList()),
                ProviderItemDto(id = "vertex", name = "Google Vertex AI"),
                ProviderItemDto(id = "bedrock", name = "AWS Bedrock"),
                ProviderItemDto(id = "azure", name = "Azure OpenAI"),
                ProviderItemDto(id = "deepseek", name = "DeepSeek"),
            ),
            presets = listOf(
                PresetItemDto(id = "claude", name = "Claude", kind = "subscription"),
                PresetItemDto(id = "deepseek", name = "DeepSeek", kind = "key"),
                PresetItemDto(id = "cursor", name = "Cursor", kind = "subscription"),
                PresetItemDto(id = "grok", name = "Grok", kind = "subscription"),
                PresetItemDto(id = "vertex", name = "Google Vertex AI", kind = "key", vertex = true),
                PresetItemDto(id = "bedrock", name = "AWS Bedrock", kind = "key"),
                PresetItemDto(id = "azure", name = "Azure OpenAI", kind = "key"),
            ),
            onPlugins = listOf("cursor"),
            movable = listOf("cursor", "grok"),
        )

        val presets = ProviderFilter.visiblePresets(response)
        assertEquals(listOf("claude", "deepseek"), presets.map { it.id })

        val providers = ProviderFilter.visibleProviders(response)
        assertEquals(listOf("claude", "deepseek"), providers.map { it.id })
    }

    @Test
    fun keepsActivePluginServedProviderVisibleWhenAccountIsSignedIn() {
        val response = ProvidersResponseDto(
            providers = listOf(
                ProviderItemDto(
                    id = "cursor",
                    name = "Cursor",
                    account = ProviderAccountBlockDto(
                        agent = "cursor",
                        user = "dev@cursor.sh",
                        logins = listOf(ProviderLoginDto(agent = "cursor", user = "dev@cursor.sh", on = true)),
                    ),
                ),
                ProviderItemDto(id = "grok", name = "Grok", accounts = emptyList()),
            ),
            presets = emptyList(),
            onPlugins = listOf("cursor"),
            movable = listOf("grok"),
        )

        val providers = ProviderFilter.visibleProviders(response)
        assertEquals(listOf("cursor"), providers.map { it.id })
    }
}
