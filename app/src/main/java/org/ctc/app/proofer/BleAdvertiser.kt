@file:Suppress("DEPRECATION")

package org.ctc.app.proofer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresPermission
import org.ctc.app.ble.IdleLinks
import java.util.UUID

typealias OnWrite = (dev: BluetoothDevice, reqId: Int, offset: Int, value: ByteArray) -> Int

sealed class BleError {
    object BluetoothOff : BleError()
    object AdvertiserNotSupported : BleError()
    object GattServerInitFailed : BleError()
    data class StartFailed(val code: Int) : BleError()
    data class Unknown(val ex: Exception) : BleError()
}

class BleAdvertiser(private val ctx: Context) {
    private val manager get() = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter get() = manager.adapter
    private val advertiser get() = adapter?.bluetoothLeAdvertiser

    private var gattServer: BluetoothGattServer? = null
    private var dataChar: BluetoothGattCharacteristic? = null
    private var cccdDescriptor: BluetoothGattDescriptor? = null
    private var onWriteCb: OnWrite? = null
    private var onDisconnectedCb: (BluetoothDevice) -> Unit = {}

    private class Link {
        var witness = false
        var latency = 0
        var asked = false
        var client: BluetoothGatt? = null

        @SuppressLint("MissingPermission")
        fun releaseClient() {
            client?.close()
            client = null
            asked = false
        }
    }

    private val links = HashMap<String, Link>()

    private var advSetCallback: AdvertisingSetCallback? = null
    private var currentSet: AdvertisingSet? = null
    private var advertising = false
    private var startedAt = 0L

    private var shown: ByteArray? = null

    fun isRunning(): Boolean = advertising && currentSet != null

    fun isStarting(): Boolean =
        advSetCallback != null && currentSet == null && SystemClock.elapsedRealtime() - startedAt < START_TIMEOUT_MS

