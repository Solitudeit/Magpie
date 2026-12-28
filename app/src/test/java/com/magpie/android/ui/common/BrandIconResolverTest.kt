package com.magpie.android.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandIconResolverTest {
    private val sampleAssets = setOf(
        "codex-color.svg",
        "openai.svg",
        "copilot-color.svg",
        "githubcopilot.svg",
        "geminicli-color.svg",
        "gemini-color.svg",
        "google-color.svg",
        "claude-color.svg",
        "mistral-color.svg",
        "opencode.svg",
        "cursor.svg",
        "xai.svg",
        "kiro-color.svg",
        "devin.svg",
        "factory.svg",
        "zcode.png",
        "qoder.svg",
        "qwen-color.svg",
        "bailian-color.svg",
        "alibaba-color.svg",
        "baiducloud-color.svg",
        "baidu-color.svg",
        "tencentcloud-color.svg",
        "tencent-color.svg",
        "stepfun.svg",
        "stepfun-color.svg",
        "ai302-color.svg",
        "cline.svg",
        "nousresearch.svg",
        "vertexai-color.svg",
        "aws.svg",
        "workbuddy-color.svg",
        "zed.svg",
        "mimocode.svg",
        "commandcode.svg",
        "deepseek-color.svg",
        "openrouter.svg",
        "kimi.svg",
    )

    @Test
    fun resolvesAllBuiltInOAuthIconsMatchingUpstream() {
        val cases = listOf(
            "codex" to ("openai.svg" to true),
            "chatgpt-api" to ("openai.svg" to true),
            "copilot" to ("githubcopilot.svg" to true),
            "gemini" to ("geminicli-color.svg" to false),
            "claude" to ("claude-color.svg" to false),
            "mistral" to ("mistral-color.svg" to false),
            "opencode" to ("opencode.svg" to true),
        )
        for ((id, expected) in cases) {
            val hint = BrandIconResolver.iconHintForBuiltInAgent(id)
            val resolved = BrandIconResolver.resolve(iconHint = hint, idHint = id, availableAssets = sampleAssets)
            assertNotNull("Expected icon for $id", resolved)
            assertEquals("Wrong asset for $id", expected.first, resolved?.assetFileName)
            assertEquals("Wrong monochrome flag for $id", expected.second, resolved?.isMonochrome)
        }
    }

    @Test
    fun resolvesAllCommunityOAuthPluginIcons() {
        val plugins = listOf(
            Triple("opencode", "opencode-zen-free", "opencode.svg"),
            Triple("zcode", "zcode", "zcode.png"),
            Triple("qoder", "qoder-cn", "qoder.svg"),
            Triple("", "qwenwork", "qoder.svg"),
            Triple("", "qwenwork-enterprise", "qoder.svg"),
            Triple("devin", "devin", "devin.svg"),
            Triple("zed", "zed", "zed.svg"),
            Triple("factory", "factory", "factory.svg"),
            Triple("xai", "grok", "xai.svg"),
            Triple("commandcode", "commandcode-plan", "commandcode.svg"),
            Triple("mimocode", "mimo-app", "mimocode.svg"),
            Triple("cursor", "cursor", "cursor.svg"),
            Triple("kiro-color", "kiro", "kiro-color.svg"),
            Triple("workbuddy-color", "workbuddy", "workbuddy-color.svg"),
        )
        for ((iconHint, idHint, expectedFile) in plugins) {
            val resolved = BrandIconResolver.resolve(iconHint = iconHint, idHint = idHint, availableAssets = sampleAssets)
            assertNotNull("Expected icon for $idHint", resolved)
            assertEquals(expectedFile, resolved?.assetFileName)
        }
        val zcode = BrandIconResolver.resolve("zcode", "zcode", sampleAssets)
        assertFalse("PNG icons must never be monochrome-tinted", zcode!!.isMonochrome)
    }

    @Test
    fun respectsUpstreamPresetIconsAndExactVariantMatching() {
        val stepfun = BrandIconResolver.resolve("stepfun", "stepfun", sampleAssets)
        assertEquals("stepfun.svg", stepfun?.assetFileName)
        assertTrue(stepfun!!.isMonochrome)

        val stepfunColor = BrandIconResolver.resolve("stepfun-color", "stepcode", sampleAssets)
        assertEquals("stepfun-color.svg", stepfunColor?.assetFileName)
        assertTrue("stepfun-color.svg is solid #000 and must be tinted on dark tiles", stepfunColor!!.isMonochrome)

        assertEquals("gemini-color.svg", BrandIconResolver.resolve("", "google", sampleAssets)?.assetFileName)
        assertEquals("gemini-color.svg", BrandIconResolver.resolve("", "google-ai-plan", sampleAssets)?.assetFileName)
        assertEquals("gemini-color.svg", BrandIconResolver.resolve("", "gemini", sampleAssets)?.assetFileName)
        assertEquals("geminicli-color.svg", BrandIconResolver.resolve("", "gemini-cli", sampleAssets)?.assetFileName)
        assertEquals("githubcopilot.svg", BrandIconResolver.resolve("", "github-copilot", sampleAssets)?.assetFileName)
        assertEquals("baiducloud-color.svg", BrandIconResolver.resolve("", "baidu-qianfan", sampleAssets)?.assetFileName)
        assertEquals("tencentcloud-color.svg", BrandIconResolver.resolve("", "tencent-cloud", sampleAssets)?.assetFileName)
        assertEquals("bailian-color.svg", BrandIconResolver.resolve("", "alibaba-token-plan", sampleAssets)?.assetFileName)
        assertEquals("ai302-color.svg", BrandIconResolver.resolve("", "302ai", sampleAssets)?.assetFileName)
        assertEquals("cline.svg", BrandIconResolver.resolve("", "clinepass", sampleAssets)?.assetFileName)
        assertEquals("nousresearch.svg", BrandIconResolver.resolve("", "nous", sampleAssets)?.assetFileName)
        assertEquals("vertexai-color.svg", BrandIconResolver.resolve("", "vertex", sampleAssets)?.assetFileName)
        assertEquals("aws.svg", BrandIconResolver.resolve("", "aws-quick", sampleAssets)?.assetFileName)
    }

    @Test
    fun classifiesExplicitAndRasterIconsCorrectly() {
        assertTrue(BrandIconResolver.isExplicitImageIcon("file:0123456789abcdef.png"))
        assertTrue(BrandIconResolver.isExplicitImageIcon("data:image/svg+xml;base64,PHN2Zz4="))
        assertTrue(BrandIconResolver.isExplicitImageIcon("https://design.minimax.io/favicon.ico"))
        assertFalse(BrandIconResolver.isExplicitImageIcon("deepseek-color"))

        assertFalse(BrandIconResolver.isLikelyRasterIconHint("https://example.com/logo.svg?v=1"))
        assertTrue(BrandIconResolver.isLikelyRasterIconHint("https://elevenlabs.io/favicon.ico"))
        assertFalse(BrandIconResolver.isLikelyRasterIconHint("data:image/svg+xml;base64,PHN2Zz4="))
        assertTrue(BrandIconResolver.isLikelyRasterIconHint("data:image/png;base64,iVBORw0KGgo="))
    }

    @Test
    fun resolvesApiKeyPresetsAndColorFallbackVariants() {
        val deepseek = BrandIconResolver.resolve("", "deepseek", sampleAssets)
        assertEquals("deepseek-color.svg", deepseek?.assetFileName)
        assertFalse(deepseek!!.isMonochrome)

        val openrouter = BrandIconResolver.resolve("", "openrouter", sampleAssets)
        assertEquals("openrouter.svg", openrouter?.assetFileName)
        assertTrue(openrouter!!.isMonochrome)

        val unknown = BrandIconResolver.resolve("", "unknown-custom-relay", sampleAssets)
        assertNull(unknown)
    }
}
