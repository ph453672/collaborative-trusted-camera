package org.ctc.api

import org.ctc.shared.utils.CryptoUtils
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.TestMethodOrder
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.io.File
import java.security.KeyStore

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
@ActiveProfiles("test")
abstract class AbstractTest {

    companion object {
        private const val PASSWORD = "test"

        private val keystore: File by lazy {
            val (caKey, caCert) = CryptoUtils.generateRootCA()
            val (serverKey, serverCert) = CryptoUtils.generateUserCertificate("CC-Server", caCert, caKey)

            File.createTempFile("test-keystore-", ".p12").apply {
                deleteOnExit()
                val store = KeyStore.getInstance("PKCS12").apply { load(null, null) }
                store.setKeyEntry("cc-ca", caKey, PASSWORD.toCharArray(), arrayOf(caCert))
                store.setKeyEntry("cc-server", serverKey, PASSWORD.toCharArray(), arrayOf(serverCert, caCert))
                outputStream().use { store.store(it, PASSWORD.toCharArray()) }
            }
        }

        @JvmStatic
        @DynamicPropertySource
        fun keystoreProperties(registry: DynamicPropertyRegistry) {
            registry.add("KEYSTORE_PATH") { keystore.toURI().toString() }
            registry.add("KEYSTORE_PASSWORD") { PASSWORD }
        }
    }
}
