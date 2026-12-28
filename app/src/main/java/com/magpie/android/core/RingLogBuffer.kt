package com.magpie.android.core

class RingLogBuffer(private val capacity: Int = 200) {
    init {
        require(capacity > 0) { "RingLogBuffer capacity must be positive" }
    }

    private val lines = ArrayDeque<String>(capacity)

    @Synchronized
    fun append(line: String) {
        if (lines.size >= capacity) {
            lines.removeFirst()
        }
        lines.addLast(line)
    }

    @Synchronized
    fun snapshot(): List<String> = lines.toList()

    @Synchronized
    fun clear() {
        lines.clear()
    }
}
