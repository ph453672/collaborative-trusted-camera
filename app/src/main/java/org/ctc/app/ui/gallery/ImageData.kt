package org.ctc.app.ui.gallery

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import java.io.File

/** Only the path: Android crashes the app if it has to save more than about 1 MB of navigation data. */
@Parcelize
data class ImageData(
    val file: File,
    val ipfsHash: String
) : Parcelable
