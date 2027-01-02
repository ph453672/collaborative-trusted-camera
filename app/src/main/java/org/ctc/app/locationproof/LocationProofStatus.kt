package org.ctc.app.locationproof

import org.ctc.camera.CaptureClock

data class LocationProofStatus(
    val verifiedUntil: Long? = null
) {
    val isVerified: Boolean
        get() = verifiedUntil?.let { it > CaptureClock.now() } ?: false
}
