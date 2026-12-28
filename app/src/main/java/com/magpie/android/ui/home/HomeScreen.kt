package com.magpie.android.ui.home

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.os.PowerManager
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magpie.android.core.GatewayStatus
import com.magpie.android.core.KeepAliveHelper
import com.magpie.android.ui.activity.RequestLogMetricsFormatter
import com.magpie.android.ui.common.AppleBadgePill
import com.magpie.android.ui.common.AppleCopyIconButton
import com.magpie.android.ui.common.AppleDesignTokens
import com.magpie.android.ui.common.AppleExpandChevron
import com.magpie.android.ui.common.AppleExpandSection
import com.magpie.android.ui.common.AppleGroupedCard
import com.magpie.android.ui.common.AppleInsetDivider
import com.magpie.android.ui.common.AppleSegmentedControl
import com.magpie.android.ui.common.BrandIconTile
import com.magpie.android.ui.common.LocalFloatingNavBottomInset
import com.magpie.android.ui.common.MochiModalSheet
import com.magpie.android.ui.common.MochiPullToRefreshLazyColumn
import com.magpie.android.ui.common.appleTactilePress
import com.magpie.android.ui.common.rememberReducedMotion
import com.magpie.android.ui.common.showImmediateSnackbar
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiStat
import ui.feice.mochi.basic.MochiStatRow
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text as MochiText
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.theme.LocalContentColor as MochiLocalContentColor
import com.magpie.android.ui.navigation.MagpieTab
import com.magpie.android.ui.theme.LocalApplePalette
import com.magpie.android.ui.theme.LocalMagpieStatusPalette
import com.magpie.android.ui.theme.MonoTabularStyle
import kotlinx.coroutines.launch
import java.util.Locale
import com.magpie.android.ui.common.L

