package org.ctc.api.service

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.ctc.shared.attestation.AttestationException
import org.ctc.api.UserAuthenticationService
import org.ctc.api.error.exceptions.*
import org.ctc.api.persistence.entity.ChallengeEntity
import org.ctc.api.persistence.entity.DeviceEntity
import org.ctc.api.persistence.entity.UserEntity
import org.ctc.api.persistence.repository.DeviceRepository
import org.ctc.api.service.attestation.AttestationService
import org.ctc.shared.constants.SystemConstants.CA_CHALLENGE_VALIDITY_DURATION
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.security.KeyFactory
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.X509EncodedKeySpec
import java.time.Clock
import java.time.Duration
import java.util.*
import java.util.concurrent.ConcurrentHashMap

@Service
class PublicKeyService(
    private val userAuth: UserAuthenticationService,
    private val deviceRepository: DeviceRepository,
    private val attestationService: AttestationService,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val clock: Clock = Clock.systemUTC()

    private val challengeStore = ConcurrentHashMap<UUID, ChallengeEntity>()
    private val rnd = SecureRandom()

    fun createChallenge(): ChallengeEntity {
        val userId = requireAuthenticatedUser()

        val nonceB64 = ByteArray(32).apply { rnd.nextBytes(this) }
            .let { Base64.getEncoder().encodeToString(it) }

        val ch = ChallengeEntity(
            id = UUID.randomUUID(),
            nonce = nonceB64,
            expiresAt = clock.instant().plusMillis(CA_CHALLENGE_VALIDITY_DURATION),
            createdBy = userId,
            createdAt = clock.instant()
        )

        challengeStore.values.removeIf { clock.instant().isAfter(it.expiresAt) }
        challengeStore[ch.id] = ch
        log.info("Challenge {} created (user {}, valid until {})", ch.id, userId, ch.expiresAt)
        return ch
    }

    fun verifyChallenge(challengeId: UUID?, signatureBase64: String, certificateChain: List<String>): PublicKey {
        val userId = requireAuthenticatedUser()
        val ch = challengeStore[challengeId] ?: throw ChallengeNotFoundException()

        if (ch.createdBy != userId) throw ChallengeNotFoundException()
        if (clock.instant().isAfter(ch.expiresAt)) {
            challengeStore.remove(challengeId)
            throw ChallengeExpiredException()
        }

        val chain = try {
            val factory = CertificateFactory.getInstance("X.509")
            certificateChain.map {
                factory.generateCertificate(Base64.getDecoder().decode(it).inputStream()) as X509Certificate
            }
        } catch (_: Exception) {
            throw InvalidPublicKeyException()
        }
        val deviceAttestation = try {
            attestationService.verify(chain, Base64.getDecoder().decode(ch.nonce))
        } catch (e: AttestationException) {
            log.warn("Device of user {} rejected: {}", userId, e.message)
            throw DeviceNotTrustedException(e.message)
        }
        val attestedKey = chain.first().publicKey
        val attestationJson = jacksonObjectMapper().writeValueAsBytes(
            mapOf(
                "verified_boot" to deviceAttestation.verifiedBoot,
                "device_locked" to deviceAttestation.deviceLocked,
                "security_level" to deviceAttestation.securityLevel,
                "os_patch_level" to deviceAttestation.osPatchLevel
            )
        )

        val ok = Signature.getInstance("SHA256withECDSA").run {
            initVerify(attestedKey)
            update(Base64.getDecoder().decode(ch.nonce))
            verify(Base64.getDecoder().decode(signatureBase64))
        }
        if (!ok) {
            throw SignatureInvalidException()
        }

        val device = deviceRepository.findByUser_Id(userId)
        if (device != null) {
            device.publicKey = attestedKey.encoded
            device.attestation = attestationJson
            device.certificate = ByteArray(0)
            deviceRepository.save(device)
        } else {
            val newDevice = DeviceEntity().apply {
                id = UUID.randomUUID()
                user = UserEntity().apply { id = userId }
                group = null
                publicKey = attestedKey.encoded
                attestation = attestationJson
                certificate = ByteArray(0)
            }
            deviceRepository.save(newDevice)
        }

        challengeStore.remove(challengeId)
        return attestedKey
    }

    fun saveCertificate(certificate: X509Certificate) {
        val device = deviceRepository.findByUser_Id(requireAuthenticatedUser()) ?: throw PublicKeyNotFoundException()
        device.certificate = certificate.serialNumber.toByteArray()
        deviceRepository.save(device)
    }

    fun getPublicKey(): PublicKey {
        val userId = requireAuthenticatedUser()

        return getPublicKey(userId)
    }

    fun getPublicKey(userId: UUID): PublicKey {
        val entity = deviceRepository.findByUser_Id(userId)
            ?: throw PublicKeyNotFoundException()

        val keyBytes = entity.publicKey
            ?: throw PublicKeyNotFoundException()

        return KeyFactory.getInstance("EC")
            .generatePublic(X509EncodedKeySpec(keyBytes))
    }

    private fun requireAuthenticatedUser(): UUID {
        return userAuth.getUserId() ?: throw NotAuthenticatedException()
    }
}
