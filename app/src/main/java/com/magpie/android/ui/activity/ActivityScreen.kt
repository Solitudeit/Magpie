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
import com.magpie.android.api.CheckinResultDto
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
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.Text as MochiText
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.theme.LocalContentColor as MochiLocalContentColor
import com.magpie.android.ui.home.HomeQuotaPresenter
import com.magpie.android.ui.providers.SignInFlowHelper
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
    val quotaLayout = remember(state.quotas, showRemainingQuota) {
        HomeQuotaPresenter.buildProviderSections(state.quotas, showRemaining = showRemainingQuota)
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
                checkingInAccountKey = state.checkingInAccountKey,
                isCheckingInAll = state.isCheckingInAll,
                onCheckinAll = viewModel::triggerAllCheckins,
                onCheckinOne = viewModel::triggerCheckin,
                onCheckinAccount = viewModel::triggerAccountCheckin,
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
                        options = listOf("剩餘", "已用"),
                        selectedIndex = if (showRemainingQuota) 0 else 1,
                        onSelect = { idx ->
                            showRemainingQuota = idx == 0
                        },
                        height = 36.dp,
                        insetStyle = false,
                        modifier = Modifier.width(124.dp),
                    )
                }
            }

            quotaLayout.cards.forEach { card ->
                val rawQuota = quotaByProvider[card.providerId]
                val refreshAll = card.accounts.size > 1
                val expectedKey = rawQuota?.let { "${it.provider}:${if (refreshAll) "" else it.user}" }
                val isRefreshingThis = expectedKey != null && state.refreshingQuotaKey == expectedKey
                item(key = "activity_quota_${card.providerId}") {
                    ActivityProviderQuotaCard(
                        card = card,
                        iconHint = state.providerIcons[card.providerId].orEmpty().ifBlank { card.providerId },
                        isRefreshing = isRefreshingThis,
                        onRefresh = {
                            rawQuota?.let { viewModel.refreshSingleQuota(it, allAccountsForProvider = refreshAll) }
                        },
                    )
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
private fun ActivityProviderQuotaCard(
    card: HomeQuotaPresenter.ProviderQuotaCard,
    iconHint: String,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val interaction = remember { MutableInteractionSource() }

    MochiListCard(
        animateHeight = false,
        modifier = Modifier
            .fillMaxWidth()
            .appleTactilePress(interaction, pressedScale = 0.985f)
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
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        fontSize = 15.5.sp,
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

            card.accounts.forEachIndexed { acctIdx, account ->
                if (acctIdx > 0) {
                    AppleInsetDivider(startIndent = 0.dp)
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (account.user.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = L(account.user),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = apple.secondaryLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (account.plan.isNotBlank() && account.plan != card.planBadge) {
                                ActivityPlanBadge(text = account.plan, compact = true)
                            }
                        }
                    }

                    account.rows.forEach { row ->
                        ActivityQuotaMeterRowView(
                            row = row,
                            statusPalette = statusPalette,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityQuotaMeterRowView(
    row: HomeQuotaPresenter.QuotaMeterRow,
    statusPalette: com.magpie.android.ui.theme.MagpieStatusPalette,
) {
    val apple = LocalApplePalette.current
    val progress = row.progress
    val barColor = when {
        row.kind == HomeQuotaPresenter.QuotaValueKind.UNLIMITED -> statusPalette.running.content
        row.isLowWarning && row.remainingPercent <= 10 -> statusPalette.error.content
        row.isLowWarning -> statusPalette.warning.content
        row.kind == HomeQuotaPresenter.QuotaValueKind.CREDITS_METER -> apple.orange
        else -> apple.blue
    }
    val valueColor = when {
        row.kind == HomeQuotaPresenter.QuotaValueKind.ERROR -> statusPalette.warning.content
        row.kind == HomeQuotaPresenter.QuotaValueKind.STALE_UNREAD -> apple.tertiaryLabel
        row.isLowWarning && row.remainingPercent <= 10 -> statusPalette.error.content
        row.isLowWarning -> statusPalette.warning.content
        row.kind == HomeQuotaPresenter.QuotaValueKind.UNLIMITED -> statusPalette.running.content
        else -> apple.label
    }

    if (row.kind == HomeQuotaPresenter.QuotaValueKind.ERROR) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = L(row.titleTag),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = statusPalette.warning.content,
                )
                if (row.label.isNotBlank()) {
                    Text(
                        text = L(row.label),
                        style = MaterialTheme.typography.labelSmall,
                        color = apple.tertiaryLabel,
                    )
                }
            }
            Text(
                text = L(row.valueText),
                style = MaterialTheme.typography.labelMedium,
                color = apple.secondaryLabel,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else if (progress == null) {
        // Pure credit / balance / stale value — clean Mochi stat row with zero fake bar or circle.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = L(row.titleTag),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = apple.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = buildList {
                    if (row.label.isNotBlank() && row.label != row.titleTag) add(row.label)
                    if (row.resetCountdown.isNotBlank()) add("${row.resetCountdown}後重置")
                }.joinToString(" · ")
                if (subtitle.isNotBlank()) {
                    Text(
                        text = L(subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = apple.tertiaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = L(row.valueText),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = valueColor,
                maxLines = 1,
            )
        }
    } else {
        // Metered quota (%) or credit allowance (amount / limit) with native MochiProgressBar.
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = L(row.label),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = apple.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = L(row.titleTag),
                        style = MaterialTheme.typography.labelSmall,
                        color = apple.tertiaryLabel,
                        maxLines = 1,
                    )
                    if (row.resetCountdown.isNotBlank()) {
                        Text(
                            text = L("· ${row.resetCountdown}"),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = apple.tertiaryLabel,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = L(row.valueText),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = valueColor,
                    maxLines = 1,
                )
            }
            MochiProgressBar(
                progress = progress.coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth(),
                color = barColor,
                trackColor = apple.tertiaryFill,
                height = 6.dp,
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
    checkingInAccountKey: String?,
    isCheckingInAll: Boolean,
    onCheckinAll: () -> Unit,
    onCheckinOne: (CheckinChannelItem) -> Unit,
    onCheckinAccount: (CheckinChannelItem, CheckinAccountItem) -> Unit,
    onToggleAuto: (CheckinChannelItem, Boolean) -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    var expanded by remember { mutableStateOf(false) }

    val totalAccounts = channels.sumOf { it.totalAccountCount }
    val checkedAccounts = channels.sumOf { it.checkedAccountCount }
    val hasMultiAccounts = channels.any { it.totalAccountCount > 1 }
    val anyBusy = isCheckingInAll || checkingInKey != null || checkingInAccountKey != null

    fun checkinBadgeFor(outcomeLower: String): Triple<String, Color, Color> = when (outcomeLower) {
        "claimed", "ok", "checked" -> Triple("簽到成功", statusPalette.running.content, statusPalette.running.container)
        "done", "already" -> Triple("今日已簽", statusPalette.running.content, statusPalette.running.container)
        "captcha" -> Triple("需驗證碼", statusPalette.warning.content, statusPalette.warning.container)
        "own-app" -> Triple("限原 App", statusPalette.warning.content, statusPalette.warning.container)
        "inactive" -> Triple("暫無活動", statusPalette.stopped.content, statusPalette.stopped.container)
        "ineligible" -> Triple("不符合條件", statusPalette.stopped.content, statusPalette.stopped.container)
        "" -> Triple("待簽到", statusPalette.lanActive.content, statusPalette.lanActive.container)
        else -> Triple(MagpieMessageLocalizer.localizeCheckinOutcome(outcomeLower), statusPalette.error.content, statusPalette.error.container)
    }

    fun checkinDetailFor(record: CheckinResultDto?, showUser: Boolean): String {
        if (record == null) return "等待今日簽到，點擊右側立即領取積分"
        val outcomeLower = record.outcome.trim().lowercase()
        val ok = MagpieMessageLocalizer.isCheckinSucceeded(outcomeLower)
        return when {
            ok -> buildString {
                append(record.day.ifBlank { "今日" })
                if (record.credit > 0) append(" · +${if (record.credit % 1.0 == 0.0) record.credit.toLong() else record.credit} 積分")
                if (record.streak > 0) append(" · 連簽 ${record.streak} 天")
                if (showUser && record.user.isNotBlank()) append(" · ${record.user}")
            }
            outcomeLower == "captcha" -> "需要圖形驗證碼，請前往官方 App 完成簽到"
            outcomeLower == "own-app" -> "該平台僅限在自家 App 內領取簽到額度"
            outcomeLower == "inactive" -> "目前沒有進行中的簽到活動"
            outcomeLower == "ineligible" -> "目前帳號不符合此簽到活動資格"
            SignInFlowHelper.isDesktopEnvironmentError(record.msg) -> "網頁簽到需桌面瀏覽器（帳號已保存，無需重導 Cookie）"
            record.msg.isNotBlank() -> MagpieMessageLocalizer.localizeErrorOrHint(record.msg)
            else -> "狀態：${MagpieMessageLocalizer.localizeCheckinOutcome(record.outcome)}"
        }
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
                    text = L(
                        when {
                            channels.isEmpty() -> "尚未偵測到可簽到平台 · 點擊展開說明"
                            hasMultiAccounts -> "今日已簽 $checkedAccounts / $totalAccounts 個帳號（${channels.size} 個平台）"
                            else -> "今日已簽 $checkedAccounts / $totalAccounts 個平台"
                        },
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (channels.isNotEmpty() && checkedAccounts == totalAccounts) {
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
                    enabled = !anyBusy,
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
                    val isMulti = channel.accounts.size > 1
                    val singleLatest = channel.accounts.firstOrNull()?.latestRecord ?: channel.records.firstOrNull()
                    val singleOutcomeLower = singleLatest?.outcome?.trim()?.lowercase().orEmpty()
                    val allCheckedToday = channel.totalAccountCount > 0 && channel.checkedAccountCount == channel.totalAccountCount
                    val isChannelBusy = isCheckingInAll || checkingInKey == channel.key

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
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    val badge = if (isMulti) {
                                        when {
                                            allCheckedToday -> Triple(
                                                "已簽 ${channel.checkedAccountCount}/${channel.totalAccountCount}",
                                                statusPalette.running.content,
                                                statusPalette.running.container,
                                            )
                                            channel.checkedAccountCount > 0 -> Triple(
                                                "部分已簽 ${channel.checkedAccountCount}/${channel.totalAccountCount}",
                                                statusPalette.warning.content,
                                                statusPalette.warning.container,
                                            )
                                            else -> Triple(
                                                "${channel.totalAccountCount} 個帳號待簽",
                                                statusPalette.lanActive.content,
                                                statusPalette.lanActive.container,
                                            )
                                        }
                                    } else {
                                        checkinBadgeFor(singleOutcomeLower)
                                    }
                                    AppleBadgePill(
                                        text = badge.first,
                                        contentColor = badge.second,
                                        containerColor = badge.third,
                                    )
                                }
                                val subText = if (isMulti) {
                                    val totalCredit = channel.accounts.mapNotNull { it.latestRecord }.sumOf { it.credit }
                                    buildString {
                                        append("共 ${channel.accounts.size} 個啟用帳號")
                                        if (totalCredit > 0) append(" · 今日累計 +${if (totalCredit % 1.0 == 0.0) totalCredit.toLong() else totalCredit} 積分")
                                    }
                                } else {
                                    checkinDetailFor(singleLatest, showUser = channel.accounts.isEmpty())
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

                        // Inline account lines directly inside the same platform card:
                        // Username on the left, ONLY today's check-in earned credits (or status) on the right.
                        if (channel.accounts.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 48.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                channel.accounts.forEachIndexed { acctIdx, account ->
                                    if (acctIdx > 0) AppleInsetDivider(startIndent = 0.dp)
                                    val rec = account.latestRecord
                                    val acctOutcome = rec?.outcome?.trim()?.lowercase().orEmpty()
                                    val acctChecked = MagpieMessageLocalizer.isCheckinSucceeded(acctOutcome)
                                    val acctBusy = isChannelBusy || checkingInAccountKey == account.key
                                    val isDesktopCheckinErr = SignInFlowHelper.isDesktopEnvironmentError(rec?.msg)
                                    val earned = rec?.credit ?: 0.0
                                    val creditText = when {
                                        earned > 0 -> "+${if (earned % 1.0 == 0.0) earned.toLong() else earned} 積分"
                                        acctChecked -> "今日已簽"
                                        isDesktopCheckinErr -> "需桌面瀏覽器簽到"
                                        acctOutcome == "captcha" -> "需驗證碼"
                                        acctOutcome == "own-app" -> "限原 App"
                                        acctOutcome == "inactive" -> "暫無活動"
                                        acctOutcome == "ineligible" -> "不符合條件"
                                        acctOutcome.isNotBlank() -> MagpieMessageLocalizer.localizeCheckinOutcome(acctOutcome)
                                        else -> "待簽到"
                                    }
                                    val rightColor = when {
                                        acctChecked -> statusPalette.running.content
                                        isDesktopCheckinErr || acctOutcome in setOf("captcha", "own-app") -> statusPalette.warning.content
                                        acctOutcome.isNotBlank() && acctOutcome !in setOf("inactive", "ineligible") -> statusPalette.error.content
                                        else -> apple.secondaryLabel
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = !anyBusy) { onCheckinAccount(channel, account) }
                                            .padding(vertical = 7.dp, horizontal = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = L(account.displayName),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = apple.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (acctBusy) {
                                            MochiActivityIndicator(
                                                size = 13.dp,
                                                color = apple.blue,
                                            )
                                        } else {
                                            Text(
                                                text = L(creditText),
                                                style = MonoTabularStyle.copy(
                                                    fontSize = 12.5.sp,
                                                    fontWeight = if (acctChecked) FontWeight.SemiBold else FontWeight.Normal,
                                                ),
                                                color = rightColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (channel.disabledAccountCount > 0) {
                            Text(
                                text = L("提示：另有 ${channel.disabledAccountCount} 個帳號已停用，僅啟用中帳號會參與簽到（可至「平台 → 帳號管理」啟用）。"),
                                style = MaterialTheme.typography.labelSmall,
                                color = apple.tertiaryLabel,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            MochiButton(
                                onClick = { onCheckinOne(channel) },
                                enabled = !anyBusy,
                                style = if (allCheckedToday) MochiButtonStyle.Tonal else MochiButtonStyle.Filled,
                                minHeight = 40.dp,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                if (isChannelBusy) {
                                    MochiActivityIndicator(
                                        size = 15.dp,
                                        color = MochiLocalContentColor.current,
                                    )
                                    MochiText(L("簽到中…"))
                                } else {
                                    MochiLucideIcon(
                                        name = if (allCheckedToday) "circle-check" else "gift",
                                        size = 16.dp,
                                    )
                                    MochiText(
                                        L(
                                            when {
                                                isMulti && allCheckedToday -> "重新檢查全部帳號"
                                                isMulti -> "全部 ${channel.accounts.size} 個帳號立即簽到"
                                                allCheckedToday -> "重新檢查簽到"
                                                else -> "立即簽到領積分"
                                            },
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
