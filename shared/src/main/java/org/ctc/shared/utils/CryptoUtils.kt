package org.ctc.shared.utils

import org.ctc.shared.packets.EncryptedPayload
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.*
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.ECNamedCurveTable
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.jce.spec.ECNamedCurveSpec
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.security.*
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.ECPublicKey
import java.security.spec.*
import java.util.*
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object CryptoUtils {
    init {
        val bcProvider = BouncyCastleProvider()
        Security.removeProvider(bcProvider.name)
        Security.insertProviderAt(bcProvider, Security.getProviders().size)
    }

    fun generateKeyPair(): KeyPair {
        val keyGen = KeyPairGenerator.getInstance("EC", "BC")
        keyGen.initialize(ECGenParameterSpec("secp256r1"))
        return keyGen.generateKeyPair()
    }

    fun sign(data: ByteArray, privateKey: PrivateKey): ByteArray {
        val signature = Signature.getInstance("SHA256withECDSA", "BC")
        signature.initSign(privateKey)
        signature.update(data)
        return signature.sign()
    }

    fun verifySignature(publicKey: PublicKey, data: ByteArray, signature: ByteArray): Boolean {
        val verifier = Signature.getInstance("SHA256withECDSA", "BC")
        verifier.initVerify(publicKey)
        verifier.update(data)
        return verifier.verify(signature)
    }

    fun getPublicKeyFromBase64(base64: String): PublicKey {
        val decoded = Base64.getDecoder().decode(base64)
        return KeyFactory.getInstance("EC", "BC").generatePublic(X509EncodedKeySpec(decoded))
    }

    fun encodePublicKeyToBase64(publicKey: PublicKey): String {
        return Base64.getEncoder().encodeToString(publicKey.encoded)
    }

    fun getPrivateKeyFromBase64(base64: String): PrivateKey {
        val decoded = Base64.getDecoder().decode(base64)
        return KeyFactory.getInstance("EC", "BC").generatePrivate(PKCS8EncodedKeySpec(decoded))
    }

    fun encodePrivateKeyToBase64(privateKey: PrivateKey): String {
        return Base64.getEncoder().encodeToString(privateKey.encoded)
    }

    fun getCompressedPublicKey(publicKey: PublicKey): ByteArray {
        val ecPublicKey = publicKey as ECPublicKey
        val curve = ECNamedCurveTable.getParameterSpec("secp256r1").curve
        val point = curve.createPoint(ecPublicKey.w.affineX, ecPublicKey.w.affineY)
        return point.getEncoded(true)
    }

    fun decompressPublicKey(compressed: ByteArray): PublicKey {
        val par = ECNamedCurveTable.getParameterSpec("secp256r1")
        val curveSpec = ECNamedCurveSpec("secp256r1", par.curve, par.g, par.n, par.h, par.seed)
        val point = par.curve.decodePoint(compressed)
        val ecPoint = ECPoint(point.affineXCoord.toBigInteger(), point.affineYCoord.toBigInteger())
        val keySpec = ECPublicKeySpec(ecPoint, curveSpec)
        return KeyFactory.getInstance("EC", "BC").generatePublic(keySpec)
    }

    fun encryptGCM(publicKey: PublicKey, payload: ByteArray): EncryptedPayload {
        val ephemeral = generateKeyPair()

        val sharedSecret = KeyAgreement.getInstance("ECDH", "BC").apply {
            init(ephemeral.private)
            doPhase(publicKey, true)
        }.generateSecret()

        val aesKey = MessageDigest.getInstance("SHA-256", "BC").digest(sharedSecret).copyOf(16)
        val secretKey = SecretKeySpec(aesKey, "AES")

        val iv = SecureRandom().generateSeed(12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding", "BC").apply {
            init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        }

        val ciphertext = cipher.doFinal(payload)
        val compressedKey = getCompressedPublicKey(ephemeral.public)

        return EncryptedPayload(
            ephemeralPublicKey = compressedKey,
            iv = iv,
            ciphertext = ciphertext
        )
    }

    fun decryptGCM(encrypted: EncryptedPayload, privateKey: PrivateKey): ByteArray {
        val clientPublicKey = decompressPublicKey(encrypted.ephemeralPublicKey)

        val keyAgreement = KeyAgreement.getInstance("ECDH", "BC").apply {
            init(privateKey)
            doPhase(clientPublicKey, true)
        }
        val sharedSecret = keyAgreement.generateSecret()

        val aesKey = MessageDigest.getInstance("SHA-256", "BC").digest(sharedSecret).copyOf(16)
        val secretKey = SecretKeySpec(aesKey, "AES")

        val cipher = Cipher.getInstance("AES/GCM/NoPadding", "BC").apply {
            init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, encrypted.iv))
        }

        return cipher.doFinal(encrypted.ciphertext)
    }

    fun generateRootCA(): Pair<PrivateKey, X509Certificate> {
        val keyPair = generateKeyPair()

        val notBefore = Date(System.currentTimeMillis() - 60_000)
        val notAfter = Date(notBefore.time + 5L * 365 * 24 * 60 * 60 * 1000)

        val subject = X500Name("CN=CC-Root CA")
        val serialNumber = BigInteger(160, SecureRandom())

        val builder = JcaX509v3CertificateBuilder(
            subject,
            serialNumber,
            notBefore,
            notAfter,
            subject,
            keyPair.public
        )

        val extUtils = org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils()

        builder.addExtension(Extension.basicConstraints, true, BasicConstraints(true))
        builder.addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.keyCertSign or KeyUsage.cRLSign))
        builder.addExtension(Extension.subjectKeyIdentifier, false, extUtils.createSubjectKeyIdentifier(keyPair.public))
        builder.addExtension(
            Extension.authorityKeyIdentifier,
            false,
            extUtils.createAuthorityKeyIdentifier(keyPair.public)
        )

        val signer = JcaContentSignerBuilder("SHA512withECDSA").setProvider("BC").build(keyPair.private)

        val cert = JcaX509CertificateConverter().setProvider("BC").getCertificate(builder.build(signer))

        return keyPair.private to cert
    }

    fun generateUserCertificate(
        subjectCN: String,
        issuerCert: X509Certificate,
        issuerKey: PrivateKey,
        publicKey: PublicKey,
        validityDays: Int = 365
    ): X509Certificate {
        val notBefore = Date(System.currentTimeMillis() - 60_000)
        val notAfter = Date(notBefore.time + validityDays * 24L * 60 * 60 * 1000)

        val subject = X500Name("CN=$subjectCN, O=CC")
        val issuer = X500Name.getInstance(issuerCert.subjectX500Principal.encoded)
        val serialNumber = BigInteger(160, SecureRandom())

        val builder = JcaX509v3CertificateBuilder(
            issuer,
            serialNumber,
            notBefore,
            notAfter,
            subject,
            publicKey
        )

        val extUtils = org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils()
        builder.addExtension(Extension.basicConstraints, false, BasicConstraints(false))
        builder.addExtension(Extension.keyUsage, false, KeyUsage(KeyUsage.digitalSignature))
        builder.addExtension(Extension.subjectKeyIdentifier, false, extUtils.createSubjectKeyIdentifier(publicKey))
        builder.addExtension(Extension.authorityKeyIdentifier, false, extUtils.createAuthorityKeyIdentifier(issuerCert.publicKey))
        builder.addExtension(Extension.extendedKeyUsage, false, ExtendedKeyUsage(KeyPurposeId.id_kp_emailProtection))

        val signer = JcaContentSignerBuilder("SHA512withECDSA").setProvider("BC").build(issuerKey)

        return JcaX509CertificateConverter().setProvider("BC").getCertificate(builder.build(signer))
    }

    fun generateUserCertificate(
        subjectCN: String,
        issuerCert: X509Certificate,
        issuerKey: PrivateKey,
        validityDays: Int = 365
    ): Pair<PrivateKey, X509Certificate> {
        val userKeyPair = generateKeyPair()
        val cert = generateUserCertificate(
            subjectCN = subjectCN,
            issuerCert = issuerCert,
            issuerKey = issuerKey,
            publicKey = userKeyPair.public,
            validityDays = validityDays
        )
        return userKeyPair.private to cert
    }

    fun convertCertificateToPem(certificate: X509Certificate): String {
        val encoder = Base64.getMimeEncoder(64, "\n".toByteArray())
        val encoded = encoder.encodeToString(certificate.encoded)
        return "-----BEGIN CERTIFICATE-----\n$encoded\n-----END CERTIFICATE-----"
    }

    fun convertPemToCertificate(pem: String): X509Certificate {
        val base64 = extractBase64FromPem(pem, "CERTIFICATE")
        val bytes = Base64.getDecoder().decode(base64)
        val certFactory = CertificateFactory.getInstance("X.509", "BC")
        return certFactory.generateCertificate(bytes.inputStream()) as X509Certificate
    }

    fun convertPrivateKeyToPem(privateKey: PrivateKey): String {
        val base64 = Base64.getMimeEncoder(64, "\n".toByteArray())
            .encodeToString(privateKey.encoded)
        return "-----BEGIN PRIVATE KEY-----\n$base64\n-----END PRIVATE KEY-----"
    }

    fun convertPemToPrivateKey(pem: String): PrivateKey {
        val base64 = extractBase64FromPem(pem, "PRIVATE KEY")
        val bytes = Base64.getDecoder().decode(base64)
        val keySpec = PKCS8EncodedKeySpec(bytes)
        return KeyFactory.getInstance("EC", "BC").generatePrivate(keySpec)
    }

    private fun extractBase64FromPem(pem: String, type: String): String {
        val beginMarker = "-----BEGIN $type-----"
        val endMarker = "-----END $type-----"

        return pem
            .substringAfter(beginMarker)
            .substringBefore(endMarker)
            .replace("\\s".toRegex(), "")
    }

    fun sha256(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(data)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
