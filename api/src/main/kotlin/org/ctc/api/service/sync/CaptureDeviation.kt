package org.ctc.api.service.sync

import java.time.Duration
import java.time.Instant
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

object CaptureDeviation {
    fun toServerTime(phoneTime: Instant, offsetMillis: Double): Instant =
        phoneTime.minusNanos((offsetMillis * 1_000_000).roundToLong())

    /** Whole milliseconds, never closer to zero than the exact value, so that the maximum deviation stays an upper bound. */
    fun millis(target: Instant, actual: Instant): Long {
        val exact = Duration.between(target, actual).toNanos() / 1e6
        return (if (exact < 0) floor(exact) else ceil(exact)).toLong()
    }
}
