package org.ctc.shared.locationproof

object DistanceBounding {
    fun bit(bytes: ByteArray, index: Int): Int = (bytes[index / 8].toInt() shr (7 - index % 8)) and 1

    fun answer(a: ByteArray, b: ByteArray, h: ByteArray, index: Int, challenge: Int): Int = when (challenge) {
        0 -> bit(a, index)
        1 -> bit(b, index) xor bit(h, index)
        else -> throw IllegalArgumentException("Challenge must be 0 or 1")
    }

    fun areAnswersValid(a: ByteArray, b: ByteArray, h: ByteArray, c: ByteArray, r: ByteArray, rounds: Int): Boolean =
        (0 until rounds).all { bit(r, it) == answer(a, b, h, it, bit(c, it)) }
}
