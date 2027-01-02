package org.ctc.api.service

import org.ctc.api.service.websocket.WebSocketService
import org.ctc.shared.constants.SystemConstants.VERIFIER_PROOF_VALIDITY_DURATION
import org.ctc.shared.constants.SystemConstants.VERIFIER_WITNESSES_PER_PROVER
import org.ctc.shared.packets.formatRequestTag
import org.ctc.shared.packets.requestTag
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@ConditionalOnProperty("app.verifier.witness-selection", havingValue = "server")
class WitnessCoordinator(
    private val webSocketService: WebSocketService,
    private val schedule: RequestSchedule,
    @Value("\${app.verifier.only-selected-witnesses}") private val onlySelectedWitnesses: Boolean
) : WitnessSelection {
    private class Selection(val at: Long, val witnesses: MutableSet<UUID> = mutableSetOf())

    private class Request(val tag: Long, val prover: UUID, val at: Long) {
        val seenBy = mutableSetOf<UUID>()
        val done = mutableSetOf<UUID>()
        val slow = mutableSetOf<UUID>()
        val attempts = mutableMapOf<UUID, Int>()
        var witness: UUID? = null
        var startedAt = 0L
    }

    private val log = LoggerFactory.getLogger(WitnessCoordinator::class.java)
    private val selections = mutableMapOf<UUID, Selection>()
    private val requests = mutableMapOf<Long, Request>()

    private val oneRoleOnly = mutableSetOf<UUID>()

    internal var clock: () -> Long = System::currentTimeMillis

    init {
        webSocketService.onConnected { webSocketService.sendToUser(it, """{"type":"witness_selection","payload":{"strategy":"server"}}""") }
        webSocketService.onMessage("request_seen") { user, payload ->
            requestSeen(user, tag(payload["tag"].asText()), payload["oneRole"]?.asBoolean() == true)
        }
        webSocketService.onMessage("witness_result") { user, payload ->
            witnessResult(user, tag(payload["tag"].asText()), payload["result"].asText())
        }
    }

    private fun tag(text: String) = text.toLong(16)

    @Synchronized
    override fun requestCreated(prover: UUID, proofId: UUID, lat: Double, lon: Double) {
        val now = clock()
        schedule.requestCreated(prover, lat, lon)
        requests.values.removeIf { it.prover == prover && it.witness == null }
        val tag = proofId.requestTag()
        requests[tag] = Request(tag, prover, now)
        select(prover, now)
    }

    @Synchronized
    fun requestSeen(user: UUID, tag: Long, oneRole: Boolean = false) {
        if (oneRole) oneRoleOnly += user else oneRoleOnly -= user
        requests[tag]?.seenBy?.add(user)
        assign()
    }

    @Synchronized
    fun witnessResult(user: UUID, tag: Long, result: String) {
        val request = requests[tag]?.takeIf { it.witness == user } ?: return
        when {
            result == "ok" || result == "slow" && user in request.slow -> request.done += user
            result == "slow" -> request.slow += user
        }
        release(request)
        assign()
    }

    override fun accepts(prover: UUID, witness: UUID): Boolean = !onlySelectedWitnesses || isSelected(prover, witness)

    @Synchronized
    fun isSelected(prover: UUID, witness: UUID): Boolean = selections[prover]?.witnesses?.contains(witness) == true

    @Synchronized
    @Scheduled(fixedDelay = 200)
    fun assign() {
        val now = clock()
        requests.values.filter { it.witness != null && now - it.startedAt > ANSWER_TIMEOUT_MS }.forEach(::release)
        requests.values.removeIf { it.witness == null && now - it.at > REQUEST_LIFETIME_MS }

        val connected = webSocketService.getConnectedUserIds()
        val open = requests.values.filter { request -> requests.values.none { it.prover == request.prover && it.witness != null } }
        for (request in open.sortedWith(compareBy({ it.done.size }, { it.at }))) {
            val busy = requests.values.mapNotNullTo(mutableSetOf()) { it.witness }
            if (request.prover in oneRoleOnly && request.prover in busy) continue
            requests.values.filter { it.witness != null && it.prover in oneRoleOnly }.mapTo(busy) { it.prover }
            val witness = select(request.prover, now)
                .filter { it in request.seenBy && it !in request.done && it !in busy && it in connected }
                .shuffled().minByOrNull { request.attempts[it] ?: 0 } ?: continue
            request.witness = witness
            request.startedAt = now
            request.attempts.merge(witness, 1, Int::plus)
            webSocketService.sendToUser(witness, """{"type":"witness_request","payload":{"tag":"${formatRequestTag(request.tag)}"}}""")
        }
    }

    private fun release(request: Request) {
        request.witness = null
        if (requests.values.any { it.prover == request.prover && it.at > request.at }) requests.remove(request.tag)
    }

    /**
     * Kept for the validity window, otherwise a prover that is not on site could ask until its own phones are selected.
     * Phones that do not receive the prover are not replaced for the same reason.
     */
    private fun select(prover: UUID, now: Long): Set<UUID> {
        val selection = selections[prover]?.takeIf { now - it.at < VERIFIER_PROOF_VALIDITY_DURATION }
            ?: Selection(now).also { selections[prover] = it }
        val free = VERIFIER_WITNESSES_PER_PROVER - selection.witnesses.size
        if (free > 0) {
            val nearby = schedule.nearby(prover) - selection.witnesses
            val added = nearby.shuffled().take(free)
            if (added.isNotEmpty()) log.debug("{} of {} nearby phones selected for {}", added.size, nearby.size, prover)
            selection.witnesses += added
        }
        return selection.witnesses
    }

    private companion object {
        const val ANSWER_TIMEOUT_MS = 8_000L
        const val REQUEST_LIFETIME_MS = 90_000L
    }
}
