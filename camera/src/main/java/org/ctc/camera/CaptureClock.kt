package org.ctc.camera

import android.os.SystemClock
import org.ctc.shared.time.MonotonicClock

object CaptureClock {
    private val clock = MonotonicClock(System::currentTimeMillis, SystemClock::elapsedRealtime)

    fun now(): Long = clock.now()

    fun fromAge(nanos: Long): Long = clock.fromAge(nanos)
}
