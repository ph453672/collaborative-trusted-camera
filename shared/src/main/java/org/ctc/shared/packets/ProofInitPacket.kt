@file:Suppress("ArrayInDataClass")

package org.ctc.shared.packets

import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_SIZE
import org.ctc.shared.utils.bytesToUuid
import org.ctc.shared.utils.readTlv
import org.ctc.shared.utils.uuidToBytes
import org.ctc.shared.utils.writeTlv
import java.util.UUID

data class ProofInitPacket(
    val h: ByteArray,
    val proofRequestId: UUID? = null
) {
    init {
        require(h.size == VERIFIER_CHALLENGE_SIZE) { "h must be exactly ${VERIFIER_CHALLENGE_SIZE} bytes" }
    }

    fun serialize(): ByteArray = buildList {
        writeTlv(0, byteArrayOf(PACKET_TYPE))
        writeTlv(1, h)
        proofRequestId?.let { writeTlv(2, uuidToBytes(it)) }
    }.toByteArray()

    companion object {
        const val PACKET_TYPE: Byte = 0x02

        fun deserialize(data: ByteArray): ProofInitPacket {
            val map = mutableMapOf<Int, ByteArray>()
            var i = 0
            while (i < data.size) {
                val (tag, next, value) = data.readTlv(i)
                map[tag] = value
                i = next
            }

            val type = map[0]?.firstOrNull() ?: error("Missing packet type")
            require(type == PACKET_TYPE) { "Unexpected packet type: $type" }

            val h = map[1] ?: error("Missing h value")
            require(h.size == VERIFIER_CHALLENGE_SIZE) { "h must be exactly ${VERIFIER_CHALLENGE_SIZE} bytes" }

            return ProofInitPacket(h, map[2]?.let(::bytesToUuid))
        }
    }
}
