package org.ctc.api.scheduler

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.ctc.api.persistence.entity.SceneEntity
import org.ctc.api.persistence.repository.CaptureContextRepository
import org.ctc.api.persistence.repository.ImageRepository
import org.ctc.api.persistence.repository.SceneRepository
import org.ctc.api.service.*
import org.ctc.api.service.sync.CaptureDeviation
import org.ctc.shared.constants.SystemConstants.AGGREGATOR_FINALIZER_INTERVAL
import org.ctc.shared.constants.SystemConstants.AGGREGATOR_UPLOAD_ACCEPTANCE_WINDOW
import jakarta.transaction.Transactional
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.web3j.crypto.Hash.sha256
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock

@Component
class SceneFinalizationScheduler(
    private val sceneRepository: SceneRepository,
    private val imageRepository: ImageRepository,
    private val ipfsService: IpfsService,
    private val polygonService: PolygonService,
    private val cryptoService: CryptoService,
    private val c2paService: C2paService,
    private val captureContextRepository: CaptureContextRepository,
    private val locationProofService: LocationProofService,
    private val clock: Clock = Clock.systemUTC()
) {
    private val mapper = jacksonObjectMapper()
    private val finalizeLock = ReentrantLock()
    private val retries = mutableMapOf<UUID, Retry>()

    private class Retry(val attempts: Int, val at: Instant)

    @Transactional
    @Scheduled(fixedRate = AGGREGATOR_FINALIZER_INTERVAL)
    fun finalizeScenes() {
        if (!polygonService.canStore()) {
            return
        }

        if (!finalizeLock.tryLock()) {
            return
        }

        try {
            val cutoff = clock.instant().minusMillis(AGGREGATOR_UPLOAD_ACCEPTANCE_WINDOW).minus(UPLOAD_GRACE)
            val expiredScenes = sceneRepository.findAllByFinalizedFalseAndTimestampBefore(cutoff)

            for (scene in expiredScenes) {
                val retry = retries[scene.id]
                if (retry != null && retry.at.isAfter(clock.instant())) continue
                try {
                    if (retry != null && polygonService.getScene(scene.id.toString()).first.isNotEmpty()) {
                        finish(scene)
                        continue
                    }
                    val group = scene.group
                    val deadline = scene.timestamp!!.plusMillis(AGGREGATOR_UPLOAD_ACCEPTANCE_WINDOW)
                    val images = imageRepository.findAllByScene_Id(scene.id!!).filter { !it.uploadedAt!!.isAfter(deadline) }
                    if (images.isEmpty()) {
                        println("No images for scene ${scene.id}")
                        finish(scene)
                        continue
                    }

                    val proofsValidAt = deadline

                    val ipfsHashes = images.mapNotNull { image ->
                        val fileHash = sha256(image.data)

                        val uploadTime = image.uploadedAt
                        val witnessProofs = locationProofService.getValidProofsForDevice(image.device?.id, proofsValidAt)

                        val witnesses: List<Map<String, Any>> =
                            witnessProofs
                                .filter { it.witness?.id != null && it.proofTimestamp != null }
                                .groupBy { it.witness!!.id!! }
                                .map { (witnessId, proofs) ->
                                    val first = proofs.minBy { it.proofTimestamp!! }
                                    mapOf(
                                        "witness_id" to witnessId.toString(),
                                        "seen_at" to first.proofTimestamp!!.toString(),
                                        "witness_lat" to first.verifiedLat!!.toString(),
                                        "witness_lon" to first.verifiedLon!!.toString(),
                                        "rtt" to first.medianRtt!!.toString(),
                                    )
                                }
                                .sortedBy { it["witness_id"] as String }

                        val deviceId = image.device?.id
                            ?: run {
                                println("Image without device: image=${image.id}")
                                return@mapNotNull null
                            }

                        val dispatch = captureContextRepository
                            .findByScene_IdAndDevice_Id(scene.id!!, deviceId)
                            ?: run {
                                println("No CaptureContext for scene=${scene.id}, device=$deviceId")
                                return@mapNotNull null
                            }

                        val offsetMs = dispatch.clockOffset
                        val delayMs = dispatch.rtt
                        val report = c2paService.read(image.data!!)
                        val capture = report?.clientMetadata?.path("capture")
                        val deviceWallAtCapture = report?.timestamp?.let(::parseInstant)
                        val deviceWallAtSave = capture?.path("saved_at")?.asText()?.let(::parseInstant)
                        val correctedUtc = offsetMs?.let { offset -> deviceWallAtCapture?.let { CaptureDeviation.toServerTime(it, offset) } }
                        val captureDeltaMs = correctedUtc?.let { CaptureDeviation.millis(scene.timestamp!!, it) }

                        val captureTime = linkedMapOf<String, Any>(
                            "scene_time" to scene.timestamp.toString(),
                            "image_client_time" to deviceWallAtCapture.toString()
                        ).apply {
                            correctedUtc?.let { put("image_server_time", it.toString()) }
                            captureDeltaMs?.let { put("scene_image_delta_ms", it) }
                            put("source", if (capture?.hasNonNull("exposure_at") == true) "sensor" else "saved")
                            if (offsetMs != null && deviceWallAtSave != null) {
                                val saved = CaptureDeviation.toServerTime(deviceWallAtSave, offsetMs)
                                put("scene_saved_delta_ms", CaptureDeviation.millis(scene.timestamp!!, saved))
                            }
                        }

                        val synchronisation = linkedMapOf<String, Any>().apply {
                            offsetMs?.let { put("offset_ms", it) }
                            delayMs?.let { put("delay_ms", it) }
                        }

                        val manifestMap = linkedMapOf(
                            "capture_time" to captureTime,
                            "synchronisation" to synchronisation,
                            "upload_time" to uploadTime.toString(),
                            "witnesses" to witnesses,
                            "device_attestation" to image.device?.attestation?.takeIf { it.isNotEmpty() }?.let(mapper::readTree)
                        )

                        val c2paBytes = c2paService.addManifest(image.data!!, mapper.valueToTree(manifestMap))
                        if (c2paBytes == null) {
                            println("WARNING: Could not create the C2PA manifest, image dropped (${fileHash})")
                            return@mapNotNull null
                        }

                        val multipart = ByteArrayMultipartFile(
                            name = "file",
                            originalFilename = "$fileHash.jpg",
                            contentType = "image/jpeg",
                            content = c2paBytes
                        )

                        val ipfsHash = ipfsService.uploadFile(multipart)
                        println("Image $fileHash verified and signed → IPFS: $ipfsHash")
                        ipfsHash
                    }

                    if (ipfsHashes.isEmpty()) {
                        println("No accepted images left for scene ${scene.id}, nothing published")
                        finish(scene)
                        continue
                    }

                    val rootPem = cryptoService.getCaCertificatePem()
                    val rootPemBytes = rootPem.toByteArray()
                    val rootMultipart = ByteArrayMultipartFile(
                        name = "file",
                        originalFilename = "root_ca.pem",
                        contentType = "application/x-pem-file",
                        content = rootPemBytes
                    )
                    val rootPemIpfsHash = ipfsService.uploadFile(rootMultipart)
                    println("Root certificate uploaded → IPFS: $rootPemIpfsHash")

                    val sceneJson = mapOf(
                        "id" to scene.id.toString(),
                        "name" to group?.name,
                        "description" to group?.description,
                        "lat" to group?.lat,
                        "lon" to group?.lon,
                        "timestamp" to scene.timestamp.toString(),
                        "images" to ipfsHashes,
                        "rootCertificate" to rootPemIpfsHash,
                    )

                    val jsonString = mapper.writeValueAsString(sceneJson)
                    val sceneHash = ipfsService.uploadJson(jsonString, "scene-${scene.id}.json")

                    polygonService.addScene(scene.id.toString(), sceneHash)
                    println("Scene ${scene.id} finalized with IPFS $sceneHash")
                    finish(scene)
                } catch (e: Exception) {
                    val attempts = (retry?.attempts ?: 0) + 1
                    println("Scene ${scene.id} failed, attempt $attempts of $MAX_ATTEMPTS: ${e.message}")
                    if (attempts < MAX_ATTEMPTS) {
                        val delay = FIRST_RETRY_DELAY.multipliedBy(1L shl (attempts - 1))
                        retries[scene.id!!] = Retry(attempts, clock.instant().plus(delay))
                    } else {
                        finish(scene)
                    }
                }
            }
        } finally {
            finalizeLock.unlock()
        }
    }

    private fun finish(scene: SceneEntity) {
        scene.finalized = true
        sceneRepository.save(scene)
        retries.remove(scene.id)
    }

    private fun parseInstant(value: String): Instant? = runCatching { Instant.parse(value) }.getOrNull()

    private companion object {
        const val MAX_ATTEMPTS = 8
        val FIRST_RETRY_DELAY: Duration = Duration.ofSeconds(30)
        val UPLOAD_GRACE: Duration = Duration.ofSeconds(10)
    }
}
