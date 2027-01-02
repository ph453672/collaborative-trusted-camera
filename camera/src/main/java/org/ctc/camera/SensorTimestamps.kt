package org.ctc.camera

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.ImageCapture
import org.ctc.shared.time.SensorClock

@OptIn(ExperimentalCamera2Interop::class)
class SensorTimestamps(private val cameraInfo: () -> CameraInfo?) : CameraCaptureSession.CaptureCallback() {
    @Volatile
    var exposureAt: Long? = null
        private set

    @Volatile
    var exposureMillis: Double? = null
        private set

    fun attachTo(builder: ImageCapture.Builder) {
        Camera2Interop.Extender(builder)
            .setSessionCaptureCallback(this)
            .setCaptureRequestOption(CaptureRequest.CONTROL_ENABLE_ZSL, false)
    }

    fun reset() {
        exposureAt = null
        exposureMillis = null
    }

    override fun onCaptureStarted(session: CameraCaptureSession, request: CaptureRequest, timestamp: Long, frame: Long) {
        if (request.isPhoto()) exposureAt = cameraInfo().toCaptureClock(timestamp)
    }

    override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
        if (!request.isPhoto()) return
        result.get(CaptureResult.SENSOR_TIMESTAMP)?.let { exposureAt = cameraInfo().toCaptureClock(it) }
        exposureMillis = result.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.let { it / 1e6 }
    }

    private fun CaptureRequest.isPhoto() =
        get(CaptureRequest.CONTROL_CAPTURE_INTENT) == CameraMetadata.CONTROL_CAPTURE_INTENT_STILL_CAPTURE
}

@OptIn(ExperimentalCamera2Interop::class)
internal fun CameraInfo?.toCaptureClock(timestamp: Long): Long? {
    val source = this?.let {
        Camera2CameraInfo.from(it).getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE)
    }
    val sinceBoot = SystemClock.elapsedRealtimeNanos()
    val awake = System.nanoTime()
    val age = if (source == CameraMetadata.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME) {
        SensorClock.ageNanos(timestamp, sinceBoot, awake)
    } else {
        SensorClock.ageNanos(timestamp, awake, sinceBoot)
    }
    return age?.let(CaptureClock::fromAge)
}
