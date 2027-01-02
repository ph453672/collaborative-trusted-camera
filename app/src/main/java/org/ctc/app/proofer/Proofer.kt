package org.ctc.app.proofer

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.annotation.WorkerThread
import androidx.core.content.ContextCompat
import org.ctc.app.api.VerifierApi
import org.ctc.app.auth.AuthManager
import org.ctc.app.ble.ExchangeLock
import org.ctc.camera.CaptureClock
import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_ROUNDS
import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_SIZE
import org.ctc.app.crypto.CryptoManager
import org.ctc.app.dto.EncryptedLocationProofDTO
import org.ctc.app.dto.LocationProofRequestDTO
import org.ctc.app.dto.VerificationResultDTO
import org.ctc.app.location.LocationManager
import org.ctc.shared.locationproof.DistanceBounding
import org.ctc.app.locationproof.LocationProofStatus
import org.ctc.app.locationproof.LocationProofStatusStore
import org.ctc.shared.packets.AdvertisementPacket
import org.ctc.shared.packets.ProofChallengePacket
import org.ctc.shared.packets.ProofChallengeResponsePacket
import org.ctc.shared.packets.ProofInitAckPacket
import org.ctc.shared.packets.ProofInitPacket
import org.ctc.shared.packets.ProofRequestPacket
import org.ctc.shared.packets.ProofRequestPayload
import org.ctc.shared.packets.ProofRequestPullPacket
import org.ctc.shared.packets.ProofResultAckPacket
import org.ctc.shared.packets.ProofResultPacket
import org.ctc.shared.packets.formatRequestTag
import org.ctc.shared.packets.requestTag
import org.ctc.app.ui.group.GroupManager
import org.ctc.shared.utils.extractPacketType
import org.ctc.shared.utils.randomLongBytes
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@SuppressLint("MissingPermission")
class Proofer(
    private val context: Context,
    private val api: VerifierApi,
    private val crypto: CryptoManager,
    private val locationManager: LocationManager,
    private val auth: AuthManager,
    private val groupManager: GroupManager,
    private val proofStatusStore: LocationProofStatusStore
) {
    /**
     * Announced to all witnesses. Each of them gets its own request for it: whoever saw the answers of two exchanges
     * with the same a and b would know both.
     */
    private class Announcement(val proofId: UUID, val userId: UUID, val lat: Double, val lon: Double) {
        val prepared = AtomicReference<Request?>()
    }

    private class Request(val packet: ProofRequestPacket, val a: ByteArray, val b: ByteArray) {
        val createdAt = CaptureClock.now()
    }

    private class Exchange(val request: Request, val h: ByteArray, val startedAt: Long) {
        var nextRound = 0
    }

    private val advertiser = BleAdvertiser(context)
    private var running = false
    @Volatile private var renewedWhileWitness = false

    @Volatile
    private var current: Announcement? = null

    @Volatile
    private var previous: Announcement? = null

    private val exchangeThread = Executors.newSingleThreadExecutor()
    private val exchanges = mutableMapOf<BluetoothDevice, Exchange>()
    private val handedOut = mutableMapOf<BluetoothDevice, Request>()

    private val announcer = Executors.newSingleThreadScheduledExecutor()

    private fun updateAdvertisement() {
        announcer.execute(::broadcastSafely)
        announcer.schedule(::broadcastSafely, PROVER_HOLD_MS + 200, TimeUnit.MILLISECONDS)
    }

    private fun broadcastSafely() {
        val again = renewedWhileWitness && !ExchangeLock.witness.isBusy()
        if (again) renewedWhileWitness = false
        runCatching { broadcast(again) }.onFailure { Log.e(TAG, "Advertisement not updated", it) }
    }

    init {
        ExchangeLock.prover.onChange = ::updateAdvertisement
        // A request renewed while this phone is connected as a witness can stay invisible (Pixel 6), so it is announced
        // again afterwards.
        ExchangeLock.witness.onChange = ::updateAdvertisement
        announcer.scheduleWithFixedDelay(::releaseIdleLinks, RELEASE_INTERVAL_MS, RELEASE_INTERVAL_MS, TimeUnit.MILLISECONDS)
        groupManager.addOnGroupChangedListener {
            runCatching { broadcast() }.onFailure { Log.e(TAG, "Group change not announced", it) }
        }
    }

    private fun releaseIdleLinks() {
        runCatching { advertiser.releaseIdleLinks() }.onFailure { Log.w(TAG, "Unused links not released: ${it.message}") }
    }

    @Synchronized
    fun start() {
        running = true
    }

    @Synchronized
    fun stop() {
        running = false
        current = null
        previous = null
        advertiser.stop()
        exchangeThread.execute { exchanges.keys.toList().forEach(::finishExchange) }
    }

    @WorkerThread
    fun requestNewProof(): Boolean {
        val userId = auth.getCurrentUser()?.userId ?: return failed("not logged in")
        if (!crypto.isKeyRegistered()) return failed("key not registered")
        val (lat, lon) = locationManager.getLocation() ?: return failed("no location")
        val proofId = try {
            api.requestLocationProof(LocationProofRequestDTO(lat, lon)).execute().body()?.proofId
        } catch (e: IOException) {
            return failed(e.message)
        } ?: return failed("rejected by the server")

        val announcement = Announcement(proofId, userId, lat, lon).apply { prepared.set(createRequest(this)) }
        synchronized(this) {
            if (!running) return false
            previous = current
            current = announcement
            renewedWhileWitness = ExchangeLock.witness.isBusy()
            broadcast()
        }
        return true
    }

    private fun failed(reason: String?): Boolean {
        Log.w(TAG, "No new proof request: $reason")
        return false
    }

    private fun createRequest(announcement: Announcement): Request {
        val a = randomLongBytes(VERIFIER_CHALLENGE_SIZE)
        val b = randomLongBytes(VERIFIER_CHALLENGE_SIZE)
        val unsigned = with(announcement) { ProofRequestPayload(a, b, userId, lat, lon, signature = byteArrayOf()) }
        val signed = unsigned.copy(signature = crypto.sign(unsigned.serializeForSigning()))
        return Request(ProofRequestPacket(announcement.proofId, crypto.encryptForServer(signed.serialize())), a, b)
    }

    private fun prepareNext() {
        announcer.execute {
            val announcement = current ?: return@execute
            if (announcement.prepared.get() != null) return@execute
            runCatching { announcement.prepared.compareAndSet(null, createRequest(announcement)) }
                .onFailure { Log.w(TAG, "Next request not prepared: ${it.message}") }
        }
    }

    @Synchronized
    private fun broadcast(again: Boolean = false) {
        val announcement = current ?: return
        if (ExchangeLock.prover.isBusy() && !ExchangeLock.serverCoordinates) {
            advertiser.pause()
            return
        }
        val payload = AdvertisementPacket(announcement.proofId.requestTag(), groupManager.currentGroup.value?.id).serialize()
        if (advertiser.isRunning()) {
            advertiser.updatePayload(payload, ::onAdvertiserError, again)
        } else if (!advertiser.isStarting()) {
            advertiser.start(
                payload, { device, _, _, value -> onWrite(device, value) }, ::onAdvertiserError, ::updateAdvertisement, ::onDisconnected
            )
        }
    }

    private fun onAdvertiserError(error: BleError) {
        Log.e(TAG, "Advertising failed: $error")
        if (error is BleError.AdvertiserNotSupported) {
            ContextCompat.getMainExecutor(context).execute {
                Toast.makeText(context, "This device does not support BLE advertising.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun onWrite(device: BluetoothDevice, packet: ByteArray): Int {
        exchangeThread.execute {
            try {
                handlePacket(device, packet)
            } catch (e: Exception) {
                Log.e(TAG, "Exchange with ${device.address} failed: ${e.message}")
                finishExchange(device)
            }
        }
        return BluetoothGatt.GATT_SUCCESS
    }

    private fun handlePacket(device: BluetoothDevice, packet: ByteArray) {
        when (val type = extractPacketType(packet)) {
            ProofRequestPullPacket.PACKET_TYPE -> sendRequest(device, ProofRequestPullPacket.deserialize(packet).requestTag)
            ProofInitPacket.PACKET_TYPE -> startExchange(device, ProofInitPacket.deserialize(packet))
            ProofChallengePacket.PACKET_TYPE -> answer(device, ProofChallengePacket.deserialize(packet))
            ProofResultPacket.PACKET_TYPE -> {
                val result = ProofResultPacket.deserialize(packet)
                finishExchange(device)
                advertiser.notifyDevice(device, ProofResultAckPacket.serialize())
                submit(result)
            }
            else -> Log.w(TAG, "Unknown packet $type from ${device.address}")
        }
    }

    private fun sendRequest(device: BluetoothDevice, requestTag: Long) {
        if (ExchangeLock.prover.isBusy()) {
            Log.d(TAG, "Busy, not answering ${device.address}")
            return
        }
        val announcement = listOfNotNull(current, previous).firstOrNull { it.proofId.requestTag() == requestTag } ?: run {
            Log.d(TAG, "Unknown request ${formatRequestTag(requestTag)} from ${device.address}")
            return
        }
        val request = announcement.prepared.getAndSet(null) ?: createRequest(announcement)
        handedOut.values.removeIf { CaptureClock.now() - it.createdAt > HANDED_OUT_TIMEOUT_MS }
        handedOut[device] = request
        advertiser.notifyDevice(device, request.packet.serialize())
    }

    private fun startExchange(device: BluetoothDevice, packet: ProofInitPacket) {
        val now = CaptureClock.now()
        exchanges.values.removeIf { now - it.startedAt > EXCHANGE_TIMEOUT_MS }
        val request = handedOut.remove(device)?.takeIf { it.packet.proofRequestId == packet.proofRequestId } ?: run {
            Log.d(TAG, "No request handed out to ${device.address}")
            return
        }
        if (!ExchangeLock.prover.tryAcquire(device.address, PROVER_HOLD_MS)) {
            Log.d(TAG, "Busy, not answering ${device.address}")
            return
        }
        exchanges[device] = Exchange(request, packet.h, now)
        advertiser.notifyDevice(device, ProofInitAckPacket.serialize())
    }

    private fun onDisconnected(device: BluetoothDevice) {
        exchangeThread.execute { if (device in exchanges) finishExchange(device) }
    }

    private fun finishExchange(device: BluetoothDevice) {
        exchanges.remove(device)
        ExchangeLock.prover.release(device.address)
        prepareNext()
    }

    private fun answer(device: BluetoothDevice, packet: ProofChallengePacket) {
        val exchange = exchanges[device] ?: return
        val round = packet.bitIndex.toInt()
        // Whoever could ask twice for a round would learn a and b.
        require(round == exchange.nextRound && round < VERIFIER_CHALLENGE_ROUNDS) { "Unexpected round $round" }
        exchange.nextRound++
        val bit = with(exchange) { DistanceBounding.answer(request.a, request.b, h, round, packet.bitValue.toInt()) }
        advertiser.notifyDevice(device, ProofChallengeResponsePacket(packet.bitIndex, bit.toByte()).serialize())
    }

    private fun submit(packet: ProofResultPacket) {
        api.submitLocationProof(EncryptedLocationProofDTO(packet.serialize()))
            .enqueue(object : Callback<VerificationResultDTO> {
                override fun onResponse(call: Call<VerificationResultDTO>, response: Response<VerificationResultDTO>) {
                    val validUntil = response.body()?.verifiesUntil
                    if (validUntil == null) {
                        Log.e(TAG, "Proof rejected: ${response.code()} ${response.errorBody()?.string()}")
                        return
                    }
                    proofStatusStore.updateStatus(LocationProofStatus(validUntil.toInstant().toEpochMilli()))
                    Log.i(TAG, "Proof accepted")
                }

                override fun onFailure(call: Call<VerificationResultDTO>, t: Throwable) {
                    Log.e(TAG, "Proof not submitted: ${t.message}")
                }
            })
    }

    private companion object {
        const val TAG = "Proofer"
        const val EXCHANGE_TIMEOUT_MS = 15_000L
        const val HANDED_OUT_TIMEOUT_MS = 5 * 60_000L
        const val PROVER_HOLD_MS = 3_000L
        const val RELEASE_INTERVAL_MS = 2_000L
    }
}
