package org.ctc.api.service

import com.fasterxml.jackson.databind.ObjectMapper
import org.ctc.api.AbstractTest
import org.ctc.api.testutil.PhotoUtil
import org.ctc.shared.utils.CryptoUtils
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import java.awt.image.DataBufferByte
import java.security.cert.X509Certificate
import java.time.Instant
import java.util.UUID
import javax.imageio.ImageIO

@SpringBootTest(classes = [C2paService::class, CryptoService::class])
class C2paServiceTest : AbstractTest() {

    @Autowired
    lateinit var c2paService: C2paService

    @Autowired
    lateinit var cryptoService: CryptoService

    private val metadata = ObjectMapper().readTree("""{"witnesses": [{"witness_id": "w"}]}""")
    private val userId = UUID.randomUUID()
    private val sceneId = UUID.randomUUID()
    private lateinit var certificate: X509Certificate
    private lateinit var photo: ByteArray

    @BeforeEach
    fun setup() {
        photo = photo(cryptoService.getCaCertificatePem()) { cryptoService.issueUserCertificate(userId.toString(), it) }
    }

    private fun photo(rootPem: String, issue: (java.security.PublicKey) -> X509Certificate): ByteArray {
        val keys = CryptoUtils.generateKeyPair()
        certificate = issue(keys.public)
        return PhotoUtil.signedPhoto(
            "Test", rootPem, CryptoUtils.convertCertificateToPem(certificate), keys.private,
            sceneId, userId, lat = 51.9625101, lon = 7.6256302, timestamp = Instant.parse("2026-12-26T14:00:00.123Z")
        )
    }

    @Test
    fun `reads everything the app has signed`() {
        val report = c2paService.read(photo)!!
        assertTrue(c2paService.isTrustedUpload(report), "${report.problems}")
        assertEquals(sceneId.toString(), report.clientMetadata!!["scene_id"].asText())
        assertEquals(userId.toString(), report.clientMetadata!!["device_id"].asText())
        assertEquals(51.9625101, report.latitude)
        assertEquals(7.6256302, report.longitude)
        assertEquals("2026-12-26T14:00:00.123Z", report.timestamp)
        assertEquals(userId.toString(), report.signerName)
        assertEquals(certificate.serialNumber, report.signerSerial)
    }

    @Test
    fun `published photo has two linked manifests and the same picture`() {
        val signed = c2paService.addManifest(photo, metadata)!!
        val report = c2paService.read(signed)!!
        assertTrue(report.isTrusted, "${report.problems}")
        assertEquals(2, report.chain.size)
        assertEquals("w", report.serverMetadata!!["witnesses"][0]["witness_id"].asText())
        assertEquals(sceneId.toString(), report.clientMetadata!!["scene_id"].asText())
        assertEquals(userId.toString(), report.signerName)
        assertArrayEquals(pixels(photo), pixels(signed))
    }

    @Test
    fun `detects changes of both manifests and of the picture`() {
        val signed = c2paService.addManifest(photo, metadata)!!
        assertFalse(c2paService.read(replace(signed, "51.9625101", "52.9625101"))!!.isTrusted, "app manifest")
        assertFalse(c2paService.read(replace(signed, "witness_id", "witness_xx"))!!.isTrusted, "server manifest")
        assertFalse(c2paService.read(signed.copyOf().also { it[it.size - 40] = (it[it.size - 40] + 1).toByte() })!!.isTrusted, "picture")
    }

    @Test
    fun `refuses to sign what is not exactly one valid manifest of the app`() {
        assertNull(c2paService.addManifest(replace(photo, "51.9625101", "52.9625101"), metadata), "changed")
        assertNull(c2paService.addManifest(c2paService.addManifest(photo, metadata)!!, metadata), "signed twice")

        val (otherKey, otherRoot) = CryptoUtils.generateRootCA()
        val foreign = photo(CryptoUtils.convertCertificateToPem(otherRoot)) {
            CryptoUtils.generateUserCertificate(userId.toString(), otherRoot, otherKey, it)
        }
        assertNotNull(c2paService.read(foreign))
        assertNull(c2paService.addManifest(foreign, metadata), "foreign certificate")
    }

    private fun pixels(jpeg: ByteArray) = (ImageIO.read(jpeg.inputStream()).raster.dataBuffer as DataBufferByte).data

    private fun replace(data: ByteArray, old: String, new: String): ByteArray {
        val text = String(data, Charsets.ISO_8859_1)
        assertTrue(old in text)
        return text.replaceFirst(old, new).toByteArray(Charsets.ISO_8859_1)
    }
}
