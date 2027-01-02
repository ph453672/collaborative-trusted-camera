package org.ctc.camera.adapter

import android.net.Uri
import org.ctc.shared.time.CaptureTiming
import java.io.File
import java.util.UUID

data class Media(
    val uri: Uri,
    val date: Long,
    val timing: CaptureTiming? = null,
    val sceneId: UUID? = null,
    /** Private copy for signing. Other apps could change the one in the gallery ([uri]) before it is signed. */
    val file: File? = null,
)
