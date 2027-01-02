package org.ctc.api

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.ctc.shared.attestation.FakeAttestation
import org.ctc.shared.c2pa.C2paReport
import org.ctc.api.Application
import org.ctc.api.persistence.entity.UserEntity
import org.ctc.api.persistence.repository.CaptureContextRepository
import org.ctc.api.persistence.repository.ImageRepository
import org.ctc.api.persistence.repository.SceneRepository
import org.ctc.api.persistence.repository.UserRepository
import org.ctc.api.scheduler.SceneFinalizationScheduler
import org.ctc.api.service.C2paService
import org.ctc.api.service.CryptoService
import org.ctc.api.service.IpfsService
import org.ctc.api.service.LocationProofService
import org.ctc.api.service.PolygonService
import org.ctc.api.service.attestation.RevocationList
import org.ctc.api.service.sync.TimeSyncService
import org.ctc.api.testutil.PhotoUtil
import org.ctc.shared.constants.SystemConstants.AGGREGATOR_UPLOAD_ACCEPTANCE_WINDOW
import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_ROUNDS
import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_SIZE
import org.ctc.shared.constants.SystemConstants.VERIFIER_MAX_MEDIAN_PROOF_RTT
import org.ctc.shared.locationproof.DistanceBounding
import org.ctc.shared.packets.ProofRequestPacket
import org.ctc.shared.packets.ProofRequestPayload
import org.ctc.shared.packets.ProofResultPacket
import org.ctc.shared.packets.ProofResultPayload
import org.ctc.shared.time.CaptureTiming
import org.ctc.shared.utils.CryptoUtils
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.security.oauth2.jwt.BadJwtException
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.multipart.MultipartFile
import org.web3j.protocol.core.methods.response.TransactionReceipt
import java.io.File
import java.math.BigInteger
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.net.http.WebSocket
import java.security.cert.X509Certificate
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Base64
import java.util.UUID
import java.util.concurrent.CompletionStage
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

@SpringBootTest(
    classes = [Application::class],
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = [
        "spring.datasource.url=jdbc:h2:mem:flow;MODE=MySQL;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false",
        "app.sync.interval-ms=100"
    ]
)
@Import(ServerFlowTest.Replacements::class)
class ServerFlowTest : AbstractTest() {

    @TestConfiguration
    class Replacements {
        @Bean
        @Primary
        fun jwtDecoder() = JwtDecoder { token ->
            val user = runCatching { UUID.fromString(token) }.getOrElse { throw BadJwtException("Unknown token") }
            Jwt.withTokenValue(token).header("alg", "none").subject(user.toString()).build()
        }

        @Bean
        @Primary
        fun fakeIpfs() = FakeIpfs()

        @Bean
        @Primary
        fun fakeChain() = FakeChain()

        @Bean
        @Primary
        fun noRevocations(): RevocationList = object : RevocationList() {
            override fun contains(certificate: X509Certificate) = false
        }
    }

    class FakeIpfs : IpfsService() {
        val files = ConcurrentHashMap<String, ByteArray>()
        override fun uploadFile(file: MultipartFile) = store(file.bytes)
        override fun uploadJson(json: String, fileName: String) = store(json.toByteArray())
        private fun store(content: ByteArray) = "Qm${UUID.randomUUID()}".replace("-", "").also { files[it] = content }
    }

    class FakeChain : PolygonService() {
        val scenes = ConcurrentHashMap<String, String>()

        @Volatile
        var available = false

        @Volatile
        var failures = 0

        override fun canStore() = available
        override fun getScene(uuid: String) = scenes[uuid].orEmpty() to BigInteger.ZERO
        override fun addScene(uuid: String, ipfsRootHash: String): TransactionReceipt {
            if (failures > 0) {
                failures--
                throw IllegalStateException("chain is down")
            }
            scenes[uuid] = ipfsRootHash
            return TransactionReceipt()
        }
    }

    @LocalServerPort
    var port = 0

    @Value("\${app.attestation.signatureDigest}")
    lateinit var signatureDigest: String

    @Autowired
    lateinit var users: UserRepository

    @Autowired
    lateinit var scenes: SceneRepository

    @Autowired
    lateinit var images: ImageRepository

