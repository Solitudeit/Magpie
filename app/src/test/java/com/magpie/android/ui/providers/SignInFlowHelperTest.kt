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

    @Test
    fun classifiesPasteCodeKindsWithoutHardcodingProviders() {
        assertEquals(
            SignInFlowHelper.PasteCodeKind.COOKIE_OR_TOKEN,
            SignInFlowHelper.classifyPasteCodeKind("登录后粘贴 Cookie（BDUSS、STOKEN）或 JSON"),
        )
        assertEquals(
            SignInFlowHelper.PasteCodeKind.COOKIE_OR_TOKEN,
            SignInFlowHelper.classifyPasteCodeKind("Paste your access_token from localStorage"),
        )
        assertEquals(
            SignInFlowHelper.PasteCodeKind.SMS_OTP,
            SignInFlowHelper.classifyPasteCodeKind("請輸入手機簡訊 6 位驗證碼"),
        )
        assertEquals(
            SignInFlowHelper.PasteCodeKind.GENERAL_CODE,
            SignInFlowHelper.classifyPasteCodeKind("Paste the authorization code shown on the page"),
        )
    }

    @Test
    fun detectsDesktopOnlyMethodsAndDesktopEnvironmentErrorsGenerically() {
        assertTrue(SignInFlowHelper.isDesktopOnlyMethod("官网网页登录（Chrome / Edge）"))
        assertTrue(SignInFlowHelper.isDesktopOnlyMethod("Browser CDP Login (Playwright)"))
        assertTrue(SignInFlowHelper.isDesktopOnlyMethod("沿用 CLI 登入憑證"))
        assertFalse(SignInFlowHelper.isDesktopOnlyMethod("手动导入 Cookie"))
        assertFalse(SignInFlowHelper.isDesktopOnlyMethod("网页令牌（服务器/Docker 可用，无需浏览器）"))
        assertFalse(SignInFlowHelper.isDesktopOnlyMethod("API Key", "api"))
        assertFalse(SignInFlowHelper.isDesktopOnlyMethod("手机号短信验证码登录"))

        assertTrue(SignInFlowHelper.isDesktopEnvironmentError("网页登录需要本机 Chrome 或 Edge。请先安装其中一个浏览器"))
        assertTrue(SignInFlowHelper.isDesktopEnvironmentError("browser executable not found in PATH"))
        assertFalse(SignInFlowHelper.isDesktopEnvironmentError("Cookie 校验失败，请检查登录态后重试"))

        val xingchiMethods = listOf(
            "Xingchi 浏览器登录（可自动签到）" to "oauth",
            "Xingchi API key" to "api",
            "Xingchi 网页令牌（服务器/Docker 可用，无需浏览器，可自动签到）" to "api",
        )
        assertTrue(
            SignInFlowHelper.isDesktopOnlyMethod(
                xingchiMethods[0].first,
                xingchiMethods[0].second,
                xingchiMethods.map { it.first },
            ),
        )
        assertEquals(2, SignInFlowHelper.findPreferredMobileFallbackMethodIndex(xingchiMethods, excludeIndex = 0))

        val kukuMethods = listOf(
            "库库官网网页登录（Chrome / Edge）" to "oauth",
            "手动导入库库 Cookie" to "oauth",
        )
        assertEquals(1, SignInFlowHelper.findPreferredMobileFallbackMethodIndex(kukuMethods, excludeIndex = 0))
    }

    @Test
    fun extractsUrlsParentDomainsAndMergesCookiesWithSpecificity() {
        assertEquals(
            "https://example.com/login",
            SignInFlowHelper.extractFirstHttpUrl("請前往 https://example.com/login 登入後複製憑證"),
        )
        assertNull(SignInFlowHelper.extractFirstHttpUrl("javascript:alert(1)"))

        assertEquals(
            listOf(
                "https://sub.portal.example.com/app",
                "https://sub.portal.example.com",
                "https://portal.example.com",
                "https://example.com",
            ),
            SignInFlowHelper.extractCandidateParentUrls("https://sub.portal.example.com/app"),
        )
        assertEquals(
            listOf(
                "https://app.example.com.cn/login",
                "https://app.example.com.cn",
                "https://example.com.cn",
            ),
            SignInFlowHelper.extractCandidateParentUrls("https://app.example.com.cn/login"),
        )

        assertEquals(
            "SESSION=specific; TOKEN=abc; PARENT=1",
            SignInFlowHelper.mergeCookieHeaders(
                "SESSION=specific; TOKEN=abc",
                "SESSION=parent; PARENT=1",
            ),
        )
    }

    @Test
    fun ranksWebStorageEntriesWithTokensAndJwtsFirst() {
        val ranked = SignInFlowHelper.rankStorageEntries(
            listOf(
                "theme" to "dark",
                "user_pref" to "zh",
                "custom_blob" to "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.sig",
                "access_token" to "tok_123",
            ),
        )
        assertEquals("access_token", ranked[0].first)
        assertEquals("custom_blob", ranked[1].first)
    }
}
