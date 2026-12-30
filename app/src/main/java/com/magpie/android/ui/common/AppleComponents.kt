package com.magpie.android.ui.common

import android.animation.ValueAnimator
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.kyant.capsule.ContinuousRoundedRectangle
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiProgressDefaults
import ui.feice.mochi.basic.MochiSearchBar
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import ui.feice.mochi.basic.MochiLazySheetScaffold
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.effect.overscroll.rememberMochiOverscrollEffect
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListIconTile
import ui.feice.mochi.list.MochiSwipeAction
import ui.feice.mochi.list.MochiSwipeRow
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.magpie.android.ui.theme.LocalApplePalette
import kotlinx.coroutines.delay

/** Extra bottom padding screens should reserve when the Floating Pill Bottom Bar is active. */
val LocalFloatingNavBottomInset = compositionLocalOf { 0.dp }

@Composable
fun rememberReducedMotion(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var reduced by remember { mutableStateOf(!ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reduced = !ValueAnimator.areAnimatorsEnabled()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return reduced
}

/**
 * iOS 26 concentric geometry tokens fused with Study 001 matte charcoal surfaces (zero liquid glass).
 */
object AppleDesignTokens {
    const val CARD_RADIUS_DP = 22f
    const val COMPACT_CARD_RADIUS_DP = 18f
    const val CONTROL_RADIUS_DP = 14f
    const val SHEET_RADIUS_DP = 28f
    const val PILL_RADIUS_DP = 999f

    fun concentricInnerRadius(outerRadiusDp: Float, insetPaddingDp: Float): Float =
        (outerRadiusDp - insetPaddingDp).coerceAtLeast(8f)

    fun navTabWeight(selected: Boolean): Float = if (selected) 1.26f else 1.0f
}

/**
 * Apple §1 instant pointer-down tactile feedback:
 * scales subtly and applies a soft matte surface lift on press, releasing with a critically damped spring.
 */
fun Modifier.appleTactilePress(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.975f,
    highlightAlpha: Float = 0.045f,
): Modifier = composed {
    val apple = LocalApplePalette.current
    val reducedMotion = rememberReducedMotion()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) pressedScale else 1f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            )
        },
        label = "appleTactileScale",
    )
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) highlightAlpha else 0f,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 90),
        label = "appleTactileHighlight",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            drawContent()
            if (overlayAlpha > 0.001f) {
                drawRect(
                    color = (if (apple.isDark) Color.White else Color.Black).copy(alpha = overlayAlpha),
                )
            }
        }
}

/**
 * Apple §12 / iOS 26 matte paper scroll-edge feathering (no transparent glass blur, no hard divider cut).
 */
@Composable
fun AppleScrollEdgeFade(
    modifier: Modifier = Modifier,
    height: Dp = 14.dp,
    topToBottom: Boolean = true,
) {
    val bg = LocalApplePalette.current.groupedBackground
    val colors = if (topToBottom) {
        listOf(bg, bg.copy(alpha = 0.65f), Color.Transparent)
    } else {
        listOf(Color.Transparent, bg.copy(alpha = 0.65f), bg)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(Brush.verticalGradient(colors = colors)),
    )
}

fun Modifier.applePressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.965f,
): Modifier = composed {
    val reducedMotion = rememberReducedMotion()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) pressedScale else 1f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            )
        },
        label = "applePressScale",
    )
    if (scale == 1f) {
        this
    } else {
        this.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    }
}

/**
 * iOS-style tactile button feedback:
 * - compresses to 0.96 on touch-down (instant, no waiting for release)
 * - draws an inset edge shadow while compressed so the surface reads as pressed into the page
 * - releases with a lightly under-damped spring, producing a small overshoot (Spring Overshoot)
 */
fun Modifier.applePressFeedback(
    interactionSource: MutableInteractionSource,
    cornerRadius: Dp = 14.dp,
    pressedScale: Float = 0.96f,
): Modifier = composed {
    val reducedMotion = rememberReducedMotion()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) pressedScale else 1f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = if (pressed) Spring.DampingRatioNoBouncy else 0.72f,
                stiffness = if (pressed) Spring.StiffnessMedium else Spring.StiffnessMediumLow,
            )
        },
        label = "applePressFeedback",
    )
    val radiusPx = with(LocalDensity.current) { cornerRadius.toPx() }
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            drawContent()
            if (pressed && !reducedMotion) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.20f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.10f),
                        ),
                    ),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
}

