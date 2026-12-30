package com.magpie.android.ui.home

import com.magpie.android.api.QuotaItemDto
import com.magpie.android.api.QuotaWindowDto
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.math.roundToInt

object HomeQuotaPresenter {

    const val LOW_REMAINING_THRESHOLD = 20

    enum class QuotaValueKind {
        QUOTA_PERCENT,
        CREDITS_METER,
        CREDITS_VALUE,
        BALANCE_VALUE,
        UNLIMITED,
        STALE_UNREAD,
        ERROR,
    }

    data class QuotaMeterRow(
        val label: String,
        val kind: QuotaValueKind,
        val titleTag: String,
        val valueText: String,
        val progress: Float?,
        val remainingPercent: Int,
        val isLowWarning: Boolean = false,
        val resetCountdown: String = "",
    )

    data class AccountQuotaBlock(
        val user: String,
        val plan: String,
        val rows: List<QuotaMeterRow>,
    )

    data class ProviderQuotaCard(
        val providerId: String,
        val providerName: String,
        val planBadge: String,
        val accounts: List<AccountQuotaBlock>,
    )

    data class ProviderQuotaLayout(
        val totalAccounts: Int,
        val cards: List<ProviderQuotaCard>,
    )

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
        return formatResetDuration(duration)
    }

    fun formatResetSeconds(resetSecs: Long): String {
        if (resetSecs <= 0L) return ""
        return formatResetDuration(Duration.ofSeconds(resetSecs))
    }

    private fun formatResetDuration(duration: Duration): String {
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

    private fun formatCount(value: Double): String {
        val rounded = value.roundToInt().toDouble()
        return if (kotlin.math.abs(value - rounded) < 0.005) {
            String.format(java.util.Locale.US, "%,d", rounded.toLong())
        } else {
            String.format(java.util.Locale.US, "%,.2f", value)
        }
    }

    private fun isCreditSemantic(window: QuotaWindowDto): Boolean {
        val combined = "${window.unit} ${window.name} ${window.label} ${window.display}".lowercase()
        return listOf("credit", "point", "積分", "积分", "點數", "点数", "次數", "次数").any { combined.contains(it) }
    }

    private fun isCurrencyOrBalanceSemantic(text: String, label: String): Boolean {
        val combined = "$text $label".lowercase()
        return listOf("$", "¥", "￥", "€", "usd", "cny", "rmb", "元", "餘額", "余额", "balance").any { combined.contains(it) }
    }

    private fun displayUnitLabel(unit: String, fallback: String): String {
        val u = unit.trim()
        val lower = u.lowercase()
        return when {
            lower in setOf("credit", "credits", "point", "points", "pts") -> "積分"
            u.isNotEmpty() -> u
            else -> fallback
        }
    }

    fun toMeterRow(
        window: QuotaWindowDto,
        showRemaining: Boolean,
        now: Instant = Instant.now(),
    ): QuotaMeterRow {
        val label = compactWindowLabel(window.displayLabel())
        val resetRaw = window.resetsAt.ifBlank { window.resetAt }
        val countdown = formatResetCountdown(resetRaw, now).ifBlank { formatResetSeconds(window.resetSecs) }

        if (window.notReadSince.isNotBlank()) {
            return QuotaMeterRow(
                label = label,
                kind = QuotaValueKind.STALE_UNREAD,
                titleTag = "待刷新",
                valueText = "週期已重置 · 點擊刷新",
                progress = null,
                remainingPercent = 100,
                isLowWarning = false,
                resetCountdown = countdown,
            )
        }

        if (window.unlimited) {
            return QuotaMeterRow(
                label = label,
                kind = QuotaValueKind.UNLIMITED,
                titleTag = "無上限",
                valueText = "無限",
                progress = 1f,
                remainingPercent = 100,
                isLowWarning = false,
                resetCountdown = countdown,
            )
        }

        val creditSemantic = isCreditSemantic(window)

        if (window.balance != null) {
            val unitLabel = displayUnitLabel(window.unit, if (creditSemantic) "積分" else "")
            val formatted = window.balanceText.trim().ifBlank {
                val base = formatCount(window.balance)
                if (unitLabel.isNotBlank()) "$base $unitLabel" else base
            }
            val isBalance = !creditSemantic && isCurrencyOrBalanceSemantic(formatted, label)
            val tag = when {
                creditSemantic -> "剩餘積分"
                isBalance -> "剩餘餘額"
                else -> "剩餘積分"
            }
            return QuotaMeterRow(
                label = label,
                kind = if (isBalance) QuotaValueKind.BALANCE_VALUE else QuotaValueKind.CREDITS_VALUE,
                titleTag = tag,
                valueText = formatted,
                progress = null,
                remainingPercent = if (window.balance <= 0.0) 0 else 100,
                isLowWarning = window.balance <= 0.0,
                resetCountdown = countdown,
            )
        }

        if (window.text) {
            val shown = window.display.trim().ifBlank { "--" }
            val isBalance = !creditSemantic && isCurrencyOrBalanceSemantic(shown, label)
            val tag = when {
                creditSemantic -> "剩餘積分"
                isBalance -> "剩餘餘額"
                else -> label
            }
            return QuotaMeterRow(
                label = label,
                kind = if (isBalance) QuotaValueKind.BALANCE_VALUE else QuotaValueKind.CREDITS_VALUE,
                titleTag = tag,
                valueText = shown,
                progress = null,
                remainingPercent = 100,
                isLowWarning = false,
                resetCountdown = countdown,
            )
        }

        if (window.limit > 0.0) {
            val usedAmount = window.amount.coerceIn(0.0, window.limit)
            val remainingAmount = (window.limit - usedAmount).coerceAtLeast(0.0)
            val usedFrac = (usedAmount / window.limit).toFloat().coerceIn(0f, 1f)
            val remFrac = (1f - usedFrac).coerceIn(0f, 1f)
            val remPct = (remFrac * 100f).roundToInt().coerceIn(0, 100)
            val unitLabel = displayUnitLabel(window.unit, if (creditSemantic) "積分" else "")
            val unitSuffix = if (unitLabel.isNotBlank()) " $unitLabel" else ""
            val shownAmt = if (showRemaining) remainingAmount else usedAmount
            val tag = when {
                creditSemantic && showRemaining -> "剩餘積分"
                creditSemantic -> "已用積分"
                showRemaining -> "剩餘額度"
                else -> "已用額度"
            }
            return QuotaMeterRow(
                label = label,
                kind = if (creditSemantic) QuotaValueKind.CREDITS_METER else QuotaValueKind.QUOTA_PERCENT,
                titleTag = tag,
                valueText = "${formatCount(shownAmt)} / ${formatCount(window.limit)}$unitSuffix",
                progress = if (showRemaining) remFrac else usedFrac,
                remainingPercent = remPct,
                isLowWarning = remPct <= LOW_REMAINING_THRESHOLD,
                resetCountdown = countdown,
            )
        }

        val usedFraction = window.usageFraction().coerceIn(0f, 1f)
        val remainingFraction = (1f - usedFraction).coerceIn(0f, 1f)
        val remainingPct = (remainingFraction * 100f).roundToInt().coerceIn(0, 100)
        val usedPct = (100 - remainingPct).coerceIn(0, 100)
        val shownPct = if (showRemaining) remainingPct else usedPct

        return QuotaMeterRow(
            label = label,
            kind = if (creditSemantic) QuotaValueKind.CREDITS_METER else QuotaValueKind.QUOTA_PERCENT,
            titleTag = when {
                creditSemantic && showRemaining -> "剩餘積分"
                creditSemantic -> "已用積分"
                showRemaining -> "剩餘額度"
                else -> "已用額度"
            },
            valueText = window.display.takeIf { it.isNotBlank() && window.text } ?: "$shownPct%",
            progress = if (showRemaining) remainingFraction else usedFraction,
            remainingPercent = remainingPct,
            isLowWarning = remainingPct <= LOW_REMAINING_THRESHOLD,
            resetCountdown = countdown,
        )
    }

    fun buildProviderSections(
        quotas: List<QuotaItemDto>,
        showRemaining: Boolean,
        now: Instant = Instant.now(),
    ): ProviderQuotaLayout {
        val validQuotas = quotas.filter {
            it.windows.isNotEmpty() ||
                it.balance.isNotBlank() ||
                it.error.isNotBlank() ||
                it.plan.isNotBlank() ||
                it.user.isNotBlank() ||
                it.provider.isNotBlank() ||
                it.name.isNotBlank()
        }
        if (validQuotas.isEmpty()) {
            return ProviderQuotaLayout(totalAccounts = 0, cards = emptyList())
        }
        val grouped = validQuotas.groupBy { it.provider.ifBlank { it.name } }
        val cards = grouped.mapNotNull { (providerKey, items) ->
            val first = items.first()
            val providerName = first.name.ifBlank { first.provider.ifBlank { providerKey } }
            val planBadge = items.firstNotNullOfOrNull { it.plan.takeIf(String::isNotBlank) }.orEmpty()
            val accountBlocks = items.mapIndexed { idx, item ->
                val rows = mutableListOf<QuotaMeterRow>()
                val sortedWindows = item.windows.sortedBy { windowOrderWeight(it.displayLabel()) }
                sortedWindows.forEach { w ->
                    rows += toMeterRow(w, showRemaining = showRemaining, now = now)
                }
                if (item.balance.isNotBlank() && rows.none { it.kind == QuotaValueKind.BALANCE_VALUE || it.kind == QuotaValueKind.CREDITS_VALUE }) {
                    val bal = item.balance.trim()
                    val isCreditBal = listOf("credit", "point", "積分", "积分", "點數", "点数").any { bal.lowercase().contains(it) }
                    rows += QuotaMeterRow(
                        label = if (isCreditBal) "積分" else "餘額",
                        kind = if (isCreditBal) QuotaValueKind.CREDITS_VALUE else QuotaValueKind.BALANCE_VALUE,
                        titleTag = if (isCreditBal) "剩餘積分" else "剩餘餘額",
                        valueText = bal,
                        progress = null,
                        remainingPercent = 100,
                    )
                }
                if (rows.isEmpty() && item.error.isNotBlank()) {
                    rows += QuotaMeterRow(
                        label = "點擊卡片重試",
                        kind = QuotaValueKind.ERROR,
                        titleTag = "讀取異常",
                        valueText = com.magpie.android.ui.common.MagpieMessageLocalizer.localizeErrorOrHint(item.error, "暫時無法讀取額度"),
                        progress = null,
                        remainingPercent = 100,
                        isLowWarning = true,
                    )
                }
                if (rows.isEmpty()) {
                    rows += QuotaMeterRow(
                        label = item.plan.ifBlank { "尚未回傳視窗數據" },
                        kind = QuotaValueKind.STALE_UNREAD,
                        titleTag = "額度狀態",
                        valueText = "暫無數據 · 點擊刷新",
                        progress = null,
                        remainingPercent = 100,
                    )
                }
                AccountQuotaBlock(
                    user = item.user.ifBlank { if (items.size > 1) "帳號 ${idx + 1}" else "" },
                    plan = item.plan,
                    rows = rows,
                )
            }
            if (accountBlocks.isEmpty()) return@mapNotNull null
            ProviderQuotaCard(
                providerId = providerKey,
                providerName = providerName,
                planBadge = planBadge,
                accounts = accountBlocks,
            )
        }
        return ProviderQuotaLayout(
            totalAccounts = cards.sumOf { it.accounts.size },
            cards = cards,
        )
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
