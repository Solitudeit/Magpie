package com.magpie.android.ui.activity

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magpie.android.api.RequestLogItemDto
import com.magpie.android.ui.common.AppleBadgePill
import com.magpie.android.ui.common.AppleConfirmDeleteDialog
import com.magpie.android.ui.common.AppleDesignTokens
import com.magpie.android.ui.common.AppleExpandChevron
import com.magpie.android.ui.common.AppleExpandSection
import com.magpie.android.ui.common.AppleGroupedCard
import com.magpie.android.ui.common.AppleInsetDivider
import com.magpie.android.ui.common.AppleSearchBar
import com.magpie.android.ui.common.AppleSectionHeader
import com.magpie.android.ui.common.AppleSegmentedControl
import com.magpie.android.ui.common.AppleSquircleIcon
import com.magpie.android.ui.common.AppleSwitch
import com.magpie.android.ui.common.BrandIconTile
import com.magpie.android.ui.common.LocalFloatingNavBottomInset
import com.magpie.android.ui.common.MagpieMessageLocalizer
import com.magpie.android.ui.common.MochiPullToRefreshLazyColumn
import com.magpie.android.ui.common.StoppedServiceCard
import com.magpie.android.ui.common.appleTactilePress
import com.magpie.android.ui.common.showImmediateSnackbar
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.Text as MochiText
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.theme.LocalContentColor as MochiLocalContentColor
import com.magpie.android.ui.home.HomeQuotaPresenter
import com.magpie.android.ui.home.QuotaRingGauge
import com.magpie.android.ui.theme.LocalApplePalette
import com.magpie.android.ui.theme.LocalMagpieStatusPalette
import com.magpie.android.ui.theme.MonoTabularStyle
import com.magpie.android.ui.common.L