    @Autowired
    lateinit var contexts: CaptureContextRepository

    @Autowired
    lateinit var proofs: LocationProofService

    @Autowired
    lateinit var timeSync: TimeSyncService

    @Autowired
    lateinit var transactions: PlatformTransactionManager

    @Autowired
    lateinit var crypto: CryptoService

    @Autowired
    lateinit var c2pa: C2paService

    @Autowired
    lateinit var ipfs: FakeIpfs

    @Autowired
    lateinit var chain: FakeChain

    private val http: HttpClient = HttpClient.newHttpClient()
    private val phones = mutableListOf<Phone>()
    private lateinit var alice: Phone
    private lateinit var bob: Phone

    @BeforeEach
    fun registerPhones() {
        chain.available = false
        alice = registeredPhone()
        bob = registeredPhone(clockError = 5_000)
    }

    @AfterEach
    fun cleanUp() {
        phones.forEach { it.disconnect() }
        phones.clear()
        scenes.saveAll(scenes.findAll().onEach { it.finalized = true })
    }

    private fun registeredPhone(clockError: Long = 0) = newPhone(clockError).also { it.registerKey() }

    private fun newPhone(clockError: Long = 0): Phone {
        val id = UUID.randomUUID()
        users.save(UserEntity().apply {
            this.id = id
            displayName = "Test"
        })
        return Phone(id, clockError).also(phones::add)
    }

    private fun groupOf(vararg members: Phone): String {
        val group = members.first().createGroup()
        members.drop(1).forEach { it.expect(200, "POST", "/api/group/$group") }
        members.forEach { it.connect() }
        return group
    }

    private inner class Publisher {
        private var ahead = Duration.ZERO
        private val clock = object : Clock() {
            override fun instant(): Instant = Instant.now().plus(ahead)
            override fun getZone(): ZoneId = ZoneOffset.UTC
            override fun withZone(zone: ZoneId) = this
        }
        private val scheduler = SceneFinalizationScheduler(
            scenes, images, ipfs, chain, crypto, c2pa, contexts, proofs, clock
        )

        fun publishAfter(time: Duration, scene: UUID): String? {
            ahead = time
            chain.available = true
            TransactionTemplate(transactions).executeWithoutResult { scheduler.finalizeScenes() }
            chain.available = false
            return chain.scenes[scene.toString()]
        }
    }

    private val afterUploads = Duration.ofMillis(AGGREGATOR_UPLOAD_ACCEPTANCE_WINDOW).plusSeconds(15)

    @Test
    fun `without a login only the documentation is open`() {
        val protectedPaths = listOf(
            "GET" to "/api/cert", "POST" to "/api/cert/challenge", "POST" to "/api/cert/challenge/submit",
            "POST" to "/api/group", "GET" to "/api/group", "POST" to "/api/group/${UUID.randomUUID()}",
            "DELETE" to "/api/group/leave", "POST" to "/api/group/capture", "POST" to "/api/image?sceneId=${UUID.randomUUID()}",
            "POST" to "/api/location-proof", "POST" to "/api/location-proof/submit", "POST" to "/crash-reports", "GET" to "/ws"
        )
        for ((method, path) in protectedPaths) {
            for (token in listOf(null, "forged")) {
                val status = request(method, path, token).statusCode()
                assertTrue(status == 401 || (token == null && status == 403), "$method $path with token $token: $status")
            }
        }
        assertEquals(200, request("GET", "/v3/api-docs", null).statusCode())
    }

    @Test
    fun `two phones take a scene, confirm each other and publish it`() {
        groupOf(alice, bob)
        alice.proveLocation(witness = bob)
        bob.proveLocation(witness = alice)
        alice.expect(204, "POST", "/api/group/capture")

        val scene = alice.takePhoto()
        assertEquals(scene, bob.takePhoto())

        assertNull(Publisher().publishAfter(Duration.ofSeconds(50), scene), "Uploads are still possible")
        val published = json(ipfs.files.getValue(Publisher().publishAfter(afterUploads, scene)!!))
        assertEquals("Test group", published["name"].asText())
        assertEquals(2, published["images"].size())
        for (hash in published["images"]) {
            val report = c2pa.read(ipfs.files.getValue(hash.asText()))!!
            assertTrue(report.isVerified, "${report.problems}")
            assertTiming(report)
            assertEquals(1, report.serverMetadata!!["witnesses"].size())
            assertTrue(report.serverMetadata!!["device_attestation"]["verified_boot"].asBoolean())
        }
        val root = String(ipfs.files.getValue(published["rootCertificate"].asText()))
        assertEquals(crypto.getCaCertificatePem(), root)
    }

