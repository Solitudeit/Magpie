package com.magpie.android.ui.models

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magpie.android.api.ProviderItemDto
import com.magpie.android.api.ProviderModelDto
import com.magpie.android.ui.common.AppleBadgePill
import com.magpie.android.ui.common.AppleCopyIconButton
import com.magpie.android.ui.common.AppleDesignTokens
import com.magpie.android.ui.common.AppleExpandChevron
import com.magpie.android.ui.common.AppleExpandSection
import com.magpie.android.ui.common.AppleGroupedCard
import com.magpie.android.ui.common.AppleInsetDivider
import com.magpie.android.ui.common.AppleMotionSpecs
import com.magpie.android.ui.common.AppleScrollEdgeFade
import com.magpie.android.ui.common.AppleSearchBar
import com.magpie.android.ui.common.AppleSectionHeader
import com.magpie.android.ui.common.AppleSegmentedControl
import com.magpie.android.ui.common.AppleSquircleIcon
import com.magpie.android.ui.common.AppleSwipeAction
import com.magpie.android.ui.common.AppleSwipeRevealRow
import com.magpie.android.ui.common.AppleSwitch
import com.magpie.android.ui.common.BrandIconTile
import com.magpie.android.ui.common.LocalFloatingNavBottomInset
import com.magpie.android.ui.common.MochiModalSheet
import com.magpie.android.ui.common.MochiPullToRefreshLazyColumn
import com.magpie.android.ui.common.StoppedServiceCard
import com.magpie.android.ui.common.appleTactilePress
import com.magpie.android.ui.common.rememberReducedMotion
import com.magpie.android.ui.common.showImmediateSnackbar
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.Text as MochiText
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.theme.LocalContentColor as MochiLocalContentColor
import com.magpie.android.ui.theme.LocalApplePalette
import com.magpie.android.ui.theme.LocalMagpieStatusPalette
import com.magpie.android.ui.theme.MonoTabularStyle
import kotlinx.coroutines.launch
import com.magpie.android.ui.common.L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ModelsScreen(
    viewModel: ModelsViewModel,
    snackbarHostState: SnackbarHostState,
    onStartService: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val floatingBottomInset = LocalFloatingNavBottomInset.current
    val reducedMotion = rememberReducedMotion()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedSegment by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedProviderId by remember { mutableStateOf<String?>(null) }
    var expandedProviderIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var collapsedOverrideIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val modelsListState = rememberLazyListState()
    var addModelTarget by remember { mutableStateOf<ProviderItemDto?>(null) }

    LaunchedEffect(searchQuery, selectedProviderId) {
        collapsedOverrideIds = emptySet()
    }
    var editAliasTarget by remember { mutableStateOf<Pair<ProviderItemDto, ProviderModelDto>?>(null) }
    var editReasoningTarget by remember { mutableStateOf<Pair<ProviderItemDto, ProviderModelDto>?>(null) }
    var showGatewayPreviewSheet by remember { mutableStateOf(false) }
    var newRuleInput by remember { mutableStateOf("") }

    fun copyModelId(modelId: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Model ID", modelId))
        scope.launch { snackbarHostState.showSnackbar("已複製模型 ID：$modelId") }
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

    val query = searchQuery.trim().lowercase()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(apple.groupedBackground)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppleSegmentedControl(
                options = listOf(
                    "對話模型 (${state.visibleModelCount})",
                    "停用規則 (${state.disabledRules.size})",
                ),
                selectedIndex = selectedSegment,
                onSelect = { selectedSegment = it },
                modifier = Modifier.weight(1f),
            )
            MochiBarGroup {
                MochiBarGroupItem(
                    onClick = {
                        viewModel.loadGatewayModelsPreview(includeAllKinds = false)
                        showGatewayPreviewSheet = true
                    },
                ) {
                    MochiLucideIcon(
                        name = "eye",
                        size = 19.dp,
                        contentDescription = L("查看 /v1/models 實際輸出"),
                    )
                }
                MochiBarGroupItem(
                    onClick = { viewModel.refresh() },
                ) {
                    MochiLucideIcon(
                        name = "refresh-cw",
                        size = 18.dp,
                        contentDescription = L("重新整理模型"),
                    )
                }
            }
        }

        if (selectedSegment == 0) {
            AppleSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "搜尋模型 ID 或平台",
            )

            if (state.providers.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    flingBehavior = MochiScrollDefaults.flingBehavior(),
                ) {
                    item(key = "filter_all") {
                        ProviderFilterPill(
                            label = "全部 (${state.providers.size})",
                            iconHint = null,
                            idHint = null,
                            selected = selectedProviderId == null,
                            onClick = { selectedProviderId = null },
                        )
                    }
                    items(items = state.providers, key = { it.id }) { provider ->
                        val count = if (state.showNonChatModels) {
                            provider.models.size
                        } else {
                            provider.models.count { !ModelsViewModel.isNonChatModel(it) }
                        }
                        ProviderFilterPill(
                            label = "${provider.name.ifBlank { provider.id }} ($count)",
                            iconHint = provider.icon,
                            idHint = provider.preset.ifBlank { provider.id },
                            selected = selectedProviderId == provider.id,
                            onClick = {
                                selectedProviderId = if (selectedProviderId == provider.id) null else provider.id
                            },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = L("已啟用 ${state.enabledModelCount} / ${state.visibleModelCount} · 已停用 ${state.disabledModelCount}"),
                    style = MaterialTheme.typography.labelSmall,
                    color = apple.secondaryLabel,
                    modifier = Modifier.weight(1f),
                )
                if (state.unconfiguredReasoningCount > 0) {
                    TextButton(
                        onClick = { viewModel.batchAutoMatchOfficialReasoning(selectedProviderId) },
                        enabled = !state.isBatchMatchingReasoning,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.heightIn(min = 32.dp),
                    ) {
                        if (state.isBatchMatchingReasoning) {
                            MochiActivityIndicator(
                                size = 13.dp,
                                color = apple.blue,
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(L("批次補齊中…"), style = MaterialTheme.typography.labelSmall, color = apple.blue)
                        } else {
                            Text(
                                text = L("一鍵補齊思考 (${state.unconfiguredReasoningCount})"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = apple.blue,
                            )
                        }
                    }
                }
            }
            if (state.hiddenNonChatCount > 0) {
                Text(
                    text = L("另預設過濾 ${state.hiddenNonChatCount} 個生圖／非對話模型（需要時可至設定 → 進階閘道設定開啟）"),
                    style = MaterialTheme.typography.labelSmall,
                    color = apple.secondaryLabel,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            val filteredProviders = state.providers
                .filter { selectedProviderId == null || it.id == selectedProviderId }
                .mapNotNull { provider ->
                    val baseModels = if (state.showNonChatModels) {
                        provider.models
                    } else {
                        provider.models.filterNot { ModelsViewModel.isNonChatModel(it) }
                    }
                    val providerMatches = query.isEmpty() ||
                        provider.name.lowercase().contains(query) ||
                        provider.id.lowercase().contains(query)
                    val models = if (providerMatches) {
                        baseModels
                    } else {
                        baseModels.filter { m ->
                            val alias = state.aliasFor(provider.id, m.id).orEmpty().lowercase()
                            m.id.lowercase().contains(query) ||
                                m.name.lowercase().contains(query) ||
                                alias.contains(query)
                        }
                    }
                    if (models.isEmpty() && query.isNotEmpty()) null else provider to models
                }

            val hasActiveFilter = query.isNotEmpty() || selectedProviderId != null
            val sectionMetas = filteredProviders.map { (provider, models) ->
                ModelsSectionLayout.SectionMeta(
                    providerId = provider.id,
                    modelCount = models.size,
                    expanded = ModelsSectionLayout.isExpanded(
                        providerId = provider.id,
                        hasActiveFilter = hasActiveFilter,
                        expandedIds = expandedProviderIds,
                        collapsedOverrideIds = collapsedOverrideIds,
                    ),
                )
            }
            val headerIndices = ModelsSectionLayout.computeHeaderIndices(sectionMetas)
            val itemFadeInSpec = AppleMotionSpecs.fadeInSpec(reducedMotion)
            val itemPlacementSpec = AppleMotionSpecs.placementSpring(reducedMotion)
            val itemFadeOutSpec = AppleMotionSpecs.fadeOutSpec(reducedMotion)

            MochiPullToRefreshLazyColumn(
                isRefreshing = state.isLoading,
                onRefresh = { viewModel.refresh() },
                listState = modelsListState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 0.dp, bottom = 28.dp + floatingBottomInset),
            ) {
                if (filteredProviders.isEmpty() && !state.isLoading) {
                    item(key = "empty_models") {
                        MochiEmptyState(
                            title = L(if (state.providers.isEmpty()) "尚未接入任何平台模型" else "找不到符合的模型"),
                            message = L(if (state.providers.isEmpty()) {
                                "先到「平台」分頁登入 OAuth 訂閱或填入 API Key，這裡會自動列出所有可調度模型並供你一鍵開關。"
                            } else {
                                "請調整搜尋關鍵字或切換平台篩選條件。"
                            }),
                            icon = { MochiLucideIcon("layers", size = 42.dp) },
                        )
                    }
                } else {
                    filteredProviders.forEach { (provider, models) ->
                        val isExpanded = ModelsSectionLayout.isExpanded(
                            providerId = provider.id,
                            hasActiveFilter = hasActiveFilter,
                            expandedIds = expandedProviderIds,
                            collapsedOverrideIds = collapsedOverrideIds,
                        )
                        val headerIndex = headerIndices[provider.id] ?: 0
                        val headerKey = ModelsSectionLayout.headerKey(provider.id)
                        val onToggleExpand: () -> Unit = {
                            val wasExpanded = isExpanded
                            val (nextExpanded, nextCollapsed) = ModelsSectionLayout.toggleExpanded(
                                providerId = provider.id,
                                hasActiveFilter = hasActiveFilter,
                                expandedIds = expandedProviderIds,
                                collapsedOverrideIds = collapsedOverrideIds,
                            )
                            expandedProviderIds = nextExpanded
                            collapsedOverrideIds = nextCollapsed
                            if (wasExpanded && ModelsSectionLayout.shouldScrollToHeaderOnCollapse(
                                    headerIndex = headerIndex,
                                    firstVisibleItemIndex = modelsListState.firstVisibleItemIndex,
                                    firstVisibleItemScrollOffset = modelsListState.firstVisibleItemScrollOffset,
                                )
                            ) {
                                scope.launch {
                                    if (reducedMotion) {
                                        modelsListState.scrollToItem(headerIndex)
                                    } else {
                                        modelsListState.animateScrollToItem(headerIndex)
                                    }
                                }
                            }
                        }

                        if (!isExpanded) {
                            item(key = headerKey) {
                                ProviderModelsHeaderCard(
                                    provider = provider,
                                    models = models,
                                    disabledRules = state.disabledRules,
                                    expanded = false,
                                    isPinned = false,
                                    reducedMotion = reducedMotion,
                                    onToggleExpand = onToggleExpand,
                                    onAddCustomModel = { addModelTarget = provider },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = null,
                                        placementSpec = itemPlacementSpec,
                                        fadeOutSpec = null,
                                    ),
                                )
                            }
                        } else {
                            stickyHeader(key = headerKey) {
                                val isPinned by remember(headerIndex) {
                                    derivedStateOf {
                                        ModelsSectionLayout.isHeaderPinned(
                                            headerIndex = headerIndex,
                                            firstVisibleItemIndex = modelsListState.firstVisibleItemIndex,
                                            firstVisibleItemScrollOffset = modelsListState.firstVisibleItemScrollOffset,
                                        )
                                    }
                                }
                                ProviderModelsHeaderCard(
                                    provider = provider,
                                    models = models,
                                    disabledRules = state.disabledRules,
                                    expanded = true,
                                    isPinned = isPinned,
                                    reducedMotion = reducedMotion,
                                    onToggleExpand = onToggleExpand,
                                    onAddCustomModel = { addModelTarget = provider },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = null,
                                        placementSpec = itemPlacementSpec,
                                        fadeOutSpec = null,
                                    ),
                                )
                            }

                            if (models.isEmpty()) {
                                item(key = "empty_${provider.id}") {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem(
                                                fadeInSpec = itemFadeInSpec,
                                                placementSpec = itemPlacementSpec,
                                                fadeOutSpec = null,
                                            )
                                            .padding(bottom = 14.dp),
                                        shape = RoundedCornerShape(
                                            bottomStart = AppleDesignTokens.CARD_RADIUS_DP.dp,
                                            bottomEnd = AppleDesignTokens.CARD_RADIUS_DP.dp,
                                        ),
                                        color = apple.cardSurface,
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            AppleInsetDivider(startIndent = 16.dp)
                                            Text(
                                                text = L("此平台尚未列出模型，可點擊上方「+」手動輸入模型 ID。"),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = apple.secondaryLabel,
                                                modifier = Modifier.padding(16.dp),
                                            )
                                        }
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = models,
                                    key = { idx, model -> "model_${provider.id}_${idx}_${model.id}" },
                                ) { idx, model ->
                                    val isLast = idx == models.lastIndex
                                    val rowShape = if (isLast) {
                                        RoundedCornerShape(
                                            bottomStart = AppleDesignTokens.CARD_RADIUS_DP.dp,
                                            bottomEnd = AppleDesignTokens.CARD_RADIUS_DP.dp,
                                        )
                                    } else {
                                        RectangleShape
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem(
                                                fadeInSpec = itemFadeInSpec,
                                                placementSpec = itemPlacementSpec,
                                                fadeOutSpec = null,
                                            )
                                            .padding(bottom = if (isLast) 14.dp else 0.dp),
                                        shape = rowShape,
                                        color = apple.cardSurface,
                                    ) {
                                        ProviderModelRowItem(
                                            provider = provider,
                                            model = model,
                                            disabledRules = state.disabledRules,
                                            alias = state.aliasFor(provider.id, model.id),
                                            onToggleModel = { modelId, enabled ->
                                                viewModel.toggleModelEnabled(provider.id, modelId, enabled)
                                            },
                                            onCopyModelId = ::copyModelId,
                                            onEditModelAlias = { targetModel ->
                                                viewModel.prepareAliasEditor()
                                                editAliasTarget = provider to targetModel
                                            },
                                            onEditModelReasoning = { targetModel ->
                                                viewModel.loadCatalogModels()
                                                viewModel.clearReasoningProbe()
                                                editReasoningTarget = provider to targetModel
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 2.dp, bottom = 28.dp + floatingBottomInset),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
            ) {
                item(key = "add_rule_card") {
                    Column {
                        AppleSectionHeader("新增全域停用規則（支援萬用字元 *）")
                        AppleGroupedCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = L("被停用的模型將不會透過閘道回應請求，可使用完整 ID（如 openai/gpt-4o-mini）或通配符（如 *mini*）。"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = apple.secondaryLabel,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    OutlinedTextField(
                                        value = newRuleInput,
                                        onValueChange = { newRuleInput = it },
                                        label = { Text(L("模型 ID 或萬用字元（如 *mini*）")) },
                                        singleLine = true,
                                        textStyle = MonoTabularStyle,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(
                                        onClick = {
                                            viewModel.addDisabledRule(newRuleInput)
                                            newRuleInput = ""
                                        },
                                        enabled = newRuleInput.isNotBlank(),
                                        modifier = Modifier.height(50.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = apple.blue,
                                            contentColor = Color.White,
                                        ),
                                    ) {
                                        Text(L("停用"), fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "rules_list_card") {
                    Column {
                        AppleSectionHeader("目前生效的停用規則")
                        AppleGroupedCard {
                            if (state.disabledRules.isEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AppleSquircleIcon(
                                        icon = Icons.Rounded.Block,
                                        backgroundColor = apple.tertiaryLabel,
                                    )
                                    Text(
                                        text = L("目前沒有任何停用規則，所有已接入平台的模型皆正常開放呼叫。"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = apple.secondaryLabel,
                                    )
                                }
                            } else {
                                state.disabledRules.forEachIndexed { idx, rule ->
                                    if (idx > 0) AppleInsetDivider(startIndent = 16.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            AppleBadgePill(
                                                text = "已停用",
                                                contentColor = statusPalette.warning.content,
                                                containerColor = statusPalette.warning.container,
                                            )
                                            Text(
                                                text = L(rule),
                                                style = MonoTabularStyle,
                                                color = apple.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        IconButton(
                                            onClick = { viewModel.removeDisabledRule(rule) },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = L("恢復啟用"),
                                                tint = apple.red,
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
    }

    addModelTarget?.let { targetProvider ->
        var customModelId by remember(targetProvider.id) { mutableStateOf("") }
        MochiModalSheet(
            onDismiss = { addModelTarget = null },
            title = "新增自訂模型",
            detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
            initial = MochiSheetDetent.Medium,
        ) { dismiss ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BrandIconTile(
                    iconHint = targetProvider.icon,
                    idHint = targetProvider.preset.ifBlank { targetProvider.id },
                    fallbackColor = apple.blue,
                    size = 40.dp,
                )
                Column {
                    Text(
                        text = L(targetProvider.name.ifBlank { targetProvider.id }),
                        style = MaterialTheme.typography.titleMedium,
                        color = apple.label,
                    )
                    Text(
                        text = L("手動新增平台支援的模型 ID"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = apple.secondaryLabel,
                    )
                }
            }
            OutlinedTextField(
                value = customModelId,
                onValueChange = { customModelId = it },
                label = { Text(L("模型 ID（如 deepseek-r1 / claude-opus-4-6）")) },
                singleLine = true,
                textStyle = MonoTabularStyle,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            MochiButton(
                onClick = {
                    viewModel.addCustomModelToProvider(targetProvider, customModelId)
                    dismiss()
                },
                enabled = customModelId.isNotBlank(),
                style = MochiButtonStyle.ProminentGlass,
                modifier = Modifier.fillMaxWidth(),
            ) {
                MochiText(L("加入模型清單"))
            }
        }
    }

    editAliasTarget?.let { (targetProvider, targetModel) ->
        val existingAlias = state.aliasFor(targetProvider.id, targetModel.id).orEmpty()
        val existingDisplay = targetModel.name.takeIf { it.isNotBlank() && it != targetModel.id }.orEmpty()
        var aliasInput by remember(targetProvider.id, targetModel.id) { mutableStateOf(existingAlias) }
        var displayInput by remember(targetProvider.id, targetModel.id) { mutableStateOf(existingDisplay) }
        var applyAllKeys by remember(targetProvider.id, targetModel.id) { mutableStateOf(true) }
        var pickedKeyIds by remember(targetProvider.id, targetModel.id, state.callerKeys.size) {
            mutableStateOf(state.callerKeys.map { it.id }.toSet())
        }
        val inlineValidationError = ModelsViewModel.validateAgentAlias(aliasInput, targetProvider.id, targetModel.id)

        MochiModalSheet(
            onDismiss = { if (!state.isSavingAlias) editAliasTarget = null },
            title = "編輯 Agent 拉取名稱",
            detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
            initial = MochiSheetDetent.Large,
        ) { _ ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = apple.groupedBackground,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = L("平台原始模型 ID（送往上游保持不變）"),
                            style = MaterialTheme.typography.labelSmall,
                            color = apple.secondaryLabel,
                        )
                        Text(
                            text = "${targetProvider.id}/${targetModel.id}",
                            style = MonoTabularStyle.copy(fontWeight = FontWeight.Medium),
                            color = apple.label,
                        )
                    }
                }

                if (state.bareModelIdsOnly) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = statusPalette.warning.container,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = L("目前開啟了「清單僅顯示裸模型名」，會導致 /v1/models 別名無法匹配顯示。"),
                                style = MaterialTheme.typography.labelMedium,
                                color = statusPalette.warning.content,
                            )
                            TextButton(
                                onClick = viewModel::disableBareIdsOnly,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(L("一鍵關閉「僅顯示裸模型名」"), color = apple.blue, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = aliasInput,
                    onValueChange = { aliasInput = it },
                    label = { Text(L("Agent 拉取到的模型名稱（/v1/models 別名）")) },
                    placeholder = { Text(L("不可含空白，例如 my-sonnet")) },
                    isError = inlineValidationError != null,
                    supportingText = {
                        Text(
                            text = L(inlineValidationError ?: "單一連續字串（不可含空白、* 或 re:），留空代表不設別名"),
                            color = if (inlineValidationError != null) apple.red else apple.secondaryLabel,
                        )
                    },
                    singleLine = true,
                    textStyle = MonoTabularStyle,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = displayInput,
                    onValueChange = { displayInput = it },
                    label = { Text(L("顯示名稱（選填）")) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                state.aliasSaveError?.let { aliasError ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = statusPalette.error.container,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = L(aliasError),
                            style = MaterialTheme.typography.bodyMedium,
                            color = statusPalette.error.content,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                if (state.callerKeys.isEmpty()) {
                    Text(
                        text = L("提示：目前尚未建立閘道 API Key；請先至「設定 → 閘道 API Keys」建立金鑰，別名才會套用於 Agent 拉取。"),
                        style = MaterialTheme.typography.labelMedium,
                        color = statusPalette.warning.content,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = L("套用至全部閘道 API Key（${state.callerKeys.size} 組）"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = apple.label,
                        )
                        AppleSwitch(
                            checked = applyAllKeys,
                            onCheckedChange = { applyAllKeys = it },
                        )
                    }
                    AppleExpandSection(expanded = !applyAllKeys) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            state.callerKeys.forEach { key ->
                                val checked = key.id in pickedKeyIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            pickedKeyIds = if (checked) pickedKeyIds - key.id else pickedKeyIds + key.id
                                        }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { on ->
                                            pickedKeyIds = if (on) pickedKeyIds + key.id else pickedKeyIds - key.id
                                        },
                                    )
                                    Text(
                                        text = L(key.name.ifBlank { key.id }),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = apple.label,
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextButton(
                        onClick = {
                            viewModel.saveModelAgentAlias(
                                providerId = targetProvider.id,
                                modelId = targetModel.id,
                                agentAlias = "",
                                displayName = "",
                                targetKeyIds = null,
                                onSuccess = { editAliasTarget = null },
                            )
                        },
                        enabled = !state.isSavingAlias,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                    ) {
                        Text(L("還原預設"), color = apple.red, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            viewModel.saveModelAgentAlias(
                                providerId = targetProvider.id,
                                modelId = targetModel.id,
                                agentAlias = aliasInput,
                                displayName = displayInput,
                                targetKeyIds = if (applyAllKeys) null else pickedKeyIds,
                                onSuccess = { editAliasTarget = null },
                            )
                        },
                        enabled = !state.isSavingAlias && inlineValidationError == null,
                        modifier = Modifier
                            .weight(1.4f)
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = apple.blue, contentColor = Color.White),
                    ) {
                        if (state.isSavingAlias) {
                            MochiActivityIndicator(size = 18.dp, color = Color.White)
                        } else {
                            Text(L("儲存名稱"), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    editReasoningTarget?.let { (targetProvider, initialModel) ->
        val liveModel = state.providers
            .firstOrNull { it.id == targetProvider.id }
            ?.models
            ?.firstOrNull { it.id == initialModel.id }
            ?: initialModel
        val expectedRef = "${targetProvider.id}/${liveModel.id}"
        ModelReasoningBottomSheet(
            provider = targetProvider,
            model = liveModel,
            catalogModels = state.catalogModels,
            isLoadingCatalog = state.isLoadingCatalogModels,
            isSaving = state.isSavingReasoning,
            isProbing = state.isProbingReasoning && state.reasoningProbeModelRef == expectedRef,
            probeResult = state.reasoningProbeResult.takeIf { state.reasoningProbeModelRef == expectedRef },
            onDismiss = {
                viewModel.clearReasoningProbe()
                editReasoningTarget = null
            },
            onToggleReasonless = { off ->
                viewModel.setModelReasonless(targetProvider.id, liveModel.id, off)
            },
            onSaveEfforts = { efforts ->
                viewModel.saveModelEfforts(targetProvider.id, liveModel.id, efforts)
            },
            onSaveSameAs = { sameAs ->
                viewModel.saveModelSameAs(targetProvider.id, liveModel.id, sameAs)
            },
            onProbeReasoning = { effort ->
                viewModel.probeModelReasoning(targetProvider.id, liveModel.id, effort)
            },
        )
    }

    if (showGatewayPreviewSheet) {
        var previewQuery by remember { mutableStateOf("") }
        var includeAllKinds by remember { mutableStateOf(false) }

        MochiModalSheet(
            onDismiss = { showGatewayPreviewSheet = false },
            title = "/v1/models 對外實況（${state.gatewayModels.size}）",
            detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
            initial = MochiSheetDetent.Large,
            scrollable = false,
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = L(state.gatewayModelsSourceLabel.ifBlank { "閘道實際回傳給外部 Agent 的模型清單" }),
                        style = MaterialTheme.typography.labelMedium,
                        color = apple.secondaryLabel,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { viewModel.loadGatewayModelsPreview(includeAllKinds = includeAllKinds) },
                        enabled = !state.isLoadingGatewayModels,
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = L("重新抓取"), tint = apple.blue)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(L("包含圖片／向量等所有類型（?kind=all）"), style = MaterialTheme.typography.bodyMedium, color = apple.label)
                    AppleSwitch(
                        checked = includeAllKinds,
                        onCheckedChange = { next ->
                            includeAllKinds = next
                            viewModel.loadGatewayModelsPreview(includeAllKinds = next)
                        },
                    )
                }
                AppleSearchBar(
                    query = previewQuery,
                    onQueryChange = { previewQuery = it },
                    placeholder = "搜尋對外輸出的模型 ID...",
                )
                val gatewayModelsError = state.gatewayModelsError
                if (state.isLoadingGatewayModels) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        MochiActivityIndicator(size = 24.dp, color = apple.blue)
                    }
                } else if (gatewayModelsError != null) {
                    Text(
                        text = L(gatewayModelsError),
                        style = MaterialTheme.typography.bodyMedium,
                        color = apple.red,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    val pq = previewQuery.trim().lowercase()
                    val shown = state.gatewayModels.filter {
                        pq.isEmpty() || it.id.lowercase().contains(pq) || it.displayName.lowercase().contains(pq)
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        flingBehavior = MochiScrollDefaults.flingBehavior(),
                    ) {
                        items(shown, key = { "${it.id}_${it.kind}" }) { entry ->
                            val tag = when {
                                entry.kind.isNotBlank() && !entry.kind.equals("chat", ignoreCase = true) -> entry.kind
                                entry.id.startsWith("group/") || entry.id.startsWith("auto/") -> "路由組"
                                !entry.id.contains('/') -> "裸名/別名"
                                else -> "平台模型"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = L(entry.id),
                                        style = MonoTabularStyle.copy(fontWeight = FontWeight.Medium),
                                        color = apple.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (entry.displayName.isNotBlank() && entry.displayName != entry.id) {
                                        Text(
                                            text = L(entry.displayName),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = apple.secondaryLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                AppleBadgePill(
                                    text = tag,
                                    contentColor = apple.secondaryLabel,
                                    containerColor = apple.tertiaryFill,
                                )
                                AppleCopyIconButton(
                                    onClick = { copyModelId(entry.id) },
                                    contentDescription = L("複製"),
                                    tint = apple.secondaryLabel,
                                    iconSize = 16.dp,
                                    modifier = Modifier.size(48.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderFilterPill(
    label: String,
    iconHint: String?,
    idHint: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val interaction = remember { MutableInteractionSource() }
    val bgColor = when {
        selected && apple.isDark -> apple.elevatedSurface
        selected -> apple.blue
        else -> apple.cardSurface
    }
    val textColor = when {
        selected && apple.isDark -> apple.label
        selected -> Color.White
        else -> apple.secondaryLabel
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = if (apple.isDark) {
            BorderStroke(1.dp, Color.White.copy(alpha = if (selected) 0.15f else 0.08f))
        } else {
            null
        },
        shadowElevation = 0.dp,
        modifier = Modifier
            .heightIn(min = 38.dp)
            .appleTactilePress(interaction, pressedScale = 0.95f)
            .clip(RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (iconHint != null && idHint != null) {
                BrandIconTile(
                    iconHint = iconHint,
                    idHint = idHint,
                    fallbackColor = apple.tertiaryFill,
                    size = 19.dp,
                    iconPadding = 2.dp,
                )
            }
            Text(
                text = L(label),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = textColor,
            )
        }
    }
}

@Composable
private fun ProviderModelsHeaderCard(
    provider: ProviderItemDto,
    models: List<ProviderModelDto>,
    disabledRules: List<String>,
    expanded: Boolean,
    isPinned: Boolean,
    reducedMotion: Boolean,
    onToggleExpand: () -> Unit,
    onAddCustomModel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val apple = LocalApplePalette.current
    val cardRadius = AppleDesignTokens.CARD_RADIUS_DP.dp
    val chromeSpec = if (reducedMotion) {
        snap<Color>()
    } else {
        tween(durationMillis = AppleMotionSpecs.PINNED_CHROME_DURATION_MS)
    }
    val floatChromeSpec = if (reducedMotion) {
        snap<Float>()
    } else {
        tween(durationMillis = AppleMotionSpecs.PINNED_CHROME_DURATION_MS)
    }
    val bottomCorner by animateDpAsState(
        targetValue = if (expanded) 0.dp else cardRadius,
        animationSpec = AppleMotionSpecs.expandSpring(reducedMotion),
        label = "providerHeaderBottomCorner",
    )
    val bottomSpacing by animateDpAsState(
        targetValue = if (expanded) 0.dp else 14.dp,
        animationSpec = AppleMotionSpecs.expandSpring(reducedMotion),
        label = "providerHeaderBottomSpacing",
    )
    val surfaceColor by animateColorAsState(
        targetValue = if (isPinned && apple.isDark) apple.tertiaryFill else apple.cardSurface,
        animationSpec = chromeSpec,
        label = "providerHeaderColor",
    )
    val pinnedFadeAlpha by animateFloatAsState(
        targetValue = if (isPinned) 1f else 0f,
        animationSpec = floatChromeSpec,
        label = "providerHeaderDividerAlpha",
    )

    // Solid groupedBackground behind top rounded corners prevents scrolling rows
    // from peeking through the corner cutouts while the header is pinned.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(apple.groupedBackground)
            .padding(bottom = bottomSpacing),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(
                topStart = cardRadius,
                topEnd = cardRadius,
                bottomStart = bottomCorner,
                bottomEnd = bottomCorner,
            ),
            color = surfaceColor,
            border = if (apple.isDark && !expanded) BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)) else null,
            shadowElevation = 0.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                ProviderModelsHeaderRow(
                    provider = provider,
                    models = models,
                    disabledRules = disabledRules,
                    expanded = expanded,
                    isPinned = isPinned,
                    reducedMotion = reducedMotion,
                    onToggleExpand = onToggleExpand,
                    onAddCustomModel = onAddCustomModel,
                )
                if (pinnedFadeAlpha > 0.01f) {
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = apple.separator,
                        modifier = Modifier.alpha(pinnedFadeAlpha),
                    )
                }
            }
        }
        // Apple §12 matte paper edge feathering underneath pinned header
        if (pinnedFadeAlpha > 0.01f) {
            AppleScrollEdgeFade(
                height = 10.dp,
                topToBottom = true,
                modifier = Modifier.alpha(pinnedFadeAlpha),
            )
        }
    }
}

@Composable
private fun ProviderModelsHeaderRow(
    provider: ProviderItemDto,
    models: List<ProviderModelDto>,
    disabledRules: List<String>,
    expanded: Boolean,
    isPinned: Boolean,
    reducedMotion: Boolean,
    onToggleExpand: () -> Unit,
    onAddCustomModel: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val enabledCount = if (provider.off) {
        0
    } else {
        models.count { m ->
            ModelsViewModel.matchingDisableRule(provider.id, m.id, disabledRules) == null
        }
    }
    val subtitleColor by animateColorAsState(
        targetValue = if (isPinned) apple.blue else apple.secondaryLabel,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = AppleMotionSpecs.PINNED_CHROME_DURATION_MS)
        },
        label = "providerHeaderSubtitleColor",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onToggleExpand)
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BrandIconTile(
            iconHint = provider.icon,
            idHint = provider.preset.ifBlank { provider.id },
            fallbackColor = apple.blue,
            size = 36.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = L(provider.name.ifBlank { provider.id }),
                    style = MaterialTheme.typography.titleMedium,
                    color = apple.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                AppleBadgePill(
                    text = if (provider.off) "已暫停" else "$enabledCount / ${models.size}",
                    contentColor = if (provider.off) statusPalette.stopped.content else statusPalette.lanActive.content,
                    containerColor = if (provider.off) statusPalette.stopped.container else statusPalette.lanActive.container,
                )
            }
            Text(
                text = L(when {
                    provider.off -> "此平台目前已暫停"
                    isPinned -> "點擊此處即可收起模型列表"
                    expanded -> "點擊複製 ID 或開關個別模型"
                    else -> "點擊展開檢視 ${models.size} 個模型"
                }),
                style = MaterialTheme.typography.labelMedium,
                color = subtitleColor,
            )
        }
        IconButton(
            onClick = onAddCustomModel,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = L("新增自訂模型"),
                tint = apple.blue,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(
            onClick = onToggleExpand,
            modifier = Modifier.size(48.dp),
        ) {
            AppleExpandChevron(
                expanded = expanded,
                contentDescription = if (expanded) "收起模型列表" else "展開模型列表",
                tint = apple.secondaryLabel,
            )
        }
    }
}

@Composable
private fun ProviderModelRowItem(
    provider: ProviderItemDto,
    model: ProviderModelDto,
    disabledRules: List<String>,
    alias: String?,
    onToggleModel: (modelId: String, enabled: Boolean) -> Unit,
    onCopyModelId: (String) -> Unit,
    onEditModelAlias: (ProviderModelDto) -> Unit,
    onEditModelReasoning: (ProviderModelDto) -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val matchedRule = ModelsViewModel.matchingDisableRule(provider.id, model.id, disabledRules)
    val isEnabled = matchedRule == null
    val isWildcardDisabled = matchedRule != null && (matchedRule.contains('*') || matchedRule.contains('?'))
    val copyValue = alias?.takeIf { it.isNotBlank() } ?: model.id
    val activeEfforts = model.activeEfforts()
    val reasoningPill = when {
        model.reasonless -> Triple("無思考", apple.tertiaryLabel, apple.tertiaryFill)
        activeEfforts.isNotEmpty() -> {
            val label = if (activeEfforts.size <= 2) {
                "思考 · ${activeEfforts.joinToString("/")}"
            } else {
                "思考 · ${activeEfforts.first()}–${activeEfforts.last()}"
            }
            Triple(label, statusPalette.running.content, statusPalette.running.container)
        }
        model.given -> Triple("未配思考", statusPalette.warning.content, statusPalette.warning.container)
        else -> null
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        AppleInsetDivider(startIndent = 16.dp)
        AppleSwipeRevealRow(
            actions = listOf(
                AppleSwipeAction(
                    label = "思考",
                    icon = Icons.Rounded.Psychology,
                    containerColor = apple.indigo,
                    onClick = { onEditModelReasoning(model) },
                ),
                AppleSwipeAction(
                    label = "改名",
                    icon = Icons.Rounded.Edit,
                    containerColor = apple.blue,
                    onClick = { onEditModelAlias(model) },
                ),
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable { onEditModelReasoning(model) }
                    .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = L(alias?.takeIf { it.isNotBlank() } ?: model.id),
                            style = MonoTabularStyle.copy(fontWeight = FontWeight.Medium),
                            color = if (isEnabled) apple.label else apple.tertiaryLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (!alias.isNullOrBlank()) {
                            AppleBadgePill(
                                text = "別名",
                                contentColor = statusPalette.lanActive.content,
                                containerColor = statusPalette.lanActive.container,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val secondaryText = when {
                            isWildcardDisabled -> "受全域規則停用：$matchedRule"
                            !alias.isNullOrBlank() -> "原 ID：${provider.id}/${model.id}"
                            model.same.isNotBlank() -> "規格同 ${model.same}"
                            model.name.isNotBlank() && model.name != model.id -> model.name
                            else -> "${provider.id}/${model.id}"
                        }
                        Text(
                            text = L(secondaryText),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isWildcardDisabled) statusPalette.warning.content else apple.secondaryLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (reasoningPill != null) {
                            AppleBadgePill(
                                text = reasoningPill.first,
                                contentColor = reasoningPill.second,
                                containerColor = reasoningPill.third,
                            )
                        }
                    }
                }
                AppleCopyIconButton(
                    onClick = { onCopyModelId(copyValue) },
                    contentDescription = L("複製模型名稱"),
                    tint = apple.secondaryLabel,
                    iconSize = 18.dp,
                    modifier = Modifier.size(48.dp),
                )
                AppleSwitch(
                    checked = isEnabled,
                    enabled = !isWildcardDisabled,
                    onCheckedChange = { checked -> onToggleModel(model.id, checked) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ModelReasoningBottomSheet(
    provider: ProviderItemDto,
    model: ProviderModelDto,
    catalogModels: List<com.magpie.android.api.CatalogModelDto>,
    isLoadingCatalog: Boolean,
    isSaving: Boolean,
    isProbing: Boolean,
    probeResult: com.magpie.android.api.QuickTestResult?,
    onDismiss: () -> Unit,
    onToggleReasonless: (Boolean) -> Unit,
    onSaveEfforts: (List<String>) -> Unit,
    onSaveSameAs: (String) -> Unit,
    onProbeReasoning: (String) -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val allLevels = model.efforts.ifEmpty { listOf("minimal", "low", "medium", "high", "xhigh", "max") }
    var selectedLevels by remember(model.id, model.kept, model.efforts, model.given, model.reasonless) {
        mutableStateOf(model.activeEfforts().toSet())
    }
    var sameQuery by remember(model.id, model.same) { mutableStateOf(model.same) }
    val suggestions = remember(model.id, catalogModels) {
        ModelsViewModel.suggestOfficialModels(model.id, catalogModels, limit = 6)
    }
    val filteredCatalog = remember(sameQuery, catalogModels, suggestions) {
        val q = sameQuery.trim().lowercase()
        if (q.isEmpty()) {
            suggestions
        } else {
            catalogModels.filter {
                it.id.lowercase().contains(q) ||
                    it.name.lowercase().contains(q) ||
                    it.maker.lowercase().contains(q)
            }.take(12)
        }
    }

    MochiModalSheet(
        onDismiss = onDismiss,
        title = "思考檔位與官方規格",
        detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large,
    ) { _ ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = apple.groupedBackground,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "${provider.id}/${model.id}",
                        style = MonoTabularStyle.copy(fontWeight = FontWeight.Medium),
                        color = apple.label,
                    )
                    Text(
                        text = L(
                            when {
                                model.reasonless -> "目前狀態：已關閉思考請求（不會送出 reasoning 欄位）"
                                !model.given && model.efforts.isNotEmpty() ->
                                    "已自動匹配官方思考檔位：${model.efforts.joinToString(" · ")}"
                                model.kept.isNotEmpty() ->
                                    "自訂思考檔位：${model.kept.joinToString(" · ")}"
                                else -> "尚未自動識別官方思考檔位，可下方一鍵關聯官方模型規格或手動勾選檔位"
                            },
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (model.given && model.kept.isEmpty()) statusPalette.warning.content else apple.secondaryLabel,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(L("啟用思考檔位"), style = MaterialTheme.typography.bodyLarge, color = apple.label)
                    Text(
                        text = L("關閉後將不對上游發送任何思考參數，適合純對話模型"),
                        style = MaterialTheme.typography.labelSmall,
                        color = apple.secondaryLabel,
                    )
                }
                AppleSwitch(
                    checked = !model.reasonless,
                    enabled = !isSaving,
                    onCheckedChange = { enabled -> onToggleReasonless(!enabled) },
                )
            }

            if (!model.reasonless) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(L("可用思考檔位"), style = MaterialTheme.typography.titleMedium, color = apple.label)
                        if (!model.given) {
                            TextButton(
                                onClick = {
                                    selectedLevels = allLevels.toSet()
                                    onSaveEfforts(emptyList())
                                },
                                enabled = !isSaving,
                            ) {
                                Text(L("全選官方檔位"), color = apple.blue, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            TextButton(
                                onClick = {
                                    selectedLevels = allLevels.toSet()
                                    onSaveEfforts(allLevels)
                                },
                                enabled = !isSaving,
                            ) {
                                Text(L("全選全部檔位"), color = apple.blue, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        allLevels.forEach { level ->
                            val picked = level in selectedLevels
                            MochiChip(
                                label = level,
                                selected = picked,
                                enabled = !isSaving,
                                showCheck = true,
                                onClick = {
                                    selectedLevels = if (picked) selectedLevels - level else selectedLevels + level
                                },
                            )
                        }
                    }
                    MochiButton(
                        onClick = {
                            val ordered = allLevels.filter { it in selectedLevels }
                            onSaveEfforts(ordered)
                        },
                        enabled = !isSaving && selectedLevels.isNotEmpty(),
                        style = MochiButtonStyle.ProminentGlass,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        MochiText(L("套用已選思考檔位"))
                    }

                    // Live reasoning verification probe so the user can confirm whether thinking really works
                    val probeEffort = listOf("high", "medium", "max", "low")
                        .firstOrNull { it in selectedLevels }
                        ?: selectedLevels.lastOrNull()
                        ?: "high"
                    MochiButton(
                        onClick = { onProbeReasoning(probeEffort) },
                        enabled = !isSaving && !isProbing,
                        style = MochiButtonStyle.Tonal,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (isProbing) {
                            MochiActivityIndicator(
                                size = 16.dp,
                                color = MochiLocalContentColor.current,
                            )
                            MochiText(L("正在實測 $probeEffort 思考檔位…"))
                        } else {
                            MochiLucideIcon("flask-conical", size = 16.dp)
                            MochiText(L("一鍵實測思考是否生效（$probeEffort）"))
                        }
                    }

                    probeResult?.let { res ->
                        val boxColors = when {
                            !res.ok -> statusPalette.error
                            res.producedReasoning -> statusPalette.running
                            else -> statusPalette.warning
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = boxColors.container,
                            border = BorderStroke(1.dp, boxColors.content.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = L(
                                        when {
                                            !res.ok -> "實測失敗 · ${res.latencyMs} ms"
                                            res.producedReasoning -> "已驗證思考生效（${res.requestedEffort} · ${res.latencyMs} ms" +
                                                (if (res.reasoningTokens > 0L) " · 推理 ${res.reasoningTokens} tokens" else "") + "）"
                                            else -> "請求成功（${res.latencyMs} ms），但未偵測到可見推理內容（上游可能隱藏或忽略該檔位）"
                                        },
                                    ),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = boxColors.content,
                                )
                                if (res.ok && res.reasoningText.isNotBlank()) {
                                    Text(
                                        text = L("思考摘要：${res.reasoningText.take(150)}"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = boxColors.content.copy(alpha = 0.85f),
                                    )
                                }
                                Text(
                                    text = L(if (res.ok) "回答：${res.replyText.ifBlank { "(空白)" }}" else res.errorMessage.orEmpty()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = boxColors.content,
                                )
                            }
                        }
                    }
                }
            }

            AppleInsetDivider(startIndent = 0.dp)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(L("關聯官方模型規格（Same As）"), style = MaterialTheme.typography.titleMedium, color = apple.label)
                    if (model.same.isNotBlank()) {
                        TextButton(
                            onClick = {
                                sameQuery = ""
                                onSaveSameAs("")
                            },
                            enabled = !isSaving,
                        ) {
                            Text(L("解除關聯"), color = apple.red, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Text(
                    text = L("若平台對模型重命名導致未自動匹配，關聯對應官方模型後將一次繼承完整官方思考檔位、上下文長度與多模態規格。"),
                    style = MaterialTheme.typography.labelMedium,
                    color = apple.secondaryLabel,
                )
                OutlinedTextField(
                    value = sameQuery,
                    onValueChange = { sameQuery = it },
                    label = { Text(L("搜尋或輸入官方模型 ID（例如 claude-opus-5-5）")) },
                    singleLine = true,
                    textStyle = MonoTabularStyle,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isLoadingCatalog) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        MochiActivityIndicator(size = 20.dp, color = apple.blue)
                    }
                } else if (filteredCatalog.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        filteredCatalog.forEach { entry ->
                            val isLinked = model.same.equals(entry.id, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isLinked) statusPalette.running.container else apple.groupedBackground,
                                border = BorderStroke(
                                    1.dp,
                                    if (isLinked) statusPalette.running.content.copy(alpha = 0.6f) else apple.separator.copy(alpha = 0.35f),
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !isSaving) {
                                        sameQuery = entry.id
                                        onSaveSameAs(entry.id)
                                    },
                            ) {
                                Text(
                                    text = entry.id,
                                    style = MonoTabularStyle,
                                    color = if (isLinked) statusPalette.running.content else apple.label,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                Button(
                    onClick = { onSaveSameAs(sameQuery) },
                    enabled = !isSaving && sameQuery.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = apple.blue, contentColor = Color.White),
                ) {
                    Text(L("關聯並同步官方全部檔位"), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
