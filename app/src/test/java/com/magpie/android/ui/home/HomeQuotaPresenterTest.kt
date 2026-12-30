package com.magpie.android.ui.home

import com.magpie.android.api.QuotaItemDto
import com.magpie.android.api.QuotaWindowDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class HomeQuotaPresenterTest {

    @Test
    fun formatsResetCountdownToCompactChineseDuration() {
        val now = Instant.parse("2026-12-16T12:00:00Z")
        // +6 days 16 hours
        assertEquals(
            "6天16時",
            HomeQuotaPresenter.formatResetCountdown("2026-12-23T04:00:00Z", now),
        )
        // +4 hours 58 minutes
        assertEquals(
            "4時58分",
            HomeQuotaPresenter.formatResetCountdown("2026-12-16T16:58:00Z", now),
        )
        // +25 minutes
        assertEquals(
            "25分",
            HomeQuotaPresenter.formatResetCountdown("2026-12-16T12:25:00Z", now),
        )
        // Already past or invalid
        assertEquals("", HomeQuotaPresenter.formatResetCountdown("2026-12-16T11:00:00Z", now))
    }

    @Test
    fun computesRemainingAndUsedPercentagesAndMarksLowQuotaAmber() {
        val healthyWindow = QuotaWindowDto(name = "7 days", used = 42.0, remaining = 58.0)
        val lowWindow = QuotaWindowDto(name = "7 days", used = 81.0, remaining = 19.0)

        val healthyRemaining = HomeQuotaPresenter.toWindowMetric(healthyWindow, showRemaining = true)
        assertEquals(58, healthyRemaining.percent)
        assertFalse(healthyRemaining.isLowWarning)

        val healthyUsed = HomeQuotaPresenter.toWindowMetric(healthyWindow, showRemaining = false)
        assertEquals(42, healthyUsed.percent)
        assertFalse(healthyUsed.isLowWarning)

        val lowRemaining = HomeQuotaPresenter.toWindowMetric(lowWindow, showRemaining = true)
        assertEquals(19, lowRemaining.percent)
        assertTrue("Remaining <= 20% must trigger amber warning", lowRemaining.isLowWarning)

        val lowUsed = HomeQuotaPresenter.toWindowMetric(lowWindow, showRemaining = false)
        assertEquals(81, lowUsed.percent)
        assertTrue("Used >= 80% must trigger amber warning", lowUsed.isLowWarning)
    }

    @Test
    fun groupsMultiAccountProviderIntoFullWidthCardAndSingleAccountsIntoSplitCards() {
        val quotas = listOf(
            QuotaItemDto(
                provider = "trae-cn",
                name = "Trae CN",
                plan = "Pro",
                user = "Alice",
                windows = listOf(
                    QuotaWindowDto(name = "30 days", used = 20.0, remaining = 80.0),
                    QuotaWindowDto(name = "5 hours", used = 0.0, remaining = 100.0),
                ),
            ),
            QuotaItemDto(
                provider = "trae-cn",
                name = "Trae CN",
                plan = "Pro",
                user = "Bob",
                windows = listOf(
                    QuotaWindowDto(name = "30 days", used = 10.0, remaining = 90.0),
                    QuotaWindowDto(name = "5 hours", used = 5.0, remaining = 95.0),
                ),
            ),
            QuotaItemDto(
                provider = "minimax-code",
                name = "MiniMax Code",
                plan = "Coding",
                user = "demo-minimax",
                windows = listOf(
                    QuotaWindowDto(name = "5 hours", used = 42.0, remaining = 58.0),
                ),
            ),
            QuotaItemDto(
                provider = "claude",
                name = "Claude",
                plan = "Pro",
                user = "me",
                windows = listOf(
                    QuotaWindowDto(name = "7 days", used = 81.0, remaining = 19.0),
                    QuotaWindowDto(name = "5 hours", used = 0.0, remaining = 100.0),
                ),
            ),
        )

        val layout = HomeQuotaPresenter.buildCards(quotas, showRemaining = true)
        assertEquals(1, layout.wideCards.size)
        assertEquals("Trae CN", layout.wideCards.first().providerName)
        assertEquals(2, layout.wideCards.first().columns.size)

        assertEquals(2, layout.compactCards.size)
        assertEquals("MiniMax Code", layout.compactCards[0].providerName)
        assertEquals("Claude", layout.compactCards[1].providerName)
        assertTrue(layout.lowestRemainingAlert != null)
        assertEquals("Claude", layout.lowestRemainingAlert?.providerName)
        assertEquals(19, layout.lowestRemainingAlert?.percent)
    }

    @Test
    fun distinguishesRemainingQuotaFromRemainingCreditsAndKeepsAllAccountsInSingleCard() {
        val quotas = listOf(
            // Credits with limit (WorkBuddy-style)
            QuotaItemDto(
                provider = "workbuddy",
                name = "WorkBuddy",
                plan = "Pro",
                user = "acct1",
                windows = listOf(
                    QuotaWindowDto(name = "credits", amount = 200.0, limit = 1000.0, unit = "credits"),
                ),
            ),
            QuotaItemDto(
                provider = "workbuddy",
                name = "WorkBuddy",
                plan = "Pro",
                user = "acct2",
                windows = listOf(
                    QuotaWindowDto(name = "credits", amount = 900.0, limit = 1000.0, unit = "credits"),
                ),
            ),
            QuotaItemDto(
                provider = "workbuddy",
                name = "WorkBuddy",
                plan = "Pro",
                user = "acct3",
                windows = listOf(
                    QuotaWindowDto(name = "credits", amount = 0.0, limit = 1000.0, unit = "credits"),
                ),
            ),
            // Pure text credit balance (Kuku-style: no fake progress bar!)
            QuotaItemDto(
                provider = "kuku",
                name = "百度庫庫 AI",
                user = "me",
                windows = listOf(
                    QuotaWindowDto(name = "库库积分", used = 0.0, display = "1,250 积分", text = true),
                ),
            ),
            // Percentage quota + stale unread window
            QuotaItemDto(
                provider = "claude",
                name = "Claude",
                plan = "Max",
                user = "me",
                windows = listOf(
                    QuotaWindowDto(name = "5 hours", used = 18.0, remaining = 82.0),
                    QuotaWindowDto(name = "7 days", used = 0.0, notReadSince = "2026-12-30T00:00:00Z"),
                ),
            ),
        )

        val layout = HomeQuotaPresenter.buildProviderSections(quotas, showRemaining = true)
        assertEquals(5, layout.totalAccounts)
        assertEquals(3, layout.cards.size)

        val wb = layout.cards.first { it.providerId == "workbuddy" }
        assertEquals(3, wb.accounts.size) // All 3 accounts kept inside 1 card!
        val wbRow1 = wb.accounts[0].rows.single()
        assertEquals(HomeQuotaPresenter.QuotaValueKind.CREDITS_METER, wbRow1.kind)
        assertEquals("剩餘積分", wbRow1.titleTag)
        assertEquals("800 / 1,000 積分", wbRow1.valueText)
        assertEquals(0.8f, wbRow1.progress!!, 0.001f)
        assertTrue(wb.accounts[1].rows.single().isLowWarning)

        val kuku = layout.cards.first { it.providerId == "kuku" }
        val kukuRow = kuku.accounts.single().rows.single()
        assertEquals(HomeQuotaPresenter.QuotaValueKind.CREDITS_VALUE, kukuRow.kind)
        assertEquals("剩餘積分", kukuRow.titleTag)
        assertEquals("1,250 积分", kukuRow.valueText)
        assertEquals(null, kukuRow.progress)

        val claude = layout.cards.first { it.providerId == "claude" }
        val claudePct = claude.accounts.single().rows.first { it.label == "5 小時" }
        assertEquals(HomeQuotaPresenter.QuotaValueKind.QUOTA_PERCENT, claudePct.kind)
        assertEquals("剩餘額度", claudePct.titleTag)
        assertEquals("82%", claudePct.valueText)
        val claudeStale = claude.accounts.single().rows.first { it.label == "7天" }
        assertEquals(HomeQuotaPresenter.QuotaValueKind.STALE_UNREAD, claudeStale.kind)
        assertEquals(null, claudeStale.progress)
    }

    @Test
    fun showsSinglePlatformSingleAccountWithWalletBalanceOrErrorOrEmptyWindows() {
        val walletOnly = listOf(
            QuotaItemDto(
                provider = "supermagic",
                name = "SuperMagic",
                user = "solo@example.com",
                windows = listOf(
                    QuotaWindowDto(
                        name = "积分",
                        balance = 6291.0,
                        balanceText = "6,291 积分",
                        unit = "积分",
                    ),
                ),
            ),
        )
        val walletLayout = HomeQuotaPresenter.buildProviderSections(walletOnly, showRemaining = true)
        assertEquals(1, walletLayout.totalAccounts)
        assertEquals(1, walletLayout.cards.size)
        val soloAcct = walletLayout.cards.single().accounts.single()
        assertEquals("solo@example.com", soloAcct.user)
        val walletRow = soloAcct.rows.single()
        assertEquals(HomeQuotaPresenter.QuotaValueKind.CREDITS_VALUE, walletRow.kind)
        assertEquals("剩餘積分", walletRow.titleTag)
        assertEquals("6,291 积分", walletRow.valueText)
        assertEquals(null, walletRow.progress)

        val singleErrorAndEmpty = listOf(
            QuotaItemDto(
                provider = "kuku",
                name = "Kuku",
                user = "solo_kuku",
                error = "库库网页登录需要本机 Chrome 或 Edge。请先安装其中一个浏览器，或选择手动导入 Cookie。",
            ),
            QuotaItemDto(
                provider = "codex",
                name = "Codex",
                plan = "Plus",
                user = "solo_codex",
            ),
        )
        val fallbackLayout = HomeQuotaPresenter.buildProviderSections(singleErrorAndEmpty, showRemaining = true)
        assertEquals(2, fallbackLayout.totalAccounts)
        assertEquals(2, fallbackLayout.cards.size)
        val kukuRow = fallbackLayout.cards.first { it.providerId == "kuku" }.accounts.single().rows.single()
        assertEquals(HomeQuotaPresenter.QuotaValueKind.ERROR, kukuRow.kind)
        assertTrue(kukuRow.valueText.contains("帳號") && kukuRow.valueText.contains("無需重導"))
        val codexRow = fallbackLayout.cards.first { it.providerId == "codex" }.accounts.single().rows.single()
        assertEquals(HomeQuotaPresenter.QuotaValueKind.STALE_UNREAD, codexRow.kind)
    }
}
