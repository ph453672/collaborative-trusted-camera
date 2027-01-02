package org.ctc.app.ble.listener

import android.bluetooth.BluetoothDevice
import android.util.Log
import org.ctc.shared.packets.AdvertisementPacket

abstract class BleDefaultScanListener : BleScanListener {
    private val reported = mutableSetOf<String>()

    final override fun invoke(data: ByteArray, device: BluetoothDevice) {
        val packet = try {
            AdvertisementPacket.deserialize(data)
        } catch (e: Exception) {
            if (reported.size >= MAX_REPORTED) reported.clear()
            if (reported.add(device.address)) Log.w(tag(), "Invalid packet from ${device.address}: ${e.message}")
            return
        }
        handleValidPacket(packet, device)
    }

    protected abstract fun handleValidPacket(packet: AdvertisementPacket, device: BluetoothDevice)
    protected abstract fun tag(): String

    private companion object {
        const val MAX_REPORTED = 200
    }
}
