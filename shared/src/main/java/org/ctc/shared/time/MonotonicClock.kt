package org.ctc.shared.time

class MonotonicClock(wallMillis: () -> Long, private val monotonicMillis: () -> Long) {
    private val base = wallMillis() - monotonicMillis()

    fun now(): Long = base + monotonicMillis()

    fun fromAge(nanos: Long): Long = now() - nanos / 1_000_000
}
