package org.ctc.shared.locationproof

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DistanceBoundingTest {
    private val a = byteArrayOf(0b11001010.toByte())
    private val b = byteArrayOf(0b10100110.toByte())
    private val h = byteArrayOf(0b01101100)

    private fun answers(challenge: Int) =
        (0 until 8).joinToString("") { DistanceBounding.answer(a, b, h, it, challenge).toString() }

    @Test
    fun `answers with a or with b xor h`() {
        assertEquals("11001010", answers(0))
        assertEquals("11001010".toInt(2), a[0].toInt() and 0xFF)
        assertEquals("%8s".format((0b10100110 xor 0b01101100).toString(2)).replace(' ', '0'), answers(1))
        assertThrows(IllegalArgumentException::class.java) { DistanceBounding.answer(a, b, h, 0, 2) }
    }

    @Test
    fun `a single wrong bit is detected in every round`() {
        val c = byteArrayOf(0b01011010)
        val r = (0 until 8).fold(0) { bits, i -> (bits shl 1) or DistanceBounding.answer(a, b, h, i, DistanceBounding.bit(c, i)) }
        assertTrue(DistanceBounding.areAnswersValid(a, b, h, c, byteArrayOf(r.toByte()), 8))
        repeat(8) {
            assertFalse(DistanceBounding.areAnswersValid(a, b, h, c, byteArrayOf((r xor (1 shl it)).toByte()), 8))
        }
    }
}
