package org.ctc.camera.fragments

import android.app.Application
import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExposureState
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.TorchState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.lifecycle.viewModelScope
import org.ctc.camera.BuildConfig
import org.ctc.camera.CameraSettings
import org.ctc.camera.CaptureClock
import org.ctc.camera.FramePicker
import org.ctc.camera.R
import org.ctc.camera.SensorTimestamps
import org.ctc.camera.ShutterLatencyStore
import org.ctc.camera.adapter.Media
import org.ctc.camera.writePhoto
import org.ctc.shared.time.CaptureTiming
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors

class CameraViewModel(private val app: Application) : AndroidViewModel(app) {
    val uiController = CameraUiController()

    private val _surfaceRequest = MutableStateFlow<SurfaceRequest?>(null)
    val surfaceRequest: StateFlow<SurfaceRequest?> = _surfaceRequest

    private val _startError = MutableStateFlow<String?>(null)
    val startError: StateFlow<String?> = _startError

    private val _exposureState = MutableStateFlow<ExposureState?>(null)
    val exposureState: StateFlow<ExposureState?> = _exposureState

    private val _flashMode = MutableStateFlow(ImageCapture.FLASH_MODE_OFF)
    val flashMode: StateFlow<Int> = _flashMode

    private val _hasFlash = MutableStateFlow(false)
    val hasFlash: StateFlow<Boolean> = _hasFlash

    private val _canSwitchLens = MutableStateFlow(false)
    val canSwitchLens: StateFlow<Boolean> = _canSwitchLens

    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var meteringPointFactory: SurfaceOrientedMeteringPointFactory? = null

    private val preview = Preview.Builder().build().apply {
        setSurfaceProvider { request ->
            _surfaceRequest.value = request
            meteringPointFactory = SurfaceOrientedMeteringPointFactory(
                request.resolution.width.toFloat(),
                request.resolution.height.toFloat()
            )
        }
    }

    private val saveExecutor = Executors.newSingleThreadExecutor()
    private val frameExecutor = Executors.newSingleThreadExecutor()
    private val framePicker by lazy { FramePicker(frameExecutor) { camera?.cameraInfo } }

    private val sensorTimestamps = SensorTimestamps { camera?.cameraInfo }
    private val imageCapture by lazy {
        ImageCapture.Builder().setJpegQuality(100).also(sensorTimestamps::attachTo).build()
    }
    private val shutterLatencies = mutableMapOf<Int, ShutterLatencyStore>()
    private val shutterLatency: ShutterLatencyStore
        get() = shutterLatencies.getOrPut(lensFacing) { ShutterLatencyStore(app, lensFacing) }

    val leadTimeMillis: Long
        get() = if (BuildConfig.CAPTURE_FROM_STREAM) STREAM_LEAD_MILLIS else shutterLatency.expectedMillis

    private val torchObserver = Observer<Int> { state ->
        _flashMode.value = if (state == TorchState.ON) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }

    suspend fun start(lifecycleOwner: LifecycleOwner) {
        try {
            val provider = cameraProvider ?: ProcessCameraProvider.awaitInstance(app).also { cameraProvider = it }
            val hasBack = provider.hasCamera(selector(CameraSelector.LENS_FACING_BACK))
            val hasFront = provider.hasCamera(selector(CameraSelector.LENS_FACING_FRONT))
            if (!hasBack && hasFront) lensFacing = CameraSelector.LENS_FACING_FRONT
            _canSwitchLens.value = hasBack && hasFront
            bind(provider, lifecycleOwner)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Camera not started", e)
            _startError.value = app.getString(R.string.camera_not_started, e.message)
        }
    }

    private fun selector(facing: Int) = CameraSelector.Builder().requireLensFacing(facing).build()

    private fun bind(provider: ProcessCameraProvider, lifecycleOwner: LifecycleOwner) {
        provider.unbindAll()
        val capture = if (BuildConfig.CAPTURE_FROM_STREAM) framePicker.useCase else imageCapture
        val bound = provider.bindToLifecycle(lifecycleOwner, selector(lensFacing), preview, capture)
        camera = bound
        _exposureState.value = bound.cameraInfo.exposureState
        _hasFlash.value = bound.cameraInfo.hasFlashUnit()
        if (BuildConfig.CAPTURE_FROM_STREAM) bound.cameraInfo.torchState.observe(lifecycleOwner, torchObserver)
    }

    suspend fun switchLensFacing(lifecycleOwner: LifecycleOwner) {
        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        start(lifecycleOwner)
    }

    fun setFlashMode(@ImageCapture.FlashMode mode: Int) {
        if (BuildConfig.CAPTURE_FROM_STREAM) {
            camera?.cameraControl?.enableTorch(mode == ImageCapture.FLASH_MODE_ON)
        } else {
            imageCapture.flashMode = mode
            _flashMode.value = mode
        }
    }

    fun zoomBy(factor: Float) {
        val zoom = camera?.cameraInfo?.zoomState?.value ?: return
        camera?.cameraControl?.setZoomRatio((zoom.zoomRatio * factor).coerceIn(zoom.minZoomRatio, zoom.maxZoomRatio))
    }

    fun setExposureCompensation(index: Int) {
        camera?.cameraControl?.setExposureCompensationIndex(index)
    }

