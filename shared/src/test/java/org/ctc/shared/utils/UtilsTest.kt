package org.ctc.shared.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class UtilsTest {
    @Test
    fun `measures distances on the ground`() {
        assertEquals(0.0, Utils.haversineMeters(52.0, 7.0, 52.0, 7.0))
        assertEquals(111_195.0, Utils.haversineMeters(52.0, 7.0, 53.0, 7.0), 1.0)
        assertEquals(68_458.0, Utils.haversineMeters(52.0, 7.0, 52.0, 8.0), 5.0)
        assertEquals(222.4, Utils.haversineMeters(52.0, 180.0, 52.002, -180.0), 0.1)
    }

    @Test
    fun `an unknown place is never close enough`() {
        assertEquals(Double.POSITIVE_INFINITY, Utils.haversineMeters(null, 7.0, 52.0, 7.0))
        assertEquals(Double.POSITIVE_INFINITY, Utils.haversineMeters(52.0, 7.0, 52.0, null))
    }
}
