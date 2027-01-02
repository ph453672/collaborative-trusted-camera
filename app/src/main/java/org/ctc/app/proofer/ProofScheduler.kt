package org.ctc.app.proofer

import android.os.SystemClock
import android.util.Log
import org.ctc.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ProofScheduler(
    private val proofer: Proofer
) {
    private var job: Job? = null

    @Volatile private var suggested: Long? = null

    fun nextIn(milliseconds: Long) {
        suggested = milliseconds.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
    }

    fun startAutoProofing() {
        if (job?.isActive == true) return
        proofer.start()
        job = CoroutineScope(Dispatchers.IO).launch {
            while (isActive) {
                val start = SystemClock.elapsedRealtime()
                suggested = null
                if (requestNewProof()) {
                    while (SystemClock.elapsedRealtime() - start < (suggested ?: BuildConfig.PROOF_INTERVAL_MS)) delay(STEP_MS)
                } else {
                    delay(RETRY_MS)
                }
            }
        }
    }

    fun stopAutoProofing() {
        job?.cancel()
        job = null
        proofer.stop()
    }

    private fun requestNewProof() = try {
        proofer.requestNewProof()
    } catch (e: Exception) {
        Log.e(TAG, "No new proof request", e)
        false
    }

    private companion object {
        const val TAG = "ProofScheduler"
        const val RETRY_MS = 10_000L
        const val STEP_MS = 250L
        const val MIN_INTERVAL_MS = 30_000L
        const val MAX_INTERVAL_MS = 90_000L
    }
}
