package org.ctc.shared.packets

import org.ctc.shared.utils.readTlv
import org.ctc.shared.utils.writeTlv

data class ProofResultPacket(
    val encryptedPayload: EncryptedPayload
) {
    fun serialize(): ByteArray = buildList {
        writeTlv(0, byteArrayOf(PACKET_TYPE))
        writeTlv(1, encryptedPayload.serialize())
    }.toByteArray()

    companion object {
        const val PACKET_TYPE: Byte = 0x06

        fun deserialize(data: ByteArray): ProofResultPacket {
            val map = mutableMapOf<Int, ByteArray>()
            var i = 0
            while (i < data.size) {
                val (tag, next, value) = data.readTlv(i)
                map[tag] = value
                i = next
            }

            val type = map[0]?.firstOrNull() ?: error("Missing packet type")
            require(type == PACKET_TYPE) { "Unexpected packet type: $type" }

            val payload = map[1] ?: error("Missing encryptedPayload")
            return ProofResultPacket(EncryptedPayload.deserialize(payload))
        }
    }
}