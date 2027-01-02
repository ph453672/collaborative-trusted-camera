package org.ctc.shared.utils

import org.ctc.shared.packets.EncryptedPayload
import org.ctc.shared.utils.CryptoUtils.decompressPublicKey
import org.ctc.shared.utils.CryptoUtils.decryptGCM
import org.ctc.shared.utils.CryptoUtils.encodePrivateKeyToBase64
import org.ctc.shared.utils.CryptoUtils.encodePublicKeyToBase64
import org.ctc.shared.utils.CryptoUtils.encryptGCM
import org.ctc.shared.utils.CryptoUtils.generateKeyPair
import org.ctc.shared.utils.CryptoUtils.generateRootCA
import org.ctc.shared.utils.CryptoUtils.generateUserCertificate
import org.ctc.shared.utils.CryptoUtils.getCompressedPublicKey
import org.ctc.shared.utils.CryptoUtils.getPrivateKeyFromBase64
import org.ctc.shared.utils.CryptoUtils.getPublicKeyFromBase64
import org.ctc.shared.utils.CryptoUtils.sign
import org.ctc.shared.utils.CryptoUtils.verifySignature
import org.bouncycastle.asn1.DERPrintableString
import org.bouncycastle.asn1.x500.RDN
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x500.style.BCStyle
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.math.BigInteger
import java.security.cert.*
import java.security.interfaces.ECPublicKey
import java.util.Date

class CryptoUtilsTest {

    @Test
    fun `compressed and decompressed public keys are always equivalent`() {
        repeat(20) { index ->
            val keyPair = generateKeyPair()
            val originalPublicKey = keyPair.public as ECPublicKey

            val compressed = getCompressedPublicKey(originalPublicKey)
            val decompressed = decompressPublicKey(compressed) as ECPublicKey

            val originalPoint = originalPublicKey.w
            val decompressedPoint = decompressed.w

            assertEquals(
                originalPoint.affineX,
                decompressedPoint.affineX,
                "X coordinates differ (iteration $index)"
            )
            assertEquals(
                originalPoint.affineY,
                decompressedPoint.affineY,
                "Y coordinates differ (iteration $index)"
            )
        }
    }

    @Test
    fun `sign and verify works correctly`() {
        val keyPair = generateKeyPair()
        val data = "Test message for signing".toByteArray()

        val signature = sign(data, keyPair.private)
        val isValid = verifySignature(keyPair.public, data, signature)

        assertTrue(isValid, "Signature could not be verified")
    }

    @Test
    fun `AES-GCM encrypt and decrypt yields original data`() {
        val keyPair = generateKeyPair()
        val originalData = ByteArray(128) { it.toByte() }

        val encrypted: EncryptedPayload = encryptGCM(keyPair.public, originalData)
        val decrypted = decryptGCM(encrypted, keyPair.private)

        assertArrayEquals(originalData, decrypted, "Decrypted data differs from the original")
    }

    @Test
    fun `encode and decode public key with Base64 should match original`() {
        val keyPair = generateKeyPair()
        val originalPublicKey = keyPair.public

        val base64 = encodePublicKeyToBase64(originalPublicKey)
        val decodedKey = getPublicKeyFromBase64(base64)

        assertEquals(originalPublicKey, decodedKey, "Public key differs after Base64 round trip")
    }

    @Test
    fun `encode and decode private key with Base64 should match original`() {
        val keyPair = generateKeyPair()
        val originalPrivateKey = keyPair.private

        val base64 = encodePrivateKeyToBase64(originalPrivateKey)
        val decodedKey = getPrivateKeyFromBase64(base64)

        assertEquals(originalPrivateKey, decodedKey, "Private key differs after Base64 round trip")
    }

    @Test
    fun `generateRootCA produces valid self-signed CA certificate`() {
        val (_, certificate) = generateRootCA()

        assertNotNull(certificate, "Certificate must not be null")
        assertEquals("EC", certificate.publicKey.algorithm, "Certificate should contain an EC key")

        certificate.verify(certificate.publicKey)

        val isCA = certificate.basicConstraints >= 0
        assertTrue(isCA, "Certificate should be marked as CA (basicConstraints)")

        val keyUsage = certificate.keyUsage
        assertNotNull(keyUsage, "KeyUsage extension should be set")
        assertTrue(keyUsage[5], "Certificate should allow keyCertSign")
    }

    @Test
    fun `generateUserCertificate produces valid certificate signed by Root CA`() {
        val (caPrivateKey, caCert) = generateRootCA()
        val (_, userCert) = generateUserCertificate(
            subjectCN = "TestUser",
            issuerCert = caCert,
            issuerKey = caPrivateKey
        )

        assertEquals("EC", userCert.publicKey.algorithm)
        assertNotEquals(userCert.issuerX500Principal, userCert.subjectX500Principal)

        userCert.verify(caCert.publicKey)

        assertTrue(userCert.basicConstraints == -1)
        assertTrue(userCert.keyUsage[0])
    }

    @Test
    fun `validate certificate chain with TrustAnchor`() {
        val (caPrivateKey, caCert) = generateRootCA()
        val (_, userCert) = generateUserCertificate(
            subjectCN = "TestUser",
            issuerCert = caCert,
            issuerKey = caPrivateKey
        )

        val trustAnchor = TrustAnchor(caCert, null)
        val params = PKIXParameters(setOf(trustAnchor)).apply {
            isRevocationEnabled = false
        }

        val certStore = CertStore.getInstance(
            "Collection",
            CollectionCertStoreParameters(listOf(caCert))
        )
        params.addCertStore(certStore)

        val certPath = CertificateFactory.getInstance("X.509")
            .generateCertPath(listOf(userCert))

        val validator = CertPathValidator.getInstance("PKIX")
        val result = validator.validate(certPath, params) as PKIXCertPathValidatorResult

        assertEquals(caCert.subjectX500Principal, result.trustAnchor.trustedCert.subjectX500Principal)
    }


    @Test
    fun `convertCertificateToPem and back should yield same certificate`() {
        val (_, cert) = generateRootCA()

        val pem = CryptoUtils.convertCertificateToPem(cert)
        val parsed = CryptoUtils.convertPemToCertificate(pem)

        assertEquals(cert.subjectX500Principal, parsed.subjectX500Principal)
        assertEquals(cert.issuerX500Principal, parsed.issuerX500Principal)
        assertEquals(cert.serialNumber, parsed.serialNumber)
        assertArrayEquals(cert.publicKey.encoded, parsed.publicKey.encoded)
    }

    @Test
    fun `convert and parse PEM private key with util function`() {
        val (priv, _) = generateRootCA()
        val pem = CryptoUtils.convertPrivateKeyToPem(priv)
        val parsed = CryptoUtils.convertPemToPrivateKey(pem)

        assertArrayEquals(priv.encoded, parsed.encoded)
    }

    @Test
    fun `issuer has exactly the same encoding as the name of the CA`() {
        val keys = generateKeyPair()
        val name = X500Name(arrayOf(RDN(BCStyle.CN, DERPrintableString("CC-Root CA"))))
        val ca = JcaX509CertificateConverter().getCertificate(
            JcaX509v3CertificateBuilder(name, BigInteger.ONE, Date(), Date(), name, keys.public)
                .build(JcaContentSignerBuilder("SHA256withECDSA").build(keys.private))
        )

        val certificate = generateUserCertificate("user", ca, keys.private, keys.public)

        assertArrayEquals(ca.subjectX500Principal.encoded, certificate.issuerX500Principal.encoded)
    }
}
