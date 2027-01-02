package org.ctc.api.service

import org.ctc.api.service.websocket.WebSocketService
import org.ctc.shared.constants.SystemConstants.VERIFIER_PROOF_VALIDITY_DURATION
import org.ctc.shared.constants.SystemConstants.VERIFIER_WITNESSES_PER_PROVER
import org.ctc.shared.packets.formatRequestTag
import org.ctc.shared.packets.requestTag
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import java.util.UUID

class WitnessCoordinatorTest {
    private val prover = UUID.randomUUID()
    private val connected = mutableSetOf<UUID>()
    private val sent = mutableListOf<Pair<UUID, Long>>()
    private val nextIn = mutableMapOf<UUID, Long>()
    private var now = 1_000_000L

    private val socket = mock(WebSocketService::class.java) { call ->
        when (call.method.name) {
            "getConnectedUserIds" -> connected.toSet()
            "sendToUser" -> {
                val message = call.arguments[1] as String
                Regex("\"tag\":\"([0-9a-f]+)\"").find(message)?.let { sent += (call.arguments[0] as UUID) to it.groupValues[1].toLong(16) }
                Regex("\"nextInMs\":(\\d+)").find(message)?.let { nextIn[call.arguments[0] as UUID] = it.groupValues[1].toLong() }
                null
            }
            else -> null
        }
    }
    private val schedule = RequestSchedule(socket).apply { clock = { now } }
    private val coordinator = coordinator(onlySelected = false)

    private fun coordinator(onlySelected: Boolean) = WitnessCoordinator(socket, schedule, onlySelected).apply { clock = { now } }

    private fun phones(count: Int, lat: Double = LAT): List<UUID> = List(count) { UUID.randomUUID() }.onEach { arrives(it, lat) }

    private fun arrives(user: UUID, lat: Double = LAT): Long {
        connected += user
        return request(user, lat)
    }

    private fun request(user: UUID, lat: Double = LAT): Long {
        val id = UUID.randomUUID()
        coordinator.requestCreated(user, id, lat, LON)
        return id.requestTag()
    }

    private fun answer(result: String): UUID {
        val (user, tag) = sent.last()
        coordinator.witnessResult(user, tag, result)
        return user
    }

    @Test
    fun `asks one witness after another, every one once`() {
        val witnesses = phones(3)
        val tag = arrives(prover)
        witnesses.forEach { coordinator.requestSeen(it, tag) }
        assertEquals(1, sent.size)
        coordinator.assign()
        assertEquals(1, sent.size)
        repeat(3) { answer("ok") }
        assertEquals(witnesses.toSet(), sent.map { it.first }.toSet())
        assertEquals(3, sent.size)
        assertTrue(sent.all { it.second == tag })
    }

    @Test
    fun `a failed witness comes again after all others, a slow one only once`() {
        val witnesses = phones(3)
        val tag = arrives(prover)
        witnesses.forEach { coordinator.requestSeen(it, tag) }
        repeat(9) { answer("failed") }
        sent.take(9).chunked(3).forEach { round -> assertEquals(witnesses.toSet(), round.map { it.first }.toSet()) }
        repeat(6) { answer("slow") }
        assertEquals(15, sent.size)
    }

    @Test
    fun `only phones that receive the request are asked, others are not replaced`() {
        val witnesses = phones(VERIFIER_WITNESSES_PER_PROVER)
        val tag = arrives(prover)
        val late = phones(1).single()
        coordinator.requestSeen(late, tag)
        assertEquals(emptyList<Pair<UUID, Long>>(), sent)
        coordinator.requestSeen(witnesses.first(), tag)
        assertEquals(listOf(witnesses.first() to tag), sent)
    }

    @Test
    fun `phones far away are not selected`() {
        val far = phones(1, LAT + 0.01).single()
        val tag = arrives(prover)
        coordinator.requestSeen(far, tag)
        assertEquals(emptyList<Pair<UUID, Long>>(), sent)
        assertFalse(coordinator.isSelected(prover, far))
    }

    @Test
    fun `accepts other witnesses only if the selection is not enforced`() {
        val near = phones(1).single()
        val far = phones(1, LAT + 0.01).single()
        val strict = coordinator(onlySelected = true).apply { requestCreated(prover, UUID.randomUUID(), LAT, LON) }
        assertTrue(strict.accepts(prover, near))
        assertFalse(strict.accepts(prover, far))
        assertTrue(coordinator.accepts(prover, far))
    }

    @Test
    fun `the selection stays for the validity window and is limited`() {
        val witnesses = phones(20)
        arrives(prover)
        val first = witnesses.filter { coordinator.isSelected(prover, it) }
        assertEquals(VERIFIER_WITNESSES_PER_PROVER, first.size)
        repeat(4) {
            now += 60_000
            witnesses.forEach(::request)
            request(prover)
            assertEquals(first, witnesses.filter { coordinator.isSelected(prover, it) })
        }
        now += VERIFIER_PROOF_VALIDITY_DURATION
        witnesses.forEach(::request)
        request(prover)
        assertNotEquals(first, witnesses.filter { coordinator.isSelected(prover, it) })
    }

    @Test
    fun `no phone is a witness for two provers at once`() {
        val witness = phones(1).single()
        val tags = List(2) { arrives(UUID.randomUUID()) }
        tags.forEach { coordinator.requestSeen(witness, it) }
        assertEquals(1, sent.size)
        answer("ok")
        assertEquals(tags.toSet(), sent.map { it.second }.toSet())
    }

    @Test
    fun `requests that start together spread over the minute`() {
        val due = List(5) { UUID.randomUUID() }.associateWithTo(mutableMapOf()) { now + it.hashCode().mod(1_000) }
        connected += due.keys
        repeat(5 * 20) {
            val (user, at) = due.minBy { it.value }
            now = at
            request(user)
            due[user] = now + nextIn.getValue(user)
        }
        val gaps = due.values.sorted().zipWithNext { a, b -> b - a }
        assertTrue(gaps.all { it > 7_000 }, gaps.toString())
    }

    @Test
    fun `a phone with one role is never witness and prover at once`() {
        val (a, b, c) = phones(3)
        val (tagA, tagB, tagC) = listOf(a, b, c).map(::request)
        fun seen(user: UUID, tag: Long) = coordinator.requestSeen(user, tag, oneRole = true)
        listOf(b to tagA, c to tagA, a to tagB, c to tagB, a to tagC, b to tagC).forEach { (user, tag) -> seen(user, tag) }
        assertEquals(1, sent.size)
        repeat(5) { answer("ok") }
        assertEquals(6, sent.toSet().size)
    }

    @Test
    fun `a witness that does not answer is skipped`() {
        val witnesses = phones(2)
        val tag = arrives(prover)
        witnesses.forEach { coordinator.requestSeen(it, tag) }
        now += 9_000
        coordinator.assign()
        assertEquals(witnesses.toSet(), sent.map { it.first }.toSet())
    }

    @Test
    fun `request tags survive the message`() {
        val id = UUID.fromString("00000000-0000-4000-8000-000000000001")
        assertEquals(id.requestTag(), formatRequestTag(id.requestTag()).toLong(16))
    }

    private companion object {
        const val LAT = 51.96
        const val LON = 7.6
    }
}
