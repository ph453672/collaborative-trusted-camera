@file:Suppress("ArrayInDataClass")

package org.ctc.shared.packets

import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_SIZE
import org.ctc.shared.utils.*
import java.util.*

data class ProofResultPayload(
    val medianRtt: Double,
    val r: ByteArray,
    val c: ByteArray,
    val h: ByteArray,
    val e: ProofRequestPacket,
    val deviceId: UUID,
    val lat: Double,
    val lon: Double,
    val timestamp: Long,
    val signature: ByteArray
) {
    init {
        require(r.size == VERIFIER_CHALLENGE_SIZE) { "r must be exactly ${VERIFIER_CHALLENGE_SIZE} bytes" }
        require(c.size == VERIFIER_CHALLENGE_SIZE) { "c must be exactly ${VERIFIER_CHALLENGE_SIZE} bytes" }
        require(h.size == VERIFIER_CHALLENGE_SIZE) { "h must be exactly ${VERIFIER_CHALLENGE_SIZE} bytes" }
    }

    fun serializeForSigning(): ByteArray = buildList {
        writeTlv(0, doubleToBytes(medianRtt))
        writeTlv(1, r)
        writeTlv(2, c)
        writeTlv(3, h)
        writeTlv(4, e.serialize())
        writeTlv(5, uuidToBytes(deviceId))
        writeTlv(6, doubleToBytes(lat))
        writeTlv(7, doubleToBytes(lon))
        writeTlv(8, longToBytes(timestamp))
    }.toByteArray()

    fun serialize(): ByteArray = buildList {
        addAll(serializeForSigning().toList())
        writeTlv(9, signature)
    }.toByteArray()

    companion object {
        fun deserialize(data: ByteArray): ProofResultPayload {
            val map = HashMap<Int, ByteArray>()
            var i = 0
            while (i < data.size) {
                val (tag, next, value) = data.readTlv(i)
                map[tag] = value
                i = next
            }

            return ProofResultPayload(
                medianRtt = bytesToDouble(map[0] ?: error("Missing medianRtt")),
                r = map[1] ?: error("Missing r"),
                c = map[2] ?: error("Missing c"),
                h = map[3] ?: error("Missing h"),
                e = ProofRequestPacket.deserialize(map[4] ?: error("Missing e")),
                deviceId = bytesToUuid(map[5] ?: error("Missing userId")),
                lat = bytesToDouble(map[6] ?: error("Missing lat")),
                lon = bytesToDouble(map[7] ?: error("Missing lon")),
                timestamp = bytesToLong(map[8] ?: error("Missing timestamp")),
                signature = map[9] ?: error("Missing signature")
            )
        }
    }
}