    private fun assertTiming(report: C2paReport) {
        val delta = report.serverMetadata!!["capture_time"]["scene_image_delta_ms"].asLong()
        assertTrue(delta in 0..400, "Deviation from the target time: $delta ms")
    }

    @Test
    fun `a failed publication is repeated and not stored twice`() {
        groupOf(alice)
        alice.expect(204, "POST", "/api/group/capture")
        val scene = alice.takePhoto()

        val publisher = Publisher()
        chain.failures = 1
        assertNull(publisher.publishAfter(afterUploads, scene))
        assertFalse(scenes.findById(scene).get().finalized!!)
        assertNull(publisher.publishAfter(afterUploads, scene), "Waits before the next attempt")

        val stored = publisher.publishAfter(afterUploads.plusSeconds(40), scene)
        assertTrue(stored != null && scenes.findById(scene).get().finalized!!)
        assertEquals(stored, publisher.publishAfter(afterUploads.plusSeconds(400), scene))
    }

    @Test
    fun `a scene whose answer from the chain got lost is not stored again`() {
        groupOf(alice)
        alice.expect(204, "POST", "/api/group/capture")
        val scene = alice.takePhoto()

        val publisher = Publisher()
        chain.failures = 1
        publisher.publishAfter(afterUploads, scene)
        chain.scenes[scene.toString()] = "stored before"
        assertEquals("stored before", publisher.publishAfter(afterUploads.plusSeconds(40), scene))
        assertTrue(scenes.findById(scene).get().finalized!!)
    }

    @Test
    fun `a scene without photos is closed and costs nothing`() {
        groupOf(alice)
        alice.expect(204, "POST", "/api/group/capture")
        val scene = alice.awaitTrigger().scene
        assertNull(Publisher().publishAfter(afterUploads, scene))
        assertTrue(scenes.findById(scene).get().finalized!!)
    }

    @Test
    fun `the button is locked only while a countdown is running`() {
        groupOf(alice, bob)
        alice.expect(204, "POST", "/api/group/capture")
        assertEquals("A capture is already running", bob.expect(409, "POST", "/api/group/capture")["message"].asText())
        assertEquals(alice.awaitTrigger().scene, bob.awaitTrigger().scene)

        Thread.sleep(3_100)
        bob.expect(204, "POST", "/api/group/capture")
    }

    @Test
    fun `without a connection the user learns why nothing happens`() {
        alice.createGroup()
        val answer = alice.expect(503, "POST", "/api/group/capture")
        assertTrue(answer["message"].asText().contains("synchronized"))
    }

    @Test
    fun `phones outside of the group are not triggered and can not upload`() {
        groupOf(alice)
        bob.createGroup()
        bob.connect()
        alice.expect(204, "POST", "/api/group/capture")
        val trigger = alice.awaitTrigger()
        assertNull(bob.triggers.poll(500, TimeUnit.MILLISECONDS))
        assertEquals(403, bob.upload(trigger.scene, bob.photo(trigger)).statusCode())
        assertEquals(200, alice.upload(trigger.scene, alice.photo(trigger)).statusCode())
    }

    @Test
    fun `leaving the group ends the triggers`() {
        groupOf(alice, bob)
        bob.expect(204, "DELETE", "/api/group/leave")
        alice.expect(204, "POST", "/api/group/capture")
        alice.awaitTrigger()
        assertNull(bob.triggers.poll(500, TimeUnit.MILLISECONDS))
        bob.expect(409, "POST", "/api/group/capture")
    }

