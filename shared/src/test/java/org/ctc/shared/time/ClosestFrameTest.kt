package org.ctc.shared.time

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.random.Random

class ClosestFrameTest {
    private val discarded = mutableListOf<Long>()
    private val picker = ClosestFrame<Long>(targetTime = 1_000, maxDeviation = 2_000) { discarded += it }

    private fun offer(vararg times: Long): Long? = times.toList().firstNotNullOfOrNull { picker.offer(it, it) }

    @Test
    fun `takes the frame before the target if it is closer`() {
        assertEquals(990, offer(957, 990, 1_023))
        assertEquals(listOf(957L, 1_023L), discarded)
    }

    @Test
    fun `takes the frame after the target if it is closer`() {
        assertEquals(1_010, offer(944, 977, 1_010))
        assertEquals(listOf(944L, 977L), discarded)
    }

    @Test
    fun `an exact hit wins over the next frame`() = assertEquals(1_000, offer(1_000, 1_033))

    @Test
    fun `also works if the stream only starts after the target`() = assertEquals(1_200, offer(1_200))

    @Test
    fun `a stream that comes back minutes later delivers no photo`() {
        assertNull(offer(200_000, 200_033))
        assertEquals(listOf(200_000L, 200_033L), discarded)
    }

    @Test
    fun `an old frame does not become the photo after an interruption either`() {
        assertNull(picker.offer(-5_000, -5_000))
        assertNull(picker.offer(200_000, 200_000))
        assertEquals(setOf(-5_000L, 200_000L), discarded.toSet())
    }

    @Test
    fun `clearing gives back the frame that was kept`() {
        offer(950)
        picker.clear()
        picker.clear()
        assertEquals(listOf(950L), discarded)
    }

    @Test
    fun `every frame is either chosen or given back exactly once, and none is closer`() {
        val random = Random(1)
        repeat(500) {
            val target = random.nextLong(0, 1_000)
            val given = mutableListOf<Long>()
            val choice = ClosestFrame<Long>(target, 2_000) { given += it }
            val frames = generateSequence(random.nextLong(-100, 1_100)) { it + random.nextLong(1, 60) }.take(60).toList()
            val offered = mutableListOf<Long>()
            val chosen = frames.firstNotNullOfOrNull { time ->
                offered += time
                choice.offer(time, time)
            }
            choice.clear()
            if (chosen != null) assertEquals(offered.minOf { abs(it - target) }, abs(chosen - target))
            assertEquals(offered.sorted(), (given + listOfNotNull(chosen)).sorted())
        }
    }
}
