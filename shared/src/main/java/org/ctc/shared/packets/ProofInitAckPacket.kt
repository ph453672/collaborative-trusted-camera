package org.ctc.shared.packets

import org.ctc.shared.utils.writeTlv

object ProofInitAckPacket {
    const val PACKET_TYPE: Byte = 0x03

    fun serialize(): ByteArray = buildList {
        writeTlv(0, byteArrayOf(PACKET_TYPE))
    }.toByteArray()
}