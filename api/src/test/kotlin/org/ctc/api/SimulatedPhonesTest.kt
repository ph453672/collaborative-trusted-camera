package org.ctc.api

import com.fasterxml.jackson.databind.JsonNode
import org.ctc.shared.attestation.FakeAttestation
import org.ctc.shared.auth.Pkce
import org.ctc.c2pa.C2pa
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.ctc.api.testutil.PhotoUtil
import org.ctc.shared.constants.SystemConstants.BASE_URL
import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_ROUNDS
import org.ctc.shared.constants.SystemConstants.VERIFIER_CHALLENGE_SIZE
import org.ctc.shared.locationproof.DistanceBounding
import org.ctc.shared.packets.ProofRequestPacket
import org.ctc.shared.packets.ProofRequestPayload
import org.ctc.shared.packets.ProofResultPacket
import org.ctc.shared.packets.ProofResultPayload
import org.ctc.shared.utils.BlockchainUtils
import org.ctc.shared.time.CaptureTiming
import org.ctc.shared.utils.CryptoUtils
import org.ctc.shared.utils.FileUtils
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.io.File
import java.net.CookieManager
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.net.http.WebSocket
import java.security.PublicKey
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.random.Random

@EnabledIfEnvironmentVariable(named = "CTC_TEST_USERS", matches = ".+")
class SimulatedPhonesTest {

    @Test
    fun `two phones take a scene and publish it`() {
        val (first, second) = System.getenv("CTC_TEST_USERS").split(",").map { it.split(":") }
        val a = Phone(first[0], first[1], clockError = 0)
        val b = Phone(second[0], second[1], clockError = 7_000)
        val phones = listOf(a, b)

        phones.forEach { it.login(); it.registerKey(); it.connect() }
        phones.forEach { it.waitForTimeSync(samples = 5) }

        val group = a.api("POST", "/api/group", mapOf(
            "name" to "Test",
            "description" to "Two simulated phones",
            "location" to mapOf("latitude" to LAT, "longitude" to LON)
        ))!!.get("id").asText()
        b.api("POST", "/api/group/$group")
        step("Group $group")

        a.proveLocation(witness = b)
        b.proveLocation(witness = a)

        a.api("POST", "/api/group/capture")
        val scenes = phones.map { CompletableFuture.supplyAsync(it::takePhoto) }.map { it.join() }.toSet()
        assertEquals(1, scenes.size, "Both phones must capture the same scene")
        val scene = scenes.single()
        phones.forEach { it.api("DELETE", "/api/group/leave"); it.disconnect() }

        val published = waitForScene(scene)
        val root = String(FileUtils.downloadFile(published["rootCertificate"].asText()))
        assertEquals(AppConfig.caCertificate.trim(), root.trim(), "Certificate of the scene does not match the app")
        val c2pa = C2pa(root)

        val images = published["images"].map { it.asText() }
        assertEquals(2, images.size)
        images.forEach { hash ->
            val report = c2pa.read(FileUtils.downloadFile(hash))
            assertTrue(report.isTrusted, "Signature of $hash: ${report.problems}")
            assertEquals(2, report.chain.size, "Manifests of $hash")

            val meta = report.serverMetadata!!
            assertTrue(meta["device_attestation"]["verified_boot"].asBoolean(), "Device attestation")
            assertEquals("sensor", meta["capture_time"]["source"].asText())
            assertEquals(480, meta["capture_time"]["scene_saved_delta_ms"].asLong() - meta["capture_time"]["scene_image_delta_ms"].asLong())
            val delta = meta["capture_time"]["scene_image_delta_ms"].asLong()
            val offset = meta["synchronisation"]["offset_ms"].asDouble()
            step("Image $hash: deviation $delta ms, clock $offset ms, witnesses ${meta["witnesses"].size()}")
            assertTrue(abs(delta) < 500, "Deviation from the capture time: $delta ms")
            assertEquals(1, meta["witnesses"].size(), "Witnesses")
        }
        step("Fertig: $BASE_URL/viewer/scene/$scene")
    }

    private fun waitForScene(scene: UUID): JsonNode {
        val deadline = Instant.now().plusSeconds(180)
        while (Instant.now().isBefore(deadline)) {
            Thread.sleep(5_000)
            val (hash, timestamp) = BlockchainUtils.getScene(scene.toString())
            if (hash.isNotBlank()) {
                step("Scene $scene is on the blockchain since ${Instant.ofEpochSecond(timestamp.toLong())}: $hash")
                return json(String(FileUtils.downloadFile(hash)))
            }
        }
        throw AssertionError("Scene $scene was not published")
    }

