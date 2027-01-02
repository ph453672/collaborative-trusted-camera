package org.ctc.shared.utils

import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.UUID

fun uuidToBytes(uuid: UUID): ByteArray {
    return ByteBuffer.allocate(16)
        .putLong(uuid.mostSignificantBits)
        .putLong(uuid.leastSignificantBits)
        .array()
}

fun bytesToUuid(data: ByteArray): UUID {
    val mostSigBits = ByteBuffer.wrap(data, 0, 8).long
    val leastSigBits = ByteBuffer.wrap(data, 8, 8).long
    return UUID(mostSigBits, leastSigBits)
}

fun doubleToBytes(value: Double): ByteArray {
    return ByteBuffer.allocate(8).putDouble(value).array()
}

fun bytesToDouble(data: ByteArray): Double {
    return ByteBuffer.wrap(data).double
}

fun randomLongBytes(num: Int): ByteArray {
    val bytes = ByteArray(num)
    SecureRandom().nextBytes(bytes)
    return bytes
}

fun longToBytes(value: Long): ByteArray {
    return ByteBuffer.allocate(8).putLong(value).array()
}

fun bytesToLong(data: ByteArray): Long {
    return ByteBuffer.wrap(data).long
}