/**
 * Apple WWDC exponential-decay momentum projection:
 * projects resting position from pointer release velocity so flicks decide
 * snap target by where the gesture is *going*, not just release position.
 */
internal fun appleProjectMomentum(
    initialVelocityPxPerSec: Float,
    decelerationRate: Float = 0.99f,
): Float = (initialVelocityPxPerSec / 1000f) * decelerationRate / (1f - decelerationRate)

/**
 * Apple WWDC progressive rubber-banding at soft boundaries.
 */
internal fun appleRubberBand(
    overshoot: Float,
    dimension: Float,
    constant: Float = 0.55f,
): Float {
    if (dimension <= 0f) return 0f
    return (overshoot * dimension * constant) / (dimension + constant * abs(overshoot))
}

/**
 * Resolves swipe-to-reveal snap point (`0f` closed vs `-revealWidthPx` open)
 * by snapping to the point nearest the momentum-projected endpoint.
 */
internal fun appleResolveSwipeTarget(
    currentOffsetPx: Float,
    velocityPxPerSec: Float,
    revealWidthPx: Float,
): Float {
    if (revealWidthPx <= 0f) return 0f
    val projected = currentOffsetPx + appleProjectMomentum(velocityPxPerSec)
    val distToClosed = abs(projected - 0f)
    val distToOpen = abs(projected - (-revealWidthPx))
    return if (distToOpen < distToClosed) -revealWidthPx else 0f
}

data class AppleSwipeAction(
    val label: String,
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color = Color.White,
    val onClick: () -> Unit,
)

/**
 * Native Mochi swipe-to-reveal row delegating to [MochiSwipeRow] with iOS capsule actions,
 * full-swipe threshold, haptics, and automatic single-open-row coordination.
 */
@Composable
fun AppleSwipeRevealRow(
    actions: List<AppleSwipeAction>,
    modifier: Modifier = Modifier,
    actionWidth: Dp = 76.dp,
    content: @Composable () -> Unit,
) {
    if (actions.isEmpty()) {
        content()
        return
    }
    val cardBg = MochiDefaults.groupedContainer()
    val mochiActions = actions.map { action ->
        MochiSwipeAction(
            label = L(action.label),
            color = action.containerColor,
            contentColor = action.contentColor,
            onClick = action.onClick,
            icon = { tint ->
                Icon(
                    imageVector = action.icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            },
        )
    }
    MochiSwipeRow(
        actions = mochiActions,
        modifier = modifier,
        fullSwipe = false,
        actionWidth = actionWidth,
        background = cardBg,
        content = content,
    )
}

/**
 * Restrained iOS 18 DisclosureGroup / UITableView motion tokens:
 * critically damped (no bounce), crisp settle, subtle opacity transition, and reduced-motion aware.
 */
object AppleMotionSpecs {
    const val EXPAND_DAMPING_RATIO = Spring.DampingRatioNoBouncy
    const val EXPAND_STIFFNESS = Spring.StiffnessMediumLow
    const val FADE_IN_DURATION_MS = 180
    const val FADE_OUT_DURATION_MS = 140
    const val PINNED_CHROME_DURATION_MS = 180

    fun <T> expandSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = EXPAND_DAMPING_RATIO,
                stiffness = EXPAND_STIFFNESS,
            )
        }

    fun placementSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<IntOffset> =
        expandSpring(reducedMotion)

    fun fadeInSpec(reducedMotion: Boolean = false): FiniteAnimationSpec<Float> =
        if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = FADE_IN_DURATION_MS, easing = FastOutSlowInEasing)
        }

    fun fadeOutSpec(reducedMotion: Boolean = false): FiniteAnimationSpec<Float> =
        if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = FADE_OUT_DURATION_MS, easing = FastOutSlowInEasing)
        }

    fun expandEnterTransition(reducedMotion: Boolean = false): EnterTransition =
        if (reducedMotion) {
            EnterTransition.None
        } else {
            expandVertically(
                animationSpec = expandSpring<IntSize>(reducedMotion = false),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = fadeInSpec(reducedMotion = false))
        }

    fun expandExitTransition(reducedMotion: Boolean = false): ExitTransition =
        if (reducedMotion) {
            ExitTransition.None
        } else {
            shrinkVertically(
                animationSpec = expandSpring<IntSize>(reducedMotion = false),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(animationSpec = fadeOutSpec(reducedMotion = false))
        }
}