    @Test
    fun `only the own, unchanged and first photo is accepted`() {
        groupOf(alice, bob)
        alice.expect(204, "POST", "/api/group/capture")
        val trigger = alice.awaitTrigger()
        val photo = alice.photo(trigger)

        assertEquals(422, alice.upload(trigger.scene, bob.photo(trigger)).statusCode(), "signed by another phone")
        val changed = photo.clone().also { it[it.size - 200] = (it[it.size - 200] + 1).toByte() }
        assertEquals(422, alice.upload(trigger.scene, changed).statusCode(), "changed afterwards")
        assertEquals(422, alice.upload(trigger.scene, "no photo".toByteArray()).statusCode(), "not a photo")
        assertEquals(422, alice.upload(trigger.scene, alice.photo(trigger, lat = LAT + 1)).statusCode(), "taken elsewhere")
        assertEquals(422, alice.upload(trigger.scene, alice.photo(trigger.copy(scene = UUID.randomUUID()))).statusCode(), "other scene")

        assertEquals(200, alice.upload(trigger.scene, photo).statusCode())
        assertEquals(200, alice.upload(trigger.scene, photo).statusCode(), "repeated after a lost answer")
        assertEquals(409, alice.upload(trigger.scene, alice.photo(trigger)).statusCode(), "second photo")
        assertEquals(404, alice.upload(UUID.randomUUID(), photo).statusCode(), "unknown scene")
    }

    @Test
    fun `a new key makes photos of the old one worthless`() {
        groupOf(alice)
        alice.expect(204, "POST", "/api/group/capture")
        val trigger = alice.awaitTrigger()
        val old = alice.photo(trigger)
        alice.registerKey()
        assertEquals(422, alice.upload(trigger.scene, old).statusCode())
        assertEquals(200, alice.upload(trigger.scene, alice.photo(trigger)).statusCode())
    }

    @Test
    fun `a phone that is not trusted gets no certificate and learns the reason`() {
        val phone = newPhone()
        val answer = phone.submitKey(claims().copy(deviceLocked = false))
        assertEquals(403, answer.statusCode())
        assertTrue(json(answer.body().toByteArray())["message"].asText().isNotBlank())
        assertEquals(404, phone.call("GET", "/api/cert").statusCode())
    }

    @Test
    fun `an unregistered phone gets a clear answer`() {
        val phone = newPhone()
        assertEquals("No public key registered", phone.expect(404, "POST", "/api/group", GROUP)["message"].asText())
        assertEquals("No public key registered", phone.expect(404, "POST", "/api/group/capture")["message"].asText())
    }

    @Test
    fun `invalid requests are the fault of the client`() {
        alice.expect(400, "POST", "/api/group", GROUP + ("name" to " "))
        assertEquals("Group name is too long", alice.expect(400, "POST", "/api/group", GROUP + ("name" to "x".repeat(256)))["message"].asText())
        alice.expect(400, "POST", "/api/group", GROUP + ("description" to ""))
        alice.expect(400, "POST", "/api/group", GROUP - "location")
        alice.expect(400, "GET", "/api/group/no-id")
        alice.expect(404, "GET", "/api/group/${UUID.randomUUID()}")
        alice.expect(404, "POST", "/api/group/${UUID.randomUUID()}")
        assertEquals(400, request("POST", "/api/group", alice.token, "{ broken").statusCode())
        assertEquals(404, alice.call("GET", "/does-not-exist").statusCode())
    }

    @Test
    fun `names keep umlauts and emojis`() {
        val group = alice.expect(200, "POST", "/api/group", GROUP + ("name" to "Café 🎉 \"Quote\""))
        assertEquals("Café 🎉 \"Quote\"", bob.expect(200, "GET", "/api/group/${group["id"].asText()}")["name"].asText())
    }

    @Test
    fun `an ordinary reconnect does not lose the phone`() {
        groupOf(alice)
        alice.disconnect()
        alice.connect()
        alice.expect(204, "POST", "/api/group/capture")
        alice.awaitTrigger()
        assertNull(alice.triggers.poll(300, TimeUnit.MILLISECONDS), "triggered twice")
    }

    @Test
    fun `broken messages do not end the connection`() {
        groupOf(alice)
        for (message in listOf("ping", "", "{", "[]", "null", """{"type":5}""", """{"type":"time_sync_response"}""", """{"type":"request_seen","payload":{}}""")) {
            alice.send(message)
        }
        alice.expect(204, "POST", "/api/group/capture")
        alice.awaitTrigger()
    }

