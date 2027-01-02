package org.ctc.shared.time

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SensorClockTest {
    private val awake = 500_000_000_000L
    private val sinceBoot = 9_000_000_000_000L
    private val age = 40_000_000L

    @Test
    fun `uses the clock the camera names`() {
        assertEquals(age, SensorClock.ageNanos(sinceBoot - age, sinceBoot, awake))
        assertEquals(age, SensorClock.ageNanos(awake - age, awake, sinceBoot))
    }

    @Test
    fun `finds the right clock if the camera names the wrong one`() {
        assertEquals(age, SensorClock.ageNanos(sinceBoot - age, awake, sinceBoot))
        assertEquals(age, SensorClock.ageNanos(awake - age, sinceBoot, awake))
    }

    @Test
    fun `a camera with a clock of its own has no usable timestamps`() {
        assertNull(SensorClock.ageNanos(303_631_379L, awake, sinceBoot))
    }

    @Test
    fun `a frame can not come from the future`() {
        assertNull(SensorClock.ageNanos(sinceBoot + age, sinceBoot, awake))
    }
}