@Composable
fun AppleExpandSection(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    AnimatedVisibility(
        visible = expanded,
        modifier = modifier,
        enter = AppleMotionSpecs.expandEnterTransition(reducedMotion),
        exit = AppleMotionSpecs.expandExitTransition(reducedMotion),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content,
        )
    }
}

@Composable
fun AppleExpandChevron(
    expanded: Boolean,
    contentDescription: String? = null,
    tint: Color = LocalApplePalette.current.secondaryLabel,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = AppleMotionSpecs.expandSpring(reducedMotion),
        label = "appleExpandChevron",
    )
    Icon(
        imageVector = Icons.Rounded.ExpandMore,
        contentDescription = contentDescription?.let { L(it) },
        tint = tint,
        modifier = modifier.rotate(rotation),
    )
}

@Composable
fun AppleCopyIconButton(
    onClick: () -> Unit,
    contentDescription: String = "複製",
    tint: Color = LocalApplePalette.current.blue,
    iconSize: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    val apple = LocalApplePalette.current
    val view = LocalView.current
    val reducedMotion = rememberReducedMotion()
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1_400L)
            copied = false
        }
    }

    MochiIconButton(
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            copied = true
            onClick()
        },
        style = MochiButtonStyle.Text,
        size = 38.dp,
        modifier = modifier,
    ) {
        AnimatedContent(
            targetState = copied,
            transitionSpec = {
                if (reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(140)) + scaleIn(initialScale = 0.90f, animationSpec = tween(140)))
                        .togetherWith(fadeOut(tween(110)))
                }
            },
            label = "appleCopyFeedback",
        ) { isCopied ->
            Icon(
                imageVector = if (isCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                contentDescription = L(contentDescription),
                tint = if (isCopied) apple.green else tint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
fun AppleConfirmDeleteDialog(
    title: String,
    message: String,
    confirmLabel: String = "刪除",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val view = LocalView.current
    val resolvedTitle = L(title)
    val resolvedMessage = L(message)
    val resolvedConfirm = L(confirmLabel)
    val resolvedCancel = L("取消")
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = resolvedTitle,
        message = resolvedMessage,
        icon = {
            MochiLucideIcon(
                name = "triangle-alert",
                tint = MochiTheme.colorScheme.error,
                size = 38.dp,
            )
        },
        actions = persistentListOf(
            MochiDialogAction(
                label = resolvedCancel,
                role = MochiDialogActionRole.Cancel,
            ),
            MochiDialogAction(
                label = resolvedConfirm,
                role = MochiDialogActionRole.Destructive,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onConfirm()
                },
            ),
        ),
    )
}

/**
 * Dismisses any currently displayed snackbar before showing the new message so rapid
 * user actions (e.g. copying Base URL then API Key) give crisp, immediate feedback.
 */
suspend fun SnackbarHostState.showImmediateSnackbar(
    message: String,
    duration: SnackbarDuration = SnackbarDuration.Short,
) {
    currentSnackbarData?.dismiss()
    showSnackbar(message = message, duration = duration)
}

internal object MochiPullRefreshMath {
    const val TRIGGER_DP = 64f
    const val HOLD_DP = 56f
    const val REARM_DP = 12f
    const val INDICATOR_SIZE_DP = 24f
    const val STATE_PROPAGATION_DELAY_MS = 120L
    const val MIN_POST_RELEASE_HOLD_MS = 750L
    const val MAX_REFRESH_WAIT_MS = 10_000L

    /**
     * Extra downward offset applied to the LazyColumn so that as rubber-band overscroll
     * springs back toward 0 after finger release, the list smoothly catches and stays
     * locked at [holdPx] while [holdingFraction] == 1f, then glides closed to 0.
     */
    fun computeHoldOffsetPx(
        overscrollY: Float,
        holdPx: Float,
        holdingFraction: Float,
    ): Float {
        if (holdingFraction <= 0f || holdPx <= 0f) return 0f
        return (holdPx - overscrollY.coerceAtLeast(0f)).coerceAtLeast(0f) * holdingFraction.coerceIn(0f, 1f)
    }

    /** Total visible top gap above the first item where the spinner sits centered. */
    fun computeGapPx(
        overscrollY: Float,
        holdPx: Float,
        holdingFraction: Float,
    ): Float = overscrollY.coerceAtLeast(0f) + computeHoldOffsetPx(overscrollY, holdPx, holdingFraction)

    /** Pull progress in [0f, 1f] used to progressively reveal the 8 iOS activity spokes. */
    fun computePullFraction(overscrollY: Float, triggerPx: Float): Float {
        if (triggerPx <= 0f) return 0f
        return (overscrollY / triggerPx).coerceIn(0f, 1f)
    }

    /**
     * Remaining post-release stationary hold duration (ms) so fast localhost refreshes
     * (~20 ms) still hold smoothly at [HOLD_DP] while showing the spinner, whereas slow
     * network refreshes retract immediately once real completion arrives.
     */
    fun remainingPostReleaseHoldMs(
        releaseTimeMs: Long,
        nowMs: Long,
        minHoldMs: Long = MIN_POST_RELEASE_HOLD_MS,
    ): Long {
        val elapsed = (nowMs - releaseTimeMs).coerceAtLeast(0L)
        return (minHoldMs - elapsed).coerceAtLeast(0L)
    }

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val span = (edge1 - edge0).coerceAtLeast(1e-4f)
        val t = ((x - edge0) / span).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

/**
 * Native Mochi pull-to-refresh LazyColumn built on [rememberMochiOverscrollEffect],
 * [MochiScrollDefaults.flingBehavior], and [MochiActivityIndicator].
 *
 * Improvements over raw [rememberMochiRefreshState]:
 * - Uses a natural iOS 64dp rubber-band trigger threshold (~105dp thumb drag instead of ~160dp).
 * - Never collapses the hold shelf before the user lifts their finger.
 * - Holds the list stationary at 56dp after release until BOTH the real refresh finishes
 *   (`!isRefreshing`) AND a minimum 750ms visible hold has elapsed, so fast localhost
 *   loopback refreshes clearly pause and spin instead of snapping back immediately.
 */
@Composable
fun MochiPullToRefreshLazyColumn(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    contentPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    refreshEnabled: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    val overscroll = rememberMochiOverscrollEffect()
    val fling = MochiScrollDefaults.flingBehavior()
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val currentIsRefreshing by rememberUpdatedState(isRefreshing)
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    val currentRefreshEnabled by rememberUpdatedState(refreshEnabled)
    val currentListState by rememberUpdatedState(listState)
    val spacingPx = with(density) { verticalArrangement.spacing.roundToPx() }
    val triggerPx = with(density) { MochiPullRefreshMath.TRIGGER_DP.dp.toPx() }
    val holdPx = with(density) { MochiPullRefreshMath.HOLD_DP.dp.toPx() }
    val rearmPx = with(density) { MochiPullRefreshMath.REARM_DP.dp.toPx() }
    val indicatorSizeDp = MochiPullRefreshMath.INDICATOR_SIZE_DP.dp
    val indicatorSizePx = with(density) { indicatorSizeDp.toPx() }
    val fadeStartPx = with(density) { 8.dp.toPx() }
    val fadeEndPx = with(density) { 28.dp.toPx() }

    var isFingerDown by remember { mutableStateOf(false) }
    var activeRefreshing by remember { mutableStateOf(false) }
    val holding = remember { Animatable(0f) }

    LaunchedEffect(overscroll, triggerPx, rearmPx) {
        var armed = true
        var peakPull = 0f
        var generation = 0
        var refreshJob: Job? = null

        fun startRefresh() {
            armed = false
            peakPull = 0f
            val token = ++generation
            refreshJob?.cancel()
            activeRefreshing = true
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            refreshJob = scope.launch {
                try {
                    try {
                        holding.snapTo(1f)
                        currentOnRefresh()
                        // Wait until finger lifts so the list lands on the 56dp hold shelf cleanly.
                        if (isFingerDown) {
                            snapshotFlow { isFingerDown }.first { !it }
                        }
                        val releaseTimeMs = SystemClock.uptimeMillis()
                        // Allow ViewModel coroutine to emit isRefreshing = true before observing completion.
                        delay(MochiPullRefreshMath.STATE_PROPAGATION_DELAY_MS)
                        withTimeoutOrNull(MochiPullRefreshMath.MAX_REFRESH_WAIT_MS) {
                            snapshotFlow { currentIsRefreshing }.first { !it }
                        }
                        val remaining = MochiPullRefreshMath.remainingPostReleaseHoldMs(
                            releaseTimeMs = releaseTimeMs,
                            nowMs = SystemClock.uptimeMillis(),
                        )
                        if (remaining > 0L) {
                            delay(remaining)
                        }
                        if (currentListState.firstVisibleItemIndex == 0 &&
                            currentListState.firstVisibleItemScrollOffset == 0
                        ) {
                            currentListState.requestScrollToItem(0)
                        }
                    } finally {
                        if (generation == token) {
                            activeRefreshing = false
                        }
                    }
                    if (generation == token) {
                        holding.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = 1f,
                                stiffness = 260f,
                                visibilityThreshold = 0.001f,
                            ),
                        )
                    }
                } finally {
                    if (generation == token) {
                        activeRefreshing = false
                        if (holding.value != 0f) {
                            withContext(NonCancellable) { holding.snapTo(0f) }
                        }
                    }
                }
            }
        }

        snapshotFlow { overscroll.offset.y to isFingerDown }
            .collect { (y, down) ->
                if (down) {
                    if (y > peakPull) peakPull = y
                    if (y < rearmPx && !activeRefreshing) {
                        armed = true
                    }
                    if (currentRefreshEnabled && armed && !activeRefreshing && y >= triggerPx) {
                        startRefresh()
                    }
                } else {
                    if (currentRefreshEnabled && armed && !activeRefreshing && peakPull >= triggerPx) {
                        startRefresh()
                    } else {
                        peakPull = 0f
                        if (!activeRefreshing) {
                            armed = true
                        }
                    }
                }
            }
    }

    val bounceFillPx by remember(listState, spacingPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) return@derivedStateOf 0
            val info = listState.layoutInfo
            val items = info.visibleItemsInfo
            if (items.isEmpty()) return@derivedStateOf 0
            val first = items[0]
            if (first.index != 0) return@derivedStateOf 0
            val count = info.totalItemsCount
            val lastItem = items[items.lastIndex]
            if (lastItem.index < count - 2) return@derivedStateOf 0
            val lastReal = if (lastItem.key != MOCHI_BOUNCE_FILL_KEY) {
                lastItem
            } else if (items.size >= 2) {
                items[items.lastIndex - 1]
            } else {
                return@derivedStateOf 0
            }
            if (lastReal.index < count - 2) return@derivedStateOf 0
            val realEnd = lastReal.offset + lastReal.size - first.offset
            val room = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding
            (room - realEnd - spacingPx + 1).coerceAtLeast(0)
        }
    }

    val indicatorActive by remember(overscroll, holdPx) {
        derivedStateOf {
            if (!currentRefreshEnabled && !activeRefreshing && holding.value <= 0.001f) {
                false
            } else {
                activeRefreshing || MochiPullRefreshMath.computeGapPx(overscroll.offset.y, holdPx, holding.value) > 0.5f
            }
        }
    }
    val indicatorSpinning by remember {
        derivedStateOf {
            activeRefreshing || (!isFingerDown && holding.value > 0.001f)
        }
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    isFingerDown = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.none { it.pressed }) break
                        }
                    } finally {
                        isFingerDown = false
                    }
                }
            },
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val holdOffset = MochiPullRefreshMath
                        .computeHoldOffsetPx(overscroll.offset.y, holdPx, holding.value)
                        .roundToInt()
                    // Keep layout height within fixed constraints (avoiding Placeable's
                    // apparentToRealOffset centering bug that eats half the 56dp hold shelf)
                    // while shifting visual + hit-test placement cleanly downward by holdOffset.
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, holdOffset)
                    }
                },
            state = listState,
            contentPadding = contentPadding,
            verticalArrangement = verticalArrangement,
            flingBehavior = fling,
            overscrollEffect = overscroll,
        ) {
            content()
            item(key = MOCHI_BOUNCE_FILL_KEY, contentType = MOCHI_BOUNCE_FILL_KEY) {
                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val h = bounceFillPx.coerceAtLeast(0)
                            val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = h))
                            layout(p.width, h) { p.place(0, 0) }
                        },
                )
            }
        }
        if (indicatorActive) {
            MochiActivityIndicator(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        val gap = MochiPullRefreshMath.computeGapPx(overscroll.offset.y, holdPx, holding.value)
                        translationY = (gap - indicatorSizePx) / 2f
                        alpha = MochiPullRefreshMath.smoothstep(fadeStartPx, fadeEndPx, gap)
                    },
                size = indicatorSizeDp,
                color = MochiProgressDefaults.activityColor(),
                reveal = if (indicatorSpinning) {
                    null
                } else {
                    {
                        maxOf(
                            MochiPullRefreshMath.computePullFraction(overscroll.offset.y, triggerPx),
                            holding.value,
                        )
                    }
                },
            )
        }
    }
}

