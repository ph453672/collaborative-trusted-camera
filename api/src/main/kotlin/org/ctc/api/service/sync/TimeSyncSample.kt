package org.ctc.api.service.sync

import org.ctc.shared.constants.SystemConstants.SYNCHRONIZER_MAX_DRIFT_PPM
import java.time.Duration
import java.time.Instant
import java.util.UUID


data class TimeSyncSample(
    val syncId: UUID,
    val userId: UUID,
    val t1: Long,
    val t2: Long,
    val t3: Long,
    val t4: Long,
    val offsetMillis: Double,
    val rttMillis: Double,
    val createdAt: Instant
) {
    fun uncertaintyAt(time: Instant): Double =
        rttMillis / 2 + Duration.between(createdAt, time).abs().toMillis() * SYNCHRONIZER_MAX_DRIFT_PPM / 1_000_000
}
