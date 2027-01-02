package org.ctc.shared.packets

import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_SIZE
import org.ctc.shared.utils.*
import org.ctc.shared.utils.CryptoUtils.decryptGCM
import org.ctc.shared.utils.CryptoUtils.encryptGCM
import org.ctc.shared.utils.CryptoUtils.generateKeyPair
import org.ctc.shared.utils.CryptoUtils.sign
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.RepeatedTest
import org.junit.jupiter.api.Test
import java.util.*

class ProofRequestPacketTest {

    @RepeatedTest(1)
    fun `serialized RequestPacket has expected size`() {
        val keyPair = generateKeyPair()

        val proofRequestPayload = ProofRequestPayload(
            nonceA = randomLongBytes(VERIFIER_CHALLENGE_SIZE),
            nonceB = randomLongBytes(VERIFIER_CHALLENGE_SIZE),
            deviceId = UUID.randomUUID(),
            lat = 52.52,
            lon = 13.405,
            signature = byteArrayOf()
        )

        val payloadToSign = proofRequestPayload.serializeForSigning()
        val signature = sign(payloadToSign, keyPair.private)
        assertTrue(signature.size in 69..72, "Unexpected ECDSA signature size: ${signature.size}")

        val signedPayload = proofRequestPayload.copy(signature = signature)
        val serializedPayload = signedPayload.serialize()

        val encrypted = encryptGCM(keyPair.public, serializedPayload)
        assertEquals(12, encrypted.iv.size, "IV must be 12 bytes for AES-GCM")
        assertEquals(33, encrypted.ephemeralPublicKey.size, "Ephemeral public key should be 33 bytes (compressed)")

        val ciphertextSize = encrypted.ciphertext.size
        assertTrue(ciphertextSize > serializedPayload.size, "Ciphertext should be larger than plaintext due to GCM tag")

        val packet = ProofRequestPacket(proofRequestId = UUID.randomUUID(), encryptedPayload = encrypted)
        val serializedPacket = packet.serialize()
        val totalSize = serializedPacket.size

        println("CHALLENGE_SIZE: $VERIFIER_CHALLENGE_SIZE")
        println("Signature size: ${signature.size}")
        println("Serialized payload size: ${serializedPayload.size}")
        println("Ciphertext size: $ciphertextSize")
        println("IV size: ${encrypted.iv.size}")
        println("Ephemeral pubkey size: ${encrypted.ephemeralPublicKey.size}")
        println("Serialized packet size: $totalSize")

        val baseSize = 203
        val expectedMin = baseSize + VERIFIER_CHALLENGE_SIZE * 2
        val expectedMax = expectedMin + 3

        assertTrue(
            totalSize in expectedMin..expectedMax,
            "Unexpected RequestPacket size: $totalSize (expected $expectedMin..$expectedMax)"
        )
    }

    @Test
    fun `serialize and deserialize RequestPacket should be consistent`() {
        val keyPair = generateKeyPair()

        val proofRequestPayload = ProofRequestPayload(
            nonceA = randomLongBytes(VERIFIER_CHALLENGE_SIZE),
            nonceB = randomLongBytes(VERIFIER_CHALLENGE_SIZE),
            deviceId = UUID.randomUUID(),
            lat = 52.52,
            lon = 13.405,
            signature = byteArrayOf()
        )

        val signature = sign(proofRequestPayload.serializeForSigning(), keyPair.private)
        val signedPayload = proofRequestPayload.copy(signature = signature)
        val encrypted = encryptGCM(keyPair.public, signedPayload.serialize())

        val originalRequestPacket = ProofRequestPacket(
            proofRequestId = UUID.randomUUID(),
            encryptedPayload = encrypted
        )

        val serialized = originalRequestPacket.serialize()
        val deserialized = ProofRequestPacket.deserialize(serialized)

        assertEquals(originalRequestPacket.proofRequestId, deserialized.proofRequestId, "Proof IDs do not match")
        assertArrayEquals(originalRequestPacket.encryptedPayload.ephemeralPublicKey, deserialized.encryptedPayload.ephemeralPublicKey)
        assertArrayEquals(originalRequestPacket.encryptedPayload.iv, deserialized.encryptedPayload.iv)
        assertArrayEquals(originalRequestPacket.encryptedPayload.ciphertext, deserialized.encryptedPayload.ciphertext)

        val decryptedBytes = decryptGCM(deserialized.encryptedPayload, keyPair.private)
        val decryptedPayload = ProofRequestPayload.deserialize(decryptedBytes)

        assertArrayEquals(signedPayload.nonceA, decryptedPayload.nonceA)
        assertArrayEquals(signedPayload.nonceB, decryptedPayload.nonceB)
        assertEquals(signedPayload.deviceId, decryptedPayload.deviceId)
        assertEquals(signedPayload.lat, decryptedPayload.lat, 0.000001)
        assertEquals(signedPayload.lon, decryptedPayload.lon, 0.000001)
        assertArrayEquals(signedPayload.signature, decryptedPayload.signature)
    }
}