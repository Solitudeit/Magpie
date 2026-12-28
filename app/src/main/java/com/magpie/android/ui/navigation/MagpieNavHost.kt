package com.magpie.android.ui.navigation

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.magpie.android.ui.common.AppLanguageRuntime
import com.magpie.android.ui.common.L
import com.magpie.android.ui.common.LocalFloatingNavBottomInset
import com.magpie.android.ui.common.LocalResolvedLanguage
import com.magpie.android.ui.common.rememberReducedMotion
import com.magpie.android.ui.home.HomeScreen
import com.magpie.android.ui.home.HomeViewModel
import com.magpie.android.ui.theme.LocalApplePalette
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiTabBar
import ui.feice.mochi.basic.MochiTabBarDefaults
import ui.feice.mochi.basic.MochiTabItem
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.effect.overscroll.ProvideMochiOverscroll
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.theme.MochiTheme

enum class MagpieTab(
    val route: String,
    val label: String,
    val title: String,
    val icon: ImageVector,
) {
    Home("home", "閘道", "Magpie", Icons.Rounded.Hub),
    Providers("providers", "平台", "AI 平台", Icons.Rounded.Dns),
    Models("models", "模型", "模型配置", Icons.AutoMirrored.Rounded.ViewList),
    Routing("routing", "路由", "路由組", Icons.Rounded.AccountTree),
    Activity("activity", "活動", "用量與日誌", Icons.AutoMirrored.Rounded.ReceiptLong),
}

const val ROUTE_SETTINGS = "settings"
const val ROUTE_FRPC_SETTINGS = "settings/frpc"

private val AppleSmoothOut = CubicBezierEasing(0.25f, 0.9f, 0.3f, 1f)

/**
 * Pure GPU-composited motion tokens for Keep-Alive tab switching and Settings push/pop,
 * paired with Mochi iOS 26/27 liquid glass MochiTabBar, MochiBackdrop, MochiTitleBar,
 * MochiToastHost, and rubber-band overscroll.
 */
private object PageMotion {
    const val TAB_DURATION_MS = 220
    const val TAB_SHIFT_FRACTION = 0.036f
    const val SETTINGS_STIFFNESS = 380f
    const val SETTINGS_PARALLAX_FRACTION = 0.20f
    const val SETTINGS_UNDERLAY_DIM = 0.30f
    const val REFRESH_SETTLE_DELAY_MS = 320L
    const val TAB_REFRESH_COOLDOWN_MS = 10_000L
}

private fun tabDirection(from: MagpieTab, to: MagpieTab): Int =
    if (to.ordinal >= from.ordinal) 1 else -1