    private object AppConfig {
        private val source = File("../app/src/main/java/org/ctc/app/conf/CryptoConfig.kt").readText()
        val caCertificate = Regex("-----BEGIN.*?-----END CERTIFICATE-----", RegexOption.DOT_MATCHES_ALL).find(source)!!.value
        val serverKey: PublicKey = CryptoUtils.getPublicKeyFromBase64(
            Regex("SERVER_PUBLIC_KEY_BASE64 =\\s*\"([^\"]+)\"").find(source)!!.groupValues[1]
        )

        val attestation = File(System.getenv("ATTESTATION_TEST_DIR")).let {
            FakeAttestation(
                CryptoUtils.convertPemToPrivateKey(it.resolve("root.key").readText()),
                CryptoUtils.convertPemToCertificate(it.resolve("root.pem").readText())
            )
        }
        val claims = FakeAttestation.Claims(
            "org.ctc.app",
            Regex("signatureDigest: \"([0-9a-f]{64})\"").find(File("src/main/resources/application.yml").readText())!!
                .groupValues[1].chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        )
    }

    private class Phone(val name: String, private val password: String, private val clockError: Long) {
        private val http = HttpClient.newBuilder().cookieHandler(CookieManager())
            .connectTimeout(Duration.ofSeconds(20)).build()
        private val keys = CryptoUtils.generateKeyPair()
        private val captures = LinkedBlockingQueue<JsonNode>()
        private val timeSyncs = AtomicInteger()
        private lateinit var token: String
        private lateinit var userId: UUID
        private lateinit var certificate: String
        private lateinit var socket: WebSocket

        private fun clock() = System.currentTimeMillis() + clockError

        fun login() {
            val oidc = "$BASE_URL/auth/realms/cc/protocol/openid-connect"
            val redirect = "cc://keycloakresponse"
            val verifier = Pkce.newVerifier()
            val challenge = "code_challenge=${Pkce.challenge(verifier)}&code_challenge_method=S256"
            val page = send(HttpRequest.newBuilder(URI("$oidc/auth?client_id=cc&redirect_uri=${enc(redirect)}&response_type=code&$challenge")))
            assertEquals(200, page.statusCode(), "Anmeldeseite")

            val action = Regex("<form[^>]*action=\"([^\"]+)\"").find(page.body())!!.groupValues[1].replace("&amp;", "&")
            val answer = send(form(action, mapOf("username" to name, "password" to password)))
            val location = answer.headers().firstValue("location").orElse("")
            assertTrue(location.startsWith(redirect), "Login of $name failed (${answer.statusCode()})")

            val code = location.substringAfter("code=").substringBefore("&").let { URLDecoder.decode(it, Charsets.UTF_8) }
            val result = send(form("$oidc/token", mapOf(
                "grant_type" to "authorization_code", "client_id" to "cc", "redirect_uri" to redirect, "code" to code,
                "code_verifier" to verifier
            )))
            assertEquals(200, result.statusCode(), result.body())
            token = json(result.body())["access_token"].asText()
            userId = UUID.fromString(json(String(Base64.getUrlDecoder().decode(token.split(".")[1])))["sub"].asText())
            step("$name logged in")
        }

        fun registerKey() {
            val challenge = api("POST", "/api/cert/challenge")!!
            val nonce = Base64.getDecoder().decode(challenge["nonce"].asText())
            val signature = CryptoUtils.sign(nonce, keys.private)
            val chain = AppConfig.attestation.chain(keys.public, nonce, AppConfig.claims)
            certificate = api("POST", "/api/cert/challenge/submit", mapOf(
                "challengeId" to challenge["challengeId"].asText(),
                "signatureBase64" to Base64.getEncoder().encodeToString(signature),
                "certificateChain" to chain.map { Base64.getEncoder().encodeToString(it.encoded) }
            ))!!["certificatePem"].asText()
            step("$name has a certificate")
        }

        fun connect() {
            val listener = object : WebSocket.Listener {
                private val buffer = StringBuilder()
                override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                    buffer.append(data)
                    if (last) {
                        val message = json(buffer.toString())
                        buffer.clear()
                        when (message["type"].asText()) {
                            "capture" -> captures.add(message["payload"])
                            "time_sync_request" -> {
                                val now = clock()
                                val payload = mapOf(
                                    "syncId" to message["payload"]["syncId"].asText(),
                                    "t1" to message["payload"]["t1"].asLong(), "t2" to now, "t3" to now
                                )
                                webSocket.sendText(mapper.writeValueAsString(mapOf("type" to "time_sync_response", "payload" to payload)), true)
                                timeSyncs.incrementAndGet()
                            }
                        }
                    }
                    webSocket.request(1)
                    return null
                }
            }
            socket = http.newWebSocketBuilder().header("Authorization", "Bearer $token")
                .buildAsync(URI(BASE_URL.replaceFirst("http", "ws") + "/ws"), listener).get(20, TimeUnit.SECONDS)
            step("$name connected over WebSocket")
        }

