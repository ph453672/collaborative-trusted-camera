package org.ctc.shared.time

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MonotonicClockTest {
    @Test
    fun `ignores changes of the wall clock`() {
        var wall = 1_000_000L
        var elapsed = 500L
        val clock = MonotonicClock({ wall }, { elapsed })
        assertEquals(1_000_000L, clock.now())

        wall -= 3_600_000
        elapsed += 250
        assertEquals(1_000_250L, clock.now())
    }
}
