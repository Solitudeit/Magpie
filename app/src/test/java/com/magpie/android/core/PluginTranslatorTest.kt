package com.magpie.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginTranslatorTest {
    @Test
    fun `needsTranslation distinguishes foreign text from Chinese text`() {
        assertTrue(PluginTranslator.needsTranslation("Community plugin for streaming Claude and OpenAI responses"))
        assertTrue(PluginTranslator.needsTranslation("OpenAI と Anthropic の統合プラグイン"))
        assertFalse(PluginTranslator.needsTranslation("支援 Claude 與 OpenAI 官方登入與自動續期"))
        assertFalse(PluginTranslator.needsTranslation("v1.2"))
    }

    @Test
    fun `parseEdgeResponse extracts translated text`() {
        val body = """[{"detectedLanguage":{"language":"en","score":1.0},"translations":[{"text":"支持流式响应的社区插件","to":"zh-Hans"}]}]"""
        assertEquals("支持流式响应的社区插件", PluginTranslator.parseEdgeResponse(body))
    }

    @Test
    fun `parseGoogleResponse concatenates multi-sentence segments`() {
        val body = """[[["第一句译文。","First sentence.",null,null,10],["第二句译文。","Second sentence.",null,null,10]],null,"en"]"""
        assertEquals("第一句译文。第二句译文。", PluginTranslator.parseGoogleResponse(body))
    }

    @Test
    fun `cleanMarkdownExcerpt strips badges and html noise`() {
        val md = """
            ![build](https://img.shields.io/badge/build-passing-green)
            # Magpie Search Plugin
            Adds **web search** via [DuckDuckGo](https://duckduckgo.com).
        """.trimIndent()
        val cleaned = PluginTranslator.cleanMarkdownExcerpt(md)
        assertTrue(cleaned.contains("Magpie Search Plugin"))
        assertTrue(cleaned.contains("Adds web search via DuckDuckGo."))
        assertFalse(cleaned.contains("shields.io"))
    }
}
