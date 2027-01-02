package org.ctc.api.apis

import org.ctc.api.models.PublicKeyChallengeDTO
import org.ctc.api.models.PublicKeyChallengeResponseDTO
import org.ctc.api.models.PublicKeyDTO
import org.ctc.api.models.X509CertificateDTO
import org.ctc.api.service.CryptoService
import org.ctc.api.service.PublicKeyService
import org.ctc.shared.utils.CryptoUtils
import org.springframework.http.ResponseEntity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Service
import java.net.URI
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.*

@Service
class CAApiDelegateImpl(
    private val publicKeyService: PublicKeyService,
    private val cryptoKeyStoreService: CryptoService
) : CAApiDelegate {
    override fun getPublicKey(): ResponseEntity<PublicKeyDTO> {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || !authentication.isAuthenticated) {
            return ResponseEntity.status(404).build()
        }

        val pubKey = publicKeyService.getPublicKey()
        val body = PublicKeyDTO(
            publicKeyBase64 = Base64.getEncoder().encodeToString(pubKey.encoded)
        )

        return ResponseEntity.ok(body)
    }

    override fun requestPublicKeyChallenge(): ResponseEntity<PublicKeyChallengeDTO> {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || !authentication.isAuthenticated) {
            return ResponseEntity.status(404).build()
        }

        val ch = publicKeyService.createChallenge()
        val body = PublicKeyChallengeDTO(
            challengeId = ch.id,
            nonce = ch.nonce,
            expiresAt = OffsetDateTime.ofInstant(ch.expiresAt, ZoneId.systemDefault())
        )
        val location = URI.create("/api/public-key/challenge/${ch.id}")
        return ResponseEntity.created(location).body(body)
    }

    override fun submitPublicKeyChallenge(
        publicKeyChallengeResponseDTO: PublicKeyChallengeResponseDTO
    ): ResponseEntity<X509CertificateDTO> {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || !authentication.isAuthenticated) {
            return ResponseEntity.status(404).build()
        }

        val userId = authentication.name
        if (userId == null) {
            return ResponseEntity.status(404).build()
        }

        val userPublicKey = publicKeyService.verifyChallenge(
            challengeId = publicKeyChallengeResponseDTO.challengeId,
            signatureBase64 = publicKeyChallengeResponseDTO.signatureBase64,
            certificateChain = publicKeyChallengeResponseDTO.certificateChain
        )

        val userCertificate = cryptoKeyStoreService.issueUserCertificate(
            subjectCN = userId,
            userPublicKey = userPublicKey
        )

        publicKeyService.saveCertificate(userCertificate)

        val pem = CryptoUtils.convertCertificateToPem(userCertificate)
        val dto = X509CertificateDTO(certificatePem = pem)
        return ResponseEntity.ok(dto)
    }
}
