package com.magpie.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RingLogBufferTest {
    @Test
    fun evictsOldestLinesBeyond200Capacity() {
        val buffer = RingLogBuffer(capacity = 200)
        for (i in 0 until 250) {
            buffer.append("line-$i")
        }

        val lines = buffer.snapshot()
        assertEquals(200, lines.size)
        assertEquals("line-50", lines.first())
        assertEquals("line-249", lines.last())

        buffer.clear()
        assertTrue(buffer.snapshot().isEmpty())
    }
}
