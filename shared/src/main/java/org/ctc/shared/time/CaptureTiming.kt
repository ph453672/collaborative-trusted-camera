package org.ctc.shared.time

data class CaptureTiming(
    val requestedAt: Long,
    val exposureAt: Long?,
    val exposureMillis: Double?,
    val savedAt: Long,
    val expectedLatencyMillis: Long
) {
    val capturedAt: Long get() = exposureAt ?: savedAt
    val latencyMillis: Long get() = capturedAt - requestedAt

    companion object {
        private const val MAX_BUFFERED_MILLIS = 1_000L

        fun of(requestedAt: Long, exposureAt: Long?, exposureMillis: Double?, savedAt: Long, expectedLatencyMillis: Long) =
            CaptureTiming(
                requestedAt = requestedAt,
                exposureAt = exposureAt?.takeIf { it in requestedAt - MAX_BUFFERED_MILLIS..savedAt },
                exposureMillis = exposureMillis,
                savedAt = savedAt,
                expectedLatencyMillis = expectedLatencyMillis
            )
    }
}
