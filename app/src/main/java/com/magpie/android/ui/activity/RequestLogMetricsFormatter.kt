package com.magpie.android.ui.activity

import com.magpie.android.api.RequestLogItemDto
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object RequestLogMetricsFormatter {

    private val localDateTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

    private fun parseInstant(raw: String): Instant? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching { Instant.parse(trimmed) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(trimmed).toInstant() }.getOrNull()
    }

    fun formatLocalTimestamp(raw: String, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val instant = parseInstant(raw) ?: return raw.trim()
        return instant.atZone(zoneId).format(localDateTimeFormatter)
    }

    fun formatDurationShort(ms: Long): String = when {
        ms <= 0L -> "0 ms"
        ms < 1000L -> "$ms ms"
        else -> String.format(Locale.US, "%.1fs", ms / 1000.0)
    }

    fun formatSummaryBadge(row: RequestLogItemDto): String = if (row.ttftMs > 0L) {
        "首字 ${formatDurationShort(row.ttftMs)} · ${formatDurationShort(row.durationMs)}"
    } else {
        formatDurationShort(row.durationMs)
    }

    fun formatSpeedBreakdown(row: RequestLogItemDto): String? {
        val parts = mutableListOf<String>()
        if (row.sentMs > 0L) {
            parts += "本機 ${row.sentMs} ms"
        }
        if (row.ttftMs > 0L) {
            if (row.sentMs > 0L) {
                parts += "上游首字 ${formatDurationShort(row.vendorTtftMs)}"
            } else {
                parts += "首字 ${formatDurationShort(row.ttftMs)}"
            }
        }
        row.tokensPerSecond?.let { tps ->
            parts += String.format(Locale.US, "速率 %.1f tok/s", tps)
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    fun buildHourlyPulseBuckets(
        rows: List<RequestLogItemDto>,
        now: Instant = Instant.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<Int> {
        val buckets = IntArray(12)
        val today = now.atZone(zoneId).toLocalDate()
        for (row in rows) {
            val instant = parseInstant(row.time) ?: continue
            val zoned = instant.atZone(zoneId)
            if (zoned.toLocalDate() == today) {
                val bucketIdx = (zoned.hour / 2).coerceIn(0, 11)
                buckets[bucketIdx] += 1
            }
        }
        return buckets.toList()
    }

    fun averageTtftMs(rows: List<RequestLogItemDto>): Long? {
        val valid = rows.mapNotNull { row -> row.ttftMs.takeIf { it > 0L } }
        if (valid.isEmpty()) return null
        return valid.sum() / valid.size
    }
}
