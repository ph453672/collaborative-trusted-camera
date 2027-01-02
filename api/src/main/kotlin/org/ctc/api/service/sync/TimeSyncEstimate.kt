package org.ctc.api.service.sync

import java.time.Instant
import java.util.UUID

data class TimeSyncEstimate(
    val userId: UUID,
    val offsetMillis: Double,
    val delayMillis: Double,
    val sampleCreatedAt: Instant,
    val ageMillis: Long
)