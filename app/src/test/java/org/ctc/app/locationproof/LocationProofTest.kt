package org.ctc.app.locationproof

import org.ctc.shared.locationproof.DistanceBounding
import android.os.Looper
import org.ctc.app.FakeRadio
import org.ctc.app.api.VerifierApi
import org.ctc.app.auth.AuthManager
import org.ctc.app.auth.Principal
import org.ctc.app.ble.ExchangeLock
import org.ctc.app.ble.IdleLinks
import org.ctc.app.ble.scanner.BleScanner
import org.ctc.camera.CaptureClock
import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_ROUNDS
import org.ctc.app.context
import org.ctc.app.crypto.CryptoManager
import org.ctc.app.dto.EncryptedLocationProofDTO
import org.ctc.app.dto.LocationProofResponseDTO
import org.ctc.app.dto.VerificationResultDTO
import org.ctc.app.location.LocationManager
import org.ctc.shared.packets.AdvertisementPacket
import org.ctc.shared.packets.EncryptedPayload
import org.ctc.shared.packets.ProofChallengePacket
import org.ctc.shared.packets.ProofChallengeResponsePacket
import org.ctc.shared.packets.ProofRequestPayload
import org.ctc.shared.packets.ProofResultPacket
import org.ctc.shared.packets.ProofResultPayload
import org.ctc.shared.packets.formatRequestTag
import org.ctc.shared.packets.requestTag
import org.ctc.app.proofer.Proofer
import org.ctc.app.ui.group.GroupManager
import org.ctc.app.waitUntil
import org.ctc.app.witness.ProofRequestManager
import org.ctc.app.witness.ProofRequestProcessor
import org.ctc.app.witness.WitnessSelection
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.time.Duration
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeoutException
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class LocationProofTest {
    private val radio = FakeRadio()
    private val prover = UUID.randomUUID()
    private val witness = UUID.randomUUID()
    private val proofIds = CopyOnWriteArrayList<UUID>()
    private val submitted = CopyOnWriteArrayList<ProofResultPayload>()
    private val status = LocationProofStatusStore()
    private var serverRejects = false

    private val api = mock(VerifierApi::class.java) { call ->
        when (call.method.name) {
            "requestLocationProof" -> answer(Response.success(LocationProofResponseDTO(UUID.randomUUID().also(proofIds::add))))
            "submitLocationProof" -> {
                val packet = ProofResultPacket.deserialize(call.getArgument<EncryptedLocationProofDTO>(0).encryptedData)
                submitted += ProofResultPayload.deserialize(packet.encryptedPayload.ciphertext)
                answer(
                    if (serverRejects) Response.error(400, "too slow".toResponseBody())
                    else Response.success(VerificationResultDTO(true, OffsetDateTime.now().plusMinutes(5)))
                )
            }
            else -> null
        }
    }

    private val proofer = Proofer(radio.proverContext, api, crypto, locations(), users(prover), groups(), status)

    private fun <T> answer(response: Response<T>): Call<*> = mock(Call::class.java) { call ->
        when (call.method.name) {
            "execute" -> response
            "enqueue" -> {
                @Suppress("UNCHECKED_CAST")
                (call.getArgument<Callback<*>>(0) as Callback<T>).onResponse(mockedCall(), response)
                null
            }
            else -> null
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> mockedCall() = mock(Call::class.java) as Call<T>

    private fun users(id: UUID) = mock(AuthManager::class.java) { if (it.method.name == "getCurrentUser") Principal(userId = id) else null }

    private fun locations() = mock(LocationManager::class.java) { if (it.method.name.startsWith("getLocation")) 52.0 to 7.5 else null }

    private fun groups() = mock(GroupManager::class.java) { if (it.method.name == "getCurrentGroup") MutableStateFlow(null) else null }

    @Before
    fun start() {
        startKoin {
            androidContext(context)
            modules(module { single { crypto } })
        }
        proofer.start()
        assertTrue(proofer.requestNewProof())
        waitUntil { radio.announced.isNotEmpty() }
    }

    @After
    fun stop() {
        proofer.stop()
        radio.close()
        stopKoin()
        ExchangeLock.serverCoordinates = false
        ExchangeLock.prover.onChange = null
        ExchangeLock.witness.onChange = null
        IdleLinks.shared.clear()
    }

    private fun witness(address: String = "00:00:00:00:00:02", tag: Long = proofIds.last().requestTag()) =
        ProofRequestProcessor.process(tag, radio.proverSeenBy(address), witness, 52.0, 7.5)

    private fun request(result: ProofResultPayload) = ProofRequestPayload.deserialize(result.e.encryptedPayload.ciphertext)

    private fun isValid(result: ProofResultPayload) = with(request(result)) {
        DistanceBounding.areAnswersValid(nonceA, nonceB, result.h, result.c, result.r, VERIFIER_CHALLENGE_ROUNDS)
    }

    @Test
    fun `a witness confirms the prover and the prover hands the proof in`() {
        val medianRtt = witness()
        waitUntil { submitted.size == 1 }

        val result = submitted.single()
        assertTrue("the server checks the answers the same way", isValid(result))
        assertEquals(medianRtt, result.medianRtt, 0.0)
        assertEquals(proofIds.single(), result.e.proofRequestId)
        assertEquals(witness, result.deviceId)
        assertEquals(prover, request(result).deviceId)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(status.status.value!!.isVerified)
        assertEquals(listOf("00:00:00:00:00:02"), radio.closed)
    }

    @Test
    fun `a proof the server rejects does not count`() {
        serverRejects = true
        witness()
        waitUntil { submitted.size == 1 }
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(status.status.value!!.isVerified)
    }

    @Test
    fun `measures the time of an answer`() {
        radio.roundTripMs = 20
        assertEquals(20.0, witness(), 15.0)
    }

    @Test
    fun `every witness gets its own secret, otherwise two of them would know all answers`() {
        witness("00:00:00:00:00:02")
        witness("00:00:00:00:00:03")
        waitUntil { submitted.size == 2 }
        assertTrue(submitted.all(::isValid))
        val (first, second) = submitted.map(::request)
        assertNotEquals(first.nonceA.toList() + first.nonceB.toList(), second.nonceA.toList() + second.nonceB.toList())
    }

    @Test
    fun `a witness that is still on the last request can finish it`() {
        assertTrue(proofer.requestNewProof())
        witness(tag = proofIds.first().requestTag())
        waitUntil { submitted.size == 1 }
        assertEquals(proofIds.first(), submitted.single().e.proofRequestId)
    }

    @Test
    fun `an unknown request gets no answer`() {
        assertThrows(TimeoutException::class.java) { witness(tag = 42) }
        assertTrue(submitted.isEmpty())
        assertFalse(ExchangeLock.prover.isBusy())
    }

    @Test
    fun `a wrong answer is not corrected on the way`() {
        radio.changeChallengeAnswer = {
            val answer = ProofChallengeResponsePacket.deserialize(it)
            ProofChallengeResponsePacket(answer.bitIndex, (1 - answer.bitValue).toByte()).serialize()
        }
        witness()
        waitUntil { submitted.size == 1 }
        assertFalse(isValid(submitted.single()))
    }

    @Test
    fun `an answer to another round ends the attempt`() {
        radio.changeChallengeAnswer = {
            ProofChallengeResponsePacket(5, ProofChallengeResponsePacket.deserialize(it).bitValue).serialize()
        }
        assertThrows(IllegalStateException::class.java) { witness() }
        waitUntil { !ExchangeLock.prover.isBusy() }
        assertTrue(submitted.isEmpty())
    }

    @Test
    fun `no rounds on a slow connection`() {
        radio.interval = 24
        val error = assertThrows(TimeoutException::class.java) { witness() }
        assertTrue(error.message, error.message!!.startsWith("No fast connection") && "30.0 ms" in error.message!!)
    }

    @Test
    fun `gives up if no connection comes about`() {
        radio.connects = false
        assertThrows(TimeoutException::class.java) { witness() }
        assertEquals(listOf("00:00:00:00:00:02"), radio.closed)
    }

    @Test
    fun `nobody gets the same round answered twice`() {
        val attacker = radio.device("00:00:00:00:00:09")
        radio.open(attacker)
        val answers = mutableListOf<Int>()
        radio.changeChallengeAnswer = {
            answers += 1
            it
        }
        witness()
        waitUntil { submitted.size == 1 }
        val before = answers.size
        radio.write(attacker, ProofChallengePacket(0, 0).serialize())
        radio.write(attacker, ProofChallengePacket(0, 1).serialize())
        Thread.sleep(100)
        assertEquals(before, answers.size)
    }

    @Test
    fun `garbage does not stop the prover`() {
        val stranger = radio.device("00:00:00:00:00:09")
        radio.open(stranger)
        for (packet in listOf(byteArrayOf(), byteArrayOf(1), byteArrayOf(0, 1, 99), ByteArray(600), Random(1).nextBytes(40))) radio.write(stranger, packet)
        witness()
        waitUntil { submitted.size == 1 }
        assertTrue(isValid(submitted.single()))
    }

    @Test
    fun `announces a new request with its tag`() {
        assertTrue(proofer.requestNewProof())
        waitUntil { AdvertisementPacket.deserialize(radio.announced.last()).requestTag == proofIds.last().requestTag() }
    }

    @Test
    fun `releases a link nobody uses, but not every moment`() {
        val late = radio.device("00:00:00:00:00:04")
        radio.open(radio.device("headphones"))
        radio.open(late)
        radio.write(late, byteArrayOf())
        ShadowSystemClock.advanceBy(Duration.ofMillis(IdleLinks.IDLE_AFTER_MS))
        waitUntil { radio.released.isNotEmpty() }
        Thread.sleep(2_500)
        assertEquals(listOf("00:00:00:00:00:04"), radio.released)
    }

    @Test
    fun `a slow start of the announcement is not started again and again`() {
        proofer.stop()
        radio.startsAdvertising = false
        proofer.start()
        val before = radio.serversOpened.size
        assertTrue(proofer.requestNewProof())
        assertTrue(proofer.requestNewProof())
        ExchangeLock.witness.tryAcquire("other", 1_000)
        ExchangeLock.witness.release("other")
        Thread.sleep(200)
        assertEquals(before + 1, radio.serversOpened.size)

        radio.finishStart()
        waitUntil { AdvertisementPacket.deserialize(radio.announced.last()).requestTag == proofIds.last().requestTag() }
    }

    @Test
    fun `an announcement that comes up after the stop does not count`() {
        proofer.stop()
        radio.startsAdvertising = false
        proofer.start()
        assertTrue(proofer.requestNewProof())
        proofer.stop()
        radio.finishStart()
        Thread.sleep(100)

        radio.startsAdvertising = true
        proofer.start()
        val before = radio.serversOpened.size
        assertTrue(proofer.requestNewProof())
        assertEquals("needs a GATT server again", before + 1, radio.serversOpened.size)
    }

    @Test
    fun `starts again if the announcement never began`() {
        proofer.stop()
        radio.startsAdvertising = false
        proofer.start()
        assertTrue(proofer.requestNewProof())
        val before = radio.serversOpened.size
        ShadowSystemClock.advanceBy(Duration.ofSeconds(10))
        assertTrue(proofer.requestNewProof())
        assertEquals(before + 1, radio.serversOpened.size)
    }

    private fun manager(answers: MutableList<String>, selection: WitnessSelection = WitnessSelection.SERVER) =
        ProofRequestManager(users(witness), locations(), mock(BleScanner::class.java), crypto).apply {
            setSender(answers::add)
            use(selection)
        }

    private fun ProofRequestManager.see(tag: Long) =
        updateProofRequests(listOf(ProofRequestManager.Seen(tag, radio.proverSeenBy("00:00:00:00:00:02"), CaptureClock.now())))

    private fun result(tag: Long, result: String) =
        """{"type":"witness_result","payload":{"tag":"${formatRequestTag(tag)}","result":"$result"}}"""

    @Test
    fun `witnesses on its own without telling the server`() {
        val answers = CopyOnWriteArrayList<String>()
        val manager = manager(answers, WitnessSelection.RANDOM)
        try {
            manager.start()
            manager.see(proofIds.last().requestTag())
            waitUntil { submitted.size == 1 }
            assertTrue("$answers", answers.isEmpty())
        } finally {
            manager.stop()
        }
    }

    @Test
    fun `waits for the server before it witnesses and reports the result`() {
        val answers = CopyOnWriteArrayList<String>()
        val tag = proofIds.last().requestTag()
        val manager = manager(answers)
        try {
            manager.start()
            manager.see(tag)
            Thread.sleep(300)
            assertTrue("request_seen" in answers.single())
            assertTrue(submitted.isEmpty())

            manager.assigned(tag)
            waitUntil { answers.size == 2 }
            assertEquals(result(tag, "ok"), answers.last())
            waitUntil { submitted.size == 1 }

            manager.assigned(tag)
            waitUntil { answers.size == 3 }
            assertEquals("a finished request is not witnessed again", result(tag, "failed"), answers.last())
            assertEquals(1, submitted.size)
        } finally {
            manager.stop()
        }
    }

    @Test
    fun `reports a proof that was too slow`() {
        radio.roundTripMs = 45
        val answers = CopyOnWriteArrayList<String>()
        val tag = proofIds.last().requestTag()
        val manager = manager(answers)
        try {
            manager.start()
            manager.see(tag)
            manager.assigned(tag)
            waitUntil { answers.size == 2 }
            assertEquals(result(tag, "slow"), answers.last())
        } finally {
            manager.stop()
        }
    }

    private companion object {
        val crypto: CryptoManager = mock(CryptoManager::class.java) { call ->
            when (call.method.name) {
                "isKeyRegistered" -> true
                "sign" -> byteArrayOf(7)
                "encryptForServer" -> EncryptedPayload(byteArrayOf(1), byteArrayOf(2), call.getArgument(0))
                else -> null
            }
        }
    }
}
