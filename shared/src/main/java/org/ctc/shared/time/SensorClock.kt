package org.ctc.shared.time

object SensorClock {
    private const val MAX_AGE_NANOS = 2_000_000_000L

    fun ageNanos(timestamp: Long, vararg clocks: Long): Long? =
        clocks.map { it - timestamp }.firstOrNull { it in 0..MAX_AGE_NANOS }
}
