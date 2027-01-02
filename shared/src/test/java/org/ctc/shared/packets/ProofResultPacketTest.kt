package org.ctc.shared.packets

import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_SIZE
import org.ctc.shared.utils.*
import org.ctc.shared.utils.CryptoUtils.decryptGCM
import org.ctc.shared.utils.CryptoUtils.encryptGCM
import org.ctc.shared.utils.CryptoUtils.generateKeyPair
import org.ctc.shared.utils.CryptoUtils.sign
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.RepeatedTest
import org.junit.jupiter.api.Test
import java.util.UUID

class ProofResultPacketTest {

    @RepeatedTest(1)
    fun `serialized ResultPacket has expected size`() {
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
        val requestPacket = ProofRequestPacket(UUID.randomUUID(), encrypted)

        val proofResultPayload = ProofResultPayload(
            medianRtt = 123.456,
            r = randomLongBytes(VERIFIER_CHALLENGE_SIZE),
            c = randomLongBytes(VERIFIER_CHALLENGE_SIZE),
            h = randomLongBytes(VERIFIER_CHALLENGE_SIZE),
            e = requestPacket,
            deviceId = UUID.randomUUID(),
            lat = 48.137,
            lon = 11.575,
            timestamp = System.currentTimeMillis(),
            signature = byteArrayOf()
        )

        val resultSignature = sign(proofResultPayload.serializeForSigning(), keyPair.private)
        val finalResult = proofResultPayload.copy(signature = resultSignature)

        val resultEncrypted = encryptGCM(keyPair.public, finalResult.serialize())
        val proofResultPacket = ProofResultPacket(resultEncrypted)
        val serialized = proofResultPacket.serialize()

        val baseSize = 413
        val expectedMin = baseSize + VERIFIER_CHALLENGE_SIZE * 5
        val expectedMax = expectedMin + 6

        assertTrue(
            serialized.size in expectedMin..expectedMax,
            "Unexpected ResultPacket size: ${serialized.size} (expected $expectedMin..$expectedMax)"
        )
    }

    @Test
    fun `serialize and deserialize ResultPacket should be consistent`() {
        val keyPair = generateKeyPair()

        val proofRequestPayload = ProofRequestPayload(
            nonceA = randomLongBytes(VERIFIER_CHALLENGE_SIZE),
            nonceB = randomLongBytes(VERIFIER_CHALLENGE_SIZE),
            deviceId = UUID.randomUUID(),
            lat = 52.52,
            lon = 13.405,
            signature = byteArrayOf()
        )
        val requestSignature = sign(proofRequestPayload.serializeForSigning(), keyPair.private)
        val signedRequestPayload = proofRequestPayload.copy(signature = requestSignature)
        val requestEncrypted = encryptGCM(keyPair.public, signedRequestPayload.serialize())
        val requestPacket = ProofRequestPacket(UUID.randomUUID(), requestEncrypted)

        val proofResultPayload = ProofResultPayload(
            medianRtt = 123.456,
            r = randomLongBytes(VERIFIER_CHALLENGE_SIZE),
            c = randomLongBytes(VERIFIER_CHALLENGE_SIZE),
            h = randomLongBytes(VERIFIER_CHALLENGE_SIZE),
            e = requestPacket,
            deviceId = UUID.randomUUID(),
            lat = 48.137,
            lon = 11.575,
            timestamp = System.currentTimeMillis(),
            signature = byteArrayOf()
        )
        val resultSignature = sign(proofResultPayload.serializeForSigning(), keyPair.private)
        val signedResultPayload = proofResultPayload.copy(signature = resultSignature)

        val encryptedResult = encryptGCM(keyPair.public, signedResultPayload.serialize())
        val originalProofResultPacket = ProofResultPacket(encryptedResult)

        val serialized = originalProofResultPacket.serialize()
        val deserialized = ProofResultPacket.deserialize(serialized)

        // @formatter:off
        assertArrayEquals(originalProofResultPacket.encryptedPayload.ephemeralPublicKey, deserialized.encryptedPayload.ephemeralPublicKey)
        assertArrayEquals(originalProofResultPacket.encryptedPayload.iv, deserialized.encryptedPayload.iv)
        assertArrayEquals(originalProofResultPacket.encryptedPayload.ciphertext, deserialized.encryptedPayload.ciphertext)
        // @formatter:off

        val decryptedBytes = decryptGCM(deserialized.encryptedPayload, keyPair.private)
        val decryptedPayload = ProofResultPayload.deserialize(decryptedBytes)

        assertEquals(signedResultPayload.medianRtt, decryptedPayload.medianRtt, 0.000001)
        assertArrayEquals(signedResultPayload.r, decryptedPayload.r)
        assertArrayEquals(signedResultPayload.c, decryptedPayload.c)
        assertArrayEquals(signedResultPayload.h, decryptedPayload.h)
        assertEquals(signedResultPayload.deviceId, decryptedPayload.deviceId)
        assertEquals(signedResultPayload.lat, decryptedPayload.lat, 0.000001)
        assertEquals(signedResultPayload.lon, decryptedPayload.lon, 0.000001)
        assertEquals(signedResultPayload.timestamp, decryptedPayload.timestamp)
        assertArrayEquals(signedResultPayload.signature, decryptedPayload.signature)

        assertEquals(requestPacket.proofRequestId, decryptedPayload.e.proofRequestId)
    }
}