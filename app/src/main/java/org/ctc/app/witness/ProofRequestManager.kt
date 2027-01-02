package org.ctc.app.witness

import android.bluetooth.BluetoothDevice
import android.util.Log
import org.ctc.app.BuildConfig
import org.ctc.app.auth.AuthManager
import org.ctc.app.ble.ExchangeLock
import org.ctc.app.ble.scanner.BleScanner
import org.ctc.camera.CaptureClock
import org.ctc.shared.constants.SystemConstants.VERIFIER_MAX_MEDIAN_PROOF_RTT
import org.ctc.app.crypto.CryptoManager
import org.ctc.app.location.LocationManager
import org.ctc.shared.packets.formatRequestTag
import java.util.UUID
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread
import kotlin.random.Random

class ProofRequestManager(
    private val authManager: AuthManager,
    private val locationManager: LocationManager,
    private val scanner: BleScanner,
    private val cryptoManager: CryptoManager
) {
    private val lock = Any()
    private val wake = Semaphore(0)
    private val pending = mutableMapOf<Long, ProofRequestEntry>()
    private val processed = linkedSetOf<Long>()
    private val reported = linkedSetOf<Long>()

    private val changing = linkedSetOf<String>()
    private val addresses = linkedMapOf<Long, String>()
    private var worker: Thread? = null

    @Volatile private var selection = WitnessSelection.RANDOM
    @Volatile private var send: (String) -> Unit = {}

    fun setSender(sender: (String) -> Unit) {
        send = sender
    }

    fun use(selection: WitnessSelection) {
        synchronized(lock) {
            this.selection = selection
            reported.clear()
            pending.values.forEach { it.assignedAt = null }
        }
        ExchangeLock.serverCoordinates = selection == WitnessSelection.SERVER
    }

    fun assigned(requestTag: Long) {
        val known = synchronized(lock) {
            pending[requestTag]?.also {
                it.assignedAt = CaptureClock.now()
                it.refused = 0
            } != null
        }
        if (known) wake.release() else report(requestTag, FAILED)
    }

    private fun report(requestTag: Long, result: String) =
        send("""{"type":"witness_result","payload":{"tag":"${formatRequestTag(requestTag)}","result":"$result"}}""")

    fun start() {
        synchronized(lock) {
            if (worker != null) return
            pending.clear()
            worker = thread(name = "Witness") { work() }
        }
    }

    fun stop() {
        synchronized(lock) {
            worker?.interrupt()
            worker = null
        }
    }

    class Seen(val requestTag: Long, val device: BluetoothDevice, val at: Long)

    fun updateProofRequests(packets: List<Seen>) {
        val new = mutableListOf<Long>()
        synchronized(lock) {
            for (seen in packets) {
                if (selection == WitnessSelection.SERVER && reported.add(seen.requestTag)) new += seen.requestTag
                if (reported.size > MAX_PROCESSED) reported.remove(reported.first())
                val before = addresses.put(seen.requestTag, seen.device.address)
                if (before != null && before != seen.device.address) changing += seen.device.address
                if (addresses.size > MAX_PROCESSED) addresses.remove(addresses.keys.first())
                if (changing.size > MAX_PROCESSED) changing.remove(changing.first())
                if (seen.requestTag in processed) continue
                val entry = pending.getOrPut(seen.requestTag) { ProofRequestEntry(seen.requestTag, seen.device) }
                entry.device = seen.device
                entry.lastSeen = seen.at
            }
        }
        for (tag in new) send("""{"type":"request_seen","payload":{"tag":"${formatRequestTag(tag)}","oneRole":${!BuildConfig.PARALLEL_ROLES}}}""")
    }

    private fun work() {
        try {
            while (true) {
                wake.tryAcquire(IDLE_MS, TimeUnit.MILLISECONDS)
                try {
                    witnessNext()
                } catch (e: InterruptedException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Request not processed", e)
                }
            }
        } catch (_: InterruptedException) {
            Log.d(TAG, "Stopped")
        }
    }

    private fun witnessNext() {
        val userId = authManager.getCurrentUser()?.userId ?: return
        val entry = nextEntry() ?: return
        if (!cryptoManager.isKeyRegistered()) return
        val location = locationManager.getLocation()
        if (location == null) {
            Log.w(TAG, "No location, can not be a witness")
            return
        }
        process(entry, userId, location)
    }

    private fun nextEntry(): ProofRequestEntry? = synchronized(lock) {
        val now = CaptureClock.now()
        pending.values.removeIf { now - it.lastSeen > FORGET_AFTER_MS }
        for (entry in pending.values) if (now - (entry.assignedAt ?: continue) > START_WITHIN_MS) {
            entry.assignedAt = null
            report(entry.requestTag, FAILED)
        }
        selection.next(
            pending.values.filter { now - it.lastSeen < if (it.device.address in changing) FRESH_MS else VISIBLE_MS }, now
        )
    }

    private fun process(entry: ProofRequestEntry, userId: UUID, location: Pair<Double, Double>) {
        val id = formatRequestTag(entry.requestTag)
        if (!ExchangeLock.witness.tryAcquire(WITNESS, WITNESS_HOLD_MS)) {
            synchronized(lock) { entry.nextAttempt = CaptureClock.now() + BUSY_RETRY_MS + Random.nextLong(BUSY_RETRY_MS) }
            return
        }
        val assigned = synchronized(lock) { entry.assignedAt != null }
        var result = FAILED
        var refused = false
        val start = CaptureClock.now()
        try {
            val medianRtt =
                ProofRequestProcessor.process(entry.requestTag, entry.device, userId, location.first, location.second)
            Log.i(TAG, "Proof $id completed in ${CaptureClock.now() - start} ms")
            result = if (medianRtt > VERIFIER_MAX_MEDIAN_PROOF_RTT) SLOW else OK
            synchronized(lock) {
                if (medianRtt > VERIFIER_MAX_MEDIAN_PROOF_RTT && !entry.repeated) {
                    entry.repeated = true
                    entry.nextAttempt = CaptureClock.now() + REPEAT_DELAY_MS + Random.nextLong(REPEAT_DELAY_MS)
                    return
                }
                pending.remove(entry.requestTag)
                processed += entry.requestTag
                if (processed.size > MAX_PROCESSED) processed.remove(processed.first())
            }
        } catch (e: InterruptedException) {
            throw e
        } catch (e: Exception) {
            refused = e is IllegalStateException && ++entry.refused < MAX_REFUSED
            if (e is TimeoutException && scanner.pause()) scanner.resume()
            synchronized(lock) {
                if (e is TimeoutException) entry.lastSeen = CaptureClock.now() - VISIBLE_MS
                entry.attempts++
                entry.nextAttempt = CaptureClock.now() + Random.nextLong(MAX_PAUSE_MS)
            }
            Log.w(TAG, "Proof $id failed after ${CaptureClock.now() - start} ms, attempt ${entry.attempts}: ${e.message}")
        } finally {
            ExchangeLock.witness.release(WITNESS)
            if (assigned && refused) {
                synchronized(lock) { entry.assignedAt = CaptureClock.now() }
                wake.release()
            } else if (assigned) {
                synchronized(lock) { entry.assignedAt = null }
                report(entry.requestTag, result)
            }
        }
    }

    private companion object {
        const val TAG = "ProofRequestManager"
        const val IDLE_MS = 100L
        const val VISIBLE_MS = 2_000L
        const val FRESH_MS = 400L
        const val MAX_REFUSED = 3
        const val MAX_PAUSE_MS = 1_000L
        const val START_WITHIN_MS = 1_000L
        const val FORGET_AFTER_MS = 90_000L
        const val OK = "ok"
        const val SLOW = "slow"
        const val FAILED = "failed"
        const val MAX_PROCESSED = 500
        const val WITNESS = "witness"
        const val WITNESS_HOLD_MS = 30_000L
        const val BUSY_RETRY_MS = 300L
        const val REPEAT_DELAY_MS = 2_000L
    }
}
