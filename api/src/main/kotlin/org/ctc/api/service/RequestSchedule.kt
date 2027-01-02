package org.ctc.api.service

import org.ctc.api.service.websocket.WebSocketService
import org.ctc.shared.constants.SystemConstants.VERIFIER_MAX_WITNESS_DISTANCE
import org.ctc.shared.utils.Utils
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class RequestSchedule(private val webSocketService: WebSocketService) {
    private class Position(val lat: Double, val lon: Double, val at: Long) {
        var nextAt = at + PROOF_INTERVAL_MS
    }

    private val positions = mutableMapOf<UUID, Position>()

    internal var clock: () -> Long = System::currentTimeMillis

    @Synchronized
    fun requestCreated(prover: UUID, lat: Double, lon: Double) {
        val now = clock()
        positions.values.removeIf { now - it.at > POSITION_LIFETIME_MS }
        positions[prover] = Position(lat, lon, now)
        val next = nextRequestIn(prover, now)
        webSocketService.sendToUser(prover, """{"type":"request_schedule","payload":{"nextInMs":$next}}""")
    }

    @Synchronized
    fun nearby(user: UUID): Set<UUID> = clock().let { now -> near(user).filterValues { now - it.at <= POSITION_LIFETIME_MS }.keys }

    private fun near(user: UUID): Map<UUID, Position> {
        val here = positions[user] ?: return emptyMap()
        return positions.filter { (other, position) ->
            other != user && Utils.haversineMeters(here.lat, here.lon, position.lat, position.lon) <= VERIFIER_MAX_WITNESS_DISTANCE
        }
    }

    private fun nextRequestIn(prover: UUID, now: Long): Long {
        val others = near(prover).values.map { it.nextAt }
        fun distance(delay: Long) = others.minOf { other ->
            val apart = (now + delay - other).mod(PROOF_INTERVAL_MS)
            minOf(apart, PROOF_INTERVAL_MS - apart)
        }
        var best = PROOF_INTERVAL_MS
        if (others.isNotEmpty()) {
            val gain = PROOF_INTERVAL_MS / (others.size + 1) / 5
            for (delay in PROOF_INTERVAL_MS - MAX_SHIFT_MS..PROOF_INTERVAL_MS + MAX_SHIFT_MS step 1_000) {
                if (distance(delay) > distance(best) + if (best == PROOF_INTERVAL_MS) gain else 0) best = delay
            }
        }
        positions.getValue(prover).nextAt = now + best
        return best
    }

    private companion object {
        const val PROOF_INTERVAL_MS = 60_000L
        const val MAX_SHIFT_MS = 15_000L
        const val POSITION_LIFETIME_MS = 90_000L
    }
}
