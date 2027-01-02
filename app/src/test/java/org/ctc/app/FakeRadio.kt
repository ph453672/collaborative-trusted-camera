@file:Suppress("DEPRECATION")

package org.ctc.app

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.content.ContextWrapper
import org.ctc.shared.packets.ProofChallengeResponsePacket
import org.ctc.shared.utils.extractPacketType
import org.mockito.Mockito.mock
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class FakeRadio {
    private val air: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()

    var interval = 12
    var latency = 0
    var roundTripMs = 0L
    var connects = true
    var startsAdvertising = true
    var changeChallengeAnswer: (ByteArray) -> ByteArray = { it }

    val announced = CopyOnWriteArrayList<ByteArray>()
    val released = CopyOnWriteArrayList<String>()
    val closed = CopyOnWriteArrayList<String>()
    val serversOpened = CopyOnWriteArrayList<BluetoothGattServer>()
    val linked = CopyOnWriteArrayList<BluetoothDevice>()

    private lateinit var proverCallback: BluetoothGattServerCallback
    private lateinit var proverCharacteristic: BluetoothGattCharacteristic
    private val witnesses = mutableMapOf<BluetoothDevice, Pair<BluetoothGatt, BluetoothGattCallback>>()
    private var advertisingCallback: AdvertisingSetCallback? = null

    private val advertisingSet = mock(AdvertisingSet::class.java) { call ->
        if (call.method.name == "setAdvertisingData") announced += payload(call.getArgument(0))
        null
    }

    private val advertiser = mock(BluetoothLeAdvertiser::class.java) { call ->
        if (call.method.name == "startAdvertisingSet") {
            val callback = call.arguments.filterIsInstance<AdvertisingSetCallback>().single()
            advertisingCallback = callback
            announced += payload(call.getArgument(1))
            if (startsAdvertising) finishStart()
        }
        null
    }

    private val adapter = mock(BluetoothAdapter::class.java) { call ->
        when (call.method.name) {
            "isEnabled" -> true
            "getBluetoothLeAdvertiser" -> advertiser
            else -> null
        }
    }

    private val manager = mock(BluetoothManager::class.java) { call ->
        when (call.method.name) {
            "getAdapter" -> adapter
            "openGattServer" -> {
                proverCallback = call.getArgument(1)
                newServer().also(serversOpened::add)
            }
            "getConnectedDevices" -> linked.toList()
            else -> null
        }
    }

    val proverContext: Context = object : ContextWrapper(context) {
        override fun getSystemService(name: String): Any? = if (name == BLUETOOTH_SERVICE) manager else super.getSystemService(name)
    }

    fun finishStart() = air.execute { advertisingCallback?.onAdvertisingSetStarted(advertisingSet, 0, AdvertisingSetCallback.ADVERTISE_SUCCESS) }

    fun close() = air.shutdownNow()

    private fun payload(data: AdvertiseData) = data.manufacturerSpecificData.valueAt(0)

    private fun newServer() = mock(BluetoothGattServer::class.java) { call ->
        when (call.method.name) {
            "addService" -> {
                proverCharacteristic = call.getArgument<BluetoothGattService>(0).characteristics.single()
                true
            }
            "sendResponse" -> {
                val (gatt, callback) = witnesses.getValue(call.getArgument(0))
                air.execute { callback.onDescriptorWrite(gatt, BluetoothGattDescriptor(CCCD, 0), call.getArgument(2)) }
                true
            }
            "notifyCharacteristicChanged" -> {
                val device = call.getArgument<BluetoothDevice>(0)
                val packet = call.getArgument<BluetoothGattCharacteristic>(1).value.clone()
                val isAnswer = extractPacketType(packet) == ProofChallengeResponsePacket.PACKET_TYPE
                air.schedule({ notify(device, if (isAnswer) changeChallengeAnswer(packet) else packet) }, if (isAnswer) roundTripMs else 0, TimeUnit.MILLISECONDS)
                true
            }
            "connect" -> true
            "cancelConnection" -> {
                released += call.getArgument<BluetoothDevice>(0).address
                null
            }
            else -> null
        }
    }

    private fun notify(device: BluetoothDevice, packet: ByteArray) {
        val (gatt, callback) = witnesses[device] ?: return
        callback.onCharacteristicChanged(gatt, BluetoothGattCharacteristic(proverCharacteristic.uuid, 0, 0).apply { value = packet })
    }

    fun proverSeenBy(witnessAddress: String, proverAddress: String = PROVER): BluetoothDevice {
        val witness = device(witnessAddress)
        return mock(BluetoothDevice::class.java) { call ->
            when (call.method.name) {
                "getAddress" -> proverAddress
                "connectGatt" -> connect(witness, call.getArgument(2))
                else -> null
            }
        }
    }

    fun device(deviceAddress: String): BluetoothDevice =
        mock(BluetoothDevice::class.java) { call -> if (call.method.name == "getAddress") deviceAddress else null }

    fun open(device: BluetoothDevice) {
        linked += device
        proverCallback.onConnectionStateChange(device, BluetoothGatt.GATT_SUCCESS, BluetoothProfile.STATE_CONNECTED)
    }

    fun write(device: BluetoothDevice, packet: ByteArray) =
        proverCallback.onCharacteristicWriteRequest(device, 1, proverCharacteristic, false, false, 0, packet)

    private fun connect(witness: BluetoothDevice, callback: BluetoothGattCallback): BluetoothGatt {
        val service = BluetoothGattService(proverCharacteristic.service.uuid, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply {
            addCharacteristic(BluetoothGattCharacteristic(proverCharacteristic.uuid, 0, 0).apply { addDescriptor(BluetoothGattDescriptor(CCCD, 0)) })
        }
        lateinit var gatt: BluetoothGatt
        gatt = mock(BluetoothGatt::class.java) { call ->
            when (call.method.name) {
                "requestConnectionPriority" -> then { updateConnection(callback, gatt) }
                "requestMtu" -> then { callback.onMtuChanged(gatt, 517, BluetoothGatt.GATT_SUCCESS) }
                "discoverServices" -> then { callback.onServicesDiscovered(gatt, BluetoothGatt.GATT_SUCCESS) }
                "getService" -> service
                "setCharacteristicNotification" -> true
                "writeDescriptor" -> {
                    val value = call.getArgument<BluetoothGattDescriptor>(0).value
                    then { proverCallback.onDescriptorWriteRequest(witness, 1, BluetoothGattDescriptor(CCCD, 0), false, true, 0, value) }
                }
                "writeCharacteristic" -> {
                    val packet = call.getArgument<BluetoothGattCharacteristic>(0).value.clone()
                    then { write(witness, packet) }
                }
                "disconnect" -> {
                    then {
                        if (witnesses.remove(witness) != null) {
                            linked -= witness
                            proverCallback.onConnectionStateChange(witness, BluetoothGatt.GATT_SUCCESS, BluetoothProfile.STATE_DISCONNECTED)
                        }
                    }
                    null
                }
                "close" -> {
                    closed += witness.address
                    null
                }
                else -> null
            }
        }
        if (connects) air.execute {
            witnesses[witness] = gatt to callback
            open(witness)
            callback.onConnectionStateChange(gatt, BluetoothGatt.GATT_SUCCESS, BluetoothProfile.STATE_CONNECTED)
        }
        return gatt
    }

    private fun then(action: () -> Unit): Boolean {
        air.execute(action)
        return true
    }

    private fun updateConnection(callback: BluetoothGattCallback, gatt: BluetoothGatt) {
        callback.javaClass.getMethod("onConnectionUpdated", BluetoothGatt::class.java, Int::class.java, Int::class.java, Int::class.java, Int::class.java)
            .apply { isAccessible = true }
            .invoke(callback, gatt, interval, latency, 500, BluetoothGatt.GATT_SUCCESS)
    }

    companion object {
        const val PROVER = "00:00:00:00:00:01"
        private val CCCD = java.util.UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