    private data class Trigger(val scene: UUID, val captureTime: Long)

    private fun claims() = FakeAttestation.Claims(
        "org.ctc.app",
        signatureDigest.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    )

    private fun request(method: String, path: String, token: String?, body: String? = null): HttpResponse<String> {
        val request = HttpRequest.newBuilder(URI("http://localhost:$port$path"))
            .header("Content-Type", if (path == "/crash-reports") "text/plain" else "application/json")
            .method(method, body?.let(BodyPublishers::ofString) ?: BodyPublishers.noBody())
        token?.let { request.header("Authorization", "Bearer $it") }
        return http.send(request.build(), BodyHandlers.ofString())
    }

    private inner class Phone(val userId: UUID, private val clockError: Long) {
        val token = userId.toString()
        val triggers = LinkedBlockingQueue<Trigger>()
        private var keys = CryptoUtils.generateKeyPair()
        private lateinit var certificate: String
        private var socket: WebSocket? = null
        private val synced = AtomicInteger()

        private fun clock() = System.currentTimeMillis() + clockError

        fun call(method: String, path: String, body: Any? = null) =
            request(method, path, token, body?.let(mapper::writeValueAsString))

        fun expect(status: Int, method: String, path: String, body: Any? = null): JsonNode {
            val answer = call(method, path, body)
            assertEquals(status, answer.statusCode(), "$method $path: ${answer.body()}")
            return json(answer.body().ifEmpty { "{}" }.toByteArray())
        }

        fun submitKey(claims: FakeAttestation.Claims): HttpResponse<String> {
            keys = CryptoUtils.generateKeyPair()
            val challenge = expect(201, "POST", "/api/cert/challenge")
            val nonce = Base64.getDecoder().decode(challenge["nonce"].asText())
            val encoder = Base64.getEncoder()
            return call("POST", "/api/cert/challenge/submit", mapOf(
                "challengeId" to challenge["challengeId"].asText(),
                "signatureBase64" to encoder.encodeToString(CryptoUtils.sign(nonce, keys.private)),
                "certificateChain" to attestation.chain(keys.public, nonce, claims).map { encoder.encodeToString(it.encoded) }
            ))
        }

        fun registerKey() {
            val answer = submitKey(claims())
            assertEquals(200, answer.statusCode(), answer.body())
            certificate = json(answer.body().toByteArray())["certificatePem"].asText()
        }

        fun createGroup(): String = expect(200, "POST", "/api/group", GROUP)["id"].asText()

        fun connect() {
            synced.set(0)
            val listener = object : WebSocket.Listener {
                private val buffer = StringBuilder()
                override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                    buffer.append(data)
                    if (last) handle(webSocket, json(buffer.toString().toByteArray()).also { buffer.clear() })
                    webSocket.request(1)
                    return null
                }
            }
            socket = http.newWebSocketBuilder().header("Authorization", "Bearer $token")
                .buildAsync(URI("ws://localhost:$port/ws"), listener).get(10, TimeUnit.SECONDS)
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
            while (synced.get() < 3) {
                check(System.nanoTime() < deadline) { "No time sync" }
                Thread.sleep(20)
            }
        }

        private fun handle(webSocket: WebSocket, message: JsonNode) {
            val payload = message["payload"]
            when (message["type"].asText()) {
                "capture" -> triggers += Trigger(UUID.fromString(payload["sceneId"].asText()), payload["captureTime"].asDouble().toLong())
                "time_sync_request" -> {
                    val now = clock()
                    webSocket.sendText(
                        """{"type":"time_sync_response","payload":{"syncId":"${payload["syncId"].asText()}","t1":${payload["t1"]},"t2":$now,"t3":$now}}""",
                        true
                    )
                    synced.incrementAndGet()
                }
            }
        }

        fun send(message: String) {
            socket!!.sendText(message, true).get(5, TimeUnit.SECONDS)
        }

        fun disconnect() {
            socket?.sendClose(WebSocket.NORMAL_CLOSURE, "")?.exceptionally { null }?.get(5, TimeUnit.SECONDS)
            socket = null
        }

