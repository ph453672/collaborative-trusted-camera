package org.ctc.api.service

import org.ctc.api.persistence.entity.DeviceEntity
import org.ctc.api.persistence.entity.LocationProofAttemptEntity
import org.ctc.api.persistence.entity.LocationProofEntity
import org.ctc.api.persistence.entity.LocationProofRequestEntity
import org.ctc.api.persistence.repository.DeviceRepository
import org.ctc.api.persistence.repository.LocationProofAttemptRepository
import org.ctc.api.persistence.repository.LocationProofRepository
import org.ctc.api.persistence.repository.LocationProofRequestRepository
import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_ROUNDS
import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_SIZE
import org.ctc.shared.constants.SystemConstants.VERIFIER_PROOF_VALIDITY_DURATION
import org.ctc.shared.packets.ProofRequestPacket
import org.ctc.shared.packets.ProofRequestPayload
import org.ctc.shared.packets.ProofResultPacket
import org.ctc.shared.packets.ProofResultPayload
import org.ctc.shared.utils.CryptoUtils
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.`when`
import java.security.PrivateKey
import java.time.Instant
import java.util.Optional
import java.util.UUID
import kotlin.experimental.and
import kotlin.experimental.inv
import kotlin.experimental.or
import kotlin.experimental.xor
import kotlin.random.Random

class LocationProofServiceTest {
    private val serverKeys = CryptoUtils.generateKeyPair()
    private val prover = Phone()
    private val witness = Phone()
    private val request = LocationProofRequestEntity().apply {
        id = UUID.randomUUID()
        prover = this@LocationProofServiceTest.prover.device
        requestedTimestamp = Instant.now()
        requestedLat = LAT
        requestedLon = LON
    }
    private val proofs = mock(LocationProofRepository::class.java)
    private val attempts = mock(LocationProofAttemptRepository::class.java)

    private val selection = mock(WitnessSelection::class.java) { if (it.method.name == "accepts") accepts else null }
    private var accepts = true

    private val service = LocationProofService(
        CryptoService().apply { caPrivateKey = serverKeys.private },
        mock(PublicKeyService::class.java).also { keys ->
            listOf(prover, witness).forEach { `when`(keys.getPublicKey(it.id)).thenReturn(it.keys.public) }
        },
        mock(LocationProofRequestRepository::class.java).also {
            `when`(it.findById(request.id!!)).thenReturn(Optional.of(request))
        },
        proofs,
        mock(DeviceRepository::class.java).also { devices ->
            listOf(prover, witness).forEach { `when`(devices.findByUser_Id(it.id)).thenReturn(it.device) }
        },
        attempts,
        selection
    )

    private class Phone {
        val id: UUID = UUID.randomUUID()
        val keys = CryptoUtils.generateKeyPair()
        val device = DeviceEntity().also { it.id = UUID.randomUUID() }
    }

    private fun result(
        rtt: Double = 20.0,
        lat: Double = LAT,
        requestKey: PrivateKey = prover.keys.private,
        resultKey: PrivateKey = witness.keys.private,
        witnessId: UUID = witness.id,
        wrongBit: Int? = null
    ): ByteArray {
        val (a, b, h, c) = List(4) { Random.nextBytes(VERIFIER_CHALLENGE_SIZE) }
        val unsignedRequest = ProofRequestPayload(a, b, prover.id, LAT, LON, byteArrayOf())
        val signedRequest = unsignedRequest.copy(
            signature = CryptoUtils.sign(unsignedRequest.serializeForSigning(), requestKey)
        )
        val packet = ProofRequestPacket(
            request.id!!, CryptoUtils.encryptGCM(serverKeys.public, signedRequest.serialize())
        )
        val r = ByteArray(VERIFIER_CHALLENGE_SIZE) { (a[it] and c[it].inv()) or ((b[it] xor h[it]) and c[it]) }
        wrongBit?.let { r[it / 8] = r[it / 8] xor (1 shl (7 - it % 8)).toByte() }
        val unsigned = ProofResultPayload(
            rtt, r, c, h, packet, witnessId, lat, LON, System.currentTimeMillis(), byteArrayOf()
        )
        val signed = unsigned.copy(signature = CryptoUtils.sign(unsigned.serializeForSigning(), resultKey))
        return ProofResultPacket(CryptoUtils.encryptGCM(serverKeys.public, signed.serialize())).serialize()
    }

    private fun savedProofs() = mockingDetails(proofs).invocations
        .filter { it.method.name == "save" }
        .map { it.arguments[0] as LocationProofEntity }

    private fun savedAttempts() = mockingDetails(attempts).invocations
        .filter { it.method.name == "save" }
        .map { it.arguments[0] as LocationProofAttemptEntity }

    private fun assertRejected(data: ByteArray, submitter: UUID = prover.id) {
        assertThrows(IllegalArgumentException::class.java) { service.processProofSubmit(submitter, data) }
        assertEquals(0, savedProofs().size)
    }

    @Test
    fun `accepts a nearby witness, valid from the time of the request`() {
        val validUntil = service.processProofSubmit(prover.id, result())
        assertEquals(request.requestedTimestamp!!.plusMillis(VERIFIER_PROOF_VALIDITY_DURATION), validUntil)
        assertSame(witness.device, savedProofs().single().witness)
    }

    @Test
    fun `keeps every attempt with its RTT, also rejected ones`() {
        service.processProofSubmit(prover.id, result(rtt = 20.5))
        assertThrows(IllegalArgumentException::class.java) { service.processProofSubmit(prover.id, result(rtt = 48.25)) }

        val (accepted, rejected) = savedAttempts()
        assertEquals(true, accepted.accepted)
        assertEquals(20.5, accepted.medianRtt)
        assertEquals(false, rejected.accepted)
        assertEquals(48.25, rejected.medianRtt)
        assertEquals(witness.id, rejected.witnessUserId)
        assertEquals(prover.id, rejected.proverUserId)
        assertEquals(0.0, rejected.distanceMeters)
        assertTrue(rejected.reason!!.contains("medianRTT=48.25"))
    }

    @Test
    fun `rejects a proof submitted by someone else`() = assertRejected(result(), submitter = witness.id)

    @Test
    fun `rejects answers slower than the limit`() =
        listOf(35.1, -1.0, Double.NaN).forEach { assertRejected(result(rtt = it)) }

    @Test
    fun `rejects a wrong answer in any round`() =
        repeat(VERIFIER_CHALLENGE_ROUNDS) { assertRejected(result(wrongBit = it)) }

    @Test
    fun `rejects a device that is its own witness`() =
        assertRejected(result(witnessId = prover.id, resultKey = prover.keys.private))

    @Test
    fun `rejects a request of another device`() {
        request.prover = witness.device
        assertRejected(result())
    }

    @Test
    fun `rejects an expired request`() {
        request.requestedTimestamp = Instant.now().minusMillis(VERIFIER_PROOF_VALIDITY_DURATION + 1_000)
        assertRejected(result())
    }

    @Test
    fun `rejects a witness more than 200 meters away`() = assertRejected(result(lat = LAT + 0.002))

    @Test
    fun `rejects a witness that the selection does not accept`() {
        accepts = false
        assertRejected(result())
        accepts = true
        service.processProofSubmit(prover.id, result())
        assertEquals(1, savedProofs().size)
    }

    @Test
    fun `rejects forged signatures of prover and witness`() {
        val stranger = CryptoUtils.generateKeyPair().private
        assertRejected(result(requestKey = stranger))
        assertRejected(result(resultKey = stranger))
    }

    private companion object {
        const val LAT = 51.9625
        const val LON = 7.6256
    }
}
