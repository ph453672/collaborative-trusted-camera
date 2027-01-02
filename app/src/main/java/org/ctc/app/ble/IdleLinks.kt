package org.ctc.app.ble

import android.os.SystemClock

class IdleLinks {
    private val phones = linkedSetOf<String>()
    private val usedAt = mutableMapOf<String, Long>()
    private var witnessing: String? = null

    @Synchronized
    fun opened(address: String) {
        usedAt[address] = SystemClock.elapsedRealtime()
    }

    @Synchronized
    fun closed(address: String) {
        usedAt.remove(address)
    }

    @Synchronized
    fun used(address: String) {
        remember(address)
        touch(address)
    }

    @Synchronized
    fun startWitnessing(address: String) {
        remember(address)
        witnessing = address
    }

    @Synchronized
    fun stopWitnessing() {
        witnessing?.let(::touch)
        witnessing = null
    }

    /** Android closes a released link after up to 4 s (Pixel 10), every release in between would start that time again. */
    @Synchronized
    fun released(address: String) = touch(address)

    @Synchronized
    fun clear() = usedAt.clear()

    @Synchronized
    fun find(): Set<String> {
        val now = SystemClock.elapsedRealtime()
        return usedAt.filter { (address, at) -> address in phones && address != witnessing && now - at >= IDLE_AFTER_MS }.keys
    }

    private fun touch(address: String) {
        if (address in usedAt) usedAt[address] = SystemClock.elapsedRealtime()
    }

    private fun remember(address: String) {
        phones.remove(address)
        phones += address
        if (phones.size > MAX_PHONES) phones.remove(phones.first())
    }

    companion object {
        const val IDLE_AFTER_MS = 6_000L
        const val MAX_PHONES = 500

        val shared = IdleLinks()
    }
}
