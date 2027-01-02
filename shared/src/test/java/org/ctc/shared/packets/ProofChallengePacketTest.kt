package org.ctc.shared.packets

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ProofChallengePacketTest {
    @Test
    fun `carries round and bit`() {
        for (round in 0..15) for (bit in 0..1) {
            val challenge = ProofChallengePacket(round.toByte(), bit.toByte())
            assertEquals(challenge, ProofChallengePacket.deserialize(challenge.serialize()))
            val answer = ProofChallengeResponsePacket(round.toByte(), bit.toByte())
            assertEquals(answer, ProofChallengeResponsePacket.deserialize(answer.serialize()))
        }
    }

    @Test
    fun `a challenge is no answer`() {
        assertThrows(IllegalArgumentException::class.java) { ProofChallengeResponsePacket.deserialize(ProofChallengePacket(0, 0).serialize()) }
        assertThrows(IllegalArgumentException::class.java) { ProofChallengePacket.deserialize(ProofChallengeResponsePacket(0, 0).serialize()) }
    }

    @Test
    fun `rejects incomplete packets`() {
        val packet = ProofChallengePacket(3, 1).serialize()
        for (size in 0 until packet.size) assertThrows(Exception::class.java) { ProofChallengePacket.deserialize(packet.copyOf(size)) }
    }
}
