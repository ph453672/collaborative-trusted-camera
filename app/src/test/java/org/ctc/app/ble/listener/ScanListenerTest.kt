package org.ctc.app.ble.listener

import android.bluetooth.BluetoothDevice
import org.ctc.shared.packets.AdvertisementPacket
import org.ctc.app.ui.group.GroupManager
import org.ctc.app.waitUntil
import org.ctc.app.witness.ProofRequestManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class ScanListenerTest {
    @Volatile
    private var groups: Set<UUID>? = null

    @Volatile
    private var requests: List<Long>? = null

    private val groupManager = mock(GroupManager::class.java) { call ->
        if (call.method.name == "updateVisibleGroups") @Suppress("UNCHECKED_CAST") run { groups = call.arguments[0] as Set<UUID> }
        null
    }
    private val requestManager = mock(ProofRequestManager::class.java) { call ->
        if (call.method.name == "updateProofRequests") {
            requests = (call.arguments[0] as List<*>).map { (it as ProofRequestManager.Seen).requestTag }
        }
        null
    }
    private val phone = mock(BluetoothDevice::class.java) { "AA:BB:CC:DD:EE:FF" }

    @Test
    fun `a group is visible as long as somebody announces it`() {
        val listener = BleGroupScanListener(groupManager)
        val group = UUID.randomUUID()
        listener(AdvertisementPacket(1, group).serialize(), phone)
        assertEquals(setOf(group), groups)
        listener(AdvertisementPacket(2, null).serialize(), phone)
        assertEquals(setOf(group), groups)

        ShadowSystemClock.advanceBy(Duration.ofSeconds(6))
        waitUntil { groups!!.isEmpty() }
    }

    @Test
    fun `proof requests are passed on and forgotten`() {
        val listener = BleProofRequestListener(requestManager)
        listener(AdvertisementPacket(7, null).serialize(), phone)
        listener(AdvertisementPacket(8, UUID.randomUUID()).serialize(), phone)
        assertEquals(setOf(7L, 8L), requests!!.toSet())
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
        waitUntil { requests!!.isEmpty() }
    }

    @Test
    fun `foreign devices with the same number do no harm`() {
        val listener = BleGroupScanListener(groupManager)
        val valid = AdvertisementPacket(1, UUID.randomUUID()).serialize()
        for (length in 0 until valid.size) listener(valid.copyOf(length), phone)
        repeat(300) { listener(kotlin.random.Random(it).nextBytes(it % 40), phone) }
        listener(valid, phone)
        assertTrue(groups!!.isNotEmpty())
    }
}
