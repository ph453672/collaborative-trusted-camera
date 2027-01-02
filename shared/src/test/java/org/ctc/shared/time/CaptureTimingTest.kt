package org.ctc.shared.time

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CaptureTimingTest {
    @Test
    fun `prefers the exposure over the time of saving`() {
        val timing = CaptureTiming(1_000, 1_150, 10.0, 1_600, 200)
        assertEquals(1_150, timing.capturedAt)
        assertEquals(150, timing.latencyMillis)
        assertEquals(1_600, timing.copy(exposureAt = null).capturedAt)
    }

    @Test
    fun `accepts a frame from just before the trigger but no foreign one`() {
        fun exposure(at: Long?) = CaptureTiming.of(10_000, at, 10.0, 10_600, 200).exposureAt
        assertEquals(10_150, exposure(10_150))
        assertEquals(9_950, exposure(9_950))
        assertEquals(null, exposure(8_000))
        assertEquals(null, exposure(10_700))
        assertEquals(null, exposure(null))
    }

    @Test
    fun `sensor timestamps are placed on the capture clock`() {
        var elapsed = 5_000L
        val clock = MonotonicClock({ 1_000_000L }, { elapsed })
        elapsed = 9_000
        assertEquals(1_003_500, clock.fromAge(500_000_000))
    }

    @Test
    fun `shutter latency is the median of the last five photos`() {
        val latency = ShutterLatency()
        assertEquals(ShutterLatency.DEFAULT_MILLIS, latency.expectedMillis)
        listOf(900L, 100, 120, 140, 160, 1_900).forEach(latency::add)
        latency.add(60_000)
        assertEquals(listOf(100L, 120, 140, 160, 1_900), latency.samples)
        assertEquals(140, latency.expectedMillis)
        assertEquals(140, ShutterLatency(latency.samples).expectedMillis)
    }
}
