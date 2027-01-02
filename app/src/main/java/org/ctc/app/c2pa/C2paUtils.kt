package org.ctc.app.c2pa

import org.ctc.shared.c2pa.C2paManifest
import org.ctc.shared.c2pa.C2paReport
import android.util.Log
import com.fasterxml.jackson.core.JsonProcessingException
import org.ctc.app.conf.CryptoConfig.CA_CERT
import org.ctc.app.conf.JsonMapper
import org.ctc.app.crypto.CryptoManager
import org.ctc.app.scene.SceneData
import org.ctc.app.scene.SceneManager
import org.ctc.shared.score.ImageMetadata
import org.ctc.shared.score.SceneScoreData
import org.ctc.shared.time.CaptureTiming
import org.contentauth.c2pa.Builder
import org.contentauth.c2pa.BuilderIntent
import org.contentauth.c2pa.C2PAContext
import org.contentauth.c2pa.C2PASettings
import org.contentauth.c2pa.DigitalSourceType
import org.contentauth.c2pa.FileStream
import org.contentauth.c2pa.KeyStoreSigner
import org.contentauth.c2pa.Reader
import org.contentauth.c2pa.SigningAlgorithm
import java.io.File
import java.util.UUID

object C2paUtils {
    private const val TAG = "C2PA"
    private const val JPEG = "image/jpeg"

    fun addContentCredentials(
        photo: File,
        certificatePem: String,
        latitude: Double?,
        longitude: Double?,
        timestamp: String,
        sceneId: UUID,
        deviceId: UUID,
        rootPem: String = CA_CERT,
        timing: CaptureTiming? = null
    ): File? {
        val signed = File(photo.parentFile, "signed_${photo.name}")
        return try {
            KeyStoreSigner.createSigner(SigningAlgorithm.ES256, certificatePem, CryptoManager.KEY_ALIAS).use { signer ->
                context(rootPem).use { context ->
                    Builder.fromContext(context)
                        .withDefinition(C2paManifest.client(sceneId, deviceId, latitude, longitude, timestamp, timing))
                        .setIntent(BuilderIntent.Create(DigitalSourceType.DIGITAL_CAPTURE))
                        .use { builder ->
                            FileStream(photo, FileStream.Mode.READ, false).use { source ->
                                FileStream(signed, FileStream.Mode.WRITE, true).use { destination ->
                                    builder.sign(JPEG, source, destination, signer)
                                }
                            }
                        }
                }
            }
            signed
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sign photo", e)
            signed.delete()
            null
        }
    }

    fun read(file: File, rootPem: String = CA_CERT): C2paReport? = try {
        context(rootPem).use { context ->
            FileStream(file, FileStream.Mode.READ, false).use { stream ->
                Reader.fromContext(context).withStream(JPEG, stream).use { C2paReport(it.json()) }
            }
        }
    } catch (e: Exception) {
        Log.w(TAG, "Failed to read manifest of ${file.name}: ${e.message}")
        null
    }

    fun C2paReport.serverCustomMetadata(): ServerCustomMetadata? = try {
        serverMetadata?.let { JsonMapper.mapper.treeToValue(it, ServerCustomMetadata::class.java) }
    } catch (e: JsonProcessingException) {
        Log.w(TAG, "Unknown format of the server metadata: ${e.message}")
        null
    }

    fun toSceneScoreData(scene: SceneData, sceneManager: SceneManager): SceneScoreData {
        val images = scene.images.sorted().mapNotNull { hash ->
            sceneManager.getImageFile(scene.id, hash).takeIf { it.exists() }?.let(::toImageMetadata)
        }
        return SceneScoreData(images = images)
    }

    private fun toImageMetadata(file: File): ImageMetadata {
        val metadata = read(file)?.takeIf { it.isTrusted }?.serverCustomMetadata()
        return ImageMetadata(
            imageDeltaTime = metadata?.capture_time?.scene_image_delta_ms,
            witnessCount = metadata?.witness_count,
            syncRttMs = metadata?.synchronisation?.delay_ms
        )
    }

    private fun context(rootPem: String): C2PAContext =
        C2PASettings.create().use { settings ->
            settings.updateFromString(C2paManifest.settings(rootPem), "json")
            C2PAContext.fromSettings(settings)
        }
}
