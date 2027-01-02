package org.ctc.app.camera

import org.ctc.camera.CameraActivity
import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.work.Configuration
import androidx.work.WorkManager
import org.ctc.app.api.AggregatorApi
import org.ctc.app.api.CoordinatorApi
import org.ctc.app.api
import org.ctc.app.auth.AuthManager
import org.ctc.app.auth.Principal
import org.ctc.camera.adapter.Media
import org.ctc.camera.fragments.CameraUiController
import org.ctc.app.context
import org.ctc.app.crash.CrashReporter
import org.ctc.app.crypto.CryptoManager
import org.ctc.app.json
import org.ctc.app.location.LocationManager
import org.ctc.app.scene.SceneManager
import org.ctc.app.waitUntil
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
class CameraManagerTest {
    private val server = MockWebServer()
    private val scene = UUID.randomUUID()
    private val scenes = CopyOnWriteArrayList<UUID>()
    private var position: Pair<Double, Double>? = 52.1 to 7.5
    private var certificate: String? = "certificate"
    private var signed: (File) -> File? = { photo -> File(photo.parentFile, "signed_${photo.name}").apply { writeText("signed") } }

    private val manager = CameraManager(
        context,
        server.api<CoordinatorApi>(),
        server.api<AggregatorApi>(),
        mock(SceneManager::class.java) { call ->
            if (call.method.name == "addSceneId") scenes += call.arguments[0] as UUID
            null
        },
        mock(LocationManager::class.java) { call -> if (call.method.name == "getLocation") position else null },
        mock(AuthManager::class.java) { call -> if (call.method.name == "getCurrentUser") Principal(UUID.randomUUID()) else null },
        mock(CryptoManager::class.java) { call -> if (call.method.name == "getCertificatePem") certificate else Unit },
        { photo, _ -> signed(photo) }
    )
    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val controller = CameraUiController()
    private var closed = 0

    @Before
    fun openCamera() {
        runCatching { WorkManager.initialize(context, Configuration.Builder().build()) }
        manager.openCamera { closed++ }
        CameraActivity.onCameraAvailable!!(activity, controller)
    }

    @After
    fun stop() = server.shutdown()

    private fun photo() = File.createTempFile("photo_", ".jpg", context.cacheDir).apply { writeText("photo") }

    private fun capture(file: File = photo()) = file.also {
        controller.onImageCaptured!!(Media(Uri.EMPTY, date = 1_000, sceneId = scene, file = it))
    }

    private fun closeCamera() = CameraActivity.onClose!!(activity)

    private fun dialog(): String {
        waitUntil {
            ShadowLooper.idleMainLooper()
            ShadowAlertDialog.getLatestAlertDialog() != null
        }
        return shadowOf(ShadowAlertDialog.getLatestAlertDialog()).let { "${it.title}: ${it.message}" }
    }

    private fun toast(): String {
        waitUntil {
            ShadowLooper.idleMainLooper()
            ShadowToast.getTextOfLatestToast() != null
        }
        return ShadowToast.getTextOfLatestToast()
    }

    private fun leftovers() = context.cacheDir.listFiles()!!.filter { "photo_" in it.name }

    @Test
    fun `an accepted photo joins the scene log and leaves no files behind`() {
        server.enqueue(json("""{"accepted":true}"""))
        capture()
        waitUntil { scenes.isNotEmpty() }
        assertEquals(listOf(scene), scenes)
        waitUntil { leftovers().isEmpty() }
    }

    @Test
    fun `a rejected photo is explained and not in the scene log`() {
        server.enqueue(json("""{"message":"The upload window of this scene is closed."}""", 410))
        capture()
        assertEquals("Upload failed: The upload window of this scene is closed.", dialog())
        assertTrue(scenes.isEmpty())
        waitUntil { leftovers().isEmpty() }
    }

    @Test
    fun `everything that is missing is named`() {
        position = null
        capture()
        assertTrue(dialog().startsWith("No location"))

        position = 52.1 to 7.5
        certificate = null
        ShadowAlertDialog.reset()
        capture()
        assertTrue(dialog().startsWith("Not registered"))

        certificate = "certificate"
        signed = { null }
        ShadowAlertDialog.reset()
        capture()
        assertEquals("Error: Could not sign the photo.", dialog())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `an unexpected error becomes a report instead of a crash`() {
        signed = { throw IllegalStateException("broken library") }
        capture()
        assertTrue(dialog().contains("broken library"))
        waitUntil { CrashReporter.reports(context).any { "broken library" in it.readText() } }
    }

    @Test
    fun `an upload goes on after the camera was closed and still reports problems`() {
        server.enqueue(json("""{"message":"Too late"}""", 410))
        signed = { photo ->
            closeCamera()
            photo.copyTo(File(photo.parentFile, "signed_${photo.name}"))
        }
        capture()
        assertEquals("Upload failed: Too late", toast())
    }

    @Test
    fun `a trigger reaches the open camera only`() {
        val countdowns = CopyOnWriteArrayList<UUID>()
        controller.onStartCountdown = { _, id -> countdowns += id }
        assertTrue(manager.hasController())
        manager.triggerCountdown(1_000, scene)
        ShadowLooper.idleMainLooper()
        assertEquals(listOf(scene), countdowns)

        closeCamera()
        assertEquals(1, closed)
        assertFalse(manager.hasController())
        manager.triggerCountdown(2_000, scene)
        ShadowLooper.idleMainLooper()
        assertEquals(1, countdowns.size)
    }

    @Test
    fun `the late end of an old camera does not switch off the new one`() {
        val closeOld: (Context) -> Unit = CameraActivity.onClose!!
        val next = Robolectric.buildActivity(Activity::class.java).setup().get()
        manager.openCamera { }
        CameraActivity.onCameraAvailable!!(next, CameraUiController())
        closeOld(activity)
        assertTrue(manager.hasController())
    }

    @Test
    fun `the button explains why nothing happens, but not during a countdown`() {
        server.enqueue(json("""{"message":"A capture is already running"}""", 409))
        controller.requestCapture()
        waitUntil { server.requestCount == 1 }
        server.enqueue(json("""{"message":"No phone is synchronized"}""", 503))
        controller.requestCapture()
        assertEquals("Capture not possible: No phone is synchronized", dialog())

        ShadowAlertDialog.reset()
        server.enqueue(MockResponse().setResponseCode(204))
        controller.requestCapture()
        waitUntil { server.requestCount == 3 }
        ShadowLooper.idleMainLooper()
        assertEquals(null, ShadowAlertDialog.getLatestAlertDialog())
    }
}
