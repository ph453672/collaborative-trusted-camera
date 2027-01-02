package org.ctc.shared.time

class ShutterLatency(samples: List<Long> = emptyList()) {
    private val recent = ArrayDeque(samples.takeLast(MAX_SAMPLES))

    val samples: List<Long> @Synchronized get() = recent.toList()

    val expectedMillis: Long
        @Synchronized get() = if (recent.isEmpty()) DEFAULT_MILLIS else recent.sorted()[recent.size / 2]

    @Synchronized
    fun add(latencyMillis: Long) {
        if (latencyMillis !in -MAX_MILLIS..MAX_MILLIS) return
        recent.addLast(latencyMillis)
        if (recent.size > MAX_SAMPLES) recent.removeFirst()
    }

    companion object {
        const val DEFAULT_MILLIS = 200L
        private const val MAX_MILLIS = 2_000L
        private const val MAX_SAMPLES = 5
    }
}
