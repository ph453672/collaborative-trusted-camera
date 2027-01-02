package org.ctc.api.service

import org.ctc.shared.packets.EncryptedPayload
import org.ctc.shared.utils.CryptoUtils.convertCertificateToPem
import org.ctc.shared.utils.CryptoUtils.decompressPublicKey
import org.ctc.shared.utils.CryptoUtils.generateUserCertificate
import jakarta.annotation.PostConstruct
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.io.Resource
import org.springframework.stereotype.Service
import java.security.*
import java.security.cert.X509Certificate
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@Service
class CryptoService {

    @Value("\${app.crypto.keystore.path}")
    private lateinit var keystore: Resource

    @Value("\${app.crypto.keystore.password}")
    private lateinit var keystorePassword: String

    @Value("\${app.crypto.keystore.serverAlias}")
    private lateinit var serverCertAlias: String

    @Value("\${app.crypto.keystore.caAlias}")
    private lateinit var caCertAlias: String

    lateinit var serverPrivateKey: PrivateKey
    lateinit var serverPublicKey: PublicKey
    lateinit var serverCertificate: X509Certificate

    lateinit var caPrivateKey: PrivateKey
    lateinit var caPublicKey: PublicKey
    lateinit var caCertificate: X509Certificate

    @PostConstruct
    fun loadKeyStore() {
        val keyStore = KeyStore.getInstance("PKCS12")
        keystore.inputStream.use { keyStore.load(it, keystorePassword.toCharArray()) }

        val serverKey = keyStore.getKey(serverCertAlias, keystorePassword.toCharArray())
            ?: throw IllegalStateException("No key with alias '$serverCertAlias' found")
        if (serverKey !is PrivateKey) {
            throw IllegalStateException("Key with alias '$serverCertAlias' is not a private key")
        }
        val serverCert = keyStore.getCertificate(serverCertAlias) as? X509Certificate
            ?: throw IllegalStateException("Certificate not found for alias '$serverCertAlias'")

        serverPrivateKey = serverKey
        serverPublicKey = serverCert.publicKey
        serverCertificate = serverCert

        val caKey = keyStore.getKey(caCertAlias, keystorePassword.toCharArray())
            ?: throw IllegalStateException("No key with alias '$caCertAlias' found")
        if (caKey !is PrivateKey) {
            throw IllegalStateException("Key with alias '$caCertAlias' is not a private key")
        }
        val caCert = keyStore.getCertificate(caCertAlias) as? X509Certificate
            ?: throw IllegalStateException("Certificate not found for alias '$caCertAlias'")

        caPrivateKey = caKey
        caPublicKey = caCert.publicKey
        caCertificate = caCert
    }

    fun getCaCertificatePem(): String {
        return convertCertificateToPem(caCertificate)
    }

    fun verifySignature(publicKey: PublicKey, data: ByteArray, signature: ByteArray): Boolean {
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(publicKey)
        verifier.update(data)
        return verifier.verify(signature)
    }

    fun issueUserCertificate(
        subjectCN: String,
        userPublicKey: PublicKey,
        validityDays: Int = 365
    ): X509Certificate {
        val cert = generateUserCertificate(
            subjectCN = subjectCN,
            issuerCert = caCertificate,
            issuerKey = caPrivateKey,
            validityDays = validityDays,
            publicKey = userPublicKey
        )

        return cert
    }

    fun decrypt(encrypted: EncryptedPayload): ByteArray {
        val clientPublicKey = decompressPublicKey(encrypted.ephemeralPublicKey)

        val keyAgreement = KeyAgreement.getInstance("ECDH")
        keyAgreement.init(caPrivateKey)
        keyAgreement.doPhase(clientPublicKey, true)
        val sharedSecret = keyAgreement.generateSecret()

        val aesKey = MessageDigest.getInstance("SHA-256").digest(sharedSecret).copyOf(16)
        val secretKey = SecretKeySpec(aesKey, "AES")

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val gcmSpec = GCMParameterSpec(128, encrypted.iv)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, gcmSpec)

        return cipher.doFinal(encrypted.ciphertext)
    }
}