package org.ctc.shared.score

import kotlin.math.abs

data class ImageMetadata(
    val imageDeltaTime: Long?,
    val witnessCount: Int?,
    val syncRttMs: Double?
) {
    val maxDeviationMs: Double?
        get() {
            val delta = imageDeltaTime ?: return null
            return abs(delta) + (offsetErrorMs ?: return null)
        }

    val offsetErrorMs: Double?
        get() = syncRttMs?.let { it.coerceAtLeast(0.0) / 2 }
}
