package org.ctc.shared.packets

import org.ctc.shared.utils.bytesToUuid
import org.ctc.shared.utils.readTlv
import org.ctc.shared.utils.uuidToBytes
import org.ctc.shared.utils.writeTlv
import java.util.*

data class ProofRequestPacket(
    val proofRequestId: UUID,
    val encryptedPayload: EncryptedPayload
) {
    fun serialize(): ByteArray = buildList {
        writeTlv(0, byteArrayOf(PACKET_TYPE))
        writeTlv(1, uuidToBytes(proofRequestId))
        writeTlv(2, encryptedPayload.serialize())
    }.toByteArray()

    companion object {
        const val PACKET_TYPE: Byte = 0x01

        fun deserialize(data: ByteArray): ProofRequestPacket {
            val map = HashMap<Int, ByteArray>()
            var i = 0
            while (i < data.size) {
                val (tag, next, value) = data.readTlv(i)
                map[tag] = value
                i = next
            }

            val type = map[0]?.firstOrNull() ?: error("Missing packetType")
            require(type == PACKET_TYPE) { "Unexpected packet type: $type" }

            return ProofRequestPacket(
                proofRequestId = bytesToUuid(map[1] ?: error("Missing proofId")),
                encryptedPayload = EncryptedPayload.deserialize(map[2] ?: error("Missing encryptedMessage"))
            )
        }
    }
}