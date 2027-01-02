package org.ctc.api.testutil

import org.ctc.c2pa.C2pa
import org.ctc.shared.c2pa.C2paManifest
import org.ctc.shared.time.CaptureTiming
import org.ctc.shared.utils.CryptoUtils
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.security.PrivateKey
import java.time.Instant
import java.util.UUID
import javax.imageio.ImageIO
import kotlin.random.Random

object PhotoUtil {
    fun signedPhoto(
        text: String,
        rootPem: String,
        certificatePem: String,
        privateKey: PrivateKey,
        sceneId: UUID,
        userId: UUID,
        lat: Double,
        lon: Double,
        timestamp: Instant,
        timing: CaptureTiming? = null
    ): ByteArray = C2pa(rootPem).sign(
        image = ByteArrayOutputStream().also { ImageIO.write(picture(text), "jpg", it) }.toByteArray(),
        manifest = C2paManifest.client(sceneId, userId, lat, lon, timestamp.toString(), timing),
        intent = C2pa.Intent.CREATE,
        certificatePem = certificatePem,
        keyPem = CryptoUtils.convertPrivateKeyToPem(privateKey)
    )

    private fun picture(text: String) = BufferedImage(1600, 1200, BufferedImage.TYPE_INT_RGB).apply {
        createGraphics().apply {
            color = Color.getHSBColor(Random.nextFloat(), 0.6f, 0.8f)
            fillRect(0, 0, width, height)
            color = Color.WHITE
            font = font.deriveFont(80f)
            drawString(text, 120, 600)
            dispose()
        }
    }
}
