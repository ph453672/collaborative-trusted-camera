package org.ctc.app

import android.graphics.Bitmap
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.ctc.app.c2pa.C2paUtils
import org.ctc.app.crypto.CryptoManager
import org.ctc.shared.utils.CryptoUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class C2paUtilsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun signsWithKeyOfSecureHardware() {
        val keys = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").run {
            initialize(
                KeyGenParameterSpec.Builder(CryptoManager.KEY_ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build()
            )
            generateKeyPair()
        }
        val (rootKey, root) = CryptoUtils.generateRootCA()
        val rootPem = CryptoUtils.convertCertificateToPem(root)
        val certificate = CryptoUtils.generateUserCertificate("user", root, rootKey, keys.public)

        val photo = File(context.cacheDir, "input.jpg")
        photo.outputStream().use {
            Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it)
        }
        val sceneId = UUID.randomUUID()
        val signed = C2paUtils.addContentCredentials(
            photo, CryptoUtils.convertCertificateToPem(certificate), 51.9625101, 7.6256302,
            "2026-12-26T14:00:00.123Z", sceneId, UUID.randomUUID(), rootPem
        )!!

        val report = C2paUtils.read(signed, rootPem)!!
        assertTrue(report.problems.toString(), report.isTrusted)
        assertEquals(1, report.chain.size)
        assertEquals(sceneId.toString(), report.clientMetadata!!["scene_id"].asText())
        assertEquals(51.9625101, report.latitude!!, 0.0)

        val changed = String(signed.readBytes(), Charsets.ISO_8859_1).replaceFirst("51.9625101", "52.9625101")
        signed.writeBytes(changed.toByteArray(Charsets.ISO_8859_1))
        assertFalse(C2paUtils.read(signed, rootPem)!!.isTrusted)
    }
}