    fun focusOn(point: Offset) {
        val action = FocusMeteringAction.Builder(meteringPointFactory?.createPoint(point.x, point.y) ?: return).build()
        if (camera?.cameraInfo?.isFocusMeteringSupported(action) == true) {
            camera?.cameraControl?.startFocusAndMetering(action)
        }
    }

    fun prepareCapture() {
        if (BuildConfig.CAPTURE_FROM_STREAM) framePicker.start()
    }

    fun cancelCapture() {
        if (BuildConfig.CAPTURE_FROM_STREAM) framePicker.stop()
    }

    fun captureImage(sceneId: UUID, targetTime: Long) {
        if (BuildConfig.CAPTURE_FROM_STREAM) pickFromStream(sceneId, targetTime) else takeSinglePhoto(sceneId)
    }

    private fun pickFromStream(sceneId: UUID, targetTime: Long) {
        val mirrored = lensFacing == CameraSelector.LENS_FACING_FRONT
        val request = framePicker.pick(targetTime) { frame ->
            Log.i(TAG, "Exposure ${frame.exposureAt - targetTime} ms after the trigger")
            saveExecutor.execute { save(frame, sceneId, targetTime, mirrored) }
        }
        viewModelScope.launch {
            delay(targetTime - CaptureClock.now() + PHOTO_TIMEOUT_MILLIS)
            if (framePicker.giveUp(request)) report(app.getString(R.string.no_photo_in_time))
        }
    }

    private fun save(frame: FramePicker.Frame, sceneId: UUID, targetTime: Long, mirrored: Boolean) {
        try {
            var settings: CameraSettings? = null
            val photo = frame.image.use { image ->
                writePhoto(app.cacheDir, image, mirrored, frame.exposureAt) {
                    framePicker.settingsOf(frame).also { settings = it }
                }
            }
            val timing = CaptureTiming(
                requestedAt = targetTime,
                exposureAt = frame.exposureAt.takeIf { frame.isMeasured },
                exposureMillis = settings?.exposureMillis,
                savedAt = if (frame.isMeasured) CaptureClock.now() else frame.exposureAt,
                expectedLatencyMillis = 0
            )
            val uri = copyToGallery(photo) ?: Uri.fromFile(photo)
            onPhotoSaved(Media(uri, date = timing.capturedAt, timing = timing, sceneId = sceneId, file = photo))
        } catch (e: Exception) {
            reportNotSaved(e)
        } catch (e: OutOfMemoryError) {
            reportNotSaved(e)
        }
    }

    private fun copyToGallery(photo: File): Uri? {
        val resolver = app.contentResolver
        var uri: Uri? = null
        return try {
            val target = resolver.insert(GALLERY, galleryEntry()) ?: throw IOException("No entry in the gallery")
            uri = target
            val output = resolver.openOutputStream(target) ?: throw IOException("Gallery not writable")
            output.use { photo.inputStream().use { input -> input.copyTo(it) } }
            target
        } catch (e: Exception) {
            Log.w(TAG, "Photo not copied to the gallery", e)
            uri?.let { runCatching { resolver.delete(it, null, null) } }
            null
        }
    }

    private fun galleryEntry() = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "${System.currentTimeMillis()}.jpg")
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/CC/")
    }

    private fun takeSinglePhoto(sceneId: UUID) {
        val metadata = ImageCapture.Metadata().apply {
            isReversedHorizontal = lensFacing == CameraSelector.LENS_FACING_FRONT
        }
        val output = ImageCapture.OutputFileOptions.Builder(app.contentResolver, GALLERY, galleryEntry())
            .setMetadata(metadata)
            .build()
        sensorTimestamps.reset()
        val latencyOfLens = shutterLatency
        val expectedLatency = latencyOfLens.expectedMillis
        val requestedAt = CaptureClock.now()
        imageCapture.takePicture(output, saveExecutor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                val timing = CaptureTiming.of(
                    requestedAt = requestedAt,
                    exposureAt = sensorTimestamps.exposureAt,
                    exposureMillis = sensorTimestamps.exposureMillis,
                    savedAt = CaptureClock.now(),
                    expectedLatencyMillis = expectedLatency
                )
                Log.i(TAG, "Exposure ${sensorTimestamps.exposureAt?.minus(requestedAt)} ms after the trigger")
                latencyOfLens.add(timing.latencyMillis)
                result.savedUri?.let { uri ->
                    onPhotoSaved(Media(uri, date = timing.capturedAt, timing = timing, sceneId = sceneId))
                }
            }

            override fun onError(exception: ImageCaptureException) = reportNotSaved(exception)
        })
    }

    private fun onPhotoSaved(media: Media) {
        uiController.onImageCaptured?.invoke(media)
    }

    private fun reportNotSaved(error: Throwable) {
        Log.e(TAG, "Photo not saved", error)
        report(app.getString(R.string.photo_not_saved, error.message))
    }

    private fun report(problem: String) {
        uiController.onProblem?.invoke(problem)
    }

    override fun onCleared() {
        if (!BuildConfig.CAPTURE_FROM_STREAM) return
        framePicker.stop()
        frameExecutor.execute(saveExecutor::shutdown)
        frameExecutor.shutdown()
    }

    private companion object {
        const val TAG = "Camera"
        const val STREAM_LEAD_MILLIS = 300L
        const val PHOTO_TIMEOUT_MILLIS = 4_000L
        val GALLERY: Uri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    }
}
