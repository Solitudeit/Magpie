package com.magpie.android.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleMotionPhysicsTest {

    @Test
    fun `appleProjectMomentum matches WWDC exponential decay formula`() {
        val projected = appleProjectMomentum(initialVelocityPxPerSec = -1000f, decelerationRate = 0.99f)
        // (-1000 / 1000) * 0.99 / 0.01 = -99.0
        assertEquals(-99f, projected, 0.01f)
    }

    @Test
    fun `appleRubberBand resists progressively past boundary`() {
        val d1 = appleRubberBand(overshoot = 50f, dimension = 150f)
        val d2 = appleRubberBand(overshoot = 150f, dimension = 150f)
        assertTrue(d1 > 0f && d1 < 50f)
        assertTrue(d2 > d1 && d2 < 150f)
    }

    @Test
    fun `appleResolveSwipeTarget snaps open on leftward flick even before halfway`() {
        // Only dragged 30px out of 150px, but flicked left at -900 px/s -> projected ~ -119px -> snaps open (-150f)
        val target = appleResolveSwipeTarget(
            currentOffsetPx = -30f,
            velocityPxPerSec = -900f,
            revealWidthPx = 150f,
        )
        assertEquals(-150f, target, 0.001f)
    }

    @Test
    fun `appleResolveSwipeTarget snaps closed on rightward flick even when mostly open`() {
        val target = appleResolveSwipeTarget(
            currentOffsetPx = -120f,
            velocityPxPerSec = 900f,
            revealWidthPx = 150f,
        )
        assertEquals(0f, target, 0.001f)
    }

    @Test
    fun `appleResolveSwipeTarget snaps to nearest resting point when released slowly`() {
        assertEquals(0f, appleResolveSwipeTarget(-40f, 0f, 150f), 0.001f)
        assertEquals(-150f, appleResolveSwipeTarget(-110f, 0f, 150f), 0.001f)
    }

    @Test
    fun `AppleMotionSpecs uses critically damped no-bounce spring and restrained fade timings`() {
        assertEquals(1.0f, AppleMotionSpecs.EXPAND_DAMPING_RATIO, 0.001f)
        assertTrue(AppleMotionSpecs.EXPAND_STIFFNESS in 300f..500f)
        assertTrue(AppleMotionSpecs.FADE_IN_DURATION_MS in 120..220)
        assertTrue(AppleMotionSpecs.FADE_OUT_DURATION_MS in 100..180)
        assertTrue(AppleMotionSpecs.FADE_OUT_DURATION_MS <= AppleMotionSpecs.FADE_IN_DURATION_MS)
    }

    @Test
    fun `AppleDesignTokens enforces iOS 26 concentric radii and active nav expansion`() {
        assertEquals(22f, AppleDesignTokens.CARD_RADIUS_DP, 0.01f)
        assertEquals(28f, AppleDesignTokens.SHEET_RADIUS_DP, 0.01f)
        assertEquals(14f, AppleDesignTokens.concentricInnerRadius(22f, 8f), 0.01f)
        assertEquals(8f, AppleDesignTokens.concentricInnerRadius(12f, 10f), 0.01f)
        assertTrue(AppleDesignTokens.navTabWeight(selected = true) > AppleDesignTokens.navTabWeight(selected = false))
    }
}
