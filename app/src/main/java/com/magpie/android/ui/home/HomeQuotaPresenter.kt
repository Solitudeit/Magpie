package com.magpie.android.ui.home

import com.magpie.android.api.QuotaItemDto
import com.magpie.android.api.QuotaWindowDto
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.math.roundToInt

object HomeQuotaPresenter {

    const val LOW_REMAINING_THRESHOLD = 20

    data class WindowMetric(
        val label: String,
        val percent: Int,
        val remainingPercent: Int,
        val resetCountdown: String,
        val isUnlimited: Boolean = false,
        val isLowWarning: Boolean = false,
        val displayOverride: String = "",
    )

    data class RingColumnModel(
        val subLabel: String,
        val outer: WindowMetric,
        val inner: WindowMetric? = null,
    )

    data class QuotaCardModel(
        val providerId: String,
        val providerName: String,
        val planBadge: String,
        val columns: List<RingColumnModel>,
    )

    data class LowQuotaAlert(
        val providerId: String,
        val providerName: String,
        val plan: String,
        val percent: Int,
        val isLowWarning: Boolean,
    )

    data class HomeQuotaLayout(
        val totalAccounts: Int,
        val wideCards: List<QuotaCardModel>,
        val compactCards: List<QuotaCardModel>,
        val lowestRemainingAlert: LowQuotaAlert?,
    )

