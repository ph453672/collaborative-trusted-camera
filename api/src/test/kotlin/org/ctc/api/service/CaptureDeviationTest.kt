package org.ctc.api.service

import org.ctc.api.service.sync.CaptureDeviation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.math.abs
import kotlin.random.Random

class CaptureDeviationTest {
    private val target = Instant.parse("2027-01-01T12:00:00.000400Z")

    @Test
    fun `keeps fractions of the offset`() {
        val phone = Instant.parse("2027-01-01T12:00:01Z")
        assertEquals(Instant.parse("2027-01-01T12:00:00.500Z"), CaptureDeviation.toServerTime(phone, 500.0))
        assertEquals(Instant.parse("2027-01-01T12:00:01.697500Z"), CaptureDeviation.toServerTime(phone, -697.5))
    }

    @Test
    fun `never rounds towards the target time`() {
        fun after(micros: Long) = CaptureDeviation.millis(target, target.plusNanos(micros * 1_000))
        assertEquals(listOf(0L, 4L, 4L, -4L, -4L), listOf(0L, 3_556L, 4_000L, -3_100L, -4_000L).map(::after))
    }

    @Test
    fun `the maximum deviation is never below the real one`() {
        val random = Random(1)
        repeat(10_000) {
            val (up, down) = List(2) { random.nextDouble(0.0, 1_000.0) }
            val trueOffset = random.nextDouble(-5_000.0, 5_000.0)
            val real = random.nextDouble(-17.0, 17.0)
            val measuredOffset = trueOffset + (up - down) / 2
            val phoneTime = target.plusNanos(((real + trueOffset) * 1e6).toLong())
            val deviation = CaptureDeviation.millis(target, CaptureDeviation.toServerTime(phoneTime, measuredOffset))
            assertTrue(abs(real) <= abs(deviation) + (up + down) / 2 + 1e-3, "$real $deviation $up $down")
        }
    }
}
