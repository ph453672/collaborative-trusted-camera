package org.ctc.shared.packets

import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_SIZE
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.random.Random

class ProofInitPacketTest {
    private val h = Random.nextBytes(VERIFIER_CHALLENGE_SIZE)

    @Test
    fun `carries the request the witness saw`() {
        val id = UUID.randomUUID()
        val packet = ProofInitPacket.deserialize(ProofInitPacket(h, id).serialize())
        assertArrayEquals(h, packet.h)
        assertEquals(id, packet.proofRequestId)
    }

    @Test
    fun `reads packets of older witnesses without request`() =
        assertNull(ProofInitPacket.deserialize(ProofInitPacket(h).serialize()).proofRequestId)
}