    fun formatResetCountdown(raw: String, now: Instant = Instant.now()): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val target = runCatching { Instant.parse(trimmed) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(trimmed).toInstant() }.getOrNull()
            ?: return ""
        val duration = Duration.between(now, target)
        if (duration.isNegative || duration.isZero) return ""
        val totalMinutes = duration.toMinutes()
        if (totalMinutes < 1L) return "<1分"
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val minutes = totalMinutes % 60
        return when {
            days > 0L && hours > 0L -> "${days}天${hours}時"
            days > 0L -> "${days}天"
            hours > 0L && minutes > 0L -> "${hours}時${minutes}分"
            hours > 0L -> "${hours}時"
            else -> "${minutes}分"
        }
    }

    fun compactWindowLabel(raw: String): String {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase()
        return when {
            lower == "7 days" || lower == "weekly" || lower == "week" -> "7天"
            lower == "30 days" || lower == "monthly" || lower == "month" -> "30天"
            lower == "24 hours" || lower == "daily" || lower == "1 day" || lower == "day" -> "每日"
            lower == "5 hours" || lower == "5h" -> "5 小時"
            lower == "session" -> "工作階段"
            lower == "credits" || lower == "credit" -> "積分"
            lower == "balance" -> "餘額"
            lower == "unlimited" -> "無上限"
            lower.endsWith(" hours") -> "${trimmed.substringBefore(' ')} 小時"
            lower.endsWith(" days") -> "${trimmed.substringBefore(' ')}天"
            else -> trimmed.ifBlank { "額度" }
        }
    }

    fun toWindowMetric(
        window: QuotaWindowDto,
        showRemaining: Boolean,
        now: Instant = Instant.now(),
    ): WindowMetric {
        val label = compactWindowLabel(window.displayLabel())
        val resetRaw = window.resetsAt.ifBlank { window.resetAt }
        val countdown = formatResetCountdown(resetRaw, now)

        if (window.unlimited) {
            return WindowMetric(
                label = label,
                percent = 100,
                remainingPercent = 100,
                resetCountdown = countdown,
                isUnlimited = true,
                isLowWarning = false,
                displayOverride = "無限",
            )
        }

        val usedFraction = window.usageFraction().coerceIn(0f, 1f)
        val remainingFraction = (1f - usedFraction).coerceIn(0f, 1f)
        val remainingPct = (remainingFraction * 100f).roundToInt().coerceIn(0, 100)
        val usedPct = (100 - remainingPct).coerceIn(0, 100)
        val shownPct = if (showRemaining) remainingPct else usedPct
        val isLow = remainingPct <= LOW_REMAINING_THRESHOLD

        return WindowMetric(
            label = label,
            percent = shownPct,
            remainingPercent = remainingPct,
            resetCountdown = countdown,
            isUnlimited = false,
            isLowWarning = isLow,
            displayOverride = if (window.text && window.display.isNotBlank()) window.display else "",
        )
    }

    private fun windowOrderWeight(raw: String): Int {
        val lower = raw.trim().lowercase()
        return when {
            lower.contains("30") || lower.contains("month") -> 0
            lower.contains("7") || lower.contains("week") -> 1
            lower.contains("24") || lower.contains("day") || lower.contains("daily") -> 2
            lower.contains("5") || lower.contains("hour") -> 3
            else -> 4
        }
    }

    fun buildCards(
        quotas: List<QuotaItemDto>,
        showRemaining: Boolean,
        now: Instant = Instant.now(),
    ): HomeQuotaLayout {
        val validQuotas = quotas.filter { it.windows.isNotEmpty() || it.balance.isNotBlank() }
        if (validQuotas.isEmpty()) {
            return HomeQuotaLayout(
                totalAccounts = 0,
                wideCards = emptyList(),
                compactCards = emptyList(),
                lowestRemainingAlert = null,
            )
        }

        val grouped = validQuotas.groupBy { it.provider.ifBlank { it.name } }
        val wide = mutableListOf<QuotaCardModel>()
        val compact = mutableListOf<QuotaCardModel>()
        var lowestAlert: LowQuotaAlert? = null

        fun considerAlert(item: QuotaItemDto, metric: WindowMetric) {
            if (metric.isUnlimited) return
            val candidate = LowQuotaAlert(
                providerId = item.provider.ifBlank { item.name },
                providerName = item.name.ifBlank { item.provider },
                plan = item.plan,
                percent = metric.remainingPercent,
                isLowWarning = metric.isLowWarning,
            )
            val current = lowestAlert
            if (current == null || candidate.percent < current.percent) {
                lowestAlert = candidate
            }
        }

        fun toColumn(item: QuotaItemDto, subLabel: String): RingColumnModel? {
            if (item.windows.isEmpty()) {
                if (item.balance.isBlank()) return null
                return RingColumnModel(
                    subLabel = subLabel,
                    outer = WindowMetric(
                        label = "餘額",
                        percent = 100,
                        remainingPercent = 100,
                        resetCountdown = "",
                        displayOverride = item.balance,
                    ),
                )
            }
            val sorted = item.windows.sortedBy { windowOrderWeight(it.displayLabel()) }
            val metrics = sorted.map { w ->
                toWindowMetric(w, showRemaining = showRemaining, now = now).also { m ->
                    considerAlert(item, m)
                }
            }
            return RingColumnModel(
                subLabel = subLabel,
                outer = metrics.first(),
                inner = metrics.getOrNull(1),
            )
        }

        for ((providerKey, items) in grouped) {
            val first = items.first()
            val providerName = first.name.ifBlank { first.provider.ifBlank { providerKey } }
            val planBadge = items.firstNotNullOfOrNull { it.plan.takeIf(String::isNotBlank) }.orEmpty()

            if (items.size >= 2) {
                val cols = items.take(2).mapIndexedNotNull { idx, item ->
                    val label = item.user.ifBlank { "帳號 ${idx + 1}" }
                    toColumn(item, label)
                }
                if (cols.size >= 2) {
                    wide += QuotaCardModel(
                        providerId = providerKey,
                        providerName = providerName,
                        planBadge = planBadge,
                        columns = cols,
                    )
                } else if (cols.size == 1) {
                    compact += QuotaCardModel(
                        providerId = providerKey,
                        providerName = providerName,
                        planBadge = planBadge,
                        columns = cols,
                    )
                }
            } else {
                val item = first
                // If a single item has 3-4 windows, split into 2 side-by-side dual-ring columns (wide card)
                if (item.windows.size >= 3) {
                    val sorted = item.windows.sortedBy { windowOrderWeight(it.displayLabel()) }
                    val metrics = sorted.map { w ->
                        toWindowMetric(w, showRemaining = showRemaining, now = now).also { m ->
                            considerAlert(item, m)
                        }
                    }
                    val leftCol = RingColumnModel(
                        subLabel = metrics[0].label,
                        outer = metrics[0],
                        inner = metrics.getOrNull(1),
                    )
                    val rightCol = RingColumnModel(
                        subLabel = metrics[2].label,
                        outer = metrics[2],
                        inner = metrics.getOrNull(3),
                    )
                    wide += QuotaCardModel(
                        providerId = providerKey,
                        providerName = providerName,
                        planBadge = planBadge,
                        columns = listOf(leftCol, rightCol),
                    )
                } else {
                    val col = toColumn(item, item.user)
                    if (col != null) {
                        compact += QuotaCardModel(
                            providerId = providerKey,
                            providerName = providerName,
                            planBadge = planBadge,
                            columns = listOf(col),
                        )
                    }
                }
            }
        }

        return HomeQuotaLayout(
            totalAccounts = validQuotas.size,
            wideCards = wide,
            compactCards = compact,
            lowestRemainingAlert = lowestAlert,
        )
    }
}
