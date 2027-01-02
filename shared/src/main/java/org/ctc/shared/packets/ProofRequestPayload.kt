@file:Suppress("ArrayInDataClass")

package org.ctc.shared.packets

import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_SIZE
import org.ctc.shared.utils.*
import java.util.*

data class ProofRequestPayload(
    val nonceA: ByteArray,
    val nonceB: ByteArray,
    val deviceId: UUID,
    val lat: Double,
    val lon: Double,
    val signature: ByteArray
) {
    init {
        require(nonceA.size == VERIFIER_CHALLENGE_SIZE) { "nonceA must be exactly ${VERIFIER_CHALLENGE_SIZE} bytes" }
        require(nonceB.size == VERIFIER_CHALLENGE_SIZE) { "nonceB must be exactly ${VERIFIER_CHALLENGE_SIZE} bytes" }
    }

    fun serializeForSigning(): ByteArray = buildList {
        writeTlv(0, nonceA)
        writeTlv(1, nonceB)
        writeTlv(2, uuidToBytes(deviceId))
        writeTlv(3, doubleToBytes(lat))
        writeTlv(4, doubleToBytes(lon))
    }.toByteArray()

    fun serialize(): ByteArray = buildList {
        addAll(serializeForSigning().toList())
        writeTlv(5, signature)
    }.toByteArray()

    companion object {
        fun deserialize(data: ByteArray): ProofRequestPayload {
            val map = HashMap<Int, ByteArray>()
            var i = 0
            while (i < data.size) {
                val (tag, next, value) = data.readTlv(i)
                map[tag] = value
                i = next
            }

            val nonceA = map[0] ?: error("Missing nonceA")
            val nonceB = map[1] ?: error("Missing nonceB")
            require(nonceA.size == VERIFIER_CHALLENGE_SIZE) { "nonceA must be exactly ${VERIFIER_CHALLENGE_SIZE} bytes" }
            require(nonceB.size == VERIFIER_CHALLENGE_SIZE) { "nonceB must be exactly ${VERIFIER_CHALLENGE_SIZE} bytes" }

            return ProofRequestPayload(
                nonceA = nonceA,
                nonceB = nonceB,
                deviceId = bytesToUuid(map[2] ?: error("Missing userId")),
                lat = bytesToDouble(map[3] ?: error("Missing lat")),
                lon = bytesToDouble(map[4] ?: error("Missing lon")),
                signature = map[5] ?: error("Missing signature")
            )
        }
    }
}