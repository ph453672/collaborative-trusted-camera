package org.ctc.app.witness

import android.bluetooth.BluetoothDevice
import org.ctc.app.witness.WitnessSelection.RANDOM
import org.ctc.app.witness.WitnessSelection.SERVER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.mockito.Mockito.mock

class WitnessSelectionTest {
    private val now = 1_000L
    private val entries = List(4) { ProofRequestEntry(it.toLong(), mock(BluetoothDevice::class.java)) }

    private fun chosen() = List(400) { RANDOM.next(entries, now)!!.requestTag }.toSet()

    @Test
    fun `random takes every visible prover without the server`() {
        assertEquals(setOf(0L, 1L, 2L, 3L), chosen())
        assertNull(RANDOM.next(emptyList(), now))
    }

    @Test
    fun `random leaves out paused provers and puts failed and repeated ones last`() {
        entries[0].nextAttempt = now + 1
        entries[1].attempts = 1
        entries[2].repeated = true
        assertEquals(setOf(3L), chosen())
        entries[3].nextAttempt = now + 1
        assertEquals(setOf(1L), chosen())
        entries[1].nextAttempt = now + 1
        assertEquals(setOf(2L), chosen())
    }

    @Test
    fun `server takes only the prover it was assigned`() {
        assertNull(SERVER.next(entries, now))
        entries[2].assignedAt = now
        assertEquals(2L, SERVER.next(entries, now)?.requestTag)
    }

    @Test
    fun `an unknown strategy leaves the choice to the phone`() {
        assertEquals(SERVER, WitnessSelection.of("server"))
        assertEquals(RANDOM, WitnessSelection.of("random"))
        assertEquals(RANDOM, WitnessSelection.of("nearest"))
    }
}
