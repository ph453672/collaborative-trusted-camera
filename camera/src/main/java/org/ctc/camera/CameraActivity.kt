package org.ctc.camera

import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.ctc.camera.fragments.CameraScreen
import org.ctc.camera.fragments.CameraUiController

class CameraActivity : ComponentActivity() {
    companion object {
        var onClose: ((Context) -> Unit)? = null
        var onCameraAvailable: ((Context, CameraUiController) -> Unit)? = null
    }

    private var notifyClosed: ((Context) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val onAvailable = onCameraAvailable
        if (onAvailable == null) return finish()
        notifyClosed = onClose
        enableEdgeToEdge()

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        onBackPressedDispatcher.addCallback(this) { close() }

        setContent {
            CameraScreen(
                onClose = { close() },
                onCameraAvailable = { controller -> onAvailable(this, controller) }
            )
        }
    }

    private fun close() {
        reportClosed()
        finish()
    }

    private fun reportClosed() {
        notifyClosed?.invoke(this)
        notifyClosed = null
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) reportClosed()
    }
}
