package org.ctc.camera

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.util.Log
import android.util.Range
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import org.ctc.shared.time.ClosestFrame
import java.util.concurrent.Executor

@OptIn(ExperimentalCamera2Interop::class)
class FramePicker(private val executor: Executor, private val cameraInfo: () -> CameraInfo?) {
    class Frame(val image: ImageProxy, val exposureAt: Long, val isMeasured: Boolean)

    class Request internal constructor(targetTime: Long, internal val onPicked: (Frame) -> Unit) {
        internal val choice = ClosestFrame<Frame>(targetTime, MAX_DEVIATION_MS) { it.image.close() }
    }

    private var request: Request? = null
    private var lastTimestamp = 0L

    private val settings = object : LinkedHashMap<Long, CameraSettings>() {
        override fun removeEldestEntry(eldest: Map.Entry<Long, CameraSettings>) = size > 60
    }

    private val results = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            val timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP) ?: return
            synchronized(settings) { settings[timestamp] = CameraSettings.of(result) }
        }
    }

    val useCase: ImageAnalysis = ImageAnalysis.Builder()
        .setResolutionSelector(
            ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                .build()
        )
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_BLOCK_PRODUCER)
        .setImageQueueDepth(4)
        .also {
            Camera2Interop.Extender(it)
                .setSessionCaptureCallback(results)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(FRAMES_PER_SECOND, FRAMES_PER_SECOND))
        }
        .build()

    fun settingsOf(frame: Frame): CameraSettings? = synchronized(settings) { settings[frame.image.imageInfo.timestamp] }

    fun start() = useCase.setAnalyzer(executor, ::analyze)

    fun stop() {
        useCase.clearAnalyzer()
        synchronized(this) { drop() }
    }

    private fun drop() {
        request?.choice?.clear()
        request = null
    }

    @Synchronized
    fun pick(targetTime: Long, onPicked: (Frame) -> Unit): Request {
        drop()
        return Request(targetTime, onPicked).also { request = it }
    }

    fun giveUp(request: Request): Boolean {
        synchronized(this) {
            if (this.request !== request) return false
            drop()
        }
        useCase.clearAnalyzer()
        return true
    }

    private fun analyze(image: ImageProxy) {
        val picked = synchronized(this) {
            val interval = (image.imageInfo.timestamp - lastTimestamp) / 1e6
            lastTimestamp = image.imageInfo.timestamp
            val request = request ?: return image.close()
            val measured = cameraInfo().toCaptureClock(image.imageInfo.timestamp)
            val frame = Frame(image, measured ?: CaptureClock.now(), isMeasured = measured != null)
            val chosen = request.choice.offer(frame, frame.exposureAt) ?: return
            this.request = null
            Log.i(TAG, "Frames ${"%.1f".format(interval)} ms apart, ${Size(image.width, image.height)}, picked the ${if (chosen === frame) "next" else "previous"} one")
            request to chosen
        }
        useCase.clearAnalyzer()
        val (request, frame) = picked
        request.onPicked(frame)
    }

    private companion object {
        const val TAG = "Camera"
        const val FRAMES_PER_SECOND = 30
        const val MAX_DEVIATION_MS = 2_000L
    }
}
