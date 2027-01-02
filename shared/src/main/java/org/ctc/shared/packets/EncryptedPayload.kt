package org.ctc.shared.packets

import org.ctc.shared.utils.readTlv
import org.ctc.shared.utils.writeTlv

data class EncryptedPayload(
    val ephemeralPublicKey: ByteArray,
    val iv: ByteArray,
    val ciphertext: ByteArray
) {
    fun serialize(): ByteArray = buildList {
        writeTlv(0, ephemeralPublicKey)
        writeTlv(1, iv)
        writeTlv(2, ciphertext)
    }.toByteArray()

    companion object {
        fun deserialize(data: ByteArray): EncryptedPayload {
            val map = HashMap<Int, ByteArray>()
            var i = 0
            while (i < data.size) {
                val (tag, next, value) = data.readTlv(i)
                map[tag] = value
                i = next
            }

            return EncryptedPayload(
                ephemeralPublicKey = map[0] ?: error("Missing ephemeralPublicKey"),
                iv = map[1] ?: error("Missing iv"),
                ciphertext = map[2] ?: error("Missing ciphertext")
            )
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as EncryptedPayload

        if (!ephemeralPublicKey.contentEquals(other.ephemeralPublicKey)) return false
        if (!iv.contentEquals(other.iv)) return false
        if (!ciphertext.contentEquals(other.ciphertext)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = ephemeralPublicKey.contentHashCode()
        result = 31 * result + iv.contentHashCode()
        result = 31 * result + ciphertext.contentHashCode()
        return result
    }
}