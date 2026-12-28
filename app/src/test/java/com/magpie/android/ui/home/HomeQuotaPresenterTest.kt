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
}
