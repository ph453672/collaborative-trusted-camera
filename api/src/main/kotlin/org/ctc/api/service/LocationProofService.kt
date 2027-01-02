package org.ctc.api.service

import org.ctc.api.persistence.entity.LocationProofAttemptEntity
import org.ctc.api.persistence.entity.LocationProofEntity
import org.ctc.api.persistence.entity.LocationProofRequestEntity
import org.ctc.api.persistence.repository.DeviceRepository
import org.ctc.api.persistence.repository.LocationProofAttemptRepository
import org.ctc.api.persistence.repository.LocationProofRepository
import org.ctc.api.persistence.repository.LocationProofRequestRepository
import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_ROUNDS
import org.ctc.shared.constants.SystemConstants.VERIFIER_MAX_MEDIAN_PROOF_RTT
import org.ctc.shared.constants.SystemConstants.VERIFIER_MAX_WITNESS_DISTANCE
import org.ctc.shared.constants.SystemConstants.VERIFIER_PROOF_VALIDITY_DURATION
import org.ctc.shared.locationproof.DistanceBounding
import org.ctc.shared.packets.ProofRequestPacket
import org.ctc.shared.packets.ProofRequestPayload
import org.ctc.shared.packets.ProofResultPacket
import org.ctc.shared.packets.ProofResultPayload
import org.ctc.shared.utils.Utils
import jakarta.transaction.Transactional
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Instant
import java.util.*

