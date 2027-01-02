package org.ctc.camera

import android.content.Context
import org.ctc.shared.time.ShutterLatency

class ShutterLatencyStore(context: Context, lensFacing: Int) {
    private val key = "samples_$lensFacing"
    private val prefs = context.getSharedPreferences("shutter_latency", Context.MODE_PRIVATE)
    private val latency = ShutterLatency(
        prefs.getString(key, null).orEmpty().split(',').mapNotNull(String::toLongOrNull)
    )

    val expectedMillis: Long get() = if (BuildConfig.SHUTTER_COMPENSATION) latency.expectedMillis else 0

    fun add(latencyMillis: Long) {
        if (!BuildConfig.SHUTTER_COMPENSATION) return
        latency.add(latencyMillis)
        prefs.edit().putString(key, latency.samples.joinToString(",")).apply()
    }
}