private const val MOCHI_BOUNCE_FILL_KEY = "__mochi_bounce_fill__"

/**
 * Native Mochi iOS 8-spoke activity spinner helper for buttons and status rows.
 */
@Composable
fun MochiSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    color: Color = LocalApplePalette.current.blue,
) {
    MochiActivityIndicator(
        modifier = modifier,
        size = size,
        color = color,
    )
}

@Composable
fun AppleSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val apple = LocalApplePalette.current
    SnackbarHost(
        hostState = hostState,
        modifier = modifier,
    ) { data ->
        Surface(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            shape = ContinuousRoundedRectangle(999.dp),
            color = if (apple.isDark) Color(0xEC2C2C2E) else Color(0xEC1C1C1E),
            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.16f)),
            shadowElevation = 10.dp,
        ) {
            Text(
                text = L(data.visuals.message),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
            )
        }
    }
}

@Composable
fun AppleScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val apple = LocalApplePalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = L(title),
            style = MaterialTheme.typography.titleLarge,
            color = apple.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            content = trailing,
        )
    }
}

@Composable
fun AppleSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    val apple = LocalApplePalette.current
    Text(
        text = L(title),
        style = MaterialTheme.typography.labelMedium.copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
        ),
        color = apple.secondaryLabel,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
fun AppleGroupedCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = AppleDesignTokens.CARD_RADIUS_DP.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val apple = LocalApplePalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = ContinuousRoundedRectangle(cornerRadius),
        color = MochiDefaults.groupedContainer(),
        border = if (apple.isDark) BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)) else null,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/**
 * Virtualized Inset Grouped List item for LazyColumn `itemsIndexed`.
 * Combines 22dp iOS 26 concentric outer corners on group boundaries with 0dp inner seams and
 * hairline inset dividers while keeping full LazyColumn virtualization.
 */
