package org.ctc.app.witness

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.content.Context
import android.util.Log
import org.ctc.app.ble.IdleLinks
import org.ctc.camera.CaptureClock
import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_ROUNDS
import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_SIZE
import org.ctc.app.crypto.CryptoManager
import org.ctc.shared.locationproof.DistanceBounding
import org.ctc.shared.packets.ProofChallengePacket
import org.ctc.shared.packets.ProofChallengeResponsePacket
import org.ctc.shared.packets.ProofInitAckPacket
import org.ctc.shared.packets.ProofInitPacket
import org.ctc.shared.packets.ProofRequestPacket
import org.ctc.shared.packets.ProofRequestPullPacket
import org.ctc.shared.packets.ProofResultAckPacket
import org.ctc.shared.packets.ProofResultPacket
import org.ctc.shared.packets.ProofResultPayload
import org.ctc.shared.packets.requestTag
import org.ctc.shared.utils.extractPacketType
import org.ctc.shared.utils.randomLongBytes
import org.koin.java.KoinJavaComponent.inject
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.experimental.or

object ProofRequestProcessor {
    private val cryptoManager: CryptoManager by inject(CryptoManager::class.java)
    private val context: Context by inject(Context::class.java)

    private const val TAG = "ProofRequestProcessor"
    private const val REQUIRED_MTU = 512
    private const val CONNECT_STEP_TIMEOUT_MS = 1_500L
    private const val EXCHANGE_STEP_TIMEOUT_MS = 500L
    private const val CONNECTION_UPDATE_TIMEOUT_MS = 2_000L
    private const val FAST_INTERVAL = 12

    @Volatile
    private var allowsLatency = false
    private const val CONNECTION_PRIORITY = BluetoothGatt.CONNECTION_PRIORITY_HIGH

    private val SERVICE_UUID = UUID.fromString("57d33f70-fef9-463c-b474-e5702b983267")
    private val CHARACTERISTIC_UUID = UUID.fromString("a852d451-195f-44ad-9b8b-ebaf8251e67f")
    private val CCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    private sealed interface Event {
        object Connected : Event
        object Disconnected : Event
        class MtuChanged(val mtu: Int) : Event
        object ConnectionUpdated : Event
        object ServicesDiscovered : Event
        object NotificationsEnabled : Event
        class Received(val packet: ByteArray, val at: Long) : Event
        class Failed(val step: String, val status: Int) : Event
    }

    private class Events : BluetoothGattCallback() {
        private val queue = ArrayBlockingQueue<Event>(32)

        @Volatile var interval = 0
        @Volatile var latency = 0
        @Volatile private var hadLatency = false

        /**
         * 15 ms or less and the prover has to listen in every interval. A phone that allows a latency (Pixel 10)
         * reports 0 while it still discovers the services, there only a change back to 0 counts.
         */
        fun isFast(): Boolean = interval in 1..FAST_INTERVAL && latency == 0 && (hadLatency || !allowsLatency)

        private val startedAt = System.nanoTime()
        private var lastMark = startedAt
        private val steps = StringBuilder()

        fun mark(step: String) {
            val now = System.nanoTime()
            steps.append(step).append("=").append("%.1f".format(Locale.ROOT, (now - lastMark) / 1e6)).append(" ")
            lastMark = now
        }

        fun timing(): String = "${steps}total=${"%.1f".format(Locale.ROOT, (System.nanoTime() - startedAt) / 1e6)}"

        private fun add(step: String, status: Int, event: Event) {
            queue.offer(if (status == BluetoothGatt.GATT_SUCCESS) event else Event.Failed(step, status))
        }

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) = when (newState) {
            BluetoothGatt.STATE_CONNECTED -> add("connect", status, Event.Connected)
            BluetoothGatt.STATE_DISCONNECTED -> add("connection", status, Event.Disconnected)
            else -> Unit
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) = add("MTU", status, Event.MtuChanged(mtu))

