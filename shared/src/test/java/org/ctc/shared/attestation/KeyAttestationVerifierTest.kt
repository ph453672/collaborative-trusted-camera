package org.ctc.shared.attestation

import org.ctc.shared.utils.CryptoUtils
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.security.cert.X509Certificate

class KeyAttestationVerifierTest {
    private val packageName = "org.ctc.app"
    private val digest = ByteArray(32) { 7 }
    private val challenge = "challenge".toByteArray()
    private val keys = CryptoUtils.generateKeyPair()
    private val fake = FakeAttestation()
    private val verifier = KeyAttestationVerifier(listOf(fake.root), packageName, digest)
    private val claims = FakeAttestation.Claims(packageName, digest)

    private fun rejected(message: String, chain: List<X509Certificate>, nonce: ByteArray = challenge) =
        assertEquals(message, assertThrows(AttestationException::class.java) { verifier.verify(chain, nonce) }.message)

    private fun rejected(message: String, claims: FakeAttestation.Claims) =
        rejected(message, fake.chain(keys.public, challenge, claims))

    @Test
    fun `accepts a locked phone with the original app`() {
        assertEquals("tee", verifier.verify(fake.chain(keys.public, challenge, claims), challenge).securityLevel)
        val strongBox = fake.chain(keys.public, challenge, claims.copy(securityLevel = 2))
        assertEquals("strongbox", verifier.verify(strongBox, challenge).securityLevel)
    }

    @Test
    fun `rejects manipulated phones and apps`() {
        rejected("Key is not in secure hardware", claims.copy(securityLevel = 0))
        rejected("Key was not generated on the device", claims.copy(origin = 2))
        rejected("Bootloader is unlocked", claims.copy(deviceLocked = false))
        rejected("Verified Boot is not active", claims.copy(bootState = 1))
        rejected("Verified Boot is not active", claims.copy(bootState = 2))
        rejected("Key belongs to another app", claims.copy(packageName = "com.example"))
        rejected("App is not the original build", claims.copy(signatureDigest = ByteArray(32)))
    }

    @Test
    fun `accepts an unlocked bootloader only when allowed and reports it`() {
        val lenient = KeyAttestationVerifier(listOf(fake.root), packageName, digest, allowUnlocked = true)
        val unlocked = fake.chain(keys.public, challenge, claims.copy(deviceLocked = false, bootState = 2))
        val result = lenient.verify(unlocked, challenge)
        assertEquals(false, result.deviceLocked)
        assertEquals(false, result.verifiedBoot)

        val locked = lenient.verify(fake.chain(keys.public, challenge, claims), challenge)
        assertEquals(true, locked.deviceLocked)
        assertEquals(true, locked.verifiedBoot)

        val wrongApp = fake.chain(keys.public, challenge, claims.copy(deviceLocked = false, packageName = "com.example"))
        assertThrows(AttestationException::class.java) { lenient.verify(wrongApp, challenge) }
    }

    @Test
    fun `rejects a replayed attestation`() = rejected(
        "Attestation does not belong to this login",
        fake.chain(keys.public, challenge, claims), "other".toByteArray()
    )

    @Test
    fun `rejects an unknown root`() =
        rejected("Attestation is not from Google", FakeAttestation().chain(keys.public, challenge, claims))

    @Test
    fun `rejects claims signed by an attested key`() {
        val honest = fake.chain(keys.public, challenge, claims.copy(deviceLocked = false))
        val forged = fake.certificate(
            CryptoUtils.generateKeyPair().public, honest.first(), keys.private, fake.extension(challenge, claims)
        )
        rejected("Device attestation is forged", listOf(forged) + honest)
    }

    @Test
    fun `rejects revoked keys`() {
        val chain = fake.chain(keys.public, challenge, claims)
        assertThrows(AttestationException::class.java) { verifier.verify(chain, challenge) { it == chain.first() } }
    }
}
