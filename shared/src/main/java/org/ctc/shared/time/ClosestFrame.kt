package org.ctc.shared.time

import kotlin.math.abs

class ClosestFrame<T>(
    private val targetTime: Long,
    private val maxDeviation: Long,
    private val discard: (T) -> Unit
) {
    private var before: Pair<T, Long>? = null

    fun offer(frame: T, time: Long): T? {
        val previous = before
        if (time <= targetTime) {
            before = frame to time
            previous?.let { discard(it.first) }
            return null
        }
        before = null
        val takePrevious = previous != null && targetTime - previous.second <= time - targetTime
        val (chosen, chosenTime) = if (takePrevious) previous else frame to time
        if (takePrevious) discard(frame) else previous?.let { discard(it.first) }
        if (abs(chosenTime - targetTime) <= maxDeviation) return chosen
        discard(chosen)
        return null
    }

    fun clear() {
        before?.let { discard(it.first) }
        before = null
    }
}
