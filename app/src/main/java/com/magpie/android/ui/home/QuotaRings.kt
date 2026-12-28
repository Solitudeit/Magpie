package com.magpie.android.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.magpie.android.ui.common.rememberReducedMotion
import com.magpie.android.ui.theme.LocalApplePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val RingSweepEasing = CubicBezierEasing(0.22f, 0.85f, 0.26f, 1f)

/**
 * MATERIAL STUDY 001 signature concentric gauge:
 * - Outer radius 17.6/40, inner radius 11/40, stroke 3.8/40 (single ring stroke 7.5/40)
 * - Track: white 11% (--line), rounded stroke caps, starts at 12 o'clock clockwise
 * - Center always stays empty; numbers live alongside it in tabular-nums
 */
@Composable
fun QuotaRingGauge(
    outerPercent: Int,
    outerColor: Color,
    innerPercent: Int? = null,
    innerColor: Color = outerColor,
    size: Dp = 40.dp,
    sweepTrigger: Int = 0,
    delayMs: Long = 0L,
    strokeRatioOverride: Float? = null,
    modifier: Modifier = Modifier,
) {
    val apple = LocalApplePalette.current
    val reducedMotion = rememberReducedMotion()
    val trackColor = if (apple.isDark) Color(0x1CFFFFFF) else Color(0x1F000000)

    val outerTarget = (outerPercent.coerceIn(0, 100)) / 100f
    val innerTarget = innerPercent?.let { (it.coerceIn(0, 100)) / 100f }

    val outerAnim = remember { Animatable(if (reducedMotion) outerTarget else 0f) }
    val innerAnim = remember { Animatable(if (reducedMotion) (innerTarget ?: 0f) else 0f) }

    LaunchedEffect(outerTarget, innerTarget, sweepTrigger, reducedMotion) {
        if (reducedMotion) {
            outerAnim.snapTo(outerTarget)
            if (innerTarget != null) innerAnim.snapTo(innerTarget)
        } else {
            outerAnim.snapTo(0f)
            if (innerTarget != null) innerAnim.snapTo(0f)
            if (delayMs > 0L) delay(delayMs)
            launch {
                outerAnim.animateTo(
                    targetValue = outerTarget,
                    animationSpec = tween(durationMillis = 920, easing = RingSweepEasing),
                )
            }
            if (innerTarget != null) {
                launch {
                    delay(110L)
                    innerAnim.animateTo(
                        targetValue = innerTarget,
                        animationSpec = tween(durationMillis = 920, easing = RingSweepEasing),
                    )
                }
            }
        }
    }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val scale = w / 40f
        val isDual = innerTarget != null

        if (isDual) {
            val strokePx = (strokeRatioOverride ?: 3.8f) * scale
            val outerR = 17.6f * scale
            val innerR = 11.0f * scale

            drawRingTrackAndArc(
                radius = outerR,
                strokeWidth = strokePx,
                progress = outerAnim.value,
                trackColor = trackColor,
                arcColor = outerColor,
            )
            drawRingTrackAndArc(
                radius = innerR,
                strokeWidth = strokePx,
                progress = innerAnim.value,
                trackColor = trackColor,
                arcColor = innerColor,
            )
        } else {
            val strokePx = (strokeRatioOverride ?: 7.5f) * scale
            val singleR = (w - strokePx) / 2f
            drawRingTrackAndArc(
                radius = singleR,
                strokeWidth = strokePx,
                progress = outerAnim.value,
                trackColor = trackColor,
                arcColor = outerColor,
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRingTrackAndArc(
    radius: Float,
    strokeWidth: Float,
    progress: Float,
    trackColor: Color,
    arcColor: Color,
) {
    val diameter = radius * 2f
    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
    val arcSize = Size(diameter, diameter)
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)

    drawArc(
        color = trackColor,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = stroke,
    )
    if (progress > 0.002f) {
        drawArc(
            color = arcColor,
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke,
        )
    }
}