@Composable
fun AppleGroupedListItem(
    isFirst: Boolean,
    isLast: Boolean,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
    dividerStartIndent: Dp = 64.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val outer = AppleDesignTokens.CARD_RADIUS_DP.dp
    val topRadius = if (isFirst) outer else 0.dp
    val bottomRadius = if (isLast) outer else 0.dp
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = ContinuousRoundedRectangle(
            topStart = topRadius,
            topEnd = topRadius,
            bottomStart = bottomRadius,
            bottomEnd = bottomRadius,
        ),
        color = MochiDefaults.groupedContainer(),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
            if (!isLast && showDivider) {
                AppleInsetDivider(startIndent = dividerStartIndent)
            }
        }
    }
}

@Composable
fun AppleInsetDivider(
    startIndent: Dp = 16.dp,
) {
    val apple = LocalApplePalette.current
    HorizontalDivider(
        modifier = Modifier.padding(start = startIndent),
        thickness = if (apple.isDark) 0.75.dp else 0.5.dp,
        color = if (apple.isDark) apple.separator else apple.separator.copy(alpha = 0.65f),
    )
}

@Composable
fun AppleSquircleIcon(
    icon: ImageVector,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    iconSize: Dp = 18.dp,
    iconTint: Color = Color.White,
) {
    val apple = LocalApplePalette.current
    val effectiveBg = if (apple.isDark) backgroundColor.copy(alpha = 0.22f) else backgroundColor
    val effectiveTint = if (apple.isDark && iconTint == Color.White) backgroundColor else iconTint
    MochiListIconTile(
        containerColor = effectiveBg,
        contentColor = effectiveTint,
        size = size,
        cornerRadius = (size.value * 0.28f).coerceAtLeast(8f).dp,
        modifier = modifier,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = effectiveTint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun AppleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    MochiSwitch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
    )
}

