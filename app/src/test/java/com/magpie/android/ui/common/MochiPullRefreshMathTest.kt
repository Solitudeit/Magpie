package com.magpie.android.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MochiPullRefreshMathTest {

    @Test
    fun holdOffsetSeamlesslyLocksGapAtHoldHeightWhileOverscrollSpringsBack() {
        val holdPx = 168f // 56dp @ 3x

        // Finger still pulled past hold height -> hold offset is 0, total gap tracks finger.
        assertEquals(0f, MochiPullRefreshMath.computeHoldOffsetPx(220f, holdPx, 1f), 0.001f)
        assertEquals(220f, MochiPullRefreshMath.computeGapPx(220f, holdPx, 1f), 0.001f)

        // Finger released and overscroll springs from 168px -> 90px -> 0px:
        // total gap stays locked at exactly holdPx with zero jump.
        for (overscrollY in listOf(168f, 120f, 60f, 12f, 0f)) {
            assertEquals(
                holdPx,
                MochiPullRefreshMath.computeGapPx(overscrollY, holdPx, 1f),
                0.001f,
            )
        }
    }

    @Test
    fun holdOffsetGlidesSmoothlyToZeroWhenHoldingAnimatesClosed() {
        val holdPx = 168f
        assertEquals(168f, MochiPullRefreshMath.computeHoldOffsetPx(0f, holdPx, 1f), 0.001f)
        assertEquals(84f, MochiPullRefreshMath.computeHoldOffsetPx(0f, holdPx, 0.5f), 0.001f)
        assertEquals(0f, MochiPullRefreshMath.computeHoldOffsetPx(0f, holdPx, 0f), 0.001f)
    }

    @Test
    fun fastLocalhostRefreshEnforcesMinimumPostReleaseHold() {
        val releaseMs = 1_000L
        // Local loopback completes in 140ms -> still waits 610ms to give a real stationary hold.
        val remaining = MochiPullRefreshMath.remainingPostReleaseHoldMs(
            releaseTimeMs = releaseMs,
            nowMs = releaseMs + 140L,
        )
        assertEquals(MochiPullRefreshMath.MIN_POST_RELEASE_HOLD_MS - 140L, remaining)
        assertTrue(remaining >= 500L)
    }

    @Test
    fun slowNetworkRefreshDoesNotAddExtraDelayAfterCompletion() {
        val releaseMs = 1_000L
        val remaining = MochiPullRefreshMath.remainingPostReleaseHoldMs(
            releaseTimeMs = releaseMs,
            nowMs = releaseMs + 1_800L,
        )
        assertEquals(0L, remaining)
    }

    @Test
    fun pullFractionClampsCleanlyAndTriggersAtNatural64dpThreshold() {
        assertEquals(64f, MochiPullRefreshMath.TRIGGER_DP, 0.001f)
        assertEquals(0f, MochiPullRefreshMath.computePullFraction(-10f, 192f), 0.001f)
        assertEquals(0.5f, MochiPullRefreshMath.computePullFraction(96f, 192f), 0.001f)
        assertEquals(1f, MochiPullRefreshMath.computePullFraction(240f, 192f), 0.001f)
    }
}
