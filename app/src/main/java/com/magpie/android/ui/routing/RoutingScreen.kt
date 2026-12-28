package com.magpie.android.ui.routing

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Rule
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magpie.android.api.ModelRefDto
import com.magpie.android.api.RoutingDefaultsDto
import com.magpie.android.api.RoutingGroupDto
import com.magpie.android.api.RoutingRuleDto
import com.magpie.android.ui.common.AppleBadgePill
import com.magpie.android.ui.common.AppleConfirmDeleteDialog
import com.magpie.android.ui.common.AppleExpandChevron
import com.magpie.android.ui.common.AppleExpandSection
import com.magpie.android.ui.common.AppleGroupedCard
import com.magpie.android.ui.common.AppleGroupedListItem
import com.magpie.android.ui.common.AppleInsetDivider
import com.magpie.android.ui.common.AppleModalBottomSheet
import com.magpie.android.ui.common.AppleSectionHeader
import com.magpie.android.ui.common.AppleSegmentedControl
import com.magpie.android.ui.common.AppleSquircleIcon
import com.magpie.android.ui.common.AppleSwipeAction
import com.magpie.android.ui.common.AppleSwipeRevealRow
import com.magpie.android.ui.common.AppleSwitch
import com.magpie.android.ui.common.BrandIconTile
import com.magpie.android.ui.common.LocalFloatingNavBottomInset
import com.magpie.android.ui.common.MochiPullToRefreshLazyColumn
import com.magpie.android.ui.common.StoppedServiceCard
import com.magpie.android.ui.common.applePressFeedback
import com.magpie.android.ui.common.showImmediateSnackbar
import com.magpie.android.ui.theme.LocalApplePalette
import com.magpie.android.ui.theme.LocalMagpieStatusPalette
import com.magpie.android.ui.theme.MonoTabularStyle
import com.magpie.android.ui.common.L
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiFloatingActionButton
import ui.feice.mochi.basic.Text as MochiText
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon

