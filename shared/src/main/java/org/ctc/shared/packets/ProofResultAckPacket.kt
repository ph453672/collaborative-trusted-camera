package org.ctc.shared.packets

import org.ctc.shared.utils.writeTlv

object ProofResultAckPacket {
    const val PACKET_TYPE: Byte = 0x07

    fun serialize(): ByteArray = buildList {
        writeTlv(0, byteArrayOf(PACKET_TYPE))
    }.toByteArray()
}