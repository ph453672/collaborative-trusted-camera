package org.ctc.api.service

import org.ctc.api.AbstractTest
import org.ctc.shared.utils.CryptoUtils.encodePrivateKeyToBase64
import org.ctc.shared.utils.CryptoUtils.encodePublicKeyToBase64
import org.ctc.shared.utils.CryptoUtils.generateKeyPair
import org.ctc.shared.utils.CryptoUtils.generateRootCA
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Disabled
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.SpringBootTest
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import kotlin.test.Test

@SpringBootTest(
    classes = [CryptoService::class ]
)
class CryptoServiceTest : AbstractTest() {
    @Value("\${app.crypto.keystore.password}")
    private lateinit var keystorePassword: String
    @Value("\${app.crypto.keystore.caAlias}")
    private lateinit var caAlias: String
    @Autowired
    private lateinit var cryptoService: CryptoService

    @Test
    @Disabled
    fun `should create keystore with root CA`() {
        val (privateKey, certificate) = generateRootCA()

        val keyStore = KeyStore.getInstance("PKCS12")
        keyStore.load(null, null)

        keyStore.setKeyEntry(
            caAlias,
            privateKey,
            keystorePassword.toCharArray(),
            arrayOf(certificate)
        )

        val keystoreFile = File("src/test/resources/keystore.p12")
        FileOutputStream(keystoreFile).use { keyStore.store(it, keystorePassword.toCharArray()) }

        println("Keystore written to: ${keystoreFile.absolutePath}")
        assertTrue(keystoreFile.exists())
    }

    @Test
    fun `should print public and private key in base64`() {
        val publicKeyBase64 = encodePublicKeyToBase64(cryptoService.serverPublicKey)
        val privateKeyBase64 = encodePrivateKeyToBase64(cryptoService.serverPrivateKey)

        println("Public Key (Base64): $publicKeyBase64")
        println("Private Key (Base64): $privateKeyBase64")

        assert(publicKeyBase64.isNotBlank()) { "Public key should not be blank" }
        assert(privateKeyBase64.isNotBlank()) { "Private key should not be blank" }
    }

    @Test
    fun `should issue user certificate signed by CA`() {
        val keyPair = generateKeyPair()

        val userCert = cryptoService.issueUserCertificate(
            subjectCN = "CC-Server",
            userPublicKey = keyPair.public,
            validityDays = 365
        )

        userCert.verify(cryptoService.caPublicKey)
        assert(userCert.subjectX500Principal.name.contains("CC-Server"))
    }
}
