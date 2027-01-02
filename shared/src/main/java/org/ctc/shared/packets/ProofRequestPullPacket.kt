package org.ctc.shared.packets

import org.ctc.shared.utils.readTlv
import org.ctc.shared.utils.writeTlv
import java.nio.ByteBuffer

data class ProofRequestPullPacket(val requestTag: Long) {
    fun serialize(): ByteArray = buildList {
        writeTlv(0, byteArrayOf(PACKET_TYPE))
        writeTlv(1, ByteBuffer.allocate(Long.SIZE_BYTES).putLong(requestTag).array())
    }.toByteArray()

    companion object {
        const val PACKET_TYPE: Byte = 0x08

        fun deserialize(data: ByteArray): ProofRequestPullPacket {
            val map = mutableMapOf<Int, ByteArray>()
            var i = 0
            while (i < data.size) {
                val (tag, next, value) = data.readTlv(i)
                map[tag] = value
                i = next
            }

            val type = map[0]?.firstOrNull() ?: error("Missing packet type")
            require(type == PACKET_TYPE) { "Unexpected packet type: $type" }
            val tag = map[1] ?: error("Missing requestTag")
            require(tag.size == Long.SIZE_BYTES) { "requestTag must be exactly ${Long.SIZE_BYTES} bytes" }
            return ProofRequestPullPacket(ByteBuffer.wrap(tag).getLong())
        }
    }
}