@Composable
fun RoutingScreen(
    viewModel: RoutingViewModel,
    snackbarHostState: SnackbarHostState,
    onStartService: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val apple = LocalApplePalette.current
    val floatingBottomInset = LocalFloatingNavBottomInset.current
    val bottomSafeInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var editingGroup by remember { mutableStateOf<RoutingGroupDto?>(null) }
    var deleteGroupTarget by remember { mutableStateOf<RoutingGroupDto?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }
    var showHiddenAuto by remember { mutableStateOf(false) }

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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(apple.groupedBackground),
    ) {
        MochiPullToRefreshLazyColumn(
            isRefreshing = state.isLoading,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp + floatingBottomInset),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "routing_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MochiButton(
                        onClick = {
                            editingGroup = null
                            showEditor = true
                        },
                        style = MochiButtonStyle.ProminentGlass,
                        minHeight = 42.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        MochiLucideIcon("plus", size = 16.dp)
                        MochiText(L("新增路由組"))
                    }
                    Spacer(Modifier.weight(1f))
                    MochiButton(
                        onClick = {
                            viewModel.startAiGeneration()
                            showAiSheet = true
                        },
                        style = MochiButtonStyle.Text,
                        minHeight = 42.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        MochiLucideIcon("sparkles", size = 16.dp)
                        MochiText(L("自動建立路由組"))
                    }
                }
            }

            item(key = "auto_groups_toggle") {
                AppleGroupedCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppleSquircleIcon(
                            icon = Icons.Rounded.AutoMode,
                            backgroundColor = apple.teal,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(L("自動發現路由組"), style = MaterialTheme.typography.bodyLarge, color = apple.label)
                            Text(
                                text = L("多個平台提供同名模型時自動聚合；關閉後僅保留自建路由組"),
                                style = MaterialTheme.typography.labelMedium,
                                color = apple.secondaryLabel,
                            )
                        }
                        AppleSwitch(
                            checked = state.autoFoundEnabled,
                            onCheckedChange = viewModel::setAutoFoundEnabled,
                        )
                    }
                }
            }

            item(key = "routing_defaults_card") {
                RoutingDefaultsCard(
                    defaults = state.defaults,
                    busyLoad = state.busyLoad,
                    onUpdateDefaults = viewModel::updateRoutingDefaults,
                    onSetBusyLoad = viewModel::setBusyLoad,
                )
            }

            if (state.groups.isEmpty() && !state.isLoading) {
                item(key = "empty_routing") {
                    MochiEmptyState(
                        title = L("尚未建立路由組"),
                        message = L("將多個平台模型組合成智慧容災路由組，或點右上角「自動建立路由組」一鍵生成。"),
                        icon = { MochiLucideIcon("git-branch", size = 40.dp) },
                    )
                }
            } else {
                item(key = "routing_header") {
                    AppleSectionHeader("模型路由與自動容災（共 ${state.groups.size} 組）")
                }

                items(items = state.groups, key = { it.id }) { group ->
                    RoutingGroupCard(
                        group = group,
                        onToggle = { enabled -> viewModel.toggleGroup(group.id, enabled) },
                        onEdit = {
                            editingGroup = group
                            showEditor = true
                        },
                        onDelete = {
                            if (group.auto) {
                                viewModel.deleteGroup(group.id)
                            } else {
                                deleteGroupTarget = group
                            }
                        },
                    )
                }
            }

            if (state.hiddenAutoGroups.isNotEmpty()) {
                item(key = "hidden_auto_groups") {
                    AppleGroupedCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable { showHiddenAuto = !showHiddenAuto }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = L("已移除的自動路由組（${state.hiddenAutoGroups.size}）"),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = apple.secondaryLabel,
                            )
                            AppleExpandChevron(
                                expanded = showHiddenAuto,
                                tint = apple.secondaryLabel,
                            )
                        }
                        AppleExpandSection(expanded = showHiddenAuto) {
                            state.hiddenAutoGroups.forEach { hidden ->
                                AppleInsetDivider(startIndent = 16.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = L(hidden.name.ifBlank { hidden.id }),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = apple.label,
                                        )
                                        Text(
                                            text = L(hidden.ref.ifBlank { "auto/${hidden.id}" }),
                                            style = MonoTabularStyle,
                                            color = apple.secondaryLabel,
                                        )
                                    }
                                    TextButton(
                                        onClick = { viewModel.restoreAutoGroup(hidden.id) },
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp), tint = apple.blue)
                                        Spacer(Modifier.width(4.dp))
                                        Text(L("恢復"), color = apple.blue, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.groups.isNotEmpty()) {
            MochiFloatingActionButton(
                onClick = {
                    editingGroup = null
                    showEditor = true
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp + floatingBottomInset),
            ) {
                MochiLucideIcon(
                    name = "plus",
                    size = 24.dp,
                    contentDescription = L("新增路由組"),
                )
            }
        }
    }

    deleteGroupTarget?.let { target ->
        AppleConfirmDeleteDialog(
            title = "刪除路由組「${target.name.ifBlank { target.id }}」？",
            message = "刪除後使用 group/${target.id} 的客戶端將無法繼續透過此路由組調度請求。",
            confirmLabel = "刪除路由組",
            onConfirm = {
                viewModel.deleteGroup(target.id)
                deleteGroupTarget = null
            },
            onDismiss = { deleteGroupTarget = null },
        )
    }

    if (showEditor) {
        RoutingGroupEditorSheet(
            initial = editingGroup,
            availableModels = state.availableModels,
            bottomInset = bottomSafeInset,
            onReorder = viewModel::reorderMember,
            onDismiss = { showEditor = false },
            onSave = { id, name, strategy, members, fromId, firstToken, patience, sinkMode, effort, rules ->
                showEditor = false
                viewModel.saveGroup(
                    id = id,
                    name = name,
                    strategy = strategy,
                    members = members,
                    fromId = fromId,
                    firstToken = firstToken,
                    patience = patience,
                    sinkMode = sinkMode,
                    effort = effort,
                    rules = rules,
                )
            },
        )
    }

    if (showAiSheet) {
        AiRoutingSheet(
            isGenerating = state.isGeneratingAi,
            aiModel = state.aiModelUsed,
            created = state.aiCreatedGroups,
            availableModels = state.availableModels,
            errors = state.aiErrors,
            bottomInset = bottomSafeInset,
            onRetry = viewModel::startAiGeneration,
            onDismiss = { showAiSheet = false },
        )
    }
}

