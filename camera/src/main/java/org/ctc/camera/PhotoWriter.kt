package org.ctc.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.camera2.CaptureResult
import android.media.ExifInterface
import android.os.Build
import androidx.camera.core.ImageProxy
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class CameraSettings(val exposureNanos: Long?, val iso: Int?, val aperture: Float?, val focalLength: Float?) {
    val exposureMillis: Double? get() = exposureNanos?.let { it / 1e6 }

    companion object {
        fun of(result: CaptureResult): CameraSettings {
            val boost = result.get(CaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) ?: 100
            return CameraSettings(
                exposureNanos = result.get(CaptureResult.SENSOR_EXPOSURE_TIME),
                iso = result.get(CaptureResult.SENSOR_SENSITIVITY)?.let { it * boost / 100 },
                aperture = result.get(CaptureResult.LENS_APERTURE),
                focalLength = result.get(CaptureResult.LENS_FOCAL_LENGTH)
            )
        }
    }
}

internal fun writePhoto(
    directory: File,
    image: ImageProxy,
    mirrored: Boolean,
    capturedAt: Long,
    settings: () -> CameraSettings?
): File {
    val matrix = Matrix().apply {
        postRotate(image.imageInfo.rotationDegrees.toFloat())
        if (mirrored) postScale(-1f, 1f)
    }
    val raw = image.toBitmap()
    val bitmap = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    val file = File.createTempFile("photo_", ".jpg", directory)
    try {
        val written = file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        if (!written) throw IOException("The JPEG could not be written")
        addExif(file, capturedAt, settings())
        return file
    } catch (e: Exception) {
        file.delete()
        throw e
    }
}

private fun addExif(file: File, capturedAt: Long, settings: CameraSettings?) {
    val time = Instant.ofEpochMilli(capturedAt).atZone(ZoneId.systemDefault())
    val date = time.format(DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.ROOT))
    val offset = time.format(DateTimeFormatter.ofPattern("xxx", Locale.ROOT))
    ExifInterface(file).apply {
        setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER)
        setAttribute(ExifInterface.TAG_MODEL, Build.MODEL)
        setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
        setAttribute(ExifInterface.TAG_DATETIME, date)
        setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, date)
        setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, offset)
        setAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, "%03d".format(Locale.ROOT, time.nano / 1_000_000))
        settings?.exposureNanos?.let { setAttribute(ExifInterface.TAG_EXPOSURE_TIME, (it / 1e9).toString()) }
        settings?.iso?.let { setAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS, it.toString()) }
        settings?.aperture?.let { setAttribute(ExifInterface.TAG_F_NUMBER, it.toString()) }
        settings?.focalLength?.let { setAttribute(ExifInterface.TAG_FOCAL_LENGTH, "${(it * 1000).toInt()}/1000") }
        saveAttributes()
    }
}

private const val JPEG_QUALITY = 95
