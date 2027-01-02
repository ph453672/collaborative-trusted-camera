package org.ctc.app

import android.Manifest
import android.util.Log
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.ctc.camera.CaptureClock
import org.ctc.camera.SensorTimestamps
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class SensorTimestampsTest {
    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun exposureIsBetweenRequestAndSaving() {
        var camera: Camera? = null
        val timestamps = SensorTimestamps { camera?.cameraInfo }
        val imageCapture = ImageCapture.Builder().also(timestamps::attachTo).build()
        val provider = runBlocking { ProcessCameraProvider.awaitInstance(context) }
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        instrumentation.runOnMainSync {
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
            val selector = if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                CameraSelector.DEFAULT_BACK_CAMERA
            } else {
                CameraSelector.DEFAULT_FRONT_CAMERA
            }
            camera = provider.bindToLifecycle(owner, selector, imageCapture)
        }

        repeat(3) { round ->
            timestamps.reset()
            val requestedAt = CaptureClock.now()
            takePicture(imageCapture).get(60, TimeUnit.SECONDS)
            val savedAt = CaptureClock.now()

            val exposureAt = timestamps.exposureAt
            Log.i("SensorTimestampsTest", "$round: exposure +${exposureAt?.minus(requestedAt)} ms, saved +${savedAt - requestedAt} ms")
            assumeTrue("This camera has no usable clock (SensorClock)", exposureAt != null)
            assertTrue("$exposureAt not in $requestedAt..$savedAt", exposureAt!! in requestedAt..savedAt)
        }
        instrumentation.runOnMainSync { owner.lifecycle.currentState = Lifecycle.State.DESTROYED }
    }

    private fun takePicture(imageCapture: ImageCapture) = CompletableFuture<Unit>().also { done ->
        val options = ImageCapture.OutputFileOptions.Builder(File(context.cacheDir, "sensor.jpg")).build()
        imageCapture.takePicture(options, Runnable::run, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(results: ImageCapture.OutputFileResults) { done.complete(Unit) }
            override fun onError(exception: ImageCaptureException) { done.completeExceptionally(exception) }
        })
    }
}