@Composable
fun ActivityScreen(
    viewModel: ActivityViewModel,
    snackbarHostState: SnackbarHostState,
    onStartService: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val apple = LocalApplePalette.current
    val floatingBottomInset = LocalFloatingNavBottomInset.current
    val periods = remember {
        listOf(
            "last:24h" to "24 小時",
            "7d" to "7 天",
            "30d" to "30 天",
            "all" to "全部",
        )
    }
    var showClearUsageConfirm by remember { mutableStateOf(false) }
    var showRemainingQuota by remember { mutableStateOf(true) }
    var quotaSweepTrigger by remember { mutableIntStateOf(0) }
    val quotaLayout = remember(state.quotas, showRemainingQuota) {
        HomeQuotaPresenter.buildCards(state.quotas, showRemaining = showRemainingQuota)
    }
    val quotaByProvider = remember(state.quotas) {
        state.quotas.associateBy { it.provider.ifBlank { it.name } }
    }

    LaunchedEffect(state.actionMessage, state.errorMessage) {
        val msg = state.actionMessage ?: state.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showImmediateSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    if (!state.isRunning) {
        StoppedServiceCard(onStartClick = onStartService, modifier = modifier)
        return
    }

    val periodPrefix = when (state.selectedPeriod) {
        "last:24h", "24h" -> "近 24 小時"
        "7d" -> "近 7 天"
        "30d" -> "近 30 天"
        "all" -> "累計全部"
        else -> state.selectedPeriod
    }

    MochiPullToRefreshLazyColumn(
        isRefreshing = state.isLoading,
        onRefresh = { viewModel.refresh() },
        modifier = modifier
            .fillMaxSize()
            .background(apple.groupedBackground),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp + floatingBottomInset),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "period_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val selectedIdx = periods.indexOfFirst { it.first == state.selectedPeriod }.coerceAtLeast(0)
                AppleSegmentedControl(
                    options = periods.map { it.second },
                    selectedIndex = selectedIdx,
                    onSelect = { idx -> viewModel.selectPeriod(periods[idx].first) },
                    insetStyle = true,
                    modifier = Modifier.weight(1f),
                )
                MochiIconButton(
                    onClick = { viewModel.refresh() },
                    style = MochiButtonStyle.Tonal,
                    size = 40.dp,
                ) {
                    MochiLucideIcon(
                        name = "refresh-cw",
                        size = 18.dp,
                        contentDescription = L("重新整理"),
                    )
                }
            }
        }

        item(key = "usage_summary") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleMetricCard(
                    title = "${periodPrefix}請求",
                    value = (state.usage?.effectiveCalls() ?: 0L).toString(),
                    icon = Icons.Rounded.Speed,
                    tint = apple.blue,
                    modifier = Modifier.weight(1f),
                )
                AppleMetricCard(
                    title = "${periodPrefix} Token",
                    value = formatCompactNumber(state.usage?.effectiveTotalTokens() ?: 0L),
                    icon = Icons.Rounded.DataUsage,
                    tint = apple.purple,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(key = "daily_checkin_card") {
            DailyCheckinSection(
                channels = state.checkinChannels,
                checkingInKey = state.checkingInKey,
                isCheckingInAll = state.isCheckingInAll,
                onCheckinAll = viewModel::triggerAllCheckins,
                onCheckinOne = viewModel::triggerCheckin,
                onToggleAuto = viewModel::toggleAutoCheckin,
            )
        }

        if (state.quotas.isNotEmpty()) {
            item(key = "quotas_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !state.isRefreshingQuotas) {
                                viewModel.forceRefreshQuotas()
                                quotaSweepTrigger += 1
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = apple.secondaryLabel)) {
                                    append(L("帳號額度狀態 "))
                                }
                                withStyle(
                                    SpanStyle(
                                        color = apple.label,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                ) {
                                    append(quotaLayout.totalAccounts.toString())
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (state.isRefreshingQuotas) {
                                MochiActivityIndicator(
                                    size = 12.dp,
                                    color = apple.secondaryLabel,
                                )
                            }
                            Text(
                                text = L(if (state.isRefreshingQuotas) "正在刷新額度…" else "點擊強制刷新"),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                color = apple.tertiaryLabel,
                            )
                        }
                    }

                    AppleSegmentedControl(
                        options = listOf("已用", "剩餘"),
                        selectedIndex = if (showRemainingQuota) 1 else 0,
                        onSelect = { idx ->
                            showRemainingQuota = idx == 1
                            quotaSweepTrigger += 1
                        },
                        height = 36.dp,
                        insetStyle = false,
                        modifier = Modifier.width(124.dp),
                    )
                }
            }

            quotaLayout.wideCards.forEachIndexed { cardIdx, card ->
                val rawQuota = quotaByProvider[card.providerId]
                val isRefreshingThis = rawQuota != null &&
                    state.refreshingQuotaKey == "${rawQuota.provider}:${rawQuota.user}"
                item(key = "activity_wide_quota_${card.providerId}") {
                    ActivityWideQuotaCard(
                        card = card,
                        iconHint = state.providerIcons[card.providerId].orEmpty().ifBlank { card.providerId },
                        isRefreshing = isRefreshingThis,
                        sweepTrigger = quotaSweepTrigger,
                        delayOffsetMs = cardIdx * 80L,
                        onRefresh = {
                            rawQuota?.let { viewModel.refreshSingleQuota(it) }
                            quotaSweepTrigger += 1
                        },
                    )
                }
            }

            if (quotaLayout.compactCards.isNotEmpty()) {
                val pairs = quotaLayout.compactCards.chunked(2)
                pairs.forEachIndexed { rowIdx, pair ->
                    item(key = "activity_compact_quota_${rowIdx}_${pair.joinToString("_") { it.providerId }}") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pair.forEachIndexed { colIdx, card ->
                                val rawQuota = quotaByProvider[card.providerId]
                                val isRefreshingThis = rawQuota != null &&
                                    state.refreshingQuotaKey == "${rawQuota.provider}:${rawQuota.user}"
                                ActivityCompactQuotaCard(
                                    card = card,
                                    iconHint = state.providerIcons[card.providerId].orEmpty().ifBlank { card.providerId },
                                    isRefreshing = isRefreshingThis,
                                    sweepTrigger = quotaSweepTrigger,
                                    delayOffsetMs = (rowIdx * 2 + colIdx) * 70L,
                                    onRefresh = {
                                        rawQuota?.let { viewModel.refreshSingleQuota(it) }
                                        quotaSweepTrigger += 1
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        item(key = "logs_header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    AppleSectionHeader("近期請求日誌")
                    if (state.requests.isNotEmpty()) {
                        TextButton(
                            onClick = { showClearUsageConfirm = true },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = apple.red,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(L("清除紀錄"), color = apple.red, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppleSearchBar(
                        query = state.searchQuery,
                        onQueryChange = viewModel::updateSearchQuery,
                        placeholder = "搜尋模型、平台、狀態碼或帳號...",
                        modifier = Modifier.weight(1f),
                    )
                    MochiChip(
                        label = L("僅看失敗"),
                        selected = state.failedOnly,
                        onClick = { viewModel.toggleFailedOnly() },
                        showCheck = true,
                    )
                }
            }
        }

        if (state.requests.isEmpty() && !state.isLoading) {
            item(key = "logs_empty") {
                MochiEmptyState(
                    title = L("尚無請求紀錄"),
                    message = L("此時間範圍內尚無閘道請求紀錄。"),
                    icon = { MochiLucideIcon("activity", size = 40.dp) },
                )
            }
        } else {
            itemsIndexed(
                items = state.requests,
                key = { idx, row -> "${idx}_${row.id}_${row.time}_${row.model}_${row.status}" },
            ) { idx, row ->
                val rowKey = "${idx}_${row.id}_${row.time}_${row.model}_${row.status}"
                RequestLogCard(
                    row = row,
                    expanded = rowKey in state.expandedRowIds,
                    onToggleExpand = { viewModel.toggleExpandRow(rowKey) },
                )
            }
        }

        if (state.hasMore) {
            item(key = "load_more") {
                MochiButton(
                    onClick = { viewModel.loadNextPage() },
                    enabled = !state.isLoadingMore,
                    style = MochiButtonStyle.Tonal,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (state.isLoadingMore) {
                        MochiActivityIndicator(size = 16.dp, color = MochiLocalContentColor.current)
                    }
                    MochiText(L(if (state.isLoadingMore) "載入中…" else "載入更多紀錄"))
                }
            }
        }
    }

    if (showClearUsageConfirm) {
        AppleConfirmDeleteDialog(
            title = "清除用量與請求紀錄？",
            message = "將清空目前介面統計與近期請求日誌清單（不影響已登入平台與金鑰限額計算）。",
            confirmLabel = "清除紀錄",
            onConfirm = {
                showClearUsageConfirm = false
                viewModel.clearUsageHistory()
            },
            onDismiss = { showClearUsageConfirm = false },
        )
    }
}

@Composable
private fun AppleMetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val apple = LocalApplePalette.current
    AppleGroupedCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppleSquircleIcon(
                    icon = icon,
                    backgroundColor = tint,
                    size = 28.dp,
                    iconSize = 16.dp,
                )
                Text(
                    text = L(title),
                    style = MaterialTheme.typography.labelMedium,
                    color = apple.secondaryLabel,
                )
            }
            Text(
                text = L(value),
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 26.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = apple.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ActivityWideQuotaCard(
    card: HomeQuotaPresenter.QuotaCardModel,
    iconHint: String,
    isRefreshing: Boolean,
    sweepTrigger: Int,
    delayOffsetMs: Long,
    onRefresh: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val interaction = remember { MutableInteractionSource() }
    AppleGroupedCard(
        cornerRadius = AppleDesignTokens.CARD_RADIUS_DP.dp,
        modifier = Modifier
            .appleTactilePress(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(AppleDesignTokens.CARD_RADIUS_DP.dp))
            .clickable(
                enabled = !isRefreshing,
                interactionSource = interaction,
                indication = null,
                onClick = onRefresh,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 15.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BrandIconTile(
                    iconHint = iconHint,
                    idHint = card.providerId,
                    displayName = card.providerName,
                    fallbackColor = apple.tertiaryFill,
                    size = 24.dp,
                    iconPadding = 2.dp,
                )
                Text(
                    text = L(card.providerName),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = apple.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isRefreshing) {
                    MochiActivityIndicator(
                        size = 14.dp,
                        color = apple.secondaryLabel,
                    )
                } else if (card.planBadge.isNotBlank()) {
                    ActivityPlanBadge(text = card.planBadge, compact = false)
                }
            }

            Spacer(Modifier.height(9.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val left = card.columns.getOrNull(0)
                val right = card.columns.getOrNull(1)
                if (left != null) {
                    ActivityQuotaMetricColumn(
                        column = left,
                        compact = false,
                        sweepTrigger = sweepTrigger,
                        delayMs = delayOffsetMs,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (right != null) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 10.dp)
                            .width(1.dp)
                            .height(74.dp)
                            .background(apple.separator),
                    )
                    ActivityQuotaMetricColumn(
                        column = right,
                        compact = false,
                        sweepTrigger = sweepTrigger,
                        delayMs = delayOffsetMs + 100L,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityCompactQuotaCard(
    card: HomeQuotaPresenter.QuotaCardModel,
    iconHint: String,
    isRefreshing: Boolean,
    sweepTrigger: Int,
    delayOffsetMs: Long,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val apple = LocalApplePalette.current
    val interaction = remember { MutableInteractionSource() }
    val col = card.columns.firstOrNull() ?: return
    AppleGroupedCard(
        cornerRadius = AppleDesignTokens.COMPACT_CARD_RADIUS_DP.dp,
        modifier = modifier
            .appleTactilePress(interaction, pressedScale = 0.975f)
            .clip(RoundedCornerShape(AppleDesignTokens.COMPACT_CARD_RADIUS_DP.dp))
            .clickable(
                enabled = !isRefreshing,
                interactionSource = interaction,
                indication = null,
                onClick = onRefresh,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 13.dp, end = 13.dp, top = 13.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BrandIconTile(
                    iconHint = iconHint,
                    idHint = card.providerId,
                    displayName = card.providerName,
                    fallbackColor = apple.tertiaryFill,
                    size = 22.dp,
                    iconPadding = 2.dp,
                )
                Text(
                    text = L(card.providerName),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = apple.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isRefreshing) {
                    MochiActivityIndicator(
                        size = 13.dp,
                        color = apple.secondaryLabel,
                    )
                } else if (card.planBadge.isNotBlank()) {
                    ActivityPlanBadge(text = card.planBadge, compact = true)
                }
            }

            ActivityQuotaMetricColumn(
                column = col.copy(subLabel = ""),
                compact = true,
                sweepTrigger = sweepTrigger,
                delayMs = delayOffsetMs,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ActivityQuotaMetricColumn(
    column: HomeQuotaPresenter.RingColumnModel,
    compact: Boolean,
    sweepTrigger: Int,
    delayMs: Long,
    modifier: Modifier = Modifier,
) {
    val apple = LocalApplePalette.current
    val signalBlue = Color(0xFF4F85DD)
    val signalAmber = Color(0xFFC8A03C)
    val outerColor = if (column.outer.isLowWarning) signalAmber else signalBlue
    val innerColor = column.inner?.let { if (it.isLowWarning) signalAmber else signalBlue } ?: outerColor

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (column.subLabel.isNotBlank()) {
            Text(
                text = L(column.subLabel),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = apple.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (compact) 52.dp else 64.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
        ) {
            QuotaRingGauge(
                outerPercent = column.outer.percent,
                outerColor = outerColor,
                innerPercent = column.inner?.percent,
                innerColor = innerColor,
                size = if (compact) 36.dp else 40.dp,
                sweepTrigger = sweepTrigger,
                delayMs = delayMs,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ActivityQuotaStatLine(metric = column.outer, compact = compact, amber = signalAmber)
                column.inner?.let { inner ->
                    Spacer(Modifier.height(1.dp))
                    ActivityQuotaStatLine(metric = inner, compact = compact, amber = signalAmber)
                }
            }
        }
    }
}

@Composable
private fun ActivityQuotaStatLine(
    metric: HomeQuotaPresenter.WindowMetric,
    compact: Boolean,
    amber: Color,
) {
    val apple = LocalApplePalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = L(metric.label),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = if (compact) 12.5.sp else 13.5.sp,
                ),
                color = apple.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = L(metric.displayOverride.ifBlank { "${metric.percent}%" }),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = if (compact) 14.sp else 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = if (metric.isLowWarning) amber else apple.label,
                maxLines = 1,
            )
        }
        if (metric.resetCountdown.isNotBlank()) {
            Text(
                text = L(metric.resetCountdown),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (compact) 11.sp else 11.5.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = apple.tertiaryLabel,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ActivityPlanBadge(
    text: String,
    compact: Boolean,
) {
    val apple = LocalApplePalette.current
    Surface(
        shape = RoundedCornerShape(if (compact) 7.dp else 9.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (apple.isDark) Color.White.copy(alpha = 0.12f) else apple.separator,
        ),
    ) {
        Text(
            text = L(text),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (compact) 10.5.sp else 12.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = apple.secondaryLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 9.dp,
                vertical = if (compact) 2.dp else 3.dp,
            ),
        )
    }
}

@Composable
private fun RequestLogCard(
    row: RequestLogItemDto,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val badgeColors = when {
        row.status in 200..299 -> statusPalette.running
        row.status == 429 -> statusPalette.warning
        row.status >= 400 -> statusPalette.error
        else -> statusPalette.stopped
    }

    AppleGroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = L(row.model.ifBlank { row.requestedModel.ifBlank { "(unknown)" } }),
                    style = MonoTabularStyle.copy(fontWeight = FontWeight.Medium),
                    color = apple.label,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (row.effort.isNotBlank() || row.reasoningTokens > 0L) {
                    Spacer(Modifier.width(6.dp))
                    val effortBadge = when {
                        row.effort.isNotBlank() && row.reasoningTokens > 0L -> "思考 ${row.effort} · ${formatCompactNumber(row.reasoningTokens)}"
                        row.effort.isNotBlank() -> "思考 ${row.effort}"
                        else -> "推理 ${formatCompactNumber(row.reasoningTokens)}"
                    }
                    AppleBadgePill(
                        text = effortBadge,
                        contentColor = apple.purple,
                        containerColor = apple.purple.copy(alpha = 0.14f),
                    )
                }
                Spacer(Modifier.size(8.dp))
                AppleBadgePill(
                    text = if (row.status > 0) "${row.status}" else "---",
                    contentColor = badgeColors.content,
                    containerColor = badgeColors.container,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val upstream = listOf(row.provider, row.account).filter { it.isNotBlank() }.joinToString(" · ")
                Text(
                    text = L(upstream.ifBlank { RequestLogMetricsFormatter.formatLocalTimestamp(row.time) }),
                    style = MaterialTheme.typography.labelMedium,
                    color = apple.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = L(RequestLogMetricsFormatter.formatSummaryBadge(row)),
                    style = MonoTabularStyle,
                    color = apple.secondaryLabel,
                )
            }
            AppleExpandSection(expanded = expanded) {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AppleInsetDivider(startIndent = 0.dp)
                    if (row.time.isNotBlank()) {
                        Text(
                            text = L("時間：${RequestLogMetricsFormatter.formatLocalTimestamp(row.time)}"),
                            style = MonoTabularStyle,
                            color = apple.secondaryLabel,
                        )
                    }
                    RequestLogMetricsFormatter.formatSpeedBreakdown(row)?.let { breakdown ->
                        Text(
                            text = L("速度：$breakdown"),
                            style = MonoTabularStyle,
                            color = apple.blue,
                        )
                    }
                    Text(
                        text = L(
                            buildString {
                                append("Token：輸入 ${row.inputTokens} / 輸出 ${row.outputTokens}")
                                if (row.reasoningTokens > 0L) append(" / 推理 ${row.reasoningTokens}")
                                if (row.cacheReadCount > 0L) append(" / 快取命中 ${row.cacheReadCount}")
                            },
                        ),
                        style = MonoTabularStyle,
                        color = apple.secondaryLabel,
                    )
                    if (row.effort.isNotBlank() || row.reasoningHidden || row.wire.isNotBlank()) {
                        val extra = buildList {
                            if (row.effort.isNotBlank()) add("請求思考檔位：${row.effort}")
                            if (row.reasoningHidden) add("上游為隱藏推理模式")
                            if (row.wire.isNotBlank() && row.wire != row.model) add("實際上游模型：${row.wire}")
                        }.joinToString(" · ")
                        Text(
                            text = L(extra),
                            style = MonoTabularStyle,
                            color = apple.purple,
                        )
                    }
                    if (row.error.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = statusPalette.error.container,
                        ) {
                            Text(
                                text = L(MagpieMessageLocalizer.localizeErrorOrHint(row.error)),
                                style = MonoTabularStyle,
                                color = statusPalette.error.content,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatCompactNumber(value: Long): String = when {
    value >= 1_000_000L -> String.format("%.2fM", value / 1_000_000.0)
    value >= 1_000L -> String.format("%.1fK", value / 1_000.0)
    else -> value.toString()
}

@Composable
private fun DailyCheckinSection(
    channels: List<CheckinChannelItem>,
    checkingInKey: String?,
    isCheckingInAll: Boolean,
    onCheckinAll: () -> Unit,
    onCheckinOne: (CheckinChannelItem) -> Unit,
    onToggleAuto: (CheckinChannelItem, Boolean) -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    var expanded by remember { mutableStateOf(false) }

    val checkedCount = channels.count { ch ->
        val outcome = ch.records.firstOrNull()?.outcome.orEmpty()
        MagpieMessageLocalizer.isCheckinSucceeded(outcome)
    }

    AppleGroupedCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clickable { expanded = !expanded }
                .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSquircleIcon(
                icon = Icons.Rounded.CardGiftcard,
                backgroundColor = apple.orange,
                size = 34.dp,
                iconSize = 19.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = L("每日簽到領取積分"),
                    style = MaterialTheme.typography.titleMedium,
                    color = apple.label,
                )
                Text(
                    text = L(if (channels.isEmpty()) {
                        "尚未偵測到可簽到平台 · 點擊展開說明"
                    } else {
                        "今日已簽 $checkedCount / ${channels.size} 個平台"
                    }),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (channels.isNotEmpty() && checkedCount == channels.size) {
                        statusPalette.running.content
                    } else {
                        apple.secondaryLabel
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (channels.isNotEmpty()) {
                MochiButton(
                    onClick = onCheckinAll,
                    enabled = !isCheckingInAll && checkingInKey == null,
                    style = MochiButtonStyle.ProminentGlass,
                    minHeight = 34.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    if (isCheckingInAll) {
                        MochiActivityIndicator(
                            size = 13.dp,
                            color = MochiLocalContentColor.current,
                        )
                        MochiText(L("簽到中"))
                    } else {
                        MochiText(L("一鍵簽到"))
                    }
                }
            }
            IconButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.size(48.dp),
            ) {
                AppleExpandChevron(
                    expanded = expanded,
                    contentDescription = if (expanded) "收起簽到卡片" else "展開簽到卡片",
                    tint = apple.secondaryLabel,
                )
            }
        }

        AppleExpandSection(expanded = expanded) {
            if (channels.isEmpty()) {
                    AppleInsetDivider(startIndent = 16.dp)
                    Text(
                        text = L("登入 WorkBuddy 國內版、Qoder、Trae CN、MiniMax Code、New API 中轉站或簽到插件後，可在此開啟每日自動簽到與一鍵領取積分。"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = apple.secondaryLabel,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    channels.forEachIndexed { idx, channel ->
                        AppleInsetDivider(startIndent = if (idx == 0) 16.dp else 64.dp)
                    val latest = channel.records.firstOrNull()
                    val outcomeLower = latest?.outcome?.trim()?.lowercase().orEmpty()
                    val checkedToday = MagpieMessageLocalizer.isCheckinSucceeded(outcomeLower)
                    val isBusy = isCheckingInAll || checkingInKey == channel.key

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            BrandIconTile(
                                iconHint = channel.iconHint,
                                idHint = channel.providerId,
                                fallbackColor = apple.orange,
                                fallbackIcon = Icons.Rounded.CardGiftcard,
                                size = 36.dp,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = L(channel.displayName),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = apple.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val badge = when (outcomeLower) {
                                        "claimed", "ok", "checked" -> Triple("簽到成功", statusPalette.running.content, statusPalette.running.container)
                                        "done", "already" -> Triple("今日已簽", statusPalette.running.content, statusPalette.running.container)
                                        "captcha" -> Triple("需驗證碼", statusPalette.warning.content, statusPalette.warning.container)
                                        "own-app" -> Triple("限原 App", statusPalette.warning.content, statusPalette.warning.container)
                                        "inactive" -> Triple("暫無活動", statusPalette.stopped.content, statusPalette.stopped.container)
                                        "ineligible" -> Triple("不符合條件", statusPalette.stopped.content, statusPalette.stopped.container)
                                        "" -> Triple("待簽到", statusPalette.lanActive.content, statusPalette.lanActive.container)
                                        else -> Triple(MagpieMessageLocalizer.localizeCheckinOutcome(outcomeLower), statusPalette.error.content, statusPalette.error.container)
                                    }
                                    AppleBadgePill(
                                        text = badge.first,
                                        contentColor = badge.second,
                                        containerColor = badge.third,
                                    )
                                }
                                val subText = when {
                                    latest == null -> "開啟右側自動簽到，或點擊下方立即領取今日積分"
                                    checkedToday -> buildString {
                                        append(latest.day.ifBlank { "今日" })
                                        if (latest.credit > 0) append(" · +${if (latest.credit % 1.0 == 0.0) latest.credit.toLong() else latest.credit} 積分")
                                        if (latest.streak > 0) append(" · 連簽 ${latest.streak} 天")
                                        if (latest.user.isNotBlank()) append(" · ${latest.user}")
                                    }
                                    outcomeLower == "captcha" -> "需要圖形驗證碼，請前往官方 App 完成簽到"
                                    outcomeLower == "own-app" -> "該平台僅限在自家 App 內領取簽到額度"
                                    outcomeLower == "inactive" -> "目前沒有進行中的簽到活動"
                                    outcomeLower == "ineligible" -> "目前帳號不符合此簽到活動資格"
                                    latest.msg.isNotBlank() -> MagpieMessageLocalizer.localizeErrorOrHint(latest.msg)
                                    else -> "狀態：${MagpieMessageLocalizer.localizeCheckinOutcome(latest.outcome)}"
                                }
                                Text(
                                    text = L(subText),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = apple.secondaryLabel,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = L("自動"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = apple.secondaryLabel,
                                )
                                AppleSwitch(
                                    checked = channel.autoEnabled,
                                    onCheckedChange = { onToggleAuto(channel, it) },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            MochiButton(
                                onClick = { onCheckinOne(channel) },
                                enabled = !isBusy && checkingInKey == null,
                                style = if (checkedToday) MochiButtonStyle.Tonal else MochiButtonStyle.Filled,
                                minHeight = 40.dp,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                if (isBusy) {
                                    MochiActivityIndicator(
                                        size = 15.dp,
                                        color = MochiLocalContentColor.current,
                                    )
                                    MochiText(L("簽到中…"))
                                } else {
                                    MochiLucideIcon(
                                        name = if (checkedToday) "circle-check" else "gift",
                                        size = 16.dp,
                                    )
                                    MochiText(L(if (checkedToday) "重新檢查簽到" else "立即簽到領積分"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