private val HomeSignalBlue = Color(0xFF4F85DD)
private val HomeSignalAmber = Color(0xFFC8A03C)
private val HomeSignalSage = Color(0xFF82998A)

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenSettings: () -> Unit,
    onNavigateTab: (MagpieTab) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val apple = LocalApplePalette.current
    val floatingBottomInset = LocalFloatingNavBottomInset.current

    var showOtherProtocols by remember { mutableStateOf(false) }
    var showQuickTestSheet by remember { mutableStateOf(false) }
    var showTodayActivitySheet by remember { mutableStateOf(false) }

    var isBatteryExempt by remember {
        mutableStateOf(
            (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
                ?.isIgnoringBatteryOptimizations(context.packageName) ?: true,
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                isBatteryExempt = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun copyToClipboard(label: String, text: String, sensitive: Boolean = false) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        if (sensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        cm.setPrimaryClip(clip)
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        scope.launch { snackbarHostState.showImmediateSnackbar("已複製 $label") }
    }

    val isRunning = state.status == GatewayStatus.RUNNING
    val isStarting = state.status == GatewayStatus.STARTING
    val isActive = isRunning || isStarting

    MochiPullToRefreshLazyColumn(
        isRefreshing = state.isRefreshing,
        onRefresh = { if (isRunning) viewModel.refresh() },
        refreshEnabled = isRunning,
        modifier = modifier
            .fillMaxSize()
            .background(apple.groupedBackground),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 14.dp,
            bottom = 26.dp + floatingBottomInset,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Calm Large Title Header + Native Mochi iOS 26 Bar Group
        item(key = "home_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Magpie",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 30.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.6).sp,
                        ),
                        color = apple.label,
                    )
                    Text(
                        text = L(when {
                            isRunning && state.lanEnabled -> {
                                val host = state.lanIp ?: state.meshIp ?: "0.0.0.0"
                                "區網閘道 · $host:${state.gatewayPort}"
                            }
                            isRunning -> "本機閘道 · 埠口 ${state.gatewayPort}"
                            isStarting -> "正在初始化引擎…"
                            state.status == GatewayStatus.ERROR -> "服務狀態需要檢查"
                            else -> "AI 模型統一閘道"
                        }),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = apple.secondaryLabel,
                    )
                }

                MochiBarGroup {
                    MochiBarGroupItem(
                        onClick = { showQuickTestSheet = true },
                        enabled = isRunning,
                    ) {
                        MochiLucideIcon(
                            name = "flask-conical",
                            size = 20.dp,
                            contentDescription = L("快速連通測試"),
                        )
                    }
                    MochiBarGroupItem(
                        onClick = onOpenSettings,
                    ) {
                        MochiLucideIcon(
                            name = "settings",
                            size = 20.dp,
                            contentDescription = L("設定"),
                        )
                    }
                }
            }
        }

        // 2. Primary Gateway Control Card (Pure warm-charcoal hairline, zero glow/shadow/solid color)
        item(key = "gateway_control_card") {
            GatewayControlCard(
                state = state,
                isRunning = isRunning,
                isStarting = isStarting,
                isActive = isActive,
                onToggleService = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    viewModel.toggleService()
                },
                onSelectLan = { enableLan ->
                    if (enableLan != state.lanEnabled) {
                        viewModel.toggleLan(enableLan)
                    }
                },
                onCopyAddress = {
                    copyToClipboard("OpenAI 端點", state.endpoints.openAiBaseUrl)
                },
            )
        }

        // Contextual alerts (restrained hairline surface, signal amber/red icon only)
        if (state.systemProxyChanged) {
            item(key = "proxy_change_banner") {
                AppleGroupedCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = HomeSignalAmber,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = L("偵測到系統代理變更"),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = apple.label,
                            )
                            Text(
                                text = L(state.currentSystemProxy?.let { "目前代理：$it，重啟後生效" }
                                    ?: "系統代理已關閉，重啟後切回直連"),
                                style = MaterialTheme.typography.labelMedium,
                                color = apple.secondaryLabel,
                            )
                        }
                        TextButton(onClick = { viewModel.restartServiceForProxySync() }) {
                            Text(L("立即套用"), color = apple.label, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        if (state.warningMessage != null) {
            item(key = "lan_warning") {
                AppleGroupedCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = HomeSignalAmber,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = L(state.warningMessage.orEmpty()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = apple.secondaryLabel,
                        )
                    }
                }
            }
        }

        if (state.errorMessage != null) {
            item(key = "error_banner") {
                AppleGroupedCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = apple.red,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = L(state.errorMessage.orEmpty()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = apple.label,
                        )
                    }
                }
            }
        }

        // 3. Three-Column Concentric Arsenal Bento (Providers / Models / Routing)
        item(key = "arsenal_bento_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ArsenalMetricTile(
                    label = "在線平台",
                    value = if (isRunning) state.activeProviders.size.toString() else "—",
                    caption = "帳號管理",
                    onClick = { onNavigateTab(MagpieTab.Providers) },
                    modifier = Modifier.weight(1f),
                )
                ArsenalMetricTile(
                    label = "對話模型",
                    value = if (isRunning) state.availableModelCount.toString() else "—",
                    caption = "模型開關",
                    onClick = { onNavigateTab(MagpieTab.Models) },
                    modifier = Modifier.weight(1f),
                )
                ArsenalMetricTile(
                    label = "路由組",
                    value = if (isRunning) state.availableGroupCount.toString() else "—",
                    caption = "智慧調度",
                    onClick = { onNavigateTab(MagpieTab.Routing) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 4. Today's Traffic & Fine-Line Signal Pulse Card (color area strictly < 3%)
        item(key = "today_traffic_card") {
            TodayTrafficPulseCard(
                calls = state.todayCalls,
                tokens = state.todayTokens,
                avgTtftMs = state.avgTtftMs,
                buckets = state.pulseBuckets,
                providers = state.activeProviders,
                isRunning = isRunning,
                onOpenActivity = {
                    if (isRunning) {
                        viewModel.refresh()
                        showTodayActivitySheet = true
                    }
                },
            )
        }

        // 5. Clean Grayscale Quick Access Card (Base URL + API Key + Collapsible Protocols, zero colored squircles)
        item(key = "quick_access_card") {
            QuickAccessMaterialCard(
                state = state,
                showOtherProtocols = showOtherProtocols,
                onToggleOtherProtocols = { showOtherProtocols = !showOtherProtocols },
                onCopy = { label, text -> copyToClipboard(label, text) },
                onToggleRevealKey = { viewModel.revealOrCopyKey() },
                onCopyKey = {
                    viewModel.revealOrCopyKey { secret ->
                        copyToClipboard("API Key", secret, sensitive = true)
                    }
                },
                onOpenSettings = onOpenSettings,
            )
        }

        if (state.lanEnabled && !isBatteryExempt) {
            item(key = "battery_banner") {
                AppleGroupedCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryAlert,
                            contentDescription = null,
                            tint = HomeSignalAmber,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = L("建議開啟「忽略電池最佳化」"),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = apple.label,
                            )
                            Text(
                                text = L("避免息屏後限制背景網路，確保區網持續低延遲"),
                                style = MaterialTheme.typography.labelMedium,
                                color = apple.secondaryLabel,
                            )
                        }
                        TextButton(onClick = { KeepAliveHelper.openBatteryOptimizationSettings(context) }) {
                            Text(L("前往"), color = apple.label, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    if (showTodayActivitySheet) {
        TodayActivityBottomSheet(
            state = state,
            onRefresh = { viewModel.refresh() },
            onDismiss = { showTodayActivitySheet = false },
            onOpenFullActivity = {
                showTodayActivitySheet = false
                onNavigateTab(MagpieTab.Activity)
            },
        )
    }

    if (showQuickTestSheet) {
        QuickTestBottomSheet(
            state = state,
            onRunQuickTest = { model, effort -> viewModel.runQuickTest(model, effort) },
            onDismiss = {
                showQuickTestSheet = false
                viewModel.clearQuickTest()
            },
        )
    }
}

@Composable
private fun GatewayControlCard(
    state: HomeUiState,
    isRunning: Boolean,
    isStarting: Boolean,
    isActive: Boolean,
    onToggleService: () -> Unit,
    onSelectLan: (Boolean) -> Unit,
    onCopyAddress: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val reducedMotion = rememberReducedMotion()

    val statusDotColor = when {
        isRunning && state.lanEnabled -> HomeSignalBlue
        isRunning -> HomeSignalSage
        isStarting -> HomeSignalAmber
        state.status == GatewayStatus.ERROR -> apple.red
        else -> apple.tertiaryLabel
    }

    val dotBreathAlpha = if (isRunning && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "statusDotBreath")
        val alpha by transition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "statusDotBreathAlpha",
        )
        alpha
    } else {
        1.0f
    }

    AppleGroupedCard(cornerRadius = AppleDesignTokens.CARD_RADIUS_DP.dp) {
        // Upper gateway status + iOS 26 capsule raised monochrome power toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = isRunning, onClick = onCopyAddress)
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusDotColor.copy(alpha = dotBreathAlpha)),
                    )
                    Text(
                        text = L(when {
                            isRunning && state.lanEnabled -> "區網共用中"
                            isRunning -> "本機運行中"
                            isStarting -> "正在啟動"
                            state.status == GatewayStatus.ERROR -> "服務異常"
                            else -> "閘道已停止"
                        }),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = apple.label,
                    )
                }
                Text(
                    text = L(if (state.lanEnabled) {
                        buildString {
                            append("0.0.0.0:${state.gatewayPort}")
                            val ip = state.lanIp ?: state.meshIp
                            if (!ip.isNullOrBlank()) append(" · $ip")
                        }
                    } else {
                        "127.0.0.1:${state.gatewayPort}"
                    }),
                    style = MonoTabularStyle.copy(fontSize = 12.5.sp),
                    color = apple.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Native Mochi elastic capsule power toggle button
            MochiButton(
                onClick = onToggleService,
                style = if (isActive) MochiButtonStyle.Tonal else MochiButtonStyle.ProminentGlass,
                minHeight = 40.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                if (isStarting) {
                    MochiActivityIndicator(
                        size = 15.dp,
                        color = MochiLocalContentColor.current,
                    )
                } else {
                    MochiLucideIcon(
                        name = "power",
                        size = 16.dp,
                    )
                }
                MochiText(L(if (isActive) "停止" else "啟動"))
            }
        }

        AppleInsetDivider(startIndent = 16.dp)

        // Lower inline network mode row with Raised (凸選中) 本機 | 區網 switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = L("監聽模式"),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = apple.label,
                )
                Text(
                    text = L(when {
                        state.isTogglingLan -> "正在切換監聽模式…"
                        state.lanEnabled -> "同 Wi-Fi 設備可連 · 強制 Key 認證"
                        else -> "僅供本機 App 呼叫"
                    }),
                    style = MaterialTheme.typography.labelSmall,
                    color = apple.tertiaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            AppleSegmentedControl(
                options = listOf("本機", "區網"),
                selectedIndex = if (state.lanEnabled) 1 else 0,
                onSelect = { idx ->
                    if (isRunning && !state.isTogglingLan) {
                        onSelectLan(idx == 1)
                    }
                },
                height = 38.dp,
                insetStyle = false,
                modifier = Modifier.width(124.dp),
            )
        }
    }
}

