package com.magpie.android.ui.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignInFlowHelperTest {

    @Test
    fun onlyAutoLaunchesBrowserForPureBrowserOAuthFlows() {
        val browserFlow = OAuthFlowState(
            id = "s1",
            agent = "trae-cn",
            url = "https://trae.cn/oauth",
            state = "waiting",
        )
        assertTrue(SignInFlowHelper.shouldAutoLaunchBrowser(browserFlow))

        // Device code must NOT auto-launch before user sees/copies code
        assertFalse(SignInFlowHelper.shouldAutoLaunchBrowser(browserFlow.copy(code = "ABCD-1234")))
        // SMS / OTP pasteCode must NOT yank user away into browser
        assertFalse(SignInFlowHelper.shouldAutoLaunchBrowser(browserFlow.copy(pasteCode = true)))
        // API key / cookie pasteKey must NOT yank user away into browser
        assertFalse(SignInFlowHelper.shouldAutoLaunchBrowser(browserFlow.copy(pasteKey = true)))
        // Terminal state must NOT launch
        assertFalse(SignInFlowHelper.shouldAutoLaunchBrowser(browserFlow.copy(state = "done")))
    }

    @Test
    fun extractsOAuthCallbackUrlFromClipboardAndIgnoresNormalLinks() {
        assertEquals(
            "http://127.0.0.1:1455/auth/callback?code=abc&state=123",
            SignInFlowHelper.extractCallbackFromClipboard("  http://127.0.0.1:1455/auth/callback?code=abc&state=123 \n"),
        )
        assertEquals(
            "http://localhost:8080/callback?code=xyz",
            SignInFlowHelper.extractCallbackFromClipboard("http://localhost:8080/callback?code=xyz"),
        )
        assertEquals(
            "http://[::1]:8080/callback?code=xyz",
            SignInFlowHelper.extractCallbackFromClipboard("http://[::1]:8080/callback?code=xyz"),
        )
        assertEquals(
            "http://127.0.0.1:1455/auth/callback?code=abc&state=foo|bar",
            SignInFlowHelper.extractCallbackFromClipboard("http://127.0.0.1:1455/auth/callback?code=abc&state=foo|bar"),
        )
        assertEquals(
            "https://example.com/oauth/callback?code=999&state=abc",
            SignInFlowHelper.extractCallbackFromClipboard("https://example.com/oauth/callback?code=999&state=abc"),
        )
        assertNull(SignInFlowHelper.extractCallbackFromClipboard("http://localhost.evil.com/phish"))
        assertNull(SignInFlowHelper.extractCallbackFromClipboard("http://127.0.0.1.evil.com/phish"))
        assertNull(SignInFlowHelper.extractCallbackFromClipboard("http://localhost@evil.com/phish"))
        assertNull(SignInFlowHelper.extractCallbackFromClipboard("https://www.google.com/search?q=magpie"))
        assertNull(SignInFlowHelper.extractCallbackFromClipboard("hello world"))
        assertNull(SignInFlowHelper.extractCallbackFromClipboard(null))
    }

    @Test
    fun detectsLongSecretPromptsAndValidatesCustomEndpointUrls() {
        assertTrue(SignInFlowHelper.isLongSecretPrompt("cookie", "Paste your session cookie", ""))
        assertTrue(SignInFlowHelper.isLongSecretPrompt("token", "匯入 JWT Token", ""))
        assertFalse(SignInFlowHelper.isLongSecretPrompt("phone", "輸入手機號碼", "138..."))
        assertFalse(SignInFlowHelper.isLongSecretPrompt("otp", "簡訊驗證碼", "6 位數字"))

        assertNull(SignInFlowHelper.validateCustomEndpointUrl("https://api.example.com/v1"))
        assertNull(SignInFlowHelper.validateCustomEndpointUrl("http://192.168.1.10:3000/v1"))
        assertNotNull(SignInFlowHelper.validateCustomEndpointUrl("api.example.com/v1"))
        assertNotNull(SignInFlowHelper.validateCustomEndpointUrl("https://"))
    }

    @Test
    fun resolvesDedicatedTransportForMistralAndOpenCode() {
        assertEquals(SignInTransport.MISTRAL, SignInFlowHelper.resolveBuiltInReAuthTransport("mistral"))
        assertEquals(SignInTransport.OPENCODE, SignInFlowHelper.resolveBuiltInReAuthTransport("opencode"))
        assertEquals(SignInTransport.STANDARD, SignInFlowHelper.resolveBuiltInReAuthTransport("codex"))
    }

    @Test
    fun allowsOnlyHttpAndHttpsBrowserSchemes() {
        assertTrue(SignInFlowHelper.isSafeBrowserUrl("https://auth.openai.com/authorize"))
        assertTrue(SignInFlowHelper.isSafeBrowserUrl("http://127.0.0.1:3425/callback"))
        assertFalse(SignInFlowHelper.isSafeBrowserUrl("intent://evil#Intent;end"))
        assertFalse(SignInFlowHelper.isSafeBrowserUrl("content://com.android.contacts/data"))
        assertFalse(SignInFlowHelper.isSafeBrowserUrl("javascript:alert(1)"))
        assertFalse(SignInFlowHelper.isSafeBrowserUrl("file:///etc/passwd"))
        assertFalse(SignInFlowHelper.isSafeBrowserUrl(""))
    }

    @Test
    fun detectsOptionalPluginPromptsForOneTapSkip() {
        assertTrue(SignInFlowHelper.isOptionalPrompt("网页会话 loomy_web_session（可选，每日签到要用）", ""))
        assertTrue(SignInFlowHelper.isOptionalPrompt("Session Cookie (Optional)", ""))
        assertTrue(SignInFlowHelper.isOptionalPrompt("備註", "選填，可留空"))
        assertFalse(SignInFlowHelper.isOptionalPrompt("请输入手机号", "13800138000"))
    }
}
