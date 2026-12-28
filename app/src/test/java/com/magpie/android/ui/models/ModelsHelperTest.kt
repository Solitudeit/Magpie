package com.magpie.android.ui.models

import com.magpie.android.api.MagpieApiClient
import com.magpie.android.api.ProviderModelDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsHelperTest {

    @Test
    fun `isNonChatModel filters image video embedding rerank and tts models while keeping chat models`() {
        assertTrue(ModelsViewModel.isNonChatModel(ProviderModelDto(id = "gpt-image-1")))
        assertTrue(ModelsViewModel.isNonChatModel(ProviderModelDto(id = "dall-e-3")))
        assertTrue(ModelsViewModel.isNonChatModel(ProviderModelDto(id = "imagen-3.0")))
        assertTrue(ModelsViewModel.isNonChatModel(ProviderModelDto(id = "text-embedding-3-large")))
        assertTrue(ModelsViewModel.isNonChatModel(ProviderModelDto(id = "custom-model", kind = "image")))
        assertTrue(ModelsViewModel.isNonChatModel(ProviderModelDto(id = "sora-2")))

        assertFalse(ModelsViewModel.isNonChatModel(ProviderModelDto(id = "claude-sonnet-4-5")))
        assertFalse(ModelsViewModel.isNonChatModel(ProviderModelDto(id = "gpt-5.4")))
        assertFalse(ModelsViewModel.isNonChatModel(ProviderModelDto(id = "deepseek-r1", kind = "chat")))
    }

    @Test
    fun `validateAgentAlias catches whitespace wildcards and identical target id`() {
        assertNull(ModelsViewModel.validateAgentAlias("my-sonnet", "workbuddy", "claude-sonnet-4-5"))
        assertNull(ModelsViewModel.validateAgentAlias("", "workbuddy", "claude-sonnet-4-5"))
        assertNotNull(ModelsViewModel.validateAgentAlias("my sonnet", "workbuddy", "claude-sonnet-4-5"))
        assertNotNull(ModelsViewModel.validateAgentAlias("claude-*", "workbuddy", "claude-sonnet-4-5"))
        assertNotNull(ModelsViewModel.validateAgentAlias("re:claude", "workbuddy", "claude-sonnet-4-5"))
        assertNotNull(ModelsViewModel.validateAgentAlias("workbuddy/claude-sonnet-4-5", "workbuddy", "claude-sonnet-4-5"))
    }

    @Test
    fun `mergeSettingsJson preserves unrelated settings when patching proxy or redact`() {
        val current = """{"proxy":"@px1","workbuddyCheckin":true,"checkinAt":"08:30","redact":false}"""
        val mergedRaw = MagpieApiClient.mergeSettingsJson(
            current,
            mapOf("redact" to JsonPrimitive(true)),
        )
        val obj = Json.parseToJsonElement(mergedRaw).jsonObject
        assertEquals("@px1", obj["proxy"]?.jsonPrimitive?.content)
        assertTrue(obj["workbuddyCheckin"]?.jsonPrimitive?.boolean == true)
        assertEquals("08:30", obj["checkinAt"]?.jsonPrimitive?.content)
        assertTrue(obj["redact"]?.jsonPrimitive?.boolean == true)
    }
}
