package com.magpie.android.ui.providers

import android.content.ClipboardManager
import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magpie.android.api.PluginEntryDto
import com.magpie.android.api.PluginListingDto
import com.magpie.android.api.PluginSubDto
import com.magpie.android.api.PresetItemDto
import com.magpie.android.api.ProviderItemDto
import com.magpie.android.core.PluginTranslator
import com.magpie.android.ui.common.AppleBadgePill
import com.magpie.android.ui.common.AppleConfirmDeleteDialog
import com.magpie.android.ui.common.AppleDesignTokens
import com.magpie.android.ui.common.AppleExpandChevron
import com.magpie.android.ui.common.AppleGroupedCard
import com.magpie.android.ui.common.AppleInsetDivider
import com.magpie.android.ui.common.AppleSearchBar
import com.magpie.android.ui.common.AppleSectionHeader
import com.magpie.android.ui.common.AppleSegmentedControl
import com.magpie.android.ui.common.AppleSquircleIcon
import com.magpie.android.ui.common.AppleSwipeAction
import com.magpie.android.ui.common.AppleSwipeRevealRow
import com.magpie.android.ui.common.AppleSwitch
import com.magpie.android.ui.common.BrandIconTile
import com.magpie.android.ui.common.LocalFloatingNavBottomInset
import com.magpie.android.ui.common.LocalResolvedLanguage
import com.magpie.android.ui.common.MochiModalSheet
import com.magpie.android.ui.common.MochiPullToRefreshLazyColumn
import com.magpie.android.ui.common.StoppedServiceCard
import com.magpie.android.ui.common.showImmediateSnackbar
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiDialogTextField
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProvidersScreen(
    viewModel: ProvidersViewModel,
    snackbarHostState: SnackbarHostState,
    onStartService: () -> Unit,
    pluginTranslator: PluginTranslator? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val signInFlow by viewModel.signInState.collectAsStateWithLifecycle()
    val pluginWizard by viewModel.pluginWizardState.collectAsStateWithLifecycle()
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val floatingBottomInset = LocalFloatingNavBottomInset.current
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val sheetHairline = if (apple.isDark) BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)) else null
    val sheetShape = RoundedCornerShape(
        topStart = AppleDesignTokens.SHEET_RADIUS_DP.dp,
        topEnd = AppleDesignTokens.SHEET_RADIUS_DP.dp,
    )

    var selectedSegment by remember { mutableIntStateOf(0) }
    var selectedPluginCategory by remember { mutableIntStateOf(0) } // 0: 平台登入, 1: 請求增強, 2: 擴充技能
    var searchQuery by remember { mutableStateOf("") }
    var apiKeyTarget by remember { mutableStateOf<PresetItemDto?>(null) }
    var deleteProviderTarget by remember { mutableStateOf<ProviderItemDto?>(null) }
    var managedAccountsProviderId by remember { mutableStateOf<String?>(null) }
    var managePluginTarget by remember { mutableStateOf<ManagedPluginTarget?>(null) }
    var removePluginTarget by remember { mutableStateOf<ManagedPluginTarget?>(null) }
    var pluginDetailTarget by remember { mutableStateOf<PluginDetailCandidate?>(null) }
    var showManualInstallDialog by remember { mutableStateOf(false) }
    var showClaudeTokenSheet by remember { mutableStateOf(false) }
    var showCustomEndpointSheet by remember { mutableStateOf(false) }
    val resolvedLanguage = LocalResolvedLanguage.current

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

    val filteredBuiltIns = remember(state.builtInOAuthOptions, query) {
        state.builtInOAuthOptions.filter {
            query.isEmpty() || it.name.lowercase().contains(query) || it.id.lowercase().contains(query)
        }
    }
    val filteredPluginSubs = remember(state.pluginSubs, query) {
        state.pluginSubs.filter {
            query.isEmpty() || it.name.lowercase().contains(query) || it.pid.lowercase().contains(query)
        }
    }
    val extraInstalledPlugins = remember(state.installedPlugins, state.pluginSubs, query) {
        val subSpecs = state.pluginSubs.mapTo(HashSet()) { it.spec }.apply { remove("") }
        state.installedPlugins.filter { entry ->
            entry.spec.isNotBlank() &&
                entry.spec !in subSpecs &&
                (
                    query.isEmpty() ||
                        entry.ownName.lowercase().contains(query) ||
                        entry.spec.lowercase().contains(query) ||
                        entry.providers.any { it.lowercase().contains(query) }
                    )
        }
    }
    val installedSpecs = remember(state.installedPlugins) {
        state.installedPlugins.mapTo(HashSet()) { it.spec }
    }
    val installedPids = remember(state.pluginSubs) {
        buildSet {
            state.pluginSubs.forEach {
                if (it.pid.isNotBlank()) add(it.pid.lowercase())
                if (it.id.isNotBlank()) add(it.id.lowercase())
            }
        }
    }
    val providerListings = remember(state.pluginListings) {
        state.pluginListings.filter { it.kind.isBlank() && it.providers.isNotEmpty() }
    }
    val enhanceListings = remember(state.pluginListings) {
        state.pluginListings.filter { it.kind.equals("middleware", ignoreCase = true) }
    }
    val skillListings = remember(state.pluginListings) {
        state.pluginListings.filter { it.kind.equals("tools", ignoreCase = true) }
    }
    val filteredMarket = remember(providerListings, enhanceListings, skillListings, selectedPluginCategory, query, installedPids) {
        val activeCategoryListings = when (selectedPluginCategory) {
            1 -> enhanceListings
            2 -> skillListings
            else -> providerListings
        }
        activeCategoryListings.filter { listing ->
            val matchesQuery = query.isEmpty() ||
                listing.name.lowercase().contains(query) ||
                listing.pkg.lowercase().contains(query) ||
                listing.localizedSummary().lowercase().contains(query) ||
                listing.providers.any { it.lowercase().contains(query) }
            val alreadyInSubList = listing.kind.isBlank() &&
                listing.providers.any { it.lowercase() in installedPids }
            matchesQuery && !alreadyInSubList
        }
    }
    val remoteSearchMatches = remember(query, state.pluginListings, state.githubPlugins, state.npmSearchHits) {
        if (query.length < 2) {
            emptyList<com.magpie.android.api.GithubTaggedPluginDto>() to emptyList<com.magpie.android.api.NpmPluginHitDto>()
        } else {
            val existingPkgs = state.pluginListings.mapTo(HashSet()) { it.pkg.lowercase() }
            val gh = state.githubPlugins.filter { repo ->
                val hay = "${repo.repo} ${repo.pkg} ${repo.description}".lowercase()
                hay.contains(query) && repo.pkg.lowercase() !in existingPkgs
            }.take(15)
            val npm = state.npmSearchHits.filter { hit ->
                hit.pkg.lowercase() !in existingPkgs
            }.take(15)
            gh to npm
        }
    }
    val filteredApiPresets = remember(state.apiKeyPresets, query) {
        state.apiKeyPresets.filter {
            query.isEmpty() ||
                it.name.lowercase().contains(query) ||
                it.id.lowercase().contains(query)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleSegmentedControl(
            options = listOf(
                "已接入 (${state.providers.size})",
                "OAuth 登入",
                "API Key",
            ),
            selectedIndex = selectedSegment,
            onSelect = { selectedSegment = it },
        )

        if (selectedSegment != 0) {
            AppleSearchBar(
                query = searchQuery,
                onQueryChange = { next ->
                    searchQuery = next
                    if (selectedSegment == 1) {
                        viewModel.searchRemotePlugins(next)
                    }
                },
                placeholder = if (selectedSegment == 1) "搜尋 80+ 平台、GitHub 第三方或 npm 插件..." else "搜尋 DeepSeek、OpenRouter、Kimi、GLM...",
            )
        }

        MochiPullToRefreshLazyColumn(
            isRefreshing = state.isLoading || state.isRefreshingListings,
            onRefresh = {
                viewModel.refresh()
                if (selectedSegment == 1) {
                    viewModel.refreshPluginMarket(silent = false)
                }
            },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = 2.dp, bottom = 24.dp + floatingBottomInset),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (selectedSegment) {
                0 -> {
                    if (state.providers.isEmpty() && !state.isLoading) {
                        item(key = "empty_providers") {
                            MochiEmptyState(
                                title = L("尚未接入任何 AI 平台"),
                                message = L("切換到「OAuth 登入」接入 ChatGPT / Copilot / Cursor / Grok / Kiro 等十多家訂閱，或在「API Key」新增金鑰。"),
                                icon = { MochiLucideIcon("server", size = 44.dp) },
                                action = {
                                    MochiButton(
                                        onClick = { selectedSegment = 1 },
                                        style = MochiButtonStyle.ProminentGlass,
                                    ) {
                                        MochiText(L("前往 OAuth 登入"))
                                    }
                                },
                            )
                        }
                    } else {
                        item(key = "configured_header") {
                            AppleSectionHeader("已設定的平台與帳號（${state.providers.size}）")
                        }
                        items(
                            items = state.providers,
                            key = { "prov_${it.id}" },
                        ) { provider ->
                            AppleGroupedCard {
                                AppleSwipeRevealRow(
                                    actions = listOf(
                                        AppleSwipeAction(
                                            label = "測試",
                                            icon = Icons.Rounded.NetworkCheck,
                                            containerColor = apple.blue,
                                            onClick = { viewModel.testProvider(provider.id) },
                                        ),
                                        AppleSwipeAction(
                                            label = "刪除",
                                            icon = Icons.Rounded.DeleteOutline,
                                            containerColor = apple.red,
                                            onClick = { deleteProviderTarget = provider },
                                        ),
                                    ),
                                ) {
                                    AppleProviderRow(
                                        provider = provider,
                                        onToggle = { enabled -> viewModel.toggleProvider(provider.id, enabled) },
                                        onOpenAccounts = {
                                            managedAccountsProviderId = provider.id
                                            viewModel.refreshAccountQuotas()
                                        },
                                        onQuickReAuth = { agent, user ->
                                            viewModel.startReAuthOrAddAccount(
                                                provider = provider,
                                                agent = agent,
                                                user = user,
                                                isAddingNew = false,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    val showClaudeRow = query.isEmpty() || "claude".contains(query)
                    if (filteredBuiltIns.isNotEmpty() || showClaudeRow) {
                        item(key = "builtin_oauth_header") {
                            AppleSectionHeader("Magpie 內建 OAuth 登入")
                        }
                        items(
                            items = filteredBuiltIns,
                            key = { "builtin_${it.id}_${it.site}" },
                        ) { opt ->
                            AppleGroupedCard {
                                AppleOAuthActionRow(
                                    title = opt.name,
                                    subtitle = opt.subtitle,
                                    iconHint = com.magpie.android.ui.common.BrandIconResolver.iconHintForBuiltInAgent(opt.id),
                                    idHint = opt.id,
                                    iconBg = colorForBrand(opt.id, apple),
                                    trailingText = "登入",
                                    onClick = { viewModel.startBuiltInOAuth(opt) },
                                )
                            }
                        }
                        if (showClaudeRow) {
                            item(key = "builtin_claude_token") {
                                AppleGroupedCard {
                                    AppleOAuthActionRow(
                                        title = "Claude（Setup Token）",
                                        subtitle = "Pro · Max · Team · 貼上 Setup Token 授權",
                                        iconHint = "claude-color",
                                        idHint = "claude",
                                        iconBg = apple.orange,
                                        trailingText = "貼上",
                                        onClick = { showClaudeTokenSheet = true },
                                    )
                                }
                            }
                        }
                    }

                    if (filteredPluginSubs.isNotEmpty() || extraInstalledPlugins.isNotEmpty()) {
                        item(key = "installed_plugin_header") {
                            AppleSectionHeader("已安裝社群插件（點擊登入 · 左滑或點 ⋯ 管理／移除）")
                        }
                        items(
                            items = filteredPluginSubs,
                            key = { "sub_${it.pid}_${it.id}_${it.spec}" },
                        ) { sub ->
                            val entry = state.installedPlugins.firstOrNull {
                                it.spec == sub.spec ||
                                    (sub.pid.isNotBlank() && sub.pid in it.providers)
                            }
                            val resolvedSpec = sub.spec.ifBlank { entry?.spec.orEmpty() }
                            val displayName = sub.name.ifBlank { sub.pid }
                            val target = ManagedPluginTarget(
                                spec = resolvedSpec,
                                displayName = displayName,
                                version = entry?.version.orEmpty(),
                                latest = entry?.latest.orEmpty(),
                                off = entry?.off ?: false,
                                sub = sub,
                            )
                            val methodSummary = when {
                                sub.methods.size > 1 -> sub.methods.joinToString(" · ") { it.localizedLabel() }
                                sub.methods.size == 1 -> sub.methods.first().localizedLabel()
                                else -> ""
                            }
                            val subtitle = buildString {
                                append(
                                    methodSummary.ifBlank {
                                        if (sub.signedIn) "已登入 · 點擊新增或切換帳號" else "點擊進行 OAuth / 簡訊驗證碼登入"
                                    },
                                )
                                if (target.version.isNotBlank()) {
                                    append(" · v${target.version}")
                                }
                            }
                            val swipeActions = if (resolvedSpec.isNotBlank()) {
                                listOf(
                                    AppleSwipeAction(
                                        label = if (target.off) "啟用" else "停用",
                                        icon = if (target.off) Icons.Rounded.PlayCircleOutline else Icons.Rounded.PauseCircleOutline,
                                        containerColor = apple.orange,
                                        onClick = { viewModel.togglePlugin(resolvedSpec, !target.off, displayName) },
                                    ),
                                    AppleSwipeAction(
                                        label = "移除",
                                        icon = Icons.Rounded.DeleteOutline,
                                        containerColor = apple.red,
                                        onClick = { removePluginTarget = target },
                                    ),
                                )
                            } else {
                                emptyList()
                            }
                            AppleGroupedCard {
                                AppleSwipeRevealRow(actions = swipeActions) {
                                    AppleInstalledPluginRow(
                                        title = displayName,
                                        subtitle = subtitle,
                                        iconHint = sub.icon,
                                        idHint = sub.pid.ifBlank { sub.id },
                                        iconBg = colorForBrand(sub.pid.ifBlank { displayName }, apple),
                                        trailingText = if (sub.signedIn) "新增帳號" else "登入",
                                        isBusy = state.busyPluginSpec == resolvedSpec && resolvedSpec.isNotBlank(),
                                        isDisabled = target.off,
                                        canManage = resolvedSpec.isNotBlank(),
                                        onClick = { viewModel.beginPluginSignIn(sub) },
                                        onManage = { managePluginTarget = target },
                                    )
                                }
                            }
                        }

                        items(
                            items = extraInstalledPlugins,
                            key = { "extra_plugin_${it.spec}" },
                        ) { entry ->
                            val displayName = entry.ownName.ifBlank {
                                entry.spec.substringAfterLast('/').ifBlank { entry.spec }
                            }
                            val target = ManagedPluginTarget(
                                spec = entry.spec,
                                displayName = displayName,
                                version = entry.version,
                                latest = entry.latest,
                                off = entry.off,
                                sub = null,
                            )
                            val subtitle = buildString {
                                append(if (entry.off) "已停用" else if (entry.error.isNotBlank()) "載入異常" else entry.spec)
                                if (entry.version.isNotBlank()) append(" · v${entry.version}")
                            }
                            AppleGroupedCard {
                                AppleSwipeRevealRow(
                                    actions = listOf(
                                        AppleSwipeAction(
                                            label = if (entry.off) "啟用" else "停用",
                                            icon = if (entry.off) Icons.Rounded.PlayCircleOutline else Icons.Rounded.PauseCircleOutline,
                                            containerColor = apple.orange,
                                            onClick = { viewModel.togglePlugin(entry.spec, !entry.off, displayName) },
                                        ),
                                        AppleSwipeAction(
                                            label = "移除",
                                            icon = Icons.Rounded.DeleteOutline,
                                            containerColor = apple.red,
                                            onClick = { removePluginTarget = target },
                                        ),
                                    ),
                                ) {
                                    AppleInstalledPluginRow(
                                        title = displayName,
                                        subtitle = subtitle,
                                        iconHint = entry.icon.ifBlank { entry.providers.firstOrNull().orEmpty() },
                                        idHint = entry.providers.firstOrNull().orEmpty().ifBlank { displayName },
                                        iconBg = colorForBrand(displayName, apple),
                                        trailingText = if (entry.off) "已停用" else "管理",
                                        isBusy = state.busyPluginSpec == entry.spec,
                                        isDisabled = entry.off,
                                        canManage = true,
                                        onClick = { managePluginTarget = target },
                                        onManage = { managePluginTarget = target },
                                    )
                                }
                            }
                        }
                    }

                    item(key = "community_plugins_controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = L("社群可下載插件（${state.pluginListings.size}）"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = apple.secondaryLabel,
                                        modifier = Modifier.padding(start = 12.dp),
                                    )
                                    IconButton(
                                        onClick = { viewModel.refreshPluginMarket(silent = false) },
                                        enabled = !state.isRefreshingListings,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        if (state.isRefreshingListings) {
                                            MochiActivityIndicator(
                                                size = 15.dp,
                                                color = apple.blue,
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = L("重新整理插件清單"),
                                                tint = apple.blue,
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    TextButton(
                                        onClick = { showManualInstallDialog = true },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(L("手動安裝"), color = apple.blue, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                                    }
                                    Text(L("國內鏡像"), style = MaterialTheme.typography.labelMedium, color = apple.secondaryLabel)
                                    AppleSwitch(
                                        checked = state.pluginMirrorEnabled,
                                        onCheckedChange = viewModel::setPluginMirror,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    Triple(0, "平台登入", providerListings.size),
                                    Triple(1, "請求增強", enhanceListings.size),
                                    Triple(2, "擴充技能", skillListings.size),
                                ).forEach { (idx, label, count) ->
                                    val selected = selectedPluginCategory == idx
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) apple.blue else apple.cardSurface,
                                        modifier = Modifier
                                            .height(34.dp)
                                            .clickable { selectedPluginCategory = idx },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = L("$label ($count)"),
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                ),
                                                color = if (selected) Color.White else apple.secondaryLabel,
                                            )
                                        }
                                    }
                                }
                            }

                            val categoryNote = when (selectedPluginCategory) {
                                1 -> "自動處理思考標籤、壓縮上下文、改寫參數或過濾敏感詞"
                                2 -> "幫 AI 加上聯網搜尋、ComfyUI 生圖或精確計算等額外能力"
                                else -> ""
                            }
                            if (categoryNote.isNotBlank()) {
                                Text(
                                    text = L(categoryNote),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = apple.secondaryLabel,
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                            }
                        }
                    }

                    if (filteredMarket.isEmpty()) {
                        item(key = "market_empty") {
                            AppleGroupedCard {
                                Text(
                                    text = L(if (state.pluginListings.isEmpty()) {
                                        "正在載入線上社群插件清單..."
                                    } else {
                                        "此分類下沒有符合條件的插件，可嘗試下方線上搜尋或點右上角「手動安裝」。"
                                    }),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = apple.secondaryLabel,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    } else {
                        items(
                            items = filteredMarket,
                            key = { "market_${it.pkg}" },
                        ) { listing ->
                            val isInstalling = state.installingPluginSpec == listing.pkg
                            val isInstalled = installedSpecs.any { it.contains(listing.pkg) }
                            val rawDesc = listing.localizedSummary().ifBlank { listing.pkg }
                            val displayDesc = pluginTranslator?.getCached(rawDesc, resolvedLanguage) ?: rawDesc
                            AppleGroupedCard {
                                ApplePluginMarketRow(
                                    listing = listing,
                                    displaySummary = displayDesc,
                                    isInstalled = isInstalled,
                                    isInstalling = isInstalling,
                                    enabled = state.installingPluginSpec == null,
                                    onOpenDetail = {
                                        pluginDetailTarget = PluginDetailCandidate(
                                            spec = listing.pkg,
                                            title = listing.name.ifBlank { listing.pkg },
                                            description = rawDesc,
                                            sourceTag = if (listing.community) "社群精選" else "官方收錄",
                                            iconHint = listing.effectiveIcon(),
                                            providers = listing.providers,
                                            kind = listing.kind,
                                            version = listing.npm?.version.orEmpty(),
                                            homepageUrl = listing.npm?.homepage.orEmpty()
                                                .ifBlank { listing.npm?.repository.orEmpty() }
                                                .ifBlank { "https://www.npmjs.com/package/${listing.pkg}" },
                                            isInstalled = isInstalled,
                                            listing = listing,
                                        )
                                    },
                                )
                            }
                        }
                    }

                    if (query.length >= 2) {
                        val (ghMatches, npmMatches) = remoteSearchMatches
                        if (state.isSearchingRemotePlugins || ghMatches.isNotEmpty() || npmMatches.isNotEmpty()) {
                            item(key = "remote_plugin_header") {
                                AppleSectionHeader(
                                    if (state.isSearchingRemotePlugins) "正在搜尋 GitHub 第三方與 npm 插件..." else "GitHub 第三方與 npm 線上搜尋結果",
                                )
                            }
                            if (state.isSearchingRemotePlugins && ghMatches.isEmpty() && npmMatches.isEmpty()) {
                                item(key = "remote_plugin_loading") {
                                    AppleGroupedCard {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            MochiActivityIndicator(size = 18.dp, color = apple.blue)
                                            Text(L("正在向 GitHub 與 npm 檢索更多插件..."), style = MaterialTheme.typography.bodyMedium, color = apple.secondaryLabel)
                                        }
                                    }
                                }
                            }
                            items(
                                items = ghMatches,
                                key = { "gh_${it.repo}_${it.spec}" },
                            ) { repo ->
                                val spec = repo.spec.ifBlank { "github:${repo.repo}" }
                                val name = repo.repo.substringAfterLast('/').ifBlank { spec }
                                val isInstalling = state.installingPluginSpec == spec
                                val isInstalled = installedSpecs.any { it.contains(spec) || it.contains(repo.repo) }
                                val rawDesc = repo.description.ifBlank { repo.repo }
                                val displayDesc = pluginTranslator?.getCached(rawDesc, resolvedLanguage) ?: rawDesc
                                AppleGroupedCard {
                                    RemotePluginRow(
                                        title = name,
                                        subtitle = displayDesc,
                                        sourceTag = "GitHub · ★${repo.stars}",
                                        iconHint = repo.icon,
                                        isInstalling = isInstalling,
                                        enabled = state.installingPluginSpec == null,
                                        onOpenDetail = {
                                            pluginDetailTarget = PluginDetailCandidate(
                                                spec = spec,
                                                title = name,
                                                description = rawDesc,
                                                sourceTag = "GitHub · ★${repo.stars}",
                                                iconHint = repo.icon,
                                                githubRepo = repo.repo,
                                                homepageUrl = "https://github.com/${repo.repo}",
                                                isInstalled = isInstalled,
                                            )
                                        },
                                    )
                                }
                            }
                            items(
                                items = npmMatches,
                                key = { "npm_${it.pkg}" },
                            ) { hit ->
                                val isInstalling = state.installingPluginSpec == hit.pkg
                                val isInstalled = installedSpecs.any { it.contains(hit.pkg) }
                                val rawDesc = hit.description.ifBlank { "npm · v${hit.version}" }
                                val displayDesc = pluginTranslator?.getCached(rawDesc, resolvedLanguage) ?: rawDesc
                                AppleGroupedCard {
                                    RemotePluginRow(
                                        title = hit.pkg,
                                        subtitle = displayDesc,
                                        sourceTag = if (hit.version.isNotBlank()) "npm · v${hit.version}" else "npm",
                                        iconHint = "",
                                        isInstalling = isInstalling,
                                        enabled = state.installingPluginSpec == null,
                                        onOpenDetail = {
                                            pluginDetailTarget = PluginDetailCandidate(
                                                spec = hit.pkg,
                                                title = hit.pkg,
                                                description = rawDesc,
                                                sourceTag = if (hit.version.isNotBlank()) "npm · v${hit.version}" else "npm",
                                                version = hit.version,
                                                publisher = hit.publisher,
                                                homepageUrl = "https://www.npmjs.com/package/${hit.pkg}",
                                                isInstalled = isInstalled,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    item(key = "custom_endpoint_entry") {
                        AppleGroupedCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 60.dp)
                                    .clickable { showCustomEndpointSheet = true }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AppleSquircleIcon(
                                    icon = Icons.Rounded.Tune,
                                    backgroundColor = apple.purple,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(L("新增自訂相容端點"), style = MaterialTheme.typography.bodyLarge, color = apple.label)
                                    Text(
                                        text = L("OpenAI / Anthropic / Gemini 任意中轉站或私有部署"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = apple.secondaryLabel,
                                    )
                                }
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = apple.blue)
                            }
                        }
                    }

                    item(key = "api_key_presets_header") {
                        AppleSectionHeader("內建 API Key 平台（共 ${filteredApiPresets.size} 家）")
                    }
                    if (filteredApiPresets.isEmpty()) {
                        item(key = "api_key_presets_empty") {
                            AppleGroupedCard {
                                Text(
                                    text = L("找不到符合的 API Key 平台"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = apple.secondaryLabel,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    } else {
                        items(
                            items = filteredApiPresets,
                            key = { "preset_${it.id}" },
                        ) { preset ->
                            AppleGroupedCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 58.dp)
                                        .clickable { apiKeyTarget = preset }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    BrandIconTile(
                                        iconHint = preset.icon,
                                        idHint = preset.id,
                                        displayName = preset.name,
                                        fallbackColor = colorForBrand(preset.id, apple),
                                        fallbackIcon = Icons.Rounded.Key,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = L(preset.name.ifBlank { preset.id }),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = apple.label,
                                        )
                                        Text(
                                            text = L(preset.note.ifBlank { preset.id }),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = apple.secondaryLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (preset.added) {
                                        AppleBadgePill(
                                            text = "已加入",
                                            contentColor = statusPalette.running.content,
                                            containerColor = statusPalette.running.container,
                                        )
                                    }
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = apple.tertiaryLabel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pluginDetailTarget?.let { candidate ->
        val isInstallingThis = state.installingPluginSpec == candidate.spec
        PluginDetailBottomSheet(
            candidate = candidate,
            translator = pluginTranslator,
            isInstalling = isInstallingThis,
            canInstall = state.installingPluginSpec == null,
            onDismiss = { pluginDetailTarget = null },
            onInstall = {
                pluginDetailTarget = null
                val listing = candidate.listing
                if (listing != null) {
                    viewModel.installAndSignInPlugin(listing)
                } else {
                    viewModel.installPluginBySpec(candidate.spec, candidate.title)
                }
            },
            onOpenHomepage = { url ->
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
        )
    }

    apiKeyTarget?.let { preset ->
        var keyInput by remember(preset.id) { mutableStateOf("") }
        var revealKey by remember(preset.id) { mutableStateOf(false) }
        MochiModalSheet(
            onDismiss = { apiKeyTarget = null },
            title = "新增 ${preset.name.ifBlank { preset.id }}",
            detents = listOf(MochiSheetDetent.Large),
        ) { _ ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    textStyle = MonoTabularStyle,
                    visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    readClipboardString(context)?.let { pasted ->
                                        keyInput = pasted
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = L("從剪貼簿貼上"),
                                    tint = apple.secondaryLabel,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            IconButton(onClick = { revealKey = !revealKey }) {
                                Icon(
                                    imageVector = if (revealKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = L(if (revealKey) "隱藏金鑰" else "顯示金鑰"),
                                    tint = apple.secondaryLabel,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        viewModel.saveApiKeyProvider(preset.id, preset.name, keyInput)
                        apiKeyTarget = null
                        selectedSegment = 0
                    },
                    enabled = keyInput.isNotBlank() || preset.noKey,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    border = sheetHairline,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (apple.isDark) apple.elevatedSurface else apple.blue,
                        contentColor = if (apple.isDark) apple.label else Color.White,
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                ) {
                    Text(L("儲存並啟用"), fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showClaudeTokenSheet) {
        var tokenInput by remember { mutableStateOf("") }
        var revealToken by remember { mutableStateOf(false) }
        MochiModalSheet(
            onDismiss = { showClaudeTokenSheet = false },
            title = "Claude Setup Token",
            detents = listOf(MochiSheetDetent.Large),
        ) { _ ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = L("貼上由 `claude setup-token` 產生的 OAuth Token，無需電腦端 CLI 即可直接接入 Claude 訂閱。"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = apple.secondaryLabel,
                )
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("sk-ant-oat...") },
                    singleLine = !revealToken,
                    maxLines = if (revealToken) 4 else 1,
                    textStyle = MonoTabularStyle,
                    visualTransformation = if (revealToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    readClipboardString(context)?.let { pasted ->
                                        tokenInput = pasted
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = L("從剪貼簿貼上"),
                                    tint = apple.secondaryLabel,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            IconButton(onClick = { revealToken = !revealToken }) {
                                Icon(
                                    imageVector = if (revealToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = L(if (revealToken) "隱藏 Token" else "顯示 Token"),
                                    tint = apple.secondaryLabel,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        viewModel.submitClaudeSetupToken(tokenInput)
                        showClaudeTokenSheet = false
                        selectedSegment = 0
                    },
                    enabled = tokenInput.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    border = sheetHairline,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (apple.isDark) apple.elevatedSurface else apple.blue,
                        contentColor = if (apple.isDark) apple.label else Color.White,
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                ) {
                    Text(L("匯入 Token"), fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showCustomEndpointSheet) {
        var customName by remember { mutableStateOf("") }
        var customProtocol by remember { mutableStateOf("openai") }
        var customUrl by remember { mutableStateOf("") }
        var customKey by remember { mutableStateOf("") }
        var revealCustomKey by remember { mutableStateOf(false) }
        val customUrlError = remember(customUrl) {
            if (customUrl.isBlank()) null else SignInFlowHelper.validateCustomEndpointUrl(customUrl)
        }
        val canSubmitCustom = customName.isNotBlank() && SignInFlowHelper.validateCustomEndpointUrl(customUrl) == null

        MochiModalSheet(
            onDismiss = { showCustomEndpointSheet = false },
            title = "新增自訂相容端點",
            detents = listOf(MochiSheetDetent.Large),
        ) { _ ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text(L("平台名稱")) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("openai" to "OpenAI", "anthropic" to "Anthropic", "gemini" to "Gemini").forEach { (id, label) ->
                        val selected = customProtocol == id
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = when {
                                selected && apple.isDark -> apple.elevatedSurface
                                selected -> apple.blue
                                apple.isDark -> apple.tertiaryFill
                                else -> apple.groupedBackground
                            },
                            border = if (selected && apple.isDark) {
                                BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                            } else {
                                sheetHairline
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    customProtocol = id
                                },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = L(label),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = when {
                                        selected && !apple.isDark -> Color.White
                                        selected -> apple.label
                                        else -> apple.secondaryLabel
                                    },
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = customUrl,
                    onValueChange = { customUrl = it },
                    label = { Text(L("Base URL（如 https://api.example.com/v1）")) },
                    singleLine = true,
                    isError = customUrlError != null,
                    supportingText = customUrlError?.let { msg ->
                        { Text(L(msg), color = statusPalette.error.content) }
                    },
                    textStyle = MonoTabularStyle,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = customKey,
                    onValueChange = { customKey = it },
                    label = { Text(L("API Key（選填）")) },
                    singleLine = true,
                    textStyle = MonoTabularStyle,
                    visualTransformation = if (revealCustomKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    readClipboardString(context)?.let { pasted ->
                                        customKey = pasted
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = L("從剪貼簿貼上"),
                                    tint = apple.secondaryLabel,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            IconButton(onClick = { revealCustomKey = !revealCustomKey }) {
                                Icon(
                                    imageVector = if (revealCustomKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = L(if (revealCustomKey) "隱藏金鑰" else "顯示金鑰"),
                                    tint = apple.secondaryLabel,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        viewModel.saveCustomProvider(customName, customProtocol, customUrl, customKey)
                        showCustomEndpointSheet = false
                        selectedSegment = 0
                    },
                    enabled = canSubmitCustom,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    border = sheetHairline,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (apple.isDark) apple.elevatedSurface else apple.blue,
                        contentColor = if (apple.isDark) apple.label else Color.White,
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                ) {
                    Text(L("新增自訂端點"), fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    deleteProviderTarget?.let { target ->
        AppleConfirmDeleteDialog(
            title = "刪除平台「${target.name.ifBlank { target.id }}」？",
            message = "移除後將解除此平台的金鑰或登入帳號設定，相關路由組將不再調度此平台模型。",
            confirmLabel = "刪除平台",
            onConfirm = {
                viewModel.deleteProvider(target.id)
                deleteProviderTarget = null
            },
            onDismiss = { deleteProviderTarget = null },
        )
    }

    pluginWizard?.let { wizard ->
        PluginSignInWizardSheet(
            wizard = wizard,
            onSelectMethod = { idx -> viewModel.selectPluginMethod(wizard.provider, idx) },
            onSubmitAnswer = { answer -> viewModel.submitPluginPromptAnswer(answer) },
            onSubmitApiKey = { key -> viewModel.submitPluginApiKey(key) },
            onBackToMethods = { viewModel.resetPluginWizardToMethodSelection() },
            onDismiss = { viewModel.dismissPluginWizard() },
        )
    }

    managePluginTarget?.let { target ->
        MochiModalSheet(
            onDismiss = { managePluginTarget = null },
            title = target.displayName,
            detents = listOf(MochiSheetDetent.Medium),
        ) { _ ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = L(buildString {
                        append(target.spec)
                        if (target.version.isNotBlank()) append(" · v${target.version}")
                        if (target.latest.isNotBlank() && target.latest != target.version) {
                            append(" → 可升級 v${target.latest}")
                        }
                    }),
                    style = MonoTabularStyle,
                    color = apple.secondaryLabel,
                )
                Spacer(Modifier.height(4.dp))
                if (target.sub != null && !target.off) {
                    ApplePluginSheetActionRow(
                        icon = Icons.AutoMirrored.Rounded.Login,
                        iconBg = apple.blue,
                        title = if (target.sub.signedIn) "新增或切換帳號" else "立即登入",
                        onClick = {
                            managePluginTarget = null
                            viewModel.beginPluginSignIn(target.sub)
                        },
                    )
                }
                ApplePluginSheetActionRow(
                    icon = if (target.off) Icons.Rounded.PlayCircleOutline else Icons.Rounded.PauseCircleOutline,
                    iconBg = apple.orange,
                    title = if (target.off) "重新啟用此插件" else "暫時停用此插件",
                    onClick = {
                        managePluginTarget = null
                        viewModel.togglePlugin(target.spec, !target.off, target.displayName)
                    },
                )
                ApplePluginSheetActionRow(
                    icon = Icons.Rounded.SystemUpdateAlt,
                    iconBg = apple.green,
                    title = "檢查並升級插件",
                    onClick = {
                        managePluginTarget = null
                        viewModel.upgradePlugin(target.spec, target.displayName)
                    },
                )
                ApplePluginSheetActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    iconBg = apple.red,
                    title = "移除插件",
                    titleColor = apple.red,
                    onClick = {
                        managePluginTarget = null
                        removePluginTarget = target
                    },
                )
            }
        }
    }

    removePluginTarget?.let { target ->
        AppleConfirmDeleteDialog(
            title = "移除 ${target.displayName} 插件？",
            message = "移除後將卸載套件（${target.spec}），此插件提供的登入方式與模型通道也會隨之停用。日後隨時可重新安裝。",
            confirmLabel = "移除插件",
            onConfirm = {
                removePluginTarget = null
                viewModel.removePlugin(target.spec, target.displayName)
            },
            onDismiss = { removePluginTarget = null },
        )
    }

    if (showManualInstallDialog) {
        var manualSpec by remember { mutableStateOf("") }
        MochiDialog(
            visible = true,
            onDismissRequest = { showManualInstallDialog = false },
            title = L("手動安裝插件"),
            message = L("輸入 npm 套件名稱（例如 @magpie-community/opencode-trae-auth）或 GitHub 倉庫（github:owner/repo）："),
            actions = persistentListOf(
                MochiDialogAction(L("取消"), MochiDialogActionRole.Cancel),
                MochiDialogAction(
                    label = L("安裝"),
                    role = MochiDialogActionRole.Primary,
                    enabled = manualSpec.isNotBlank(),
                    onClick = {
                        val spec = manualSpec.trim()
                        if (spec.isNotBlank()) {
                            viewModel.installPluginBySpec(spec, spec)
                        }
                    },
                ),
            ),
        ) {
            MochiDialogTextField(
                value = manualSpec,
                onValueChange = { manualSpec = it },
                placeholder = L("套件名或 GitHub 倉庫"),
            )
        }
    }

    val managedProvider = managedAccountsProviderId?.let { targetId ->
        state.providers.firstOrNull { it.id == targetId }
    }
    if (managedProvider != null) {
        ProviderAccountsSheet(
            provider = managedProvider,
            quotas = state.accountQuotas,
            accentColor = colorForBrand(managedProvider.id, apple),
            onAddAccount = {
                viewModel.startReAuthOrAddAccount(
                    provider = managedProvider,
                    isAddingNew = true,
                )
            },
            onReAuthAccount = { agent, user ->
                viewModel.startReAuthOrAddAccount(
                    provider = managedProvider,
                    agent = agent,
                    user = user,
                    isAddingNew = false,
                )
            },
            onToggleAccount = { agent, user, enabled ->
                viewModel.toggleLoginAccount(agent, user, enabled)
            },
            onSwitchPrimary = { agent, user ->
                viewModel.switchPrimaryAccount(agent, user, managedProvider)
            },
            onReorderAccounts = { orderedUsers ->
                viewModel.reorderAccounts(managedProvider.id, orderedUsers)
            },
            onLiftRest = { restKey, userLabel ->
                viewModel.liftAccountRest(restKey, userLabel)
            },
            onForgetAccount = { agent, user ->
                viewModel.forgetLoginAccount(agent, user)
            },
            onSetAccountAlias = { user, alias ->
                viewModel.setAccountAlias(managedProvider.id, user, alias)
            },
            onSetAccountCap = { user, capPercent ->
                viewModel.setAccountCap(managedProvider.id, user, capPercent)
            },
            onSetAccountConcurrency = { user, limit ->
                viewModel.setAccountConcurrency(managedProvider.id, user, limit)
            },
            onSetAccountWeight = { user, weight ->
                viewModel.setAccountWeight(managedProvider.id, user, weight)
            },
            onToggleCapCareful = { enabled ->
                viewModel.setProviderCapCareful(managedProvider.id, enabled)
            },
            onToggleCapStop = { enabled ->
                viewModel.setProviderCapStop(managedProvider.id, enabled)
            },
            onSetProviderRouting = { routing ->
                viewModel.setProviderRouting(managedProvider, routing)
            },
            onDismiss = { managedAccountsProviderId = null },
        )
    }

    signInFlow?.let { flow ->
        OAuthSignInSheet(
            flow = flow,
            onSubmitCallback = { viewModel.submitManualCallback(it) },
            onRetry = { viewModel.retryLastSignIn() },
            onCancel = { viewModel.cancelOAuth() },
            onDismissDone = { viewModel.dismissOAuthResult() },
            onCopiedNotice = { label ->
                scope.launch { snackbarHostState.showSnackbar("已複製 $label") }
            },
            onSwitchMethod = if ((flow.pluginSub?.methods?.size ?: 0) > 1) {
                { viewModel.switchPluginSignInMethod() }
            } else {
                null
            },
            onSelectFallbackMethod = if ((flow.pluginSub?.methods?.size ?: 0) > 1) {
                { idx -> viewModel.switchToPluginMethod(idx) }
            } else {
                null
            },
        )
    }
}

private fun readClipboardString(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
}

@Composable
private fun AppleProviderRow(
    provider: ProviderItemDto,
    onToggle: (Boolean) -> Unit,
    onOpenAccounts: () -> Unit,
    onQuickReAuth: (agent: String, user: String) -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val view = LocalView.current
    val effectiveAccounts = provider.effectiveAccounts()
    val isOAuth = provider.isOAuthAccount()
    val badgeColors = if (!provider.off) statusPalette.running else statusPalette.stopped
    val restCount = provider.accountRests.values.sumOf { it.size }
    val enabledAccountCount = effectiveAccounts.count { !it.off }
    val lapsedAccounts = effectiveAccounts.filter { it.error.isNotBlank() }
    val firstLapsed = lapsedAccounts.firstOrNull()
    val firstLapsedAgent = provider.account?.logins
        ?.firstOrNull { it.lapsed.isNotBlank() }
        ?.agent
        ?.ifBlank { provider.account.agent }
        ?: provider.account?.agent.orEmpty().ifBlank { provider.id }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isOAuth) Modifier.clickable(onClick = onOpenAccounts) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BrandIconTile(
                iconHint = provider.icon,
                idHint = provider.preset.ifBlank { provider.id },
                displayName = provider.name.ifBlank { provider.id },
                fallbackColor = colorForBrand(provider.id, apple),
                fallbackIcon = if (isOAuth) Icons.AutoMirrored.Rounded.Login else Icons.Rounded.Key,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                        text = if (isOAuth) "OAuth · ${effectiveAccounts.size}" else "API Key",
                        contentColor = badgeColors.content,
                        containerColor = badgeColors.container,
                    )
                }
                val subtitle = when {
                    effectiveAccounts.isNotEmpty() ->
                        effectiveAccounts.joinToString(", ") { acct ->
                            val raw = acct.user.ifBlank { acct.name.ifBlank { acct.id } }
                            provider.accountAliasFor(acct.user).ifBlank { raw }
                        }
                    provider.host.isNotBlank() -> provider.host
                    else -> provider.id
                }
                Text(
                    text = L(subtitle),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = apple.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AppleSwitch(checked = !provider.off, onCheckedChange = onToggle)
        }

        if (isOAuth) {
            AppleInsetDivider(startIndent = 48.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val footerText = when {
                    lapsedAccounts.isNotEmpty() -> buildString {
                        append("${lapsedAccounts.size} 個帳號授權失效")
                        if (restCount > 0) append(" · $restCount 項冷卻中")
                    }
                    else -> buildString {
                        append("管理帳號（$enabledAccountCount/${effectiveAccounts.size} 啟用）")
                        if (effectiveAccounts.size > 1 && provider.routing.equals("order", ignoreCase = true)) {
                            append(" · 優先主號")
                        }
                        val cappedCount = effectiveAccounts.count { provider.accountCapFor(it.user) > 0 }
                        if (cappedCount > 0) append(" · $cappedCount 號限額")
                        if (restCount > 0) append(" · $restCount 項冷卻中")
                    }
                }
                val footerColor = when {
                    lapsedAccounts.isNotEmpty() -> statusPalette.error.content
                    restCount > 0 -> statusPalette.warning.content
                    apple.isDark -> apple.secondaryLabel
                    else -> apple.blue
                }
                Text(
                    text = L(footerText),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = footerColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (firstLapsed != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = statusPalette.error.container,
                        border = BorderStroke(1.dp, statusPalette.error.content.copy(alpha = 0.35f)),
                        modifier = Modifier.clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onQuickReAuth(firstLapsedAgent, firstLapsed.user)
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = statusPalette.error.content,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = L("重登"),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = statusPalette.error.content,
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = L("管理多帳號"),
                    tint = apple.tertiaryLabel,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun AppleOAuthActionRow(
    title: String,
    subtitle: String,
    iconHint: String,
    idHint: String,
    iconBg: Color,
    trailingText: String,
    onClick: () -> Unit,
) {
    val apple = LocalApplePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BrandIconTile(
            iconHint = iconHint,
            idHint = idHint,
            displayName = title,
            fallbackColor = iconBg,
            fallbackIcon = Icons.AutoMirrored.Rounded.Login,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(L(title), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = apple.label)
            Text(
                text = L(subtitle),
                style = MaterialTheme.typography.labelMedium,
                color = apple.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = L(trailingText),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = apple.blue,
        )
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = apple.tertiaryLabel, modifier = Modifier.size(18.dp))
    }
}

private data class ManagedPluginTarget(
    val spec: String,
    val displayName: String,
    val version: String,
    val latest: String,
    val off: Boolean,
    val sub: PluginSubDto?,
)

@Composable
private fun AppleInstalledPluginRow(
    title: String,
    subtitle: String,
    iconHint: String,
    idHint: String,
    iconBg: Color,
    trailingText: String,
    isBusy: Boolean,
    isDisabled: Boolean,
    canManage: Boolean,
    onClick: () -> Unit,
    onManage: () -> Unit,
) {
    val apple = LocalApplePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(enabled = !isBusy, onClick = onClick)
            .padding(start = 16.dp, end = if (canManage) 6.dp else 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BrandIconTile(
            iconHint = iconHint,
            idHint = idHint,
            displayName = title,
            fallbackColor = if (isDisabled) apple.tertiaryLabel else iconBg,
            fallbackIcon = Icons.Rounded.Extension,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = L(title),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = if (isDisabled) apple.secondaryLabel else apple.label,
            )
            Text(
                text = L(subtitle),
                style = MaterialTheme.typography.labelMedium,
                color = apple.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isBusy) {
            MochiActivityIndicator(
                modifier = Modifier.padding(end = 10.dp),
                size = 20.dp,
                color = apple.blue,
            )
        } else {
            Text(
                text = L(trailingText),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (isDisabled) apple.secondaryLabel else apple.blue,
            )
            if (canManage) {
                IconButton(
                    onClick = onManage,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = L("管理插件"),
                        tint = apple.secondaryLabel,
                    )
                }
            } else {
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = apple.tertiaryLabel, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ApplePluginSheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconBg: Color,
    title: String,
    titleColor: Color = LocalApplePalette.current.label,
    onClick: () -> Unit,
) {
    val apple = LocalApplePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleSquircleIcon(
            icon = icon,
            backgroundColor = iconBg,
            size = 32.dp,
            iconSize = 18.dp,
        )
        Text(
            text = L(title),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = titleColor,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = apple.tertiaryLabel,
            modifier = Modifier.size(18.dp),
        )
    }
}

private data class PluginDetailCandidate(
    val spec: String,
    val title: String,
    val description: String,
    val sourceTag: String,
    val iconHint: String = "",
    val providers: List<String> = emptyList(),
    val kind: String = "",
    val version: String = "",
    val publisher: String = "",
    val githubRepo: String = "",
    val homepageUrl: String = "",
    val isInstalled: Boolean = false,
    val listing: PluginListingDto? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PluginDetailBottomSheet(
    candidate: PluginDetailCandidate,
    translator: PluginTranslator?,
    isInstalling: Boolean,
    canInstall: Boolean,
    onDismiss: () -> Unit,
    onInstall: () -> Unit,
    onOpenHomepage: (String) -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val resolvedLanguage = LocalResolvedLanguage.current

    var readmeExcerpt by remember(candidate.spec) { mutableStateOf<String?>(null) }
    var isLoadingReadme by remember(candidate.spec) { mutableStateOf(false) }

    var translatedDesc by remember(candidate.spec, resolvedLanguage) {
        mutableStateOf(translator?.getCached(candidate.description, resolvedLanguage))
    }
    var translatedReadme by remember(candidate.spec, resolvedLanguage) { mutableStateOf<String?>(null) }
    var translationEngine by remember(candidate.spec, resolvedLanguage) { mutableStateOf<String?>(null) }
    var isTranslating by remember(candidate.spec, resolvedLanguage) { mutableStateOf(false) }
    var showOriginal by remember(candidate.spec) { mutableStateOf(false) }

    LaunchedEffect(candidate.spec, resolvedLanguage) {
        if (translator == null) return@LaunchedEffect
        val descNeeds = PluginTranslator.needsTranslation(candidate.description)
        if (descNeeds && translatedDesc == null) {
            isTranslating = true
            val res = translator.translate(candidate.description, resolvedLanguage)
            if (res != null) {
                translatedDesc = res.translatedText
                translationEngine = res.engineLabel
            }
            isTranslating = false
        }
        isLoadingReadme = true
        val excerpt = translator.fetchReadmeExcerpt(pkg = candidate.spec, githubRepo = candidate.githubRepo)
        isLoadingReadme = false
        if (!excerpt.isNullOrBlank() && !excerpt.equals(candidate.description.trim(), ignoreCase = true)) {
            readmeExcerpt = excerpt
            if (PluginTranslator.needsTranslation(excerpt)) {
                isTranslating = true
                val res = translator.translate(excerpt, resolvedLanguage)
                if (res != null) {
                    translatedReadme = res.translatedText
                    if (translationEngine == null) translationEngine = res.engineLabel
                }
                isTranslating = false
            }
        }
    }

    val hasAnyTranslation = !translatedDesc.isNullOrBlank() || !translatedReadme.isNullOrBlank()
    val shownDesc = if (!showOriginal && !translatedDesc.isNullOrBlank()) translatedDesc!! else candidate.description
    val shownReadme = if (!showOriginal && !translatedReadme.isNullOrBlank()) translatedReadme else readmeExcerpt

    MochiModalSheet(
        onDismiss = onDismiss,
        title = candidate.title,
        detents = listOf(MochiSheetDetent.Large),
    ) { _ ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BrandIconTile(
                    iconHint = candidate.iconHint,
                    idHint = candidate.providers.firstOrNull().orEmpty().ifBlank { candidate.title },
                    displayName = candidate.title,
                    fallbackColor = colorForBrand(candidate.title, apple),
                    fallbackIcon = Icons.Rounded.Extension,
                    size = 46.dp,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = L(candidate.title),
                        style = MaterialTheme.typography.titleLarge,
                        color = apple.label,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppleBadgePill(
                            text = candidate.sourceTag,
                            contentColor = apple.secondaryLabel,
                            containerColor = apple.tertiaryFill,
                        )
                        if (candidate.version.isNotBlank()) {
                            AppleBadgePill(
                                text = "v${candidate.version.removePrefix("v")}",
                                contentColor = apple.blue,
                                containerColor = apple.blue.copy(alpha = 0.12f),
                            )
                        }
                        if (candidate.isInstalled) {
                            AppleBadgePill(
                                text = "已安裝",
                                contentColor = statusPalette.running.content,
                                containerColor = statusPalette.running.container,
                            )
                        }
                    }
                }
            }

            // Package / Spec metadata block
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
                        text = L("插件識別碼：${candidate.spec}"),
                        style = MonoTabularStyle,
                        color = apple.label,
                    )
                    if (candidate.providers.isNotEmpty()) {
                        Text(
                            text = L("對應平台：${candidate.providers.joinToString(" · ")}"),
                            style = MaterialTheme.typography.labelMedium,
                            color = apple.secondaryLabel,
                        )
                    }
                    if (candidate.publisher.isNotBlank()) {
                        Text(
                            text = L("發布者：${candidate.publisher}"),
                            style = MaterialTheme.typography.labelMedium,
                            color = apple.secondaryLabel,
                        )
                    }
                }
            }

            // Description + free auto-translation toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = L("插件介紹"),
                        style = MaterialTheme.typography.titleMedium,
                        color = apple.label,
                    )
                    if (isTranslating) {
                        MochiActivityIndicator(size = 14.dp, color = apple.blue)
                        Text(L("免費翻譯中…"), style = MaterialTheme.typography.labelSmall, color = apple.blue)
                    } else if (!showOriginal && !translationEngine.isNullOrBlank()) {
                        AppleBadgePill(
                            text = translationEngine!!,
                            contentColor = apple.blue,
                            containerColor = apple.blue.copy(alpha = 0.12f),
                        )
                    }
                }
                if (hasAnyTranslation) {
                    TextButton(
                        onClick = { showOriginal = !showOriginal },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.heightIn(min = 34.dp),
                    ) {
                        Text(
                            text = L(if (showOriginal) "顯示譯文" else "查看原文"),
                            color = apple.blue,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = apple.groupedBackground,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = L(shownDesc.ifBlank { "暫無插件簡介" }),
                        style = MaterialTheme.typography.bodyMedium,
                        color = apple.label,
                    )
                    if (isLoadingReadme) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MochiActivityIndicator(size = 14.dp, color = apple.secondaryLabel)
                            Text(
                                text = L("正在載入更多說明（README 摘要）…"),
                                style = MaterialTheme.typography.labelSmall,
                                color = apple.secondaryLabel,
                            )
                        }
                    } else if (!shownReadme.isNullOrBlank()) {
                        AppleInsetDivider(startIndent = 0.dp)
                        Text(
                            text = L(shownReadme),
                            style = MaterialTheme.typography.bodySmall,
                            color = apple.secondaryLabel,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (candidate.homepageUrl.isNotBlank()) {
                    MochiButton(
                        onClick = { onOpenHomepage(candidate.homepageUrl) },
                        style = MochiButtonStyle.Tonal,
                    ) {
                        MochiText(L("檢視主頁"))
                    }
                }
                MochiButton(
                    onClick = onInstall,
                    enabled = canInstall && !isInstalling,
                    style = MochiButtonStyle.ProminentGlass,
                    modifier = Modifier.weight(1f),
                ) {
                    if (isInstalling) {
                        MochiActivityIndicator(size = 18.dp, color = MochiLocalContentColor.current)
                        MochiText(L("安裝中…"))
                    } else {
                        MochiText(
                            L(
                                when {
                                    candidate.isInstalled && candidate.listing != null -> "已安裝 · 立即登入／使用"
                                    candidate.isInstalled -> "重新安裝／更新插件"
                                    else -> "確認安裝插件"
                                },
                            ),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ApplePluginMarketRow(
    listing: PluginListingDto,
    displaySummary: String,
    isInstalled: Boolean,
    isInstalling: Boolean,
    enabled: Boolean,
    onOpenDetail: () -> Unit,
) {
    val apple = LocalApplePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(enabled = enabled && !isInstalling, onClick = onOpenDetail)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BrandIconTile(
            iconHint = listing.effectiveIcon(),
            idHint = listing.providers.firstOrNull().orEmpty().ifBlank { listing.name },
            displayName = listing.name.ifBlank { listing.pkg },
            fallbackColor = colorForBrand(listing.providers.firstOrNull() ?: listing.name, apple),
            fallbackIcon = Icons.Rounded.Extension,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = L(listing.name.ifBlank { listing.pkg }),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = apple.label,
            )
            Text(
                text = L(displaySummary.ifBlank { listing.pkg }),
                style = MaterialTheme.typography.labelMedium,
                color = apple.secondaryLabel,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isInstalling) {
            MochiActivityIndicator(size = 20.dp, color = apple.blue)
        } else {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = L("檢視插件詳情"),
                tint = apple.tertiaryLabel,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun RemotePluginRow(
    title: String,
    subtitle: String,
    sourceTag: String,
    iconHint: String,
    isInstalling: Boolean,
    enabled: Boolean,
    onOpenDetail: () -> Unit,
) {
    val apple = LocalApplePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(enabled = enabled && !isInstalling, onClick = onOpenDetail)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BrandIconTile(
            iconHint = iconHint,
            idHint = title,
            displayName = title,
            fallbackColor = colorForBrand(title, apple),
            fallbackIcon = Icons.Rounded.Extension,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = L(title),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = apple.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                AppleBadgePill(
                    text = sourceTag,
                    contentColor = apple.secondaryLabel,
                    containerColor = apple.tertiaryFill,
                )
            }
            Text(
                text = L(subtitle),
                style = MaterialTheme.typography.labelMedium,
                color = apple.secondaryLabel,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isInstalling) {
            MochiActivityIndicator(size = 20.dp, color = apple.blue)
        } else {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = L("檢視插件詳情"),
                tint = apple.tertiaryLabel,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun colorForBrand(id: String, apple: com.magpie.android.ui.theme.ApplePalette): Color {
    val key = id.lowercase()
    return when {
        key.contains("codex") || key.contains("openai") || key.contains("chatgpt") -> apple.teal
        key.contains("claude") || key.contains("anthropic") -> apple.orange
        key.contains("copilot") || key.contains("github") -> apple.indigo
        key.contains("gemini") || key.contains("google") -> apple.blue
        key.contains("cursor") || key.contains("kiro") -> apple.purple
        key.contains("grok") || key.contains("xai") -> apple.label.copy(alpha = 0.78f)
        key.contains("deepseek") || key.contains("qwen") || key.contains("zcode") -> apple.blue
        key.contains("kimi") || key.contains("mistral") || key.contains("mimo") -> apple.pink
        else -> {
            val palette = listOf(apple.blue, apple.indigo, apple.teal, apple.purple, apple.orange, apple.green, apple.pink)
            palette[kotlin.math.abs(key.hashCode()) % palette.size]
        }
    }
}
