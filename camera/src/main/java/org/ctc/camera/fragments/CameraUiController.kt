package org.ctc.camera.fragments

import org.ctc.camera.adapter.Media
import java.util.UUID

class CameraUiController {
    var onStartCountdown: ((time: Long, sceneId: UUID) -> Unit)? = null
    var onRequestCapture: (() -> Unit)? = null
    var onImageCaptured: ((Media) -> Unit)? = null
    var onProblem: ((String) -> Unit)? = null

    fun startCountdown(time: Long, sceneId: UUID) {
        onStartCountdown?.invoke(time, sceneId)
    }

    fun requestCapture() {
        onRequestCapture?.invoke()
    }
}
