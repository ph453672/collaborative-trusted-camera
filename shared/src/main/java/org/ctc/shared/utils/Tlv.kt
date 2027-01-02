package org.ctc.shared.utils

private const val MAX_TAG = 0x3F

private const val MAX_LEN = 0x3FF

fun MutableList<Byte>.writeTlv(tag: Int, value: ByteArray) {
    require(tag in 0..MAX_TAG) { "Tag $tag out of range (0-63)" }
    require(value.size <= MAX_LEN) { "Value too large (max 1023 B)" }

    val header = (tag shl 10) or value.size
    add(((header ushr 8) and 0xFF).toByte())
    add((header and 0xFF).toByte())
    addAll(value.toList())
}

fun ByteArray.readTlv(offset: Int): Triple<Int, Int, ByteArray> {
    if (offset + 1 >= size) error("Incomplete TLV header at $offset")

    val header = ((this[offset].toInt() and 0xFF) shl 8) or
            (this[offset + 1].toInt() and 0xFF)

    val tag = header ushr 10
    val len = header and MAX_LEN
    val end = offset + 2 + len
    if (end > size) error("TLV length too long at $offset")

    val value = copyOfRange(offset + 2, end)
    return Triple(tag, end, value)
}

fun extractPacketType(value: ByteArray): Byte? {
    return try {
        val (tag, _, valueBytes) = value.readTlv(0)
        if (tag != 0 || valueBytes.size != 1) {
            return null
        }
        valueBytes[0]
    } catch (e: Exception) {
        null
    }
}