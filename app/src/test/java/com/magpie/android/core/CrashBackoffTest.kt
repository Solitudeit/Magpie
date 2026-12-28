package com.magpie.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CrashBackoffTest {
    @Test
    fun returns1s3s10sThenNullAfterThreeConsecutiveCrashes() {
        val backoff = CrashBackoff()

        assertEquals(1_000L, backoff.nextDelayOrNull(lastStartElapsedMs = 0L, nowElapsedMs = 5_000L))
        assertEquals(3_000L, backoff.nextDelayOrNull(lastStartElapsedMs = 6_000L, nowElapsedMs = 10_000L))
        assertEquals(10_000L, backoff.nextDelayOrNull(lastStartElapsedMs = 13_000L, nowElapsedMs = 20_000L))
        assertNull(backoff.nextDelayOrNull(lastStartElapsedMs = 30_000L, nowElapsedMs = 35_000L))
    }

    @Test
    fun resetsAttemptCounterAfterFiveMinutesHealthyUptime() {
        val backoff = CrashBackoff()

        assertEquals(1_000L, backoff.nextDelayOrNull(lastStartElapsedMs = 0L, nowElapsedMs = 2_000L))
        assertEquals(3_000L, backoff.nextDelayOrNull(lastStartElapsedMs = 3_000L, nowElapsedMs = 5_000L))
        // Healthy run >= 5 minutes (300_000 ms) resets backoff counter
        assertEquals(1_000L, backoff.nextDelayOrNull(lastStartElapsedMs = 8_000L, nowElapsedMs = 308_000L))
    }
}