        fun awaitTrigger(): Trigger = triggers.poll(5, TimeUnit.SECONDS) ?: throw AssertionError("No trigger")

        fun photo(trigger: Trigger, lat: Double = LAT): ByteArray {
            val timing = CaptureTiming(trigger.captureTime, trigger.captureTime + 10, 8.0, trigger.captureTime + 600, 0)
            return PhotoUtil.signedPhoto(
                "Test", crypto.getCaCertificatePem(), certificate, keys.private,
                trigger.scene, userId, lat, LON, Instant.ofEpochMilli(timing.capturedAt), timing
            )
        }

        fun takePhoto(): UUID {
            val trigger = awaitTrigger()
            val answer = upload(trigger.scene, photo(trigger))
            assertEquals(200, answer.statusCode(), answer.body())
            return trigger.scene
        }

        fun upload(scene: UUID, photo: ByteArray): HttpResponse<String> {
            val boundary = "----${UUID.randomUUID()}"
            val head = "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"photo.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n"
            val request = HttpRequest.newBuilder(URI("http://localhost:$port/api/image?sceneId=$scene"))
                .header("Authorization", "Bearer $token")
                .header("Content-Type", "multipart/form-data; boundary=$boundary")
                .POST(BodyPublishers.ofByteArray(head.toByteArray() + photo + "\r\n--$boundary--\r\n".toByteArray()))
            return http.send(request.build(), BodyHandlers.ofString())
        }

        fun proveLocation(witness: Phone) {
            val id = UUID.fromString(expect(201, "POST", "/api/location-proof", mapOf("lat" to LAT, "lon" to LON))["proofId"].asText())
            val a = Random.nextBytes(VERIFIER_CHALLENGE_SIZE)
            val b = Random.nextBytes(VERIFIER_CHALLENGE_SIZE)
            val unsigned = ProofRequestPayload(a, b, userId, LAT, LON, byteArrayOf())
            val signed = unsigned.copy(signature = CryptoUtils.sign(unsigned.serializeForSigning(), keys.private))
            val request = ProofRequestPacket(id, CryptoUtils.encryptGCM(crypto.caPublicKey, signed.serialize()))
            val result = expect(200, "POST", "/api/location-proof/submit", mapOf("encryptedData" to witness.witness(request, a, b).serialize()))
            assertTrue(result["verified"].asBoolean())
        }

        private fun witness(request: ProofRequestPacket, a: ByteArray, b: ByteArray): ProofResultPacket {
            val h = Random.nextBytes(VERIFIER_CHALLENGE_SIZE)
            val c = Random.nextBytes(VERIFIER_CHALLENGE_SIZE)
            val r = ByteArray(VERIFIER_CHALLENGE_SIZE)
            for (round in 0 until VERIFIER_CHALLENGE_ROUNDS) {
                val bit = DistanceBounding.answer(a, b, h, round, DistanceBounding.bit(c, round))
                r[round / 8] = (r[round / 8].toInt() or (bit shl (7 - round % 8))).toByte()
            }
            val unsigned = ProofResultPayload(VERIFIER_MAX_MEDIAN_PROOF_RTT / 2, r, c, h, request, userId, LAT, LON, clock(), byteArrayOf())
            val signed = unsigned.copy(signature = CryptoUtils.sign(unsigned.serializeForSigning(), keys.private))
            return ProofResultPacket(CryptoUtils.encryptGCM(crypto.caPublicKey, signed.serialize()))
        }
    }

    companion object {
        private const val LAT = 51.9625101
        private const val LON = 7.6256302
        private val GROUP = mapOf(
            "name" to "Test group", "description" to "Phones of a test", "location" to mapOf("latitude" to LAT, "longitude" to LON)
        )
        private val mapper = jacksonObjectMapper()
        private val attestation = FakeAttestation()

        private fun json(content: ByteArray): JsonNode = mapper.readTree(content)

        @JvmStatic
        @DynamicPropertySource
        fun attestationRoot(registry: DynamicPropertyRegistry) {
            val root = File.createTempFile("attestation", ".pem").apply {
                deleteOnExit()
                writeText(CryptoUtils.convertCertificateToPem(attestation.root))
            }
            registry.add("app.attestation.testRoot") { root.path }
        }
    }
}