@Composable
private fun RoutingGroupCard(
    group: RoutingGroupDto,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val badgeColors = if (!group.disabled) statusPalette.lanActive else statusPalette.stopped
    val normalized = group.routing.lowercase()
    val strategyLabel = routingStrategyDisplayLabel(normalized)
    val strategyIcon = when (normalized) {
        "order" -> Icons.Rounded.FormatListNumbered
        "rotate" -> Icons.Rounded.Sync
        "fast" -> Icons.Rounded.Speed
        else -> Icons.Rounded.Shuffle
    }
    val strategyColor = when (normalized) {
        "order" -> apple.blue
        "rotate" -> apple.teal
        "fast" -> apple.green
        "usage", "drain", "pace" -> apple.orange
        else -> apple.indigo
    }

    AppleGroupedCard {
        AppleSwipeRevealRow(
            actions = listOf(
                AppleSwipeAction(
                    label = "編輯",
                    icon = Icons.Rounded.Edit,
                    containerColor = apple.blue,
                    onClick = onEdit,
                ),
                AppleSwipeAction(
                    label = if (group.auto) "隱藏" else "刪除",
                    icon = Icons.Rounded.DeleteOutline,
                    containerColor = apple.red,
                    onClick = onDelete,
                ),
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleSquircleIcon(
                    icon = strategyIcon,
                    backgroundColor = if (group.disabled) apple.tertiaryLabel else strategyColor,
                    size = 38.dp,
                    iconSize = 20.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = L(group.name.ifBlank { group.id }),
                            style = MaterialTheme.typography.titleMedium,
                            color = apple.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        AppleBadgePill(
                            text = strategyLabel,
                            contentColor = badgeColors.content,
                            containerColor = badgeColors.container,
                        )
                        if (group.auto) {
                            AppleBadgePill(
                                text = "自動",
                                contentColor = statusPalette.warning.content,
                                containerColor = statusPalette.warning.container,
                            )
                        }
                    }
                    val displayRef = group.ref.ifBlank { "group/${group.id}" }
                    Text(
                        text = L("$displayRef · ${group.members.size} 個成員模型"),
                        style = MonoTabularStyle,
                        color = apple.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                AppleSwitch(
                    checked = !group.disabled,
                    onCheckedChange = onToggle,
                )
            }

            if (group.members.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = apple.groupedBackground,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = L(group.members.take(3).joinToString(" → ") +
                            if (group.members.size > 3) " → …" else ""),
                        style = MonoTabularStyle,
                        color = apple.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
            val metaTags = buildList {
                if (group.firstToken > 0) add("首字 ${formatSecondsShort(group.firstToken)}")
                if (group.firstToken == -1) add("首字不逾時")
                if (group.patience > 0) add("排隊 ${formatSecondsShort(group.patience)}")
                if (group.effort.isNotBlank()) add("思考 ${effortLabel(group.effort)}")
                if (group.rules.isNotEmpty()) add("${group.rules.size} 條分流規則")
            }
            if (metaTags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    metaTags.forEach { tag ->
                        AppleBadgePill(
                            text = tag,
                            contentColor = apple.secondaryLabel,
                            containerColor = if (apple.isDark) apple.tertiaryFill else apple.groupedBackground,
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun AiRoutingSheet(
    isGenerating: Boolean,
    aiModel: String?,
    created: List<AiRoutingProposal>,
    availableModels: List<ModelRefDto>,
    errors: List<String>,
    bottomInset: Dp,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val apple = LocalApplePalette.current

    AppleModalBottomSheet(
        onDismissRequest = onDismiss,
        partialVisibleFraction = 0.6f,
        containerColor = apple.groupedBackground,
        bottomInset = bottomInset,
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            item(key = "ai_title") {
                Text(
                    text = L("自動建立路由組"),
                    style = MaterialTheme.typography.titleLarge,
                    color = apple.label,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            if (isGenerating) {
                item(key = "ai_progress") {
                    AppleGroupedCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MochiActivityIndicator(
                                size = 18.dp,
                                color = apple.blue,
                            )
                            Text(
                                text = L("正在分析帳號與額度"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = apple.label,
                            )
                        }
                    }
                }
            } else if (created.isNotEmpty()) {
                item(key = "ai_created_title") {
                    AppleSectionHeader(
                        if (aiModel.isNullOrBlank()) {
                            "已建立"
                        } else {
                            "已建立（$aiModel）"
                        },
                    )
                }
                itemsIndexed(created, key = { _, proposal -> "ai-created-${proposal.id}" }) { index, proposal ->
                    AppleGroupedListItem(
                        isFirst = index == 0,
                        isLast = index == created.lastIndex,
                        dividerStartIndent = 16.dp,
                    ) {
                        val providerId = proposal.id.removePrefix("ai-").ifBlank {
                            proposal.members.firstOrNull().orEmpty().substringBefore('/')
                        }
                        val matchedModel = availableModels.firstOrNull {
                            it.provider.equals(providerId, ignoreCase = true) ||
                                it.id.substringBefore('/').equals(providerId, ignoreCase = true)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BrandIconTile(
                                iconHint = matchedModel?.icon?.ifBlank { providerId } ?: providerId,
                                idHint = providerId,
                                displayName = matchedModel?.providerName?.ifBlank { proposal.name } ?: proposal.name,
                                fallbackColor = apple.blue,
                                size = 30.dp,
                                iconPadding = 4.dp,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = L(proposal.name),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = apple.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = L(proposal.members.joinToString(" → ")),
                                    style = MonoTabularStyle,
                                    color = apple.secondaryLabel,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            if (errors.isNotEmpty()) {
                item(key = "ai_errors") {
                    AppleGroupedCard {
                        Text(
                            text = L(errors.joinToString("\n")),
                            style = MaterialTheme.typography.bodyMedium,
                            color = apple.label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    }
                }
            }

            if (!isGenerating) {
                item(key = "ai_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (created.isNotEmpty()) {
                            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(
                                    text = L("確認"),
                                    color = apple.blue,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        } else {
                            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(L("關閉"), color = apple.blue, style = MaterialTheme.typography.bodyMedium)
                            }
                            TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(L("再試一次"), color = apple.blue, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoutingGroupEditorSheet(
    initial: RoutingGroupDto?,
    availableModels: List<ModelRefDto>,
    bottomInset: Dp,
    onReorder: (List<String>, Int, Int) -> List<String>,
    onDismiss: () -> Unit,
    onSave: (
        id: String,
        name: String,
        strategy: String,
        members: List<String>,
        fromId: String?,
        firstToken: Int,
        patience: Int,
        sinkMode: String,
        effort: String,
        rules: List<RoutingRuleDto>,
    ) -> Unit,
) {
    val apple = LocalApplePalette.current
    val view = LocalView.current
    val hairline = if (apple.isDark) BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)) else null
    var groupId by remember(initial) { mutableStateOf(initial?.id.orEmpty()) }
    var groupName by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    val strategies = remember {
        listOf(
            "order" to "順序",
            "smart" to "智慧",
            "rotate" to "輪詢",
            "usage" to "餘額優先",
            "drain" to "榨乾再切",
            "pace" to "到期先用",
            "fast" to "速度優先",
            "weight" to "按權重",
            "cheap" to "低價優先",
            "free" to "免費優先",
        )
    }
    var strategy by remember(initial) {
        mutableStateOf(
            when (initial?.routing?.lowercase()) {
                null -> "order"
                "" -> "smart"
                else -> initial.routing.lowercase()
            },
        )
    }
    var selectedMembers by remember(initial) { mutableStateOf(initial?.members.orEmpty()) }
    var manualModelInput by remember { mutableStateOf("") }
    var firstToken by remember(initial) { mutableStateOf(initial?.firstToken ?: 0) }
    var patience by remember(initial) { mutableStateOf(initial?.patience ?: 0) }
    var sinkMode by remember(initial) {
        mutableStateOf(
            when {
                initial?.sink == true -> "sink"
                initial?.noSink == true -> "nosink"
                else -> "def"
            },
        )
    }
    var effort by remember(initial) { mutableStateOf(initial?.effort.orEmpty()) }
    var rules by remember(initial) { mutableStateOf(initial?.rules.orEmpty()) }
    var showAdvancedSection by remember(initial) {
        mutableStateOf(
            (initial?.firstToken ?: 0) != 0 ||
                (initial?.patience ?: 0) != 0 ||
                initial?.sink == true ||
                initial?.noSink == true ||
                !initial?.effort.isNullOrBlank(),
        )
    }
    var showRulesSection by remember(initial) { mutableStateOf(initial?.rules?.isNotEmpty() == true) }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    AppleModalBottomSheet(
        onDismissRequest = onDismiss,
        bottomInset = bottomInset,
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            item(key = "editor_title") {
                Text(
                    text = L(if (initial == null) "新增路由組" else "編輯路由組"),
                    style = MaterialTheme.typography.titleLarge,
                    color = apple.label,
                )
            }
            item(key = "editor_group_id") {
                OutlinedTextField(
                    value = groupId,
                    onValueChange = { groupId = it },
                    label = { Text(L("路由組 ID（呼叫時用 group/<ID>）")) },
                    singleLine = true,
                    textStyle = MonoTabularStyle,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "editor_group_name") {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text(L("顯示名稱")) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "editor_strategy_label") {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = L("容災與調度策略"),
                        style = MaterialTheme.typography.labelMedium,
                        color = apple.secondaryLabel,
                    )
                    Text(
                        text = L(routingStrategyDescription(strategy)),
                        style = MaterialTheme.typography.labelSmall,
                        color = apple.tertiaryLabel,
                    )
                }
            }
            item(key = "editor_strategy") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    strategies.forEach { (id, label) ->
                        RoutingMatteChip(
                            label = label,
                            selected = strategy == id,
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                strategy = id
                            },
                        )
                    }
                }
            }

            item(key = "editor_advanced_tuning") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (apple.isDark) apple.tertiaryFill else apple.groupedBackground,
                    border = hairline,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAdvancedSection = !showAdvancedSection }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = apple.secondaryLabel,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = L("防卡頓秒切與限流調度"),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = apple.label,
                                )
                                val summary = buildList {
                                    if (firstToken > 0) add("首字 ${formatSecondsShort(firstToken)}")
                                    else if (firstToken == -1) add("首字等待")
                                    if (patience > 0) add("排隊 ${formatSecondsShort(patience)}")
                                    else if (patience == -1) add("不排隊")
                                    if (sinkMode == "sink") add("限流沉底")
                                    else if (sinkMode == "nosink") add("保持順位")
                                }.joinToString(" · ").ifBlank { "跟隨全域預設" }
                                Text(
                                    text = L(summary),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = apple.secondaryLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            AppleExpandChevron(expanded = showAdvancedSection, tint = apple.secondaryLabel)
                        }
                        AppleExpandSection(expanded = showAdvancedSection) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AppleInsetDivider(startIndent = 0.dp)
                                Text(L("首字逾時自動秒切"), style = MaterialTheme.typography.labelMedium, color = apple.secondaryLabel)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(0 to "跟隨預設", -1 to "等待", 15 to "15 秒", 30 to "30 秒", 60 to "1 分鐘", 120 to "2 分鐘").forEach { (sec, label) ->
                                        RoutingMatteChip(label = label, selected = firstToken == sec) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            firstToken = sec
                                        }
                                    }
                                }

                                Text(L("全員忙碌時排隊等待"), style = MaterialTheme.typography.labelMedium, color = apple.secondaryLabel)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(0 to "跟隨預設", -1 to "不排隊", 60 to "1 分鐘", 120 to "2 分鐘", 240 to "4 分鐘").forEach { (sec, label) ->
                                        RoutingMatteChip(label = label, selected = patience == sec) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            patience = sec
                                        }
                                    }
                                }

                                Text(L("觸發限流處理方式"), style = MaterialTheme.typography.labelMedium, color = apple.secondaryLabel)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf("def" to "跟隨預設", "nosink" to "保持順位", "sink" to "自動沉底").forEach { (mode, label) ->
                                        RoutingMatteChip(label = label, selected = sinkMode == mode) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            sinkMode = mode
                                        }
                                    }
                                }
                                Text(
                                    text = L("提示：固定思考強度（低／中／高／最大）可在下方「條件分流規則」針對指定模型單獨覆寫。"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = apple.tertiaryLabel,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "editor_conditional_rules") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (apple.isDark) apple.tertiaryFill else apple.groupedBackground,
                    border = hairline,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showRulesSection = !showRulesSection }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Rule,
                                contentDescription = null,
                                tint = apple.secondaryLabel,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = L("條件自動分流規則（${rules.size}）"),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = apple.label,
                                )
                                Text(
                                    text = L(if (rules.isEmpty()) "依圖片、長上下文、高思考或壓縮請求自動路由至指定成員" else "命中第一條規則即優先派發給對應模型"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = apple.secondaryLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            AppleExpandChevron(expanded = showRulesSection, tint = apple.secondaryLabel)
                        }
                        AppleExpandSection(expanded = showRulesSection) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AppleInsetDivider(startIndent = 0.dp)
                                rules.forEachIndexed { idx, rule ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (apple.isDark) apple.elevatedSurface else apple.cardSurface,
                                        border = hairline,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = L(formatRuleConditionSummary(rule)),
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = apple.label,
                                                )
                                                Text(
                                                    text = L(buildString {
                                                        append("→ ${rule.use}")
                                                        if (rule.useEffort.isNotBlank()) append(" · 思考 ${effortLabel(rule.useEffort)}")
                                                    }),
                                                    style = MonoTabularStyle,
                                                    color = apple.secondaryLabel,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            IconButton(
                                                onClick = { rules = rules.filterIndexed { i, _ -> i != idx } },
                                                modifier = Modifier.size(36.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = L("移除規則"),
                                                    tint = apple.red,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                Button(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        showAddRuleDialog = true
                                    },
                                    enabled = selectedMembers.isNotEmpty(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp),
                                    shape = RoundedCornerShape(999.dp),
                                    border = hairline,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (apple.isDark) apple.elevatedSurface else apple.cardSurface,
                                        contentColor = apple.label,
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = L(if (selectedMembers.isEmpty()) "請先在下方選擇成員模型" else "新增條件分流規則"),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (selectedMembers.isNotEmpty()) {
                item(key = "editor_members_label") {
                    Text(
                        text = L("已選成員（依優先序容災切換）"),
                        style = MaterialTheme.typography.labelMedium,
                        color = apple.secondaryLabel,
                    )
                }
                itemsIndexed(selectedMembers, key = { _, member -> "member:$member" }) { index, member ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = apple.groupedBackground,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val providerId = member.substringBefore('/').trim()
                            val provider = availableModels.firstOrNull {
                                it.provider.equals(providerId, ignoreCase = true) ||
                                    it.id.substringBefore('/').equals(providerId, ignoreCase = true)
                            }
                            BrandIconTile(
                                iconHint = provider?.icon?.ifBlank { providerId } ?: providerId,
                                idHint = providerId,
                                displayName = provider?.providerName?.ifBlank { providerId } ?: providerId,
                                fallbackColor = apple.blue,
                                size = 24.dp,
                                iconPadding = 3.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${index + 1}. $member",
                                style = MonoTabularStyle,
                                color = apple.label,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = { selectedMembers = onReorder(selectedMembers, index, index - 1) },
                                enabled = index > 0,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = L("上移"))
                            }
                            IconButton(
                                onClick = { selectedMembers = onReorder(selectedMembers, index, index + 1) },
                                enabled = index < selectedMembers.lastIndex,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = L("下移"))
                            }
                            IconButton(
                                onClick = { selectedMembers = selectedMembers - member },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = L("移除"),
                                    tint = apple.red,
                                )
                            }
                        }
                    }
                }
            }

            if (availableModels.isNotEmpty()) {
                item(key = "editor_models_label") {
                    Text(
                        text = L("點擊加入可用模型"),
                        style = MaterialTheme.typography.labelMedium,
                        color = apple.secondaryLabel,
                    )
                }
                items(availableModels, key = { "model:${it.id}" }) { model ->
                    val picked = selectedMembers.any {
                        it.substringBeforeLast('#', it) == model.id
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (picked) {
                            apple.blue.copy(alpha = 0.12f)
                        } else {
                            apple.groupedBackground
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedMembers = if (picked) {
                                    selectedMembers.filterNot {
                                        it.substringBeforeLast('#', it) == model.id
                                    }
                                } else {
                                    selectedMembers + model.id
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val providerId = model.provider.ifBlank { model.id.substringBefore('/') }
                            BrandIconTile(
                                iconHint = model.icon.ifBlank { providerId },
                                idHint = providerId,
                                displayName = model.providerName.ifBlank { providerId },
                                fallbackColor = apple.blue,
                                size = 28.dp,
                                iconPadding = 4.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = L(model.id),
                                    style = MonoTabularStyle,
                                    color = if (picked) apple.blue else apple.label,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val providerLabel = model.providerName.ifBlank { providerId }
                                if (providerLabel.isNotBlank()) {
                                    Text(
                                        text = L(providerLabel),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = apple.secondaryLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (picked) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = L("已選擇"),
                                    tint = apple.blue,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "editor_manual_model") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = manualModelInput,
                            onValueChange = { manualModelInput = it },
                            label = { Text(L("手動輸入模型 ID（如 claude/sonnet）")) },
                            singleLine = true,
                            textStyle = MonoTabularStyle,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        val addModelInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = {
                                val trimmed = manualModelInput.trim()
                                if (trimmed.isNotEmpty() && trimmed !in selectedMembers) {
                                    selectedMembers = selectedMembers + trimmed
                                    manualModelInput = ""
                                }
                            },
                            interactionSource = addModelInteraction,
                            modifier = Modifier
                                .height(50.dp)
                                .applePressFeedback(addModelInteraction, cornerRadius = 14.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = apple.blue,
                                contentColor = Color.White,
                            ),
                        ) {
                            Text(L("加入"), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item(key = "editor_save") {
                val saveInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        val validRules = rules.mapNotNull { rule ->
                            if (rule.use !in selectedMembers) return@mapNotNull null
                            rule.copy(more = rule.more.filter { it in selectedMembers })
                        }
                        onSave(
                            groupId,
                            groupName,
                            strategy,
                            selectedMembers,
                            initial?.id,
                            firstToken,
                            patience,
                            sinkMode,
                            effort,
                            validRules,
                        )
                    },
                    enabled = groupId.isNotBlank() && selectedMembers.isNotEmpty(),
                    interactionSource = saveInteraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .applePressFeedback(saveInteraction, cornerRadius = 999.dp),
                    shape = RoundedCornerShape(999.dp),
                    border = hairline,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (apple.isDark) apple.elevatedSurface else apple.blue,
                        contentColor = if (apple.isDark) apple.label else Color.White,
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                ) {
                    Text(L("儲存路由組"), fontWeight = FontWeight.SemiBold)
                }
            }
            item(key = "editor_bottom_spacer") {
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showAddRuleDialog && selectedMembers.isNotEmpty()) {
        AddRoutingRuleDialog(
            members = selectedMembers,
            onAdd = { newRule ->
                rules = rules + newRule
                showAddRuleDialog = false
            },
            onDismiss = { showAddRuleDialog = false },
        )
    }
}

@Composable
private fun RoutingDefaultsCard(
    defaults: RoutingDefaultsDto,
    busyLoad: Int,
    onUpdateDefaults: (firstToken: Int, patience: Int, sink: Boolean) -> Unit,
    onSetBusyLoad: (Int) -> Unit,
) {
    val apple = LocalApplePalette.current
    val view = LocalView.current
    var expanded by remember { mutableStateOf(false) }

    val firstLabel = if (defaults.firstToken > 0) formatSecondsShort(defaults.firstToken) else "等待"
    val patienceLabel = when (defaults.patience) {
        -1 -> "關閉"
        0 -> "1 分鐘"
        else -> formatSecondsShort(defaults.patience)
    }
    val busyLabel = if (busyLoad > 0) "${busyLoad}%" else "關閉"

    AppleGroupedCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSquircleIcon(
                icon = Icons.Rounded.Bolt,
                backgroundColor = apple.orange,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(L("防卡頓秒切與全域調度預設"), style = MaterialTheme.typography.bodyLarge, color = apple.label)
                Text(
                    text = L("首字逾時 $firstLabel · 忙碌排隊 $patienceLabel · 繁忙後置 $busyLabel"),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = apple.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AppleExpandChevron(expanded = expanded, tint = apple.secondaryLabel)
        }

        AppleExpandSection(expanded = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleInsetDivider(startIndent = 0.dp)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = L("首字逾時自動秒切（所有路由組預設）"),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = apple.label,
                    )
                    Text(
                        text = L("上游超過設定時間仍未輸出第一個字，不等假死直接切下一個成員重試"),
                        style = MaterialTheme.typography.labelSmall,
                        color = apple.secondaryLabel,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(0 to "等待不切", 15 to "15 秒", 30 to "30 秒", 60 to "1 分鐘", 120 to "2 分鐘").forEach { (sec, label) ->
                            RoutingMatteChip(label = label, selected = defaults.firstToken == sec) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onUpdateDefaults(sec, defaults.patience, defaults.sink)
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = L("全員忙碌時排隊等待（不直接拋 429）"),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = apple.label,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val normalizedPatience = if (defaults.patience == 60) 0 else defaults.patience
                        listOf(-1 to "關閉", 0 to "1 分鐘", 120 to "2 分鐘", 240 to "4 分鐘").forEach { (sec, label) ->
                            RoutingMatteChip(label = label, selected = normalizedPatience == sec) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onUpdateDefaults(defaults.firstToken, sec, defaults.sink)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = L("觸發限流自動沉底"),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = apple.label,
                        )
                        Text(
                            text = L("成員遇到 429 限流時自動暫放隊尾，優先用其他正常成員"),
                            style = MaterialTheme.typography.labelSmall,
                            color = apple.secondaryLabel,
                        )
                    }
                    AppleSwitch(
                        checked = defaults.sink,
                        onCheckedChange = { sinkOn ->
                            onUpdateDefaults(defaults.firstToken, defaults.patience, sinkOn)
                        },
                    )
                }

                AppleInsetDivider(startIndent = 0.dp)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = L("繁忙模型自動後置（Busy Load）"),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = apple.label,
                    )
                    Text(
                        text = L("上游模型即時負載高於門檻時自動往後排，優先挑空閒通道"),
                        style = MaterialTheme.typography.labelSmall,
                        color = apple.secondaryLabel,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(0 to "關閉", 50 to "50%", 70 to "70%", 80 to "80%", 90 to "90%").forEach { (pct, label) ->
                            RoutingMatteChip(label = label, selected = busyLoad == pct) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSetBusyLoad(pct)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddRoutingRuleDialog(
    members: List<String>,
    onAdd: (RoutingRuleDto) -> Unit,
    onDismiss: () -> Unit,
) {
    val apple = LocalApplePalette.current
    var conditionType by remember { mutableStateOf("images") } // images, tokens, effort, compact
    var tokenThreshold by remember { mutableStateOf(64_000) }
    var reqEffort by remember { mutableStateOf("high") }
    var targetMember by remember(members) { mutableStateOf(members.first()) }
    var targetUseEffort by remember { mutableStateOf("") }

    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = L("新增條件分流規則"),
        actions = persistentListOf(
            MochiDialogAction(L("取消"), MochiDialogActionRole.Cancel),
            MochiDialogAction(L("加入規則"), MochiDialogActionRole.Primary) {
                val rule = when (conditionType) {
                    "images" -> RoutingRuleDto(use = targetMember, images = true, useEffort = targetUseEffort)
                    "tokens" -> RoutingRuleDto(use = targetMember, tokens = tokenThreshold, useEffort = targetUseEffort)
                    "effort" -> RoutingRuleDto(use = targetMember, effort = reqEffort, useEffort = targetUseEffort)
                    "compact" -> RoutingRuleDto(use = targetMember, compact = true, useEffort = targetUseEffort)
                    else -> RoutingRuleDto(use = targetMember)
                }
                onAdd(rule)
            },
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(L("觸發條件"), style = MaterialTheme.typography.labelMedium, color = apple.secondaryLabel)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "images" to "含圖片",
                    "tokens" to "長上下文",
                    "effort" to "高思考請求",
                    "compact" to "對話壓縮",
                ).forEach { (type, label) ->
                    RoutingMatteChip(label = label, selected = conditionType == type) {
                        conditionType = type
                    }
                }
            }

            if (conditionType == "tokens") {
                Text(L("上下文長度門檻"), style = MaterialTheme.typography.labelMedium, color = apple.secondaryLabel)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(32_000 to "32K", 64_000 to "64K", 128_000 to "128K", 200_000 to "200K").forEach { (tok, label) ->
                        RoutingMatteChip(label = "≥ $label", selected = tokenThreshold == tok) {
                            tokenThreshold = tok
                        }
                    }
                }
            }

            if (conditionType == "effort") {
                Text(L("請求至少要求此思考等級"), style = MaterialTheme.typography.labelMedium, color = apple.secondaryLabel)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("on" to "開啟", "medium" to "中", "high" to "高", "xhigh" to "超高", "max" to "最大").forEach { (lv, label) ->
                        RoutingMatteChip(label = label, selected = reqEffort == lv) {
                            reqEffort = lv
                        }
                    }
                }
            }

            Text(L("優先派發給成員"), style = MaterialTheme.typography.labelMedium, color = apple.secondaryLabel)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                members.forEach { m ->
                    RoutingMatteChip(
                        label = m.substringAfter('/').ifBlank { m },
                        selected = targetMember == m,
                    ) {
                        targetMember = m
                    }
                }
            }

            Text(L("覆寫思考強度（選填）"), style = MaterialTheme.typography.labelMedium, color = apple.secondaryLabel)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("" to "不覆寫", "low" to "低", "medium" to "中", "high" to "高", "max" to "最大").forEach { (lv, label) ->
                    RoutingMatteChip(label = label, selected = targetUseEffort == lv) {
                        targetUseEffort = lv
                    }
                }
            }
        }
    }
}

@Composable
private fun RoutingMatteChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    MochiChip(
        label = L(label),
        selected = selected,
        onClick = onClick,
    )
}

private fun routingStrategyDisplayLabel(normalized: String): String = when (normalized) {
    "order" -> "順序"
    "rotate" -> "輪詢"
    "", "smart" -> "智慧"
    "usage" -> "餘額優先"
    "drain" -> "榨乾再切"
    "pace" -> "到期先用"
    "fast" -> "速度優先"
    "weight" -> "按權重"
    "cheap" -> "低價優先"
    "free" -> "免費優先"
    "expiring" -> "免費到期"
    "fit" -> "小窗優先"
    else -> normalized
}

private fun routingStrategyDescription(normalized: String): String = when (normalized) {
    "order" -> "永遠優先第一位，失敗或觸頂才依序容災切下一個"
    "rotate" -> "每次請求依序輪流派發到下一個成員"
    "", "smart" -> "智慧挑最快重置或最有餘裕的成員，失敗自動退避"
    "usage" -> "優先派發給剩餘額度比例最高的帳號／模型"
    "drain" -> "集中用完目前成員再切下一個，適合榨乾單號配額"
    "pace" -> "優先消化即將重置或到期的週期額度"
    "fast" -> "依據近期實測首字與輸出速度，優先走最快通道"
    "weight" -> "依各成員權重比例分攤流量"
    "cheap" -> "優先走單價最低的可用模型"
    "free" -> "優先消耗免費額度模型，用完再走付費成員"
    else -> "自訂路由組調度策略"
}

private fun formatSecondsShort(seconds: Int): String = when {
    seconds <= 0 -> "關閉"
    seconds % 60 == 0 -> "${seconds / 60} 分鐘"
    else -> "${seconds} 秒"
}

private fun effortLabel(effort: String): String = when (effort.lowercase()) {
    "off" -> "關"
    "low" -> "低"
    "medium" -> "中"
    "high" -> "高"
    "xhigh" -> "超高"
    "max" -> "最大"
    "on" -> "開"
    else -> effort
}

private fun formatRuleConditionSummary(rule: RoutingRuleDto): String = buildList {
    if (rule.images) add("含圖片請求")
    if (rule.compact) add("對話壓縮摘要")
    if (rule.tokens > 0) {
        val label = if (rule.tokens >= 1000) "${rule.tokens / 1000}K" else "${rule.tokens}"
        add("上下文 ≥ $label tokens")
    }
    if (rule.effort.isNotBlank()) add("要求思考 ≥ ${effortLabel(rule.effort)}")
    if (rule.intent.isNotBlank()) add("意圖：${rule.intent}")
    if (rule.agents.isNotEmpty()) add("限定客戶端：${rule.agents.joinToString(",")}")
}.joinToString(" + ").ifBlank { "預設條件" }
