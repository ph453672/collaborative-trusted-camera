package org.ctc.shared.packets

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.UUID

class ProofAdvertisementPacketTest {
    private val request = UUID.randomUUID()
    private val group = UUID.randomUUID()

    @Test
    fun `fits into a legacy advertisement`() {
        assertEquals(24, AdvertisementPacket(request.requestTag(), group).serialize().size)
        assertEquals(8, AdvertisementPacket(request.requestTag()).serialize().size)
    }

    @Test
    fun `reads back what it announces`() {
        for (id in listOf(request, UUID(-1, -1), UUID(0, 0)))
            for (groupId in listOf(group, UUID(-1, -1), null)) {
                val packet = AdvertisementPacket(id.requestTag(), groupId)
                assertEquals(packet, AdvertisementPacket.deserialize(packet.serialize()))
            }
    }

    @Test
    fun `the tag is the beginning of the request ID`() {
        assertEquals(request.toString().replace("-", "").take(14), formatRequestTag(request.requestTag()))
        assertNotEquals(request.requestTag(), UUID.randomUUID().requestTag())
    }

    @Test
    fun `rejects foreign and older advertisements`() {
        for (data in listOf(byteArrayOf(), ByteArray(8), ByteArray(24), ByteArray(24) { -1 }, ByteArray(217)))
            assertThrows(IllegalArgumentException::class.java) { AdvertisementPacket.deserialize(data) }
    }

    @Test
    fun `the pull names the announced request`() {
        val pull = ProofRequestPullPacket(request.requestTag())
        assertEquals(pull, ProofRequestPullPacket.deserialize(pull.serialize()))
    }
}
