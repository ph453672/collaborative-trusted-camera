package org.ctc.app.ble.listener

import org.ctc.camera.CaptureClock
import android.bluetooth.BluetoothDevice
import org.ctc.shared.packets.AdvertisementPacket
import org.ctc.app.witness.ProofRequestManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class BleProofRequestListener(
    private val proofRequestManager: ProofRequestManager
) : BleDefaultScanListener() {
    private val seenProofRequests = mutableMapOf<Long, VisibleProofRequest>()
    private val lock = Any()

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var cleanupJob: Job? = null
    private val threadDelay = 500L
    private val expireAfterMs = 500L

    override fun handleValidPacket(packet: AdvertisementPacket, device: BluetoothDevice) {
        val now = CaptureClock.now()

        synchronized(lock) {
            seenProofRequests[packet.requestTag] = VisibleProofRequest(now, packet.requestTag, device)
        }

        updateVisibleProofRequests()
        ensureCleanupRunning()
    }

    private fun ensureCleanupRunning() {
        if (cleanupJob?.isActive == true) {
            return
        }

        cleanupJob = scope.launch {
            while (true) {
                delay(threadDelay)
                val visibleList: List<ProofRequestManager.Seen>

                synchronized(lock) {
                    val now = CaptureClock.now()
                    seenProofRequests.entries.removeIf {
                        now - it.value.timestamp > expireAfterMs
                    }
                    visibleList = seenProofRequests.values.map { it.seen() }
                }

                proofRequestManager.updateProofRequests(visibleList)

                if (visibleList.isEmpty()) { break }
            }
        }
    }

    private fun updateVisibleProofRequests() {
        val list = synchronized(lock) { seenProofRequests.values.map { it.seen() } }

        proofRequestManager.updateProofRequests(list)
    }

    override fun tag(): String = "ProofRequestListener"

    private data class VisibleProofRequest(
        val timestamp: Long,
        val requestTag: Long,
        val device: BluetoothDevice
    ) {
        fun seen() = ProofRequestManager.Seen(requestTag, device, timestamp)
    }
}