        fun disconnect() {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, "Ende").get(10, TimeUnit.SECONDS)
        }

        fun waitForTimeSync(samples: Int) {
            val deadline = Instant.now().plusSeconds(30)
            while (timeSyncs.get() < samples) {
                assertTrue(Instant.now().isBefore(deadline), "$name: no time sync")
                Thread.sleep(200)
            }
        }

        fun proveLocation(witness: Phone) {
            val id = UUID.fromString(api("POST", "/api/location-proof", mapOf("lat" to LAT, "lon" to LON))!!["proofId"].asText())
            val nonceA = Random.nextBytes(VERIFIER_CHALLENGE_SIZE)
            val nonceB = Random.nextBytes(VERIFIER_CHALLENGE_SIZE)
            val unsigned = ProofRequestPayload(nonceA, nonceB, userId, LAT, LON, byteArrayOf())
            val signed = unsigned.copy(signature = CryptoUtils.sign(unsigned.serializeForSigning(), keys.private))
            val request = ProofRequestPacket(id, CryptoUtils.encryptGCM(AppConfig.serverKey, signed.serialize()))

            val result = api("POST", "/api/location-proof/submit", mapOf(
                "encryptedData" to witness.witness(request, nonceA, nonceB).serialize()
            ))!!
            assertTrue(result["verified"].asBoolean(), "Location proof: $result")
            step("$name: location of ${witness.name} confirmed")
        }

        private fun witness(request: ProofRequestPacket, nonceA: ByteArray, nonceB: ByteArray): ProofResultPacket {
            val h = Random.nextBytes(VERIFIER_CHALLENGE_SIZE)
            val c = Random.nextBytes(VERIFIER_CHALLENGE_SIZE)
            val r = ByteArray(VERIFIER_CHALLENGE_SIZE)
            for (round in 0 until VERIFIER_CHALLENGE_ROUNDS) {
                val bit = DistanceBounding.answer(nonceA, nonceB, h, round, DistanceBounding.bit(c, round))
                r[round / 8] = (r[round / 8].toInt() or (bit shl (7 - round % 8))).toByte()
            }
            val unsigned = ProofResultPayload(12.5, r, c, h, request, userId, LAT, LON, clock(), byteArrayOf())
            val signed = unsigned.copy(signature = CryptoUtils.sign(unsigned.serializeForSigning(), keys.private))
            return ProofResultPacket(CryptoUtils.encryptGCM(AppConfig.serverKey, signed.serialize()))
        }

        fun takePhoto(): UUID {
            val capture = captures.poll(15, TimeUnit.SECONDS) ?: throw AssertionError("$name: no trigger")
            val scene = UUID.fromString(capture["sceneId"].asText())
            Thread.sleep(maxOf(0, capture["captureTime"].asLong() - clock()))
            val requested = clock()
            val timing = CaptureTiming(requested, requested + 120, 8.0, requested + 600, 200)
            val timestamp = Instant.ofEpochMilli(timing.capturedAt)

            val photo = PhotoUtil.signedPhoto(name, AppConfig.caCertificate, certificate, keys.private, scene, userId, LAT, LON, timestamp, timing)

            val boundary = "----ctc${UUID.randomUUID()}"
            val body = "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"photo.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n".toByteArray() +
                photo + "\r\n--$boundary--\r\n".toByteArray()
            val answer = send(authorized("/api/image?sceneId=$scene")
                .header("Content-Type", "multipart/form-data; boundary=$boundary").POST(BodyPublishers.ofByteArray(body)))
            assertEquals(200, answer.statusCode(), "Upload of $name: ${answer.body()}")
            step("$name uploaded a photo (${photo.size / 1024} KB)")
            return scene
        }

        fun api(method: String, path: String, body: Any? = null): JsonNode? {
            val content = if (body == null) BodyPublishers.noBody() else BodyPublishers.ofString(mapper.writeValueAsString(body))
            val answer = send(authorized(path).header("Content-Type", "application/json").method(method, content))
            assertTrue(answer.statusCode() in 200..299, "$method $path: ${answer.statusCode()} ${answer.body()}")
            return answer.body().takeIf { it.isNotBlank() }?.let { json(it) }
        }

        private fun authorized(path: String) = HttpRequest.newBuilder(URI(BASE_URL + path)).header("Authorization", "Bearer $token")

        private fun send(request: HttpRequest.Builder): HttpResponse<String> =
            http.send(request.timeout(Duration.ofSeconds(60)).build(), BodyHandlers.ofString())

        private fun form(url: String, fields: Map<String, String>) = HttpRequest.newBuilder(URI(url))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(BodyPublishers.ofString(fields.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }))
    }

    private companion object {
        const val LAT = 51.9625101
        const val LON = 7.6256302
        val mapper = jacksonObjectMapper()

        fun json(text: String): JsonNode = mapper.readTree(text)
        fun enc(text: String): String = URLEncoder.encode(text, Charsets.UTF_8)
        fun step(text: String) = println("==> $text")
    }
}