@Composable
fun AppleSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    insetStyle: Boolean = false,
) {
    if (options.isEmpty()) return
    val localizedItems = options.map { L(it) }.toImmutableList()
    MochiSegmentedControl(
        selectedIndex = selectedIndex.coerceIn(0, options.lastIndex),
        onSelect = onSelect,
        items = localizedItems,
        behavior = MochiSegmentedDefaults.behavior(
            height = height,
            segmentPadding = if (options.size >= 4) 8.dp else 12.dp,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun AppleSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    MochiSearchBar(
        query = query,
        onQueryChange = onQueryChange,
        placeholder = L(placeholder),
        cancelText = L("取消"),
        height = 42.dp,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun AppleBadgePill(
    text: String,
    contentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = ContinuousRoundedRectangle(999.dp),
        color = containerColor,
    ) {
        Text(
            text = L(text),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

/**
 * Native Mochi iOS bottom sheet wrapper built on [MochiSheet], [MochiSheetHeader], and
 * [MochiSheetScaffold] / [MochiSheetContent].
 *
 * Uses a single detent by default ([MochiSheetDetent.Large]) because Mochi's dual-detent
 * (`[Medium, Large]`) nested-scroll coordinator intercepts upward body scroll at Medium to expand
 * the sheet and measures content at Large height, which prevents scrolling overflow content in
 * half-screen mode. Short sheets without keyboard input can pass
 * `detents = listOf(MochiSheetDetent.Medium)` so they stay half-screen AND remain scrollable.
 *
 * Automatically provides [ProvideMochiSheetBodyOverscroll], concentric header clearance below the
 * grabber, predictive back, IME tracking, and bottom navigation-bar safe padding.
 */
@Composable
fun MochiModalSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    detents: List<MochiSheetDetent> = listOf(MochiSheetDetent.Large),
    initial: MochiSheetDetent = detents.lastOrNull() ?: MochiSheetDetent.Large,
    headerActions: (@Composable () -> Unit)? = null,
    showCloseButton: Boolean = true,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.(requestDismiss: () -> Unit) -> Unit,
) {
    val sheetState = rememberMochiSheetState(detents = detents, initial = initial)
    LaunchedEffect(sheetState) {
        sheetState.show()
    }
    val requestDismiss = remember(sheetState) { { sheetState.hide() } }
    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
    ) {
        if (title != null) {
            val header: @Composable () -> Unit = {
                MochiSheetHeader(
                    title = L(title),
                    navigationIcon = if (showCloseButton) {
                        {
                            MochiBarIconButton(onClick = requestDismiss) {
                                MochiLucideIcon("x", size = 18.dp, contentDescription = L("關閉"))
                            }
                        }
                    } else {
                        null
                    },
                    actions = headerActions,
                )
            }
            if (scrollable) {
                MochiSheetScaffold(header = header) {
                    content(requestDismiss)
                }
            } else {
                header()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                ) {
                    content(requestDismiss)
                }
            }
        } else if (scrollable) {
            MochiSheetContent {
                content(requestDismiss)
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                content(requestDismiss)
            }
        }
    }
}

/**
 * Native Mochi iOS bottom sheet backed by [MochiLazySheetScaffold] for [LazyColumn]-based sheets.
 * Guarantees proper concentric top clearance below the sheet grabber, translucent scroll-under
 * header edge, bottom navigation-bar safe inset, and coordinated sheet overscroll.
 */
@Composable
fun MochiLazyModalSheet(
    onDismiss: () -> Unit,
    title: String,
    detents: List<MochiSheetDetent> = listOf(MochiSheetDetent.Large),
    initial: MochiSheetDetent = detents.lastOrNull() ?: MochiSheetDetent.Large,
    headerActions: (@Composable () -> Unit)? = null,
    showCloseButton: Boolean = true,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    content: LazyListScope.(requestDismiss: () -> Unit) -> Unit,
) {
    val sheetState = rememberMochiSheetState(detents = detents, initial = initial)
    LaunchedEffect(sheetState) {
        sheetState.show()
    }
    val requestDismiss = remember(sheetState) { { sheetState.hide() } }
    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
    ) {
        MochiLazySheetScaffold(
            header = {
                MochiSheetHeader(
                    title = L(title),
                    navigationIcon = if (showCloseButton) {
                        {
                            MochiBarIconButton(onClick = requestDismiss) {
                                MochiLucideIcon("x", size = 18.dp, contentDescription = L("關閉"))
                            }
                        }
                    } else {
                        null
                    },
                    actions = headerActions,
                )
            },
            verticalArrangement = verticalArrangement,
        ) {
            content(requestDismiss)
        }
    }
}