    @RequiresPermission(
        allOf = [Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT]
    )
    fun start(
        payload: ByteArray,
        onWrite: OnWrite,
        onError: (BleError) -> Unit = {},
        onStarted: () -> Unit = {},
        onDisconnected: (BluetoothDevice) -> Unit = onDisconnectedCb
    ) {
        if (adapter == null || !adapter.isEnabled) {
            onError(BleError.BluetoothOff); return
        }
        if (advertiser == null) {
            onError(BleError.AdvertiserNotSupported); return
        }

        stop()
        onWriteCb = onWrite
        onDisconnectedCb = onDisconnected
        if (!initGatt(onError)) return
        startAdvertising(payload, onStarted, onError)
    }

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.BLUETOOTH_ADVERTISE)
    fun updatePayload(payload: ByteArray, onError: (BleError) -> Unit = {}, again: Boolean = false) {
        if (!again && payload.contentEquals(shown)) return
        try {
            if (currentSet == null) {
                Log.w(TAG, "No active advertising set, restarting")
                start(payload, onWriteCb ?: return, onError)
                return
            }
            val adData = buildAdvertiseData(payload)
            currentSet!!.setAdvertisingData(adData)
            if (again || shown == null) currentSet!!.enableAdvertising(true, 0, 0)
            shown = payload
            Log.d(TAG, "Advertising payload updated (${payload.size} bytes)")
        } catch (e: Exception) {
            Log.e(TAG, "Updating the advertising payload failed: ${e.message}", e)
            onError(BleError.Unknown(e))
        }
    }

    @SuppressLint("MissingPermission")
    fun pause() {
        shown = null
        currentSet?.enableAdvertising(false, 0, 0)
    }

    @RequiresPermission(allOf = [Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT])
    fun stop() {
        advSetCallback?.let { advertiser?.stopAdvertisingSet(it) }
        advSetCallback = null
        currentSet = null
        advertising = false
        shown = null
        gattServer?.close()
        gattServer = null
        synchronized(links) {
            links.values.forEach { it.client?.close() }
            links.clear()
        }
        IdleLinks.shared.clear()
        Log.d(TAG, "Advertising gestoppt")
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun initGatt(err: (BleError) -> Unit): Boolean {
        gattServer = manager.openGattServer(ctx, gattCb)
        if (gattServer == null) { err(BleError.GattServerInitFailed); return false }

        val service = BluetoothGattService(SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        dataChar = BluetoothGattCharacteristic(
            CHAR_UUID,
            BluetoothGattCharacteristic.PROPERTY_READ or
                    BluetoothGattCharacteristic.PROPERTY_WRITE or
                    BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE or
                    BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ or BluetoothGattCharacteristic.PERMISSION_WRITE
        ).apply {
            cccdDescriptor = BluetoothGattDescriptor(
                CCCD_UUID,
                BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
            )
            addDescriptor(cccdDescriptor)
        }

        service.addCharacteristic(dataChar)
        gattServer!!.addService(service)
        return true
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_ADVERTISE)
    private fun startAdvertising(
        payload: ByteArray,
        onStarted: () -> Unit,
        err: (BleError) -> Unit
    ) {
        val adData = buildAdvertiseData(payload)
        val params = AdvertisingSetParameters.Builder()
            .setLegacyMode(true)
            .setConnectable(true)
            .setScannable(true)
            .setInterval(AdvertisingSetParameters.INTERVAL_MIN)
            .setTxPowerLevel(AdvertisingSetParameters.TX_POWER_MAX)
            .build()

        val cb = object : AdvertisingSetCallback() {
            override fun onAdvertisingSetStarted(set: AdvertisingSet?, txPower: Int, status: Int) {
                if (advSetCallback !== this) return
                if (status == ADVERTISE_SUCCESS && set != null) {
                    currentSet = set
                    advertising = true
                    shown = payload
                    Log.d(TAG, "Advertising started (${payload.size} bytes)")
                    onStarted()
                } else {
                    advertising = false
                    advSetCallback = null
                    err(BleError.StartFailed(status))
                }
            }

            override fun onAdvertisingSetStopped(set: AdvertisingSet?) {
                advertising = false
                Log.d(TAG, "Advertising gestoppt (Callback)")
            }
        }

        advSetCallback = cb
        startedAt = SystemClock.elapsedRealtime()
        advertiser?.startAdvertisingSet(params, adData, null, null, null, cb)
    }

    private fun buildAdvertiseData(payload: ByteArray): AdvertiseData {
        return AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addManufacturerData(MANUFACTURER_ID, payload)
            .build()
    }

    private val gattCb = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> IdleLinks.shared.opened(device.address)
                BluetoothProfile.STATE_DISCONNECTED -> {
                    IdleLinks.shared.closed(device.address)
                    forget(device)
                    onDisconnectedCb(device)
                }
            }
        }

        // Hidden in the SDK, but Android calls it on every app that defines it. It also reports the links this phone
        // opened as a witness, there the other phone never enables notifications.
        @Suppress("unused")
        fun onConnectionUpdated(device: BluetoothDevice, interval: Int, latency: Int, timeout: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) update(device) { it.latency = latency }
        }

        @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
        override fun onCharacteristicWriteRequest(
            dev: BluetoothDevice?,
            req: Int,
            ch: BluetoothGattCharacteristic?,
            prepared: Boolean,
            respNeeded: Boolean,
            ofs: Int,
            value: ByteArray?
        ) {
            val valid = dev != null && ch?.uuid == CHAR_UUID && value != null
            if (valid) IdleLinks.shared.used(dev.address)
            val status = if (valid)
                onWriteCb?.invoke(dev, req, ofs, value) ?: BluetoothGatt.GATT_FAILURE
            else BluetoothGatt.GATT_FAILURE

            if (respNeeded && dev != null) {
                gattServer?.sendResponse(dev, req, status, ofs, null)
            }
        }

        @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
        override fun onDescriptorWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray
        ) {
            if (descriptor.uuid == CCCD_UUID) {
                IdleLinks.shared.used(device.address)
                when {
                    value contentEquals BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE ->
                        update(device) {
                            it.witness = true
                            it.asked = false
                        }
                    value contentEquals BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE ->
                        Log.d(TAG, "Notifications disabled for ${device.address}")
                }
            }
            if (responseNeeded)
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null)
        }
    }

    /**
     * The witness chooses the connection parameters. Some phones (Pixel 10) allow a peripheral latency of 1 with HIGH.
     * A prover that uses it (OnePlus 6) only listens in every second interval, a round then takes four intervals
     * instead of two. A peripheral may ask for other parameters. On Android this needs a client handle on the
     * same link, connectGatt does not open a second one.
     */
    @SuppressLint("MissingPermission")
    private fun update(device: BluetoothDevice, change: (Link) -> Unit) {
        synchronized(links) {
            val link = links.getOrPut(device.address) { Link() }
            change(link)
            if (link.latency == 0) link.asked = false
            if (!link.witness || link.latency == 0 || link.asked) return
            link.asked = true
            val client = link.client
            if (client != null) {
                ask(client)
                return
            }
            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    when (newState) {
                        BluetoothProfile.STATE_CONNECTED -> ask(gatt)
                        BluetoothProfile.STATE_DISCONNECTED -> forget(device)
                    }
                }
            }
            link.client = device.connectGatt(ctx, false, callback, BluetoothDevice.TRANSPORT_LE)
        }
    }

    @SuppressLint("MissingPermission")
    private fun ask(client: BluetoothGatt) {
        val asked = client.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
        Log.d(TAG, "Asked ${client.device.address} for a connection without latency: $asked")
    }

    @SuppressLint("MissingPermission")
    private fun forget(device: BluetoothDevice) {
        synchronized(links) { links.remove(device.address) }?.client?.close()
    }

    /** A link without an owner can not be closed, so the GATT server first takes hold of it. */
    @SuppressLint("MissingPermission")
    fun releaseIdleLinks() {
        val server = gattServer ?: return
        val idle = IdleLinks.shared.find()
        if (idle.isEmpty()) return
        for (device in manager.getConnectedDevices(BluetoothProfile.GATT_SERVER).filter { it.address in idle }) {
            Log.i(TAG, "Releasing the unused link to ${device.address}")
            synchronized(links) { links[device.address]?.releaseClient() }
            server.connect(device, false)
            server.cancelConnection(device)
            IdleLinks.shared.released(device.address)
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    fun notifyDevice(device: BluetoothDevice?, payload: ByteArray?) {
        if (device == null || payload == null) return
        dataChar?.value = payload
        val success = gattServer?.notifyCharacteristicChanged(device, dataChar, false)
        if (success != true) Log.w(TAG, "Notify failed: ${device.address}")
    }

    companion object {
        private const val TAG = "BleAdvertiser"
        private const val MANUFACTURER_ID = 0xFFFF
        private const val START_TIMEOUT_MS = 5_000L
        private val SERVICE_UUID = UUID.fromString("57d33f70-fef9-463c-b474-e5702b983267")
        private val CHAR_UUID = UUID.fromString("a852d451-195f-44ad-9b8b-ebaf8251e67f")
        private val CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}