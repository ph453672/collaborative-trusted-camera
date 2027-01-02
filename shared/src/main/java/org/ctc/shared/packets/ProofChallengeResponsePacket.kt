package org.ctc.shared.packets

import org.ctc.shared.utils.readTlv
import org.ctc.shared.utils.writeTlv

data class ProofChallengeResponsePacket(
    val bitIndex: Byte,
    val bitValue: Byte
) {
    fun serialize(): ByteArray = buildList {
        writeTlv(0, byteArrayOf(PACKET_TYPE))
        writeTlv(1, byteArrayOf(bitIndex))
        writeTlv(2, byteArrayOf(bitValue))
    }.toByteArray()

    companion object {
        const val PACKET_TYPE: Byte = 0x05

        fun deserialize(data: ByteArray): ProofChallengeResponsePacket {
            val map = mutableMapOf<Int, ByteArray>()
            var i = 0
            while (i < data.size) {
                val (tag, next, value) = data.readTlv(i)
                map[tag] = value
                i = next
            }

            val type = map[0]?.firstOrNull() ?: error("Missing packet type")
            require(type == PACKET_TYPE) { "Unexpected packet type: $type" }

            val bitIndex = map[1]?.firstOrNull() ?: error("Missing bitIndex")
            val bitValue = map[2]?.firstOrNull() ?: error("Missing bitValue")

            return ProofChallengeResponsePacket(bitIndex, bitValue)
        }
    }
}