        // Hidden in the SDK, but Android calls it on every app that defines it.
        @Suppress("unused")
        fun onConnectionUpdated(gatt: BluetoothGatt, interval: Int, latency: Int, timeout: Int, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            this.interval = interval
            this.latency = latency
            if (latency > 0) {
                hadLatency = true
                allowsLatency = true
            }
            queue.offer(Event.ConnectionUpdated)
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) =
            add("service discovery", status, Event.ServicesDiscovered)

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) =
            add("descriptor", status, Event.NotificationsEnabled)

        @Suppress("DEPRECATION")
        @Deprecated("Needed below Android 13")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            val receivedAt = System.nanoTime()
            queue.offer(Event.Received(characteristic.value ?: return, receivedAt))
        }

        inline fun <reified T : Event> await(timeoutMillis: Long): T {
            val deadline = System.nanoTime() + timeoutMillis * 1_000_000
            while (true) {
                val event = queue.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)
                    ?: throw TimeoutException("No ${T::class.java.simpleName} within $timeoutMillis ms")
                when (event) {
                    is T -> return event
                    is Event.Connected, is Event.MtuChanged, is Event.ConnectionUpdated -> continue
                    is Event.Failed -> throw IllegalStateException("${event.step} failed with status ${event.status}")
                    else -> throw IllegalStateException("${event.javaClass.simpleName} instead of ${T::class.java.simpleName}")
                }
            }
        }
    }

    fun process(
        requestTag: Long,
        device: BluetoothDevice,
        userId: UUID,
        lat: Double,
        lon: Double
    ): Double {
        IdleLinks.shared.startWitnessing(device.address)
        try {
            return exchange(requestTag, device, userId, lat, lon)
        } finally {
            IdleLinks.shared.stopWitnessing()
        }
    }

    @SuppressLint("MissingPermission")
    private fun exchange(
        requestTag: Long,
        device: BluetoothDevice,
        userId: UUID,
        lat: Double,
        lon: Double
    ): Double {
        val events = Events()
        val gatt = checkNotNull(device.connectGatt(context, false, events, BluetoothDevice.TRANSPORT_LE)) { "Bluetooth is off" }
        try {
            val characteristic = connect(gatt, events)
            val request = fetchRequest(gatt, characteristic, events, requestTag)
            awaitFastConnection(events)
            events.mark("update")

            val h = randomLongBytes(VERIFIER_CHALLENGE_SIZE)
            val c = randomLongBytes(VERIFIER_CHALLENGE_SIZE)

            gatt.send(characteristic, ProofInitPacket(h, request.proofRequestId).serialize())
            events.awaitPacket(ProofInitAckPacket.PACKET_TYPE)
            events.mark("init")

            val (r, medianRtt) = challenge(gatt, characteristic, events, c)
            events.mark("rounds")

            val unsigned = ProofResultPayload(
                medianRtt, r, c, h, request, userId, lat, lon, CaptureClock.now(), signature = byteArrayOf()
            )
            val signed = unsigned.copy(signature = cryptoManager.sign(unsigned.serializeForSigning()))
            gatt.send(characteristic, ProofResultPacket(cryptoManager.encryptForServer(signed.serialize())).serialize())
            events.awaitPacket(ProofResultAckPacket.PACKET_TYPE)
            events.mark("result")
            return medianRtt
        } finally {
            gatt.disconnect()
            gatt.close()
            Log.i(TAG, "Timing in ms: ${events.timing()}")
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun connect(gatt: BluetoothGatt, events: Events): BluetoothGattCharacteristic {
        events.await<Event.Connected>(CONNECT_STEP_TIMEOUT_MS)
        events.mark("connect")
        check(gatt.requestConnectionPriority(CONNECTION_PRIORITY)) { "Connection priority $CONNECTION_PRIORITY not requested" }

        check(gatt.requestMtu(REQUIRED_MTU)) { "MTU not requested" }
        val mtu = events.await<Event.MtuChanged>(CONNECT_STEP_TIMEOUT_MS).mtu
        check(mtu >= REQUIRED_MTU) { "MTU too small: $mtu" }
        events.mark("mtu")

        check(gatt.discoverServices()) { "Service discovery not started" }
        events.await<Event.ServicesDiscovered>(CONNECT_STEP_TIMEOUT_MS)
        events.mark("discovery")
        val characteristic = checkNotNull(gatt.getService(SERVICE_UUID)?.getCharacteristic(CHARACTERISTIC_UUID)) {
            "Not a prover"
        }

        check(gatt.setCharacteristicNotification(characteristic, true)) { "Notifications not enabled" }
        val descriptor = checkNotNull(characteristic.getDescriptor(CCD_UUID)) { "No notifications" }
        descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        check(gatt.writeDescriptor(descriptor)) { "Descriptor not written" }
        events.await<Event.NotificationsEnabled>(EXCHANGE_STEP_TIMEOUT_MS)
        events.mark("notify")
        return characteristic
    }

    // Before h: the prover has to commit to a and b first.
    private fun fetchRequest(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        events: Events,
        requestTag: Long
    ): ProofRequestPacket {
        gatt.send(characteristic, ProofRequestPullPacket(requestTag).serialize())
        val request = ProofRequestPacket.deserialize(events.awaitPacket(ProofRequestPacket.PACKET_TYPE).packet)
        check(request.proofRequestId.requestTag() == requestTag) { "Other request than announced" }
        events.mark("request")
        return request
    }

    private fun awaitFastConnection(events: Events) {
        val deadline = System.nanoTime() + CONNECTION_UPDATE_TIMEOUT_MS * 1_000_000
        while (!events.isFast()) {
            val left = ((deadline - System.nanoTime()) / 1_000_000).coerceAtLeast(0)
            try {
                events.await<Event.ConnectionUpdated>(left)
            } catch (_: TimeoutException) {
                throw TimeoutException(
                    "No fast connection within $CONNECTION_UPDATE_TIMEOUT_MS ms: " +
                        "interval ${events.interval * 1.25} ms, latency ${events.latency}"
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun keepFast(gatt: BluetoothGatt, events: Events, round: Int) {
        if (events.isFast()) return
        Log.i(TAG, "Slow again before round $round: interval ${events.interval * 1.25} ms, latency ${events.latency}")
        gatt.requestConnectionPriority(CONNECTION_PRIORITY)
        awaitFastConnection(events)
    }

    private fun challenge(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        events: Events,
        c: ByteArray
    ): Pair<ByteArray, Double> {
        val r = ByteArray(VERIFIER_CHALLENGE_SIZE)
        val rtts = (0 until VERIFIER_CHALLENGE_ROUNDS).map { round ->
            keepFast(gatt, events, round)
            val packet = ProofChallengePacket(round.toByte(), DistanceBounding.bit(c, round).toByte()).serialize()
            val sentAt = System.nanoTime()
            gatt.send(characteristic, packet)
            val received = events.awaitPacket(ProofChallengeResponsePacket.PACKET_TYPE)
            val response = ProofChallengeResponsePacket.deserialize(received.packet)
            check(response.bitIndex.toInt() == round) { "Answer to round ${response.bitIndex} instead of $round" }

            val bit = (response.bitValue.toInt() and 1) shl (7 - round % 8)
            r[round / 8] = r[round / 8] or bit.toByte()
            (received.at - sentAt) / 1_000_000.0
        }
        Log.i(
            TAG,
            "RTTs in ms (priority $CONNECTION_PRIORITY, interval ${events.interval * 1.25} ms, latency ${events.latency}): " +
                rtts.joinToString(" ") { "%.3f".format(Locale.ROOT, it) }
        )
        val sorted = rtts.sorted()
        val median = (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2
        return r to median
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun BluetoothGatt.send(characteristic: BluetoothGattCharacteristic, packet: ByteArray) {
        characteristic.value = packet
        characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        check(writeCharacteristic(characteristic)) { "Packet not sent" }
    }

    private fun Events.awaitPacket(type: Byte): Event.Received {
        val event = await<Event.Received>(EXCHANGE_STEP_TIMEOUT_MS)
        check(extractPacketType(event.packet) == type) { "Unexpected packet" }
        return event
    }
}
