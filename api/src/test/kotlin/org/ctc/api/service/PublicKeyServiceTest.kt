package org.ctc.api.service

import org.ctc.shared.attestation.FakeAttestation
import org.ctc.api.UserAuthenticationService
import org.ctc.api.error.exceptions.DeviceNotTrustedException
import org.ctc.api.error.exceptions.SignatureInvalidException
import org.ctc.api.persistence.entity.DeviceEntity
import org.ctc.api.persistence.repository.DeviceRepository
import org.ctc.api.service.attestation.AttestationService
import org.ctc.api.service.attestation.RevocationList
import org.ctc.shared.utils.CryptoUtils
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.io.File
import java.util.Base64
import java.util.UUID

class PublicKeyServiceTest {
    private val userId = UUID.randomUUID()
    private val digest = ByteArray(32) { 7 }
    private val fake = FakeAttestation()
    private val keys = CryptoUtils.generateKeyPair()
    private val device = DeviceEntity()
    private val claims = FakeAttestation.Claims("org.ctc.app", digest)

    private val service = service()

    private fun service(allowUnattested: Boolean = false) = PublicKeyService(
        mock(UserAuthenticationService::class.java).also { `when`(it.getUserId()).thenReturn(userId) },
        mock(DeviceRepository::class.java).also { `when`(it.findByUser_Id(userId)).thenReturn(device) },
        AttestationService(
            RevocationList(), "org.ctc.app", digest.joinToString("") { "%02x".format(it) },
            File.createTempFile("root-", ".pem").apply {
                deleteOnExit()
                writeText(CryptoUtils.convertCertificateToPem(fake.root))
            }.path,
            false,
            allowUnattested
        )
    )

    private fun register(
        claims: FakeAttestation.Claims,
        signingKey: java.security.PrivateKey = keys.private,
        service: PublicKeyService = this.service,
        chain: (ByteArray) -> List<java.security.cert.X509Certificate> = { fake.chain(keys.public, it, claims) }
    ) {
        val challenge = service.createChallenge()
        val nonce = Base64.getDecoder().decode(challenge.nonce)
        val encoder = Base64.getEncoder()
        service.verifyChallenge(
            challenge.id,
            encoder.encodeToString(CryptoUtils.sign(nonce, signingKey)),
            chain(nonce).map { encoder.encodeToString(it.encoded) }
        )
    }

    private val unattested: (ByteArray) -> List<java.security.cert.X509Certificate> =
        { listOf(fake.certificate(keys.public, fake.root, keys.private)) }

    @Test
    fun `accepts a phone without attestation only when allowed and marks it`() {
        assertThrows(DeviceNotTrustedException::class.java) { register(claims, chain = unattested) }
        assertEquals(null, device.publicKey)

        register(claims, service = service(allowUnattested = true), chain = unattested)
        assertArrayEquals(keys.public.encoded, device.publicKey)
        assertTrue(String(device.attestation!!).contains("\"security_level\":\"none\""))
    }

    @Test
    fun `registers the attested key`() {
        register(claims)
        assertArrayEquals(keys.public.encoded, device.publicKey)
        assertTrue(device.attestation!!.size in 1..255, "must fit into the database column")
    }

    @Test
    fun `rejects a phone with an unlocked bootloader and keeps the old key`() {
        val error = assertThrows(DeviceNotTrustedException::class.java) { register(claims.copy(deviceLocked = false)) }
        assertEquals("Bootloader is unlocked", error.message)
        assertEquals(null, device.publicKey)
    }

    @Test
    fun `rejects an attestation without the matching private key`() {
        assertThrows(SignatureInvalidException::class.java) { register(claims, CryptoUtils.generateKeyPair().private) }
    }
}
