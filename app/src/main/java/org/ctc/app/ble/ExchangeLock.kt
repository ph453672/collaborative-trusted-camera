package org.ctc.app.ble

import android.os.SystemClock
import org.ctc.app.BuildConfig

class ExchangeLock private constructor() {
    private var owner: Any? = null
    private var expiresAt = 0L

    @Volatile var onChange: (() -> Unit)? = null

    @Synchronized
    fun tryAcquire(who: Any, holdMillis: Long): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (owner != null && owner != who && now < expiresAt) return false
        val changed = owner != who
        owner = who
        expiresAt = now + holdMillis
        if (changed) onChange?.invoke()
        return true
    }

    @Synchronized
    fun release(who: Any) {
        if (owner != who) return
        owner = null
        onChange?.invoke()
    }

    @Synchronized
    fun isBusy(): Boolean = owner != null && SystemClock.elapsedRealtime() < expiresAt

    companion object {
        @Volatile var serverCoordinates = false

        private val shared = ExchangeLock()

        val witness: ExchangeLock = shared

        val prover: ExchangeLock = if (BuildConfig.PARALLEL_ROLES) ExchangeLock() else shared
    }
}
