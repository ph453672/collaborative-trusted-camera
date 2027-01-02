package org.ctc.shared.packets

import java.nio.ByteBuffer
import java.util.UUID

fun UUID.requestTag(): Long = mostSignificantBits ushr 8

fun formatRequestTag(tag: Long): String = "%014x".format(tag)

data class AdvertisementPacket(
    val requestTag: Long,
    val groupId: UUID? = null
) {
    fun serialize(): ByteArray {
        val buffer = ByteBuffer.allocate(if (groupId == null) SIZE_WITHOUT_GROUP else MAX_SIZE)
        buffer.putLong((VERSION.toLong() shl 56) or requestTag)
        groupId?.let { buffer.putLong(it.mostSignificantBits).putLong(it.leastSignificantBits) }
        return buffer.array()
    }

    companion object {
        const val MAX_SIZE = 24
        private const val SIZE_WITHOUT_GROUP = 8
        const val VERSION: Byte = 0x20

        fun deserialize(data: ByteArray): AdvertisementPacket {
            require(data.size == SIZE_WITHOUT_GROUP || data.size == MAX_SIZE) { "Unexpected size: ${data.size}" }
            val buffer = ByteBuffer.wrap(data)
            val head = buffer.getLong()
            require(data[0] == VERSION) { "Unexpected version: ${data[0]}" }
            return AdvertisementPacket(
                requestTag = head and 0x00ff_ffff_ffff_ffff,
                groupId = if (data.size == MAX_SIZE) UUID(buffer.getLong(), buffer.getLong()) else null
            )
        }
    }
}
