package com.magpie.android.core

class CrashBackoff(
    private val delaysMs: List<Long> = listOf(1_000L, 3_000L, 10_000L),
    private val healthyResetMs: Long = 300_000L,
) {
    private var attempts = 0

    @Synchronized
    fun nextDelayOrNull(lastStartElapsedMs: Long, nowElapsedMs: Long): Long? {
        if (nowElapsedMs - lastStartElapsedMs >= healthyResetMs) {
            attempts = 0
        }
        if (attempts >= delaysMs.size) {
            return null
        }
        val delay = delaysMs[attempts]
        attempts++
        return delay
    }

    @Synchronized
    fun reset() {
        attempts = 0
    }
}
