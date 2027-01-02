package org.ctc.app.socket.packets

import android.util.Log
import org.ctc.app.camera.CameraManager
import org.ctc.app.socket.SocketMessageHandler
import org.json.JSONObject
import java.util.UUID

class TriggerHandler(
    private val cameraManager: CameraManager
) : SocketMessageHandler {

    override fun supports(type: String): Boolean {
        return type.equals("capture", ignoreCase = true)
    }

    override fun handle(payload: JSONObject) {
        val sceneId = try {
            UUID.fromString(payload.optString("sceneId"))
        } catch (_: IllegalArgumentException) {
            null
        }

        if (sceneId == null) {
            Log.w("TriggerHandler", "Invalid or missing sceneId, trigger ignored")
            return
        }

        val captureTime = payload.optLong("captureTime", Long.MIN_VALUE)
        if (captureTime == Long.MIN_VALUE) {
            Log.w("TriggerHandler", "No captureTime in trigger payload")
            return
        }

        if (cameraManager.hasController()) {
            cameraManager.triggerCountdown(captureTime, sceneId)
        }
    }
}