@Composable
fun MagpieNavHost(
    homeViewModel: HomeViewModel,
    floatingNavBar: Boolean = false,
    liquidGlass: Boolean = true,
    isGatewayRunning: Boolean = true,
    onForegroundRefresh: (route: String) -> Unit = { route ->
        if (route == MagpieTab.Home.route) homeViewModel.refresh()
    },
    providersContent: @Composable (SnackbarHostState) -> Unit = { PlaceholderTab("平台管理") },
    modelsContent: @Composable (SnackbarHostState) -> Unit = { PlaceholderTab("模型配置") },
    routingContent: @Composable (SnackbarHostState) -> Unit = { PlaceholderTab("路由組") },
    activityContent: @Composable (SnackbarHostState) -> Unit = { PlaceholderTab("活動與日誌") },
    settingsContent: @Composable (SnackbarHostState, onOpenFrpc: () -> Unit) -> Unit = { _, _ -> PlaceholderTab("設定") },
    frpcSettingsContent: @Composable (SnackbarHostState) -> Unit = { PlaceholderTab("內網穿透（FRPC）") },
) {
    val apple = LocalApplePalette.current
    val resolvedLanguage = LocalResolvedLanguage.current
    val reducedMotion = rememberReducedMotion()
    val snackbarHostState = remember { SnackbarHostState() }
    val mochiToastState = rememberMochiToastState()
    val navScope = rememberCoroutineScope()

    // Seamlessly bridge every SnackbarHostState message across all screens into Mochi's
    // native iOS top Liquid Glass capsule MochiToastHost with Lucide icon + blur morph.
    val currentSnackbar = snackbarHostState.currentSnackbarData
    LaunchedEffect(currentSnackbar) {
        val data = currentSnackbar ?: return@LaunchedEffect
        val rawMessage = data.visuals.message
        val localized = AppLanguageRuntime.tr(rawMessage)
        val iconName = when {
            rawMessage.contains("失敗") || rawMessage.contains("錯誤") || rawMessage.contains("異常") ||
                rawMessage.contains("無法") || rawMessage.contains("無效") || rawMessage.contains("不可") -> "circle-alert"
            rawMessage.contains("複製") -> "copy-check"
            rawMessage.contains("刪除") || rawMessage.contains("清除") || rawMessage.contains("移除") -> "trash-2"
            else -> "circle-check"
        }
        mochiToastState.show(
            title = localized,
            icon = { tint ->
                MochiLucideIcon(
                    name = iconName,
                    tint = tint,
                    size = 18.dp,
                )
            },
            durationMillis = 2400L,
        )
        data.dismiss()
    }

    var selectedTab by remember { mutableStateOf(MagpieTab.Home) }
    var exitingTab by remember { mutableStateOf<MagpieTab?>(null) }
    var transitionDir by remember { mutableIntStateOf(1) }
    var visitedTabs by remember { mutableStateOf(setOf(MagpieTab.Home)) }
    var showSettings by remember { mutableStateOf(false) }
    var showFrpcSettings by remember { mutableStateOf(false) }

    val tabTransition = remember { Animatable(1f) }
    var transitionJob by remember { mutableStateOf<Job?>(null) }

    val settingsProgress by animateFloatAsState(
        targetValue = if (showSettings) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(dampingRatio = 1f, stiffness = PageMotion.SETTINGS_STIFFNESS)
        },
        label = "settingsPushProgress",
    )
    val frpcProgress by animateFloatAsState(
        targetValue = if (showSettings && showFrpcSettings) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(dampingRatio = 1f, stiffness = PageMotion.SETTINGS_STIFFNESS)
        },
        label = "frpcPushProgress",
    )

    val isSettings = showSettings
    val activeRoute = when {
        showSettings && showFrpcSettings -> ROUTE_FRPC_SETTINGS
        showSettings -> ROUTE_SETTINGS
        else -> selectedTab.route
    }
    val lastRefreshAtMs = remember { mutableStateMapOf<String, Long>() }

    fun navigateToTab(tab: MagpieTab) {
        if (showSettings) {
            showFrpcSettings = false
            showSettings = false
        }
        if (selectedTab == tab) return
        val fromTab = selectedTab
        val isFirstVisit = tab !in visitedTabs
        transitionJob?.cancel()
        transitionDir = tabDirection(fromTab, tab)
        transitionJob = navScope.launch {
            tabTransition.snapTo(0f)
            exitingTab = fromTab
            visitedTabs = visitedTabs + tab
            selectedTab = tab
            if (isFirstVisit) {
                delay(16L)
            }
            if (reducedMotion) {
                tabTransition.animateTo(1f, tween(110))
            } else {
                tabTransition.animateTo(1f, tween(PageMotion.TAB_DURATION_MS, easing = AppleSmoothOut))
            }
            exitingTab = null
        }
    }

    BackHandler(enabled = showSettings && showFrpcSettings) {
        showFrpcSettings = false
    }
    BackHandler(enabled = showSettings && !showFrpcSettings) {
        showSettings = false
    }
    BackHandler(enabled = !showSettings && selectedTab != MagpieTab.Home) {
        navigateToTab(MagpieTab.Home)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, activeRoute, isGatewayRunning) {
        if (!isGatewayRunning) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            delay(PageMotion.REFRESH_SETTLE_DELAY_MS)
            val now = SystemClock.elapsedRealtime()
            val last = lastRefreshAtMs[activeRoute]
            if (last == null || (now - last) >= PageMotion.TAB_REFRESH_COOLDOWN_MS) {
                lastRefreshAtMs[activeRoute] = now
                onForegroundRefresh(activeRoute)
            }
            while (true) {
                delay(30_000L)
                lastRefreshAtMs[activeRoute] = SystemClock.elapsedRealtime()
                onForegroundRefresh(activeRoute)
            }
        }
    }

    val tabBarItems = remember(resolvedLanguage) {
        MagpieTab.entries.map { tab ->
            MochiTabItem(
                label = AppLanguageRuntime.tr(tab.label),
                icon = tab.icon,
                selectedIcon = tab.icon,
                size = 22.dp,
            )
        }.toImmutableList()
    }

    val backdrop = rememberMochiBackdrop(background = apple.groupedBackground)
    val floatingBottomInset = if (!isSettings) 92.dp else 0.dp

    ProvideMochiOverscroll {
        // Never provide LocalMochiBackdrop above mochiBackdropSource(backdrop):
        // MochiBarGroup, MochiSearchBar, and MochiFloatingActionButton inside the tab screens
        // read LocalMochiBackdrop and would sample their own enclosing captureLayer while its
        // RenderNode is actively recording, creating a cyclic DisplayList crash on launch.
        // Instead, pass `backdrop` explicitly to the sibling MochiTabBar below (same pattern
        // as MochiTabScaffold).
        CompositionLocalProvider(
            LocalFloatingNavBottomInset provides floatingBottomInset,
            LocalContentColor provides apple.label,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(apple.groupedBackground),
            ) {
                // Keep-Alive main tabs container recorded into MochiBackdrop so Liquid Glass
                // MochiTabBar refracts real scrolling cards & typography beneath it.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .mochiBackdropSource(if (liquidGlass) backdrop else null)
                        .background(apple.groupedBackground)
                        .statusBarsPadding()
                        .graphicsLayer {
                            if (settingsProgress > 0.001f) {
                                translationX = if (reducedMotion) 0f else -size.width * PageMotion.SETTINGS_PARALLAX_FRACTION * settingsProgress
                                alpha = 1f - PageMotion.SETTINGS_UNDERLAY_DIM * settingsProgress
                            }
                        },
                ) {
                    MagpieTab.entries.forEach { tab ->
                        if (tab !in visitedTabs) return@forEach
                        key(tab.route) {
                            val isCurrent = tab == selectedTab
                            val isExiting = tab == exitingTab
                            val hasTransition = exitingTab != null
                            val baseModifier = Modifier
                                .fillMaxSize()
                                .zIndex(
                                    when {
                                        isCurrent -> 2f
                                        isExiting -> 1f
                                        else -> 0f
                                    },
                                )
                                .graphicsLayer {
                                    val p = tabTransition.value
                                    when {
                                        isCurrent && hasTransition -> {
                                            translationX = if (reducedMotion) {
                                                0f
                                            } else {
                                                size.width * PageMotion.TAB_SHIFT_FRACTION * (1f - p) * transitionDir
                                            }
                                            alpha = 0.15f + 0.85f * p
                                        }
                                        isExiting -> {
                                            translationX = if (reducedMotion) {
                                                0f
                                            } else {
                                                -size.width * (PageMotion.TAB_SHIFT_FRACTION * 0.55f) * p * transitionDir
                                            }
                                            alpha = (1f - p).coerceIn(0f, 1f)
                                        }
                                        isCurrent -> {
                                            translationX = 0f
                                            alpha = 1f
                                        }
                                        else -> {
                                            translationX = 0f
                                            alpha = 0f
                                        }
                                    }
                                }
                                .drawWithContent {
                                    val p = tabTransition.value
                                    if (isCurrent || (isExiting && p < 0.999f)) {
                                        drawContent()
                                    }
                                }
                                .background(apple.groupedBackground)

                            val finalModifier = if (isCurrent && !showSettings) {
                                baseModifier
                            } else {
                                baseModifier.clearAndSetSemantics {}
                            }

                            Box(modifier = finalModifier) {
                                when (tab) {
                                    MagpieTab.Home -> HomeScreen(
                                        viewModel = homeViewModel,
                                        snackbarHostState = snackbarHostState,
                                        onOpenSettings = { showSettings = true },
                                        onNavigateTab = ::navigateToTab,
                                    )
                                    MagpieTab.Providers -> providersContent(snackbarHostState)
                                    MagpieTab.Models -> modelsContent(snackbarHostState)
                                    MagpieTab.Routing -> routingContent(snackbarHostState)
                                    MagpieTab.Activity -> activityContent(snackbarHostState)
                                }
                            }
                        }
                    }
                }

                // Bottom soft scrim + iconic Mochi iOS 26/27 Liquid Glass TabBar
                if (!isSettings) {
                    val scrimBase = apple.groupedBackground
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .height(88.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        scrimBase.copy(alpha = if (liquidGlass) 0.35f else 0.72f),
                                        scrimBase.copy(alpha = if (liquidGlass) 0.65f else 0.96f),
                                    ),
                                ),
                            ),
                    )

                    MochiTabBar(
                        selectedIndex = selectedTab.ordinal,
                        onSelect = { index ->
                            MagpieTab.entries.getOrNull(index)?.let(::navigateToTab)
                        },
                        items = tabBarItems,
                        behavior = MochiTabBarDefaults.behavior(
                            height = if (floatingNavBar) 56.dp else 62.dp,
                            itemWidth = 76.dp,
                            showLabels = true,
                            selectedLabelOnly = floatingNavBar,
                        ),
                        material = if (liquidGlass) MochiTheme.materials.bar else null,
                        backdrop = if (liquidGlass) backdrop else null,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                // Settings overlay pushed over active tab with MochiTitleBar + MochiBackButton
                if (showSettings || settingsProgress > 0.001f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(10f)
                            .graphicsLayer {
                                val baseShift = if (reducedMotion) 0f else size.width * (1f - settingsProgress)
                                val subParallax = if (reducedMotion) 0f else -size.width * PageMotion.SETTINGS_PARALLAX_FRACTION * frpcProgress
                                translationX = baseShift + subParallax
                                alpha = if (reducedMotion) {
                                    settingsProgress
                                } else {
                                    1f - PageMotion.SETTINGS_UNDERLAY_DIM * frpcProgress
                                }
                            }
                            .background(apple.groupedBackground)
                            .navigationBarsPadding(),
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            MochiTitleBar(
                                title = L("設定"),
                                navigationIcon = {
                                    MochiBackButton(
                                        onClick = {
                                            showFrpcSettings = false
                                            showSettings = false
                                        },
                                    )
                                },
                                background = apple.groupedBackground,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            ) {
                                settingsContent(snackbarHostState) {
                                    showFrpcSettings = true
                                }
                            }
                        }
                    }
                }

                // Dedicated FRPC sub-page pushed over Settings with MochiTitleBar + MochiBackButton
                if ((showSettings && showFrpcSettings) || frpcProgress > 0.001f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(12f)
                            .graphicsLayer {
                                translationX = if (reducedMotion) 0f else size.width * (1f - frpcProgress)
                                alpha = if (reducedMotion) frpcProgress else 1f
                            }
                            .background(apple.groupedBackground)
                            .navigationBarsPadding(),
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            MochiTitleBar(
                                title = L("內網穿透（FRPC）"),
                                navigationIcon = {
                                    MochiBackButton(
                                        onClick = { showFrpcSettings = false },
                                    )
                                },
                                background = apple.groupedBackground,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            ) {
                                frpcSettingsContent(snackbarHostState)
                            }
                        }
                    }
                }

                // Native Mochi iOS top Liquid Glass capsule toast host
                MochiToastHost(state = mochiToastState)
            }
        }
    }
}

@Composable
private fun PlaceholderTab(name: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(L(name), style = MaterialTheme.typography.titleMedium)
    }
}