@Service
class LocationProofService(
    private val cryptoKeyStoreService: CryptoService,
    private val publicKeyService: PublicKeyService,
    private val locationProofRequestRepository: LocationProofRequestRepository,
    private val locationProofRepository: LocationProofRepository,
    private val deviceRepository: DeviceRepository,
    private val locationProofAttemptRepository: LocationProofAttemptRepository,
    private val witnessSelection: WitnessSelection
) {
    private val log = LoggerFactory.getLogger(LocationProofService::class.java)

    fun processProofRequest(userId: UUID, lat: Double, lon: Double): UUID {
        val id = UUID.randomUUID()
        val now = Instant.now()
        val device = deviceRepository.findByUser_Id(userId)
            ?: throw IllegalStateException("No device found for user $userId")

        val entity = LocationProofRequestEntity().apply {
            this.id = id
            this.prover = device
            this.requestedTimestamp = now
            this.requestedLat = lat
            this.requestedLon = lon
        }

        locationProofRequestRepository.save(entity)
        log.debug("Persisted proof request: id={}, device={}, lat={}, lon={}, ts={}", id, device.id, lat, lon, now)
        return id
    }


    @Transactional
    fun getValidProofsForDevice(deviceId: UUID?, at: Instant): List<LocationProofEntity> {
        val cutoff = at.minusMillis(VERIFIER_PROOF_VALIDITY_DURATION)

        return locationProofRequestRepository.findAllByProverDeviceIdWithProofs(deviceId!!)
            .flatMap { req -> req.locationProofs.filter { it.proofTimestamp?.let { time -> time > cutoff && time <= at } == true } }
    }


    fun processProofSubmit(userId: UUID, data: ByteArray): Instant {
        val attempt = LocationProofAttemptEntity().apply {
            id = UUID.randomUUID()
            submitterUserId = userId
            submittedAt = Instant.now()
        }
        try {
            return verifyAndStore(userId, data, attempt).also { attempt.accepted = true }
        } catch (e: IllegalArgumentException) {
            attempt.reason = e.message?.take(255)
            throw e
        } finally {
            runCatching { locationProofAttemptRepository.save(attempt) }
                .onFailure { log.warn("Proof attempt not stored: {}", it.message) }
        }
    }

    private fun verifyAndStore(userId: UUID, data: ByteArray, attempt: LocationProofAttemptEntity): Instant {
        val proofResultPayload = decryptProofResultPacket(data)
        val (proofId, req) = decryptProofRequestPacket(proofResultPayload.e.serialize())
        attempt.requestId = proofId
        attempt.proverUserId = req.deviceId
        attempt.witnessUserId = proofResultPayload.deviceId
        attempt.medianRtt = proofResultPayload.medianRtt

        if (userId != req.deviceId) {
            throw IllegalArgumentException(
                "Proof submitter ($userId) does not match the request user (${req.deviceId})."
            )
        }

        val proofRequest = locationProofRequestRepository.findById(proofId)
            .orElseThrow {
                IllegalArgumentException("Proof request $proofId does not exist or has expired.")
            }
        attempt.distanceMeters = Utils.haversineMeters(
            proofRequest.requestedLat, proofRequest.requestedLon, proofResultPayload.lat, proofResultPayload.lon
        )

        if (proofRequest.prover?.id != deviceRepository.findByUser_Id(userId)?.id) {
            throw IllegalArgumentException("The proof request belongs to another device.")
        }
        if (proofResultPayload.deviceId == req.deviceId) {
            throw IllegalArgumentException("A device can not witness itself.")
        }
        if (!witnessSelection.accepts(req.deviceId, proofResultPayload.deviceId)) {
            throw IllegalArgumentException("The witness was not selected for this prover.")
        }
        if (proofRequest.requestedTimestamp!!.isBefore(Instant.now().minusMillis(VERIFIER_PROOF_VALIDITY_DURATION))) {
            throw IllegalArgumentException("The proof request has expired.")
        }

        val requestKey = publicKeyService.getPublicKey(req.deviceId)
        val resultKey = publicKeyService.getPublicKey(proofResultPayload.deviceId)

        val isRequestSigValid = cryptoKeyStoreService.verifySignature(
            requestKey, req.serializeForSigning(), req.signature
        )
        val isResultSigValid = cryptoKeyStoreService.verifySignature(
            resultKey, proofResultPayload.serializeForSigning(), proofResultPayload.signature
        )

        if (!isRequestSigValid || !isResultSigValid) {
            throw IllegalArgumentException("Signature check failed.")
        }

        val answersValid = with(proofResultPayload) {
            DistanceBounding.areAnswersValid(req.nonceA, req.nonceB, h, c, r, VERIFIER_CHALLENGE_ROUNDS)
        }
        if (!answersValid) {
            throw IllegalArgumentException("Proof rejected: wrong answers to the challenges.")
        }

        if (proofResultPayload.medianRtt !in 0.0..VERIFIER_MAX_MEDIAN_PROOF_RTT) {
            throw IllegalArgumentException(
                "Proof rejected: medianRTT=${proofResultPayload.medianRtt} ms (max=$VERIFIER_MAX_MEDIAN_PROOF_RTT ms)"
            )
        }

        val distanceMeters = Utils.haversineMeters(
            proofRequest.requestedLat,
            proofRequest.requestedLon,
            proofResultPayload.lat,
            proofResultPayload.lon
        )

        if (distanceMeters > VERIFIER_MAX_WITNESS_DISTANCE) {
            throw IllegalArgumentException(
                "Proof rejected: locations differ by ${"%.2f".format(distanceMeters)} m " +
                        "(max=$VERIFIER_MAX_WITNESS_DISTANCE m)"
            )
        }

        val witnessDevice = deviceRepository.findByUser_Id(proofResultPayload.deviceId)
            ?: throw IllegalStateException("No device for witness user ${proofResultPayload.deviceId}")

        val proof = LocationProofEntity().apply {
            id = UUID.randomUUID()
            request = proofRequest
            witness = witnessDevice
            verifiedLat = proofResultPayload.lat
            verifiedLon = proofResultPayload.lon
            medianRtt = proofResultPayload.medianRtt
            // Server time of the request instead of the witness clock: a proof is never older than its request,
            // and a manipulated clock can not extend its validity.
            proofTimestamp = proofRequest.requestedTimestamp
        }
        locationProofRepository.save(proof)

        log.debug(
            "Proof accepted and stored: requestId={}, proverUser={}, witnessUser={}, lat={}, lon={}, timestamp={}",
            proofRequest.id,
            proofRequest.prover?.user?.id,
            witnessDevice.user?.id,
            proof.verifiedLat,
            proof.verifiedLon,
            proof.proofTimestamp
        )
        return proof.proofTimestamp!!.plusMillis(VERIFIER_PROOF_VALIDITY_DURATION)
    }

    private fun decryptProofResultPacket(data: ByteArray): ProofResultPayload {
        val packet = ProofResultPacket.deserialize(data)
        val decryptedBytes = cryptoKeyStoreService.decrypt(packet.encryptedPayload)
        return ProofResultPayload.deserialize(decryptedBytes)
    }

    private fun decryptProofRequestPacket(data: ByteArray): Pair<UUID, ProofRequestPayload> {
        val packet = ProofRequestPacket.deserialize(data)
        val decrypted = cryptoKeyStoreService.decrypt(packet.encryptedPayload)
        val payload = ProofRequestPayload.deserialize(decrypted)
        return packet.proofRequestId to payload
    }
}