@Composable
private fun ArsenalMetricTile(
    label: String,
    value: String,
    caption: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val apple = LocalApplePalette.current
    val interaction = remember { MutableInteractionSource() }
    AppleGroupedCard(
        cornerRadius = AppleDesignTokens.COMPACT_CARD_RADIUS_DP.dp,
        modifier = modifier
            .appleTactilePress(interaction, pressedScale = 0.965f)
            .clip(RoundedCornerShape(AppleDesignTokens.COMPACT_CARD_RADIUS_DP.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = L(label),
                style = MaterialTheme.typography.labelMedium,
                color = apple.secondaryLabel,
                maxLines = 1,
            )
            Text(
                text = L(value),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = apple.label,
                maxLines = 1,
            )
            Text(
                text = L(caption),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = apple.tertiaryLabel,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TodayTrafficPulseCard(
    calls: Long,
    tokens: Long,
    avgTtftMs: Long?,
    buckets: List<Int>,
    providers: List<ActiveProviderBadge>,
    isRunning: Boolean,
    onOpenActivity: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val interaction = remember { MutableInteractionSource() }
    val emptyTrack = if (apple.isDark) Color(0x1CFFFFFF) else Color(0x1F000000)

    AppleGroupedCard(
        cornerRadius = AppleDesignTokens.CARD_RADIUS_DP.dp,
        modifier = Modifier
            .appleTactilePress(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(AppleDesignTokens.CARD_RADIUS_DP.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onOpenActivity,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = L("今日活動"),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = apple.label,
                    )
                    if (isRunning && providers.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            providers.take(4).forEach { p ->
                                BrandIconTile(
                                    iconHint = p.icon,
                                    idHint = p.preset.ifBlank { p.id },
                                    displayName = p.name,
                                    fallbackColor = apple.tertiaryFill,
                                    size = 18.dp,
                                    iconPadding = 2.dp,
                                )
                            }
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = L("額度與日誌"),
                        style = MaterialTheme.typography.labelSmall,
                        color = apple.tertiaryLabel,
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = apple.tertiaryLabel,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TrafficStatCell(
                    label = "請求數",
                    value = if (isRunning) calls.toString() else "—",
                    valueColor = apple.label,
                    modifier = Modifier.weight(1f),
                )
                TrafficStatCell(
                    label = "總 Token",
                    value = if (isRunning) formatHomeCompactNumber(tokens) else "—",
                    valueColor = apple.label,
                    modifier = Modifier.weight(1f),
                )
                val ttftColor = when {
                    !isRunning || avgTtftMs == null -> apple.label
                    avgTtftMs >= 4000L -> HomeSignalAmber
                    else -> HomeSignalSage
                }
                TrafficStatCell(
                    label = "平均首字",
                    value = if (isRunning && avgTtftMs != null) {
                        RequestLogMetricsFormatter.formatDurationShort(avgTtftMs)
                    } else {
                        "—"
                    },
                    valueColor = ttftColor,
                    modifier = Modifier.weight(1f),
                )
            }

            // Ultra-fine 12-bar signal-blue micro histogram (keeps color coverage < 3%)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val safeBuckets = if (buckets.size == 12) buckets else List(12) { 0 }
                val maxBucket = (safeBuckets.maxOrNull() ?: 0).coerceAtLeast(1)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp),
                ) {
                    val count = 12
                    val slotWidth = size.width / count
                    val lineWidth = 4.dp.toPx()
                    val radius = CornerRadius(lineWidth / 2f, lineWidth / 2f)
                    val baselineH = 3.5.dp.toPx()
                    val minActiveH = 8.dp.toPx()

                    safeBuckets.forEachIndexed { idx, value ->
                        val left = idx * slotWidth + (slotWidth - lineWidth) / 2f
                        if (value <= 0 || !isRunning) {
                            drawRoundRect(
                                color = emptyTrack,
                                topLeft = Offset(left, size.height - baselineH),
                                size = Size(lineWidth, baselineH),
                                cornerRadius = radius,
                            )
                        } else {
                            val ratio = (value.toFloat() / maxBucket.toFloat()).coerceIn(0f, 1f)
                            val h = (minActiveH + (size.height - minActiveH) * ratio).coerceAtMost(size.height)
                            drawRoundRect(
                                color = HomeSignalBlue,
                                topLeft = Offset(left, size.height - h),
                                size = Size(lineWidth, h),
                                cornerRadius = radius,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    listOf("00", "06", "12", "18", "24").forEach { mark ->
                        Text(
                            text = L(mark),
                            style = MonoTabularStyle.copy(fontSize = 10.sp),
                            color = apple.tertiaryLabel,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrafficStatCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val apple = LocalApplePalette.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = L(label),
            style = MaterialTheme.typography.labelSmall,
            color = apple.tertiaryLabel,
        )
        Text(
            text = L(value),
            style = MonoTabularStyle.copy(
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickAccessMaterialCard(
    state: HomeUiState,
    showOtherProtocols: Boolean,
    onToggleOtherProtocols: () -> Unit,
    onCopy: (String, String) -> Unit,
    onToggleRevealKey: () -> Unit,
    onCopyKey: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val apple = LocalApplePalette.current
    AppleGroupedCard(cornerRadius = AppleDesignTokens.CARD_RADIUS_DP.dp) {
        // OpenAI Base URL (clean monochrome row, zero colored squircles)
        HomeEndpointRow(
            label = "OpenAI Base URL",
            value = state.endpoints.openAiBaseUrl,
            onCopy = { onCopy("OpenAI 端點", state.endpoints.openAiBaseUrl) },
        )

        if (state.lanEnabled && !state.meshIp.isNullOrBlank() && state.meshIp != state.lanIp) {
            val meshUrl = "http://${state.meshIp}:${state.gatewayPort}/v1"
            AppleInsetDivider(startIndent = 16.dp)
            HomeEndpointRow(
                label = "固定內網端點（切網不斷線）",
                value = meshUrl,
                onCopy = { onCopy("固定內網端點", meshUrl) },
            )
        }

        AppleInsetDivider(startIndent = 16.dp)

        // Gateway API Key
        val displayedKey = when {
            state.isKeyRevealed && !state.revealedKeySecret.isNullOrBlank() ->
                state.revealedKeySecret.orEmpty()
            !state.primaryKey?.masked.isNullOrBlank() ->
                state.primaryKey?.masked.orEmpty()
            else -> "尚未建立（點右側自動產生）"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = L("閘道 API Key"),
                    style = MaterialTheme.typography.labelSmall,
                    color = apple.tertiaryLabel,
                )
                Text(
                    text = L(displayedKey),
                    style = MonoTabularStyle.copy(fontSize = 13.sp),
                    color = apple.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onToggleRevealKey,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = if (state.isKeyRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = L("切換顯示 API Key"),
                    tint = apple.secondaryLabel,
                    modifier = Modifier.size(18.dp),
                )
            }
            AppleCopyIconButton(
                onClick = onCopyKey,
                contentDescription = L("複製 API Key"),
                tint = apple.label,
            )
        }

        AppleInsetDivider(startIndent = 16.dp)

        // Collapsible other protocols + Manage keys inline footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onToggleOtherProtocols)
                .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = L("Anthropic / Gemini 端點"),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                    color = apple.secondaryLabel,
                )
                AppleExpandChevron(
                    expanded = showOtherProtocols,
                    tint = apple.tertiaryLabel,
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = apple.tertiaryLabel,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = L("管理金鑰"),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
                    color = apple.secondaryLabel,
                )
            }
        }

        AppleExpandSection(expanded = showOtherProtocols) {
            AppleInsetDivider(startIndent = 16.dp)
            HomeEndpointRow(
                label = "Anthropic / Claude（不含 /v1）",
                value = state.endpoints.anthropicBaseUrl,
                onCopy = { onCopy("Anthropic 端點", state.endpoints.anthropicBaseUrl) },
            )
            AppleInsetDivider(startIndent = 16.dp)
            HomeEndpointRow(
                label = "Gemini 原生端點",
                value = state.endpoints.geminiBaseUrl,
                onCopy = { onCopy("Gemini 端點", state.endpoints.geminiBaseUrl) },
            )
            AppleInsetDivider(startIndent = 16.dp)
            Text(
                text = L("第三方客戶端（如 Chatbox）填寫位址請保留 http://；模型名預設為 provider/model（例如 opencode/deepseek-v4.1-flash-free），亦可至設定開啟裸模型 ID。"),
                style = MaterialTheme.typography.labelSmall,
                color = apple.tertiaryLabel,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun HomeEndpointRow(
    label: String,
    value: String,
    onCopy: () -> Unit,
) {
    val apple = LocalApplePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = L(label),
                style = MaterialTheme.typography.labelSmall,
                color = apple.tertiaryLabel,
            )
            Text(
                text = L(value),
                style = MonoTabularStyle.copy(fontSize = 13.sp),
                color = apple.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AppleCopyIconButton(
            onClick = onCopy,
            contentDescription = L("複製 $label"),
            tint = apple.label,
        )
    }
}

@Composable
private fun TodayActivityBottomSheet(
    state: HomeUiState,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    onOpenFullActivity: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val usage = state.todayUsage

    MochiModalSheet(
        onDismiss = onDismiss,
        title = "今日活動（近 24 小時）",
        detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
        initial = MochiSheetDetent.Medium,
        headerActions = {
            MochiBarButton(text = L("刷新"), onClick = onRefresh)
        },
    ) { dismiss ->
        MochiListCard(animateHeight = false) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MochiStatRow {
                    MochiStat(
                        value = state.todayCalls.toString(),
                        label = L("24 小時請求"),
                    )
                    MochiStat(
                        value = formatHomeCompactNumber(state.todayTokens),
                        label = L("總 Token"),
                    )
                    MochiStat(
                        value = state.avgTtftMs?.toString(),
                        unit = if (state.avgTtftMs != null) "ms" else null,
                        label = L("平均首字"),
                    )
                }

                if (usage != null) {
                    AppleInsetDivider(startIndent = 0.dp)
                    val details = buildList {
                        add("輸入 ${formatHomeCompactNumber(usage.effectiveInputTokens())}")
                        add("輸出 ${formatHomeCompactNumber(usage.effectiveOutputTokens())}")
                        if (usage.reasoning > 0L) add("推理 ${formatHomeCompactNumber(usage.reasoning)}")
                        if (usage.cacheRead > 0L) add("快取命中 ${formatHomeCompactNumber(usage.cacheRead)}")
                        if (usage.errors > 0L) add("失敗 ${usage.errors} 次")
                    }.joinToString(" · ")
                    Text(
                        text = L(details),
                        style = MonoTabularStyle.copy(fontSize = 11.5.sp),
                        color = apple.secondaryLabel,
                    )
                }

                FineLinePulseSparkline(
                    buckets = state.pulseBuckets,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                )
            }
        }

        val topModels = usage?.models.orEmpty().sortedByDescending { it.calls }.take(4)
        if (topModels.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = L("熱門模型（24 小時）"),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = apple.secondaryLabel,
                )
                MochiListCard(animateHeight = false) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        topModels.forEachIndexed { idx, m ->
                            if (idx > 0) AppleInsetDivider(startIndent = 0.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = L(m.displayName()),
                                    style = MonoTabularStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                                    color = apple.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = L("${m.calls} 次 · ${formatHomeCompactNumber(m.totalTokens())}"),
                                    style = MonoTabularStyle.copy(fontSize = 11.5.sp),
                                    color = apple.secondaryLabel,
                                )
                            }
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = L("最近請求（${state.recentRequests.size}）"),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = apple.secondaryLabel,
            )
            if (state.recentRequests.isEmpty()) {
                MochiListCard(animateHeight = false) {
                    Text(
                        text = L("近 24 小時內尚無閘道請求紀錄。"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = apple.secondaryLabel,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                MochiListCard(animateHeight = false) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                        state.recentRequests.take(6).forEachIndexed { idx, row ->
                            if (idx > 0) AppleInsetDivider(startIndent = 0.dp)
                            val badgeColors = when {
                                row.status in 200..299 -> statusPalette.running
                                row.status == 429 -> statusPalette.warning
                                row.status >= 400 -> statusPalette.error
                                else -> statusPalette.stopped
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = L(row.model.ifBlank { row.requestedModel.ifBlank { "(unknown)" } }),
                                        style = MonoTabularStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                                        color = apple.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = buildList {
                                        if (row.provider.isNotBlank()) add(row.provider)
                                        if (row.effort.isNotBlank()) add("思考 ${row.effort}")
                                        add(RequestLogMetricsFormatter.formatSummaryBadge(row))
                                    }.joinToString(" · ")
                                    Text(
                                        text = L(meta),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = apple.secondaryLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                AppleBadgePill(
                                    text = if (row.status > 0) "${row.status}" else "---",
                                    containerColor = badgeColors.container,
                                    contentColor = badgeColors.content,
                                )
                            }
                        }
                    }
                }
            }
        }

        MochiButton(
            onClick = {
                dismiss()
                onOpenFullActivity()
            },
            style = MochiButtonStyle.Tonal,
            modifier = Modifier.fillMaxWidth(),
        ) {
            MochiText(L("前往完整活動與日誌"))
        }
    }
}

@Composable
private fun QuickTestBottomSheet(
    state: HomeUiState,
    onRunQuickTest: (String, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    var modelInput by remember {
        mutableStateOf(state.availableModels.firstOrNull().orEmpty())
    }
    var selectedEffort by remember { mutableStateOf("") }
    val effortChoices = remember {
        listOf("" to "預設", "low" to "low", "medium" to "medium", "high" to "high", "xhigh" to "xhigh", "max" to "max")
    }
    val matchingModels = remember(state.availableModels, modelInput) {
        val q = modelInput.trim().lowercase()
        val list = if (q.isEmpty()) {
            state.availableModels
        } else {
            state.availableModels.filter { it.lowercase().contains(q) && it != modelInput.trim() }
        }
        list.take(6)
    }

    MochiModalSheet(
        onDismiss = onDismiss,
        title = "快速連通與思考測試",
        detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
        initial = MochiSheetDetent.Medium,
    ) { _ ->
        Text(
            text = L("從下方直接點選路由組或模型（或手動輸入），可選擇性指定思考檔位實測回應。"),
            style = MaterialTheme.typography.bodyMedium,
            color = apple.secondaryLabel,
        )
        MochiTextField(
            value = modelInput,
            onValueChange = { modelInput = it },
            placeholder = L("模型或路由組 ID（如 group/daily）"),
            singleLine = true,
            textStyle = MonoTabularStyle,
            modifier = Modifier.fillMaxWidth(),
        )
        if (matchingModels.isNotEmpty()) {
            MochiChipGroup(contentPadding = PaddingValues(0.dp)) {
                matchingModels.forEach { candidate ->
                    MochiChip(
                        label = candidate,
                        selected = modelInput == candidate,
                        onClick = { modelInput = candidate },
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = L("思考檔位（可選）"),
                style = MaterialTheme.typography.labelMedium,
                color = apple.secondaryLabel,
            )
            MochiChipGroup(contentPadding = PaddingValues(0.dp)) {
                effortChoices.forEach { (effortVal, label) ->
                    MochiChip(
                        label = L(label),
                        selected = selectedEffort == effortVal,
                        onClick = { selectedEffort = effortVal },
                    )
                }
            }
        }
        MochiButton(
            onClick = { onRunQuickTest(modelInput, selectedEffort.takeIf { it.isNotBlank() }) },
            enabled = modelInput.isNotBlank() && !state.isTestingModel,
            style = MochiButtonStyle.ProminentGlass,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (state.isTestingModel) {
                MochiActivityIndicator(
                    size = 18.dp,
                    color = MochiLocalContentColor.current,
                )
                Spacer(Modifier.width(6.dp))
                MochiText(L("測試中…"))
            } else {
                MochiLucideIcon("play", size = 16.dp)
                MochiText(L("發送測試請求"))
            }
        }
        state.quickTestResult?.let { res ->
            val colors = if (res.ok) statusPalette.running else statusPalette.error
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.container,
                border = BorderStroke(1.dp, colors.content.copy(alpha = 0.25f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = if (res.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = colors.content,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = L(if (res.ok) "測試成功 · ${res.latencyMs} ms" else "測試失敗 · ${res.latencyMs} ms"),
                            style = MonoTabularStyle,
                            color = colors.content,
                        )
                        if (res.ok && res.requestedEffort.isNotBlank()) {
                            val thinkStatus = when {
                                res.producedReasoning -> "已觸發思考（檔位 ${res.requestedEffort}" +
                                    (if (res.reasoningTokens > 0L) " · 推理 ${res.reasoningTokens} tokens" else "") + "）"
                                else -> "已送出檔位 ${res.requestedEffort}，但上游未回傳可見推理內容（可能隱藏或未支援）"
                            }
                            Text(
                                text = L(thinkStatus),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.content,
                            )
                        }
                        if (res.ok && res.reasoningText.isNotBlank()) {
                            Text(
                                text = L("思考摘要：${res.reasoningText.take(160)}"),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.content.copy(alpha = 0.85f),
                            )
                        }
                        Text(
                            text = L(if (res.ok) res.replyText.ifBlank { "(空白回應)" } else res.errorMessage.orEmpty()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.content,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FineLinePulseSparkline(
    buckets: List<Int>,
    modifier: Modifier = Modifier,
) {
    val apple = LocalApplePalette.current
    val safeBuckets = if (buckets.isNotEmpty()) buckets else List(12) { 0 }
    val maxVal = (safeBuckets.maxOrNull() ?: 0).coerceAtLeast(1)
    val activeColor = HomeSignalBlue
    val idleColor = if (apple.isDark) Color.White.copy(alpha = 0.14f) else apple.separator.copy(alpha = 0.55f)
    Canvas(modifier = modifier) {
        val count = safeBuckets.size
        val gap = 6.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(3.dp.toPx())
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        safeBuckets.forEachIndexed { idx, value ->
            val fraction = if (value <= 0) 0.14f else (value.toFloat() / maxVal.toFloat()).coerceIn(0.22f, 1f)
            val barH = size.height * fraction
            val left = idx * (barWidth + gap)
            drawRoundRect(
                color = if (value > 0) activeColor else idleColor,
                topLeft = Offset(left, size.height - barH),
                size = Size(barWidth, barH),
                cornerRadius = radius,
            )
        }
    }
}

private fun formatHomeCompactNumber(value: Long): String = when {
    value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    value >= 1_000L -> String.format(Locale.US, "%.1fK", value / 1_000.0)
    else -> value.toString()
}
