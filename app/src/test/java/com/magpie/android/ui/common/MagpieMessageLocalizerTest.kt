package com.magpie.android.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MagpieMessageLocalizerTest {
    @Test
    fun localizesAllUpstreamCheckinOutcomesToChinese() {
        assertEquals("簽到成功", MagpieMessageLocalizer.localizeCheckinOutcome("claimed"))
        assertEquals("今日已簽", MagpieMessageLocalizer.localizeCheckinOutcome("done"))
        assertEquals("需驗證碼", MagpieMessageLocalizer.localizeCheckinOutcome("captcha"))
        assertEquals("限原 App 簽到", MagpieMessageLocalizer.localizeCheckinOutcome("own-app"))
        assertEquals("暫無活動", MagpieMessageLocalizer.localizeCheckinOutcome("inactive"))
        assertEquals("不符合條件", MagpieMessageLocalizer.localizeCheckinOutcome("ineligible"))
        assertEquals("簽到失敗", MagpieMessageLocalizer.localizeCheckinOutcome("failed"))

        assertTrue(MagpieMessageLocalizer.isCheckinSucceeded("claimed"))
        assertTrue(MagpieMessageLocalizer.isCheckinSucceeded("done"))
        assertFalse(MagpieMessageLocalizer.isCheckinSucceeded("captcha"))
        assertFalse(MagpieMessageLocalizer.isCheckinSucceeded("failed"))
    }

    @Test
    fun localizesCommonEnglishNetworkAndGatewayErrorsToChinese() {
        val timeout = MagpieMessageLocalizer.localizeErrorOrHint(
            """502 "acp-proxy failure: connect-timeout UND_ERR_CONNECT_TIMEOUT <private-host>:34252"""",
        )
        assertTrue(timeout.contains("連線逾時"))

        val circuit = MagpieMessageLocalizer.localizeErrorOrHint(
            """503 "acp-proxy failure: connect-timeout <private-host>:34252 (circuit open, next probe +53s)"""",
        )
        assertTrue(circuit.contains("連線逾時") || circuit.contains("熔斷"))

        val rateLimit = MagpieMessageLocalizer.localizeErrorOrHint("HTTP 429 Too Many Requests")
        assertTrue(rateLimit.contains("頻率限制"))

        val quota = MagpieMessageLocalizer.localizeQuotaWindowLabel("5 hours")
        assertEquals("5 小時額度", quota)

        val desktopBrowserErr = MagpieMessageLocalizer.localizeErrorOrHint(
            "库库网页登录需要本机 Chrome 或 Edge。请先安装其中一个浏览器，或选择手动导入 Cookie。",
        )
        assertTrue("Desktop browser error should be rewritten clearly, got: $desktopBrowserErr", desktopBrowserErr.contains("無需重導"))
        assertFalse("Must not tell Android users to install Chrome or re-import Cookie", desktopBrowserErr.contains("请先安装"))
    }

    @Test
    fun preservesDistinctQualifiersWhenLocalizingPluginMethods() {
        val cn = MagpieMessageLocalizer.localizePluginMethodLabel("OAuth (China)")
        val global = MagpieMessageLocalizer.localizePluginMethodLabel("OAuth (Global)")
        assertNotEquals("Distinct OAuth methods must not collapse to identical labels", cn, global)

        val personal = MagpieMessageLocalizer.localizePluginMethodLabel("Sign in with Browser (Personal)")
        val enterprise = MagpieMessageLocalizer.localizePluginMethodLabel("Sign in with Browser (Enterprise)")
        assertNotEquals("Personal and Enterprise browser logins must stay distinct", personal, enterprise)

        val webAuto = MagpieMessageLocalizer.localizePluginMethodLabel("Browser OAuth")
        val webManual = MagpieMessageLocalizer.localizePluginMethodLabel("Web OAuth (Manual Code)")
        assertEquals("瀏覽器授權登入", webAuto)
        assertNotEquals(webAuto, webManual)
    }

    @Test
    fun putsAccountTypeInTitleForDuplicateChannelMethodsLikeTraeCn() {
        val methods = MagpieMessageLocalizer.localizePluginMethods(
            methods = listOf(
                "Trae CN account (browser)" to "oauth",
                "Trae CN enterprise account (browser)" to "oauth",
            ),
            providerName = "Trae CN",
        )
        assertEquals(2, methods.size)
        assertEquals("個人帳號", methods[0].title)
        assertEquals("企業帳號", methods[1].title)
        assertFalse("Main title must not repeat 瀏覽器授權登入 prefix", methods[0].title.contains("瀏覽器授權登入"))
        assertFalse("Main title must not repeat 瀏覽器授權登入 prefix", methods[1].title.contains("瀏覽器授權登入"))
        assertTrue(methods[0].subtitle.contains("瀏覽器"))
        assertTrue(methods[1].subtitle.contains("企業"))
    }

    @Test
    fun differentiatesRegionsAndEditionsAcrossPluginMethods() {
        val regionPair = MagpieMessageLocalizer.localizePluginMethods(
            methods = listOf(
                "OAuth (China)" to "oauth",
                "OAuth (Global)" to "oauth",
            ),
            providerName = "Trae",
        )
        assertEquals("國內站帳號", regionPair[0].title)
        assertEquals("國際站帳號", regionPair[1].title)
        assertEquals("透過瀏覽器授權登入", regionPair[0].subtitle)
        assertEquals("透過瀏覽器授權登入", regionPair[1].subtitle)

        val mixedThree = MagpieMessageLocalizer.localizePluginMethods(
            methods = listOf(
                "Trae CN account (browser)" to "oauth",
                "Trae CN enterprise account (browser)" to "oauth",
                "Trae Global account (browser)" to "oauth",
            ),
            providerName = "Trae",
        )
        assertEquals("國內站 · 個人帳號", mixedThree[0].title)
        assertEquals("國內站 · 企業帳號", mixedThree[1].title)
        assertEquals("國際站帳號", mixedThree[2].title)
    }

    @Test
    fun differentiatesManualFlowThirdPartyOAuthAndSingleChannelMethods() {
        val autoVsManual = MagpieMessageLocalizer.localizePluginMethods(
            methods = listOf(
                "Browser OAuth" to "oauth",
                "Web OAuth (Manual Code)" to "oauth",
            ),
            providerName = "Claude",
        )
        assertEquals("瀏覽器授權登入", autoVsManual[0].title)
        assertEquals("手動貼碼登入", autoVsManual[1].title)
        assertTrue(autoVsManual[1].subtitle.contains("回呼") || autoVsManual[1].subtitle.contains("瀏覽器"))

        val thirdParty = MagpieMessageLocalizer.localizePluginMethods(
            methods = listOf(
                "OAuth (Google)" to "oauth",
                "OAuth (GitHub)" to "oauth",
            ),
            providerName = "Cursor",
        )
        assertEquals("Google 帳號", thirdParty[0].title)
        assertEquals("GitHub 帳號", thirdParty[1].title)
        assertEquals("透過瀏覽器授權登入", thirdParty[0].subtitle)

        val singleBrowser = MagpieMessageLocalizer.localizePluginMethods(
            methods = listOf("WorkBuddy account (browser)" to "oauth"),
            providerName = "WorkBuddy",
        )
        assertEquals("瀏覽器授權登入", singleBrowser[0].title)
        assertTrue(singleBrowser[0].subtitle.contains("瀏覽器"))

        val browserAndApi = MagpieMessageLocalizer.localizePluginMethods(
            methods = listOf(
                "Sign in with Browser" to "oauth",
                "API Key" to "api",
            ),
            providerName = "OpenAI",
        )
        assertEquals("瀏覽器授權登入", browserAndApi[0].title)
        assertEquals("API 金鑰登入", browserAndApi[1].title)
        assertTrue(browserAndApi[1].subtitle.contains("API Key"))
    }
}
