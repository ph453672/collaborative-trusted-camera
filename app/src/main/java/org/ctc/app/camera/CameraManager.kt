package org.ctc.app.camera

import org.ctc.camera.CameraActivity
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import org.ctc.app.api.AggregatorApi
import org.ctc.app.api.CoordinatorApi
import org.ctc.app.auth.AuthManager
import org.ctc.app.c2pa.C2paUtils.addContentCredentials
import org.ctc.camera.adapter.Media
import org.ctc.camera.fragments.CameraUiController
import org.ctc.app.conf.problem
import org.ctc.app.crash.CrashReporter
import org.ctc.app.crypto.CryptoManager
import org.ctc.app.location.LocationManager
import org.ctc.app.scene.SceneManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

class SignatureData(
    val certificatePem: String,
    val latitude: Double,
    val longitude: Double,
    val media: Media,
    val sceneId: UUID,
    val deviceId: UUID
)

private fun signWithSecureHardware(photo: File, data: SignatureData): File? = addContentCredentials(
    photo = photo,
    certificatePem = data.certificatePem,
    latitude = data.latitude,
    longitude = data.longitude,
    timestamp = Instant.ofEpochMilli(data.media.date).toString(),
    sceneId = data.sceneId,
    deviceId = data.deviceId,
    timing = data.media.timing
)

class CameraManager(
    private val appContext: Context,
    private val triggerApi: CoordinatorApi,
    imageApi: AggregatorApi,
    private val sceneManager: SceneManager,
    private val locationManager: LocationManager,
    private val authManager: AuthManager,
    private val cryptoManager: CryptoManager,
    private val sign: (photo: File, SignatureData) -> File? = ::signWithSecureHardware
) {
    @Volatile
    private var cameraController: CameraUiController? = null
    private var uiContext: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val uploader = PhotoUploader(imageApi)

    fun openCamera(onCameraClosed: () -> Unit) {
        CameraActivity.onClose = { context ->
            if (uiContext === context) {
                uiContext = null
                cameraController = null
            }
            onCameraClosed()
        }
        CameraActivity.onCameraAvailable = { context, controller ->
            uiContext = context
            cameraController = controller
            controller.onRequestCapture = { requestCapture() }
            controller.onImageCaptured = { media -> scope.launch(Dispatchers.IO) { upload(media) } }
            controller.onProblem = { message -> showInfo("No photo", message) }
        }
        appContext.startActivity(
            Intent(appContext, CameraActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun triggerCountdown(time: Long, sceneId: UUID) {
        scope.launch { cameraController?.startCountdown(time, sceneId) }
    }

    fun hasController(): Boolean = cameraController != null

    private fun requestCapture() {
        scope.launch(Dispatchers.IO) {
            try {
                val call = triggerApi.triggerPhoto().apply { timeout().timeout(TRIGGER_TIMEOUT_SECONDS, TimeUnit.SECONDS) }
                val response = call.execute()
                if (!response.isSuccessful && response.code() != HTTP_CONFLICT) {
                    showInfo("Capture not possible", response.problem())
                }
            } catch (e: IOException) {
                showInfo("Network error", "Trigger failed: ${e.localizedMessage}")
            } catch (e: Exception) {
                CrashReporter.report(appContext, e)
                showInfo("Error", "Trigger failed: ${e.localizedMessage}")
            }
        }
    }

    private suspend fun upload(media: Media) {
        try {
            val file = media.file ?: copyToTempFile(media.uri)
            try {
                signAndUpload(media, file)
            } finally {
                file.delete()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: UploadException) {
            showInfo(e.title, e.message)
        } catch (e: Exception) {
            CrashReporter.report(appContext, e)
            showInfo("Error", "The photo could not be uploaded: ${e.localizedMessage}")
        }
    }

    private class UploadException(val title: String, override val message: String) : Exception(message)

    private fun copyToTempFile(uri: Uri): File {
        val file = File.createTempFile("upload_", ".jpg", appContext.cacheDir)
        val input = appContext.contentResolver.openInputStream(uri) ?: throw IOException("Could not read the photo")
        input.use { source -> file.outputStream().use { source.copyTo(it) } }
        return file
    }

    private suspend fun signAndUpload(media: Media, file: File) {
        val sceneId = checkNotNull(media.sceneId) { "Photo without a scene" }
        val (latitude, longitude) = locationManager.getLocation(LOCATION_TIMEOUT_MS)
            ?: throw UploadException("No location", "The server does not accept photos without a location. Is GPS turned on?")
        val (certificate, deviceId) = registration()

        val signedFile = sign(file, SignatureData(certificate, latitude, longitude, media, sceneId, deviceId))
            ?: throw UploadException("Error", "Could not sign the photo.")

        try {
            uploader.upload(sceneId, signedFile)?.let { throw UploadException("Upload failed", it) }
            sceneManager.addSceneId(sceneId)
        } finally {
            signedFile.delete()
        }
    }

    private suspend fun registration(): Pair<String, UUID> {
        val problem = try {
            cryptoManager.ensureKeyRegistered()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Key not registered", e)
            e.localizedMessage
        }
        val certificate = cryptoManager.certificatePem
        val deviceId = authManager.getCurrentUser()?.userId
        if (certificate == null || deviceId == null) {
            throw UploadException("Not registered", "This device is not registered with the server yet. ${problem.orEmpty()}".trim())
        }
        return certificate to deviceId
    }

    private fun showInfo(title: String, message: String) {
        scope.launch {
            val activity = (uiContext as? Activity)?.takeUnless { it.isFinishing || it.isDestroyed }
            if (activity == null) {
                Toast.makeText(appContext, "$title: $message", Toast.LENGTH_LONG).show()
                return@launch
            }
            AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
    }

    private companion object {
        const val TAG = "CameraManager"
        const val LOCATION_TIMEOUT_MS = 20_000L
        const val TRIGGER_TIMEOUT_SECONDS = 10L
    }
}
