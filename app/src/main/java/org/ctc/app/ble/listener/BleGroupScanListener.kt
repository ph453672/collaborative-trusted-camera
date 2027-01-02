package org.ctc.app.ble.listener

import org.ctc.camera.CaptureClock
import android.bluetooth.BluetoothDevice
import org.ctc.shared.packets.AdvertisementPacket
import org.ctc.app.ui.group.GroupManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

class BleGroupScanListener(
    private val groupManager: GroupManager
) : BleDefaultScanListener() {
    private val seenGroups = mutableMapOf<UUID, Long>()
    private val lock = Any()

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var cleanupJob: Job? = null
    private val threadDelay = 500L
    private val expireAfterMs = 5_000L

    override fun handleValidPacket(packet: AdvertisementPacket, device: BluetoothDevice) {
        val groupId = packet.groupId ?: return
        val now = CaptureClock.now()

        synchronized(lock) {
            seenGroups[groupId] = now
        }

        updateVisibleGroups()
        ensureCleanupRunning()
    }

    private fun ensureCleanupRunning() {
        if (cleanupJob?.isActive == true) {
            return
        }

        cleanupJob = scope.launch {
            while (true) {
                delay(threadDelay)

                val changed: Boolean
                val currentVisible: Set<UUID>

                synchronized(lock) {
                    val now = CaptureClock.now()
                    changed = seenGroups.entries.removeIf {
                        now - it.value > expireAfterMs
                    }
                    currentVisible = seenGroups.keys.toSet()
                }

                if (changed) {
                    groupManager.updateVisibleGroups(currentVisible)
                }

                if (currentVisible.isEmpty()) {
                    break
                }
            }
        }
    }

    private fun updateVisibleGroups() {
        val ids: Set<UUID> = synchronized(lock) {
            seenGroups.keys.toSet()
        }
        groupManager.updateVisibleGroups(ids)
    }

    override fun tag(): String = "GroupScanListener"
}