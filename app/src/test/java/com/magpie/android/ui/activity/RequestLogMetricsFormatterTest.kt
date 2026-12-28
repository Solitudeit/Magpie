package com.magpie.android.ui.activity

import com.magpie.android.api.RequestLogItemDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class RequestLogMetricsFormatterTest {

    @Test
    fun convertsUtcNanosecondTimestampToLocalReadableFormat() {
        val shanghai = ZoneId.of("Asia/Shanghai")
        val formatted = RequestLogMetricsFormatter.formatLocalTimestamp(
            raw = "2026-12-14T00:13:48.662318468Z",
            zoneId = shanghai,
        )
        assertEquals("2026-12-14 08:13:48", formatted)
        assertEquals("not-a-date", RequestLogMetricsFormatter.formatLocalTimestamp("not-a-date", shanghai))
    }

    @Test
    fun formatsTtftDurationSummaryAndSpeedBreakdown() {
        val row = RequestLogItemDto(
            model = "MiniMax-M3.1-Flash",
            status = 200,
            ms = 5073L,
            ttftMs = 1840L,
            sentMs = 18L,
            inputCount = 1855L,
            outputCount = 186L,
        )
        assertEquals("首字 1.8s · 5.1s", RequestLogMetricsFormatter.formatSummaryBadge(row))

        val breakdown = RequestLogMetricsFormatter.formatSpeedBreakdown(row)
        assertNotNull(breakdown)
        assertTrue(breakdown!!.contains("本機 18 ms"))
        assertTrue(breakdown.contains("上游首字 1.8s"))
        assertTrue(breakdown.contains("tok/s"))

        val noTtftRow = RequestLogItemDto(ms = 640L, outputCount = 0L)
        assertEquals("640 ms", RequestLogMetricsFormatter.formatSummaryBadge(noTtftRow))
        assertNull(RequestLogMetricsFormatter.formatSpeedBreakdown(noTtftRow))
    }

    @Test
    fun buildsTwelveTwoHourPulseBucketsForTodayOnlyAndComputesAvgTtft() {
        val shanghai = ZoneId.of("Asia/Shanghai")
        val now = Instant.parse("2026-12-14T12:30:00Z") // 20:30 Shanghai on 2026-12-14
        val rows = listOf(
            // 08:13 Shanghai -> bucket 4 (08:00-09:59)
            RequestLogItemDto(t = "2026-12-14T00:13:48.662318468Z", ttftMs = 1200L),
            // 09:45 Shanghai -> bucket 4 (08:00-09:59)
            RequestLogItemDto(t = "2026-12-14T01:45:00Z", ttftMs = 2400L),
            // 19:10 Shanghai -> bucket 9 (18:00-19:59)
            RequestLogItemDto(t = "2026-12-14T11:10:00Z", ttftMs = 0L),
            // Yesterday (2026-12-13 23:00 Shanghai) -> ignored from today's pulse
            RequestLogItemDto(t = "2026-12-13T15:00:00Z", ttftMs = 9999L),
        )

        val buckets = RequestLogMetricsFormatter.buildHourlyPulseBuckets(rows, now = now, zoneId = shanghai)
        assertEquals(12, buckets.size)
        assertEquals(2, buckets[4])
        assertEquals(1, buckets[9])
        assertEquals(3, buckets.sum())

        assertEquals(1800L, RequestLogMetricsFormatter.averageTtftMs(rows.take(3)))
        assertNull(RequestLogMetricsFormatter.averageTtftMs(listOf(RequestLogItemDto(ttftMs = 0L))))
    }
}
