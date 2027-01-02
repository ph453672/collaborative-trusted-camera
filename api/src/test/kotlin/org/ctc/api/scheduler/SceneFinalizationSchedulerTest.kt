package org.ctc.api.scheduler

import org.ctc.api.persistence.entity.CaptureContextEntity
import org.ctc.api.persistence.entity.DeviceEntity
import org.ctc.api.persistence.entity.ImageEntity
import org.ctc.api.persistence.entity.SceneEntity
import org.ctc.api.persistence.entity.UserEntity
import org.ctc.api.persistence.repository.CaptureContextRepository
import org.ctc.api.persistence.repository.ImageRepository
import org.ctc.api.persistence.repository.SceneRepository
import org.ctc.api.service.C2paService
import org.ctc.api.service.CryptoService
import org.ctc.api.service.IpfsService
import org.ctc.api.service.LocationProofService
import org.ctc.api.service.PolygonService
import org.ctc.shared.constants.SystemConstants.AGGREGATOR_UPLOAD_ACCEPTANCE_WINDOW
import com.fasterxml.jackson.databind.JsonNode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.RETURNS_DEFAULTS
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.`when`
import java.time.Instant
import java.util.UUID

class SceneFinalizationSchedulerTest {
    private val scene = SceneEntity().apply {
        id = UUID.randomUUID()
        timestamp = Instant.now().minusSeconds(120)
        finalized = false
    }
    private var chainWorks = true
    private var hasContext = true
    private val context = CaptureContextEntity().apply { clockOffset = 300.0; rtt = 400.0 }
    private var manifest: JsonNode? = null
    private val device = DeviceEntity().apply {
        id = UUID.randomUUID()
        user = UserEntity().apply { id = UUID.randomUUID() }
    }
    private val image = ImageEntity().apply {
        data = byteArrayOf(1)
        device = this@SceneFinalizationSchedulerTest.device
        uploadedAt = this@SceneFinalizationSchedulerTest.scene.timestamp!!.plusSeconds(1)
    }

    private val scenes = mock(SceneRepository::class.java) { call ->
        if (call.method.name.startsWith("findAllByFinalizedFalse")) listOf(scene) else RETURNS_DEFAULTS.answer(call)
    }
    private val images = mock(ImageRepository::class.java).also {
        `when`(it.findAllByScene_Id(scene.id!!)).thenReturn(listOf(image))
    }
    private val polygon = mock(PolygonService::class.java) { call ->
        when (call.method.name) {
            "canStore" -> true
            "addScene" -> if (chainWorks) null else throw IllegalStateException("chain is down")
            else -> RETURNS_DEFAULTS.answer(call)
        }
    }
    private val scheduler = SceneFinalizationScheduler(
        scenes,
        images,
        mock(IpfsService::class.java) { "hash" },
        polygon,
        mock(CryptoService::class.java) { "certificate" },
        mock(C2paService::class.java) { call ->
            if (call.method.name == "addManifest") byteArrayOf(2).also { manifest = call.arguments[1] as JsonNode } else null
        },
        mock(CaptureContextRepository::class.java) { if (hasContext) context else null },
        mock(LocationProofService::class.java) { emptyList<Any>() }
    )

    private fun storeAttempts() = mockingDetails(polygon).invocations.count { it.method.name == "addScene" }

    @Test
    fun `a stored scene is finished`() {
        scheduler.finalizeScenes()
        assertEquals(true, scene.finalized)
        assertEquals(1, storeAttempts())
    }

    @Test
    fun `a failed scene stays open and is not repeated at once`() {
        chainWorks = false
        repeat(3) { scheduler.finalizeScenes() }
        assertEquals(false, scene.finalized)
        assertEquals(1, storeAttempts())
    }

    @Test
    fun `a scene without a usable image is not published`() {
        hasContext = false
        scheduler.finalizeScenes()
        assertEquals(true, scene.finalized)
        assertEquals(0, storeAttempts())
    }

    private fun synchronisation() = manifest!!.path("synchronisation")

    @Test
    fun `a photo carries the offset and the delay of the trigger`() {
        scheduler.finalizeScenes()
        assertEquals(300.0, synchronisation().path("offset_ms").asDouble())
        assertEquals(400.0, synchronisation().path("delay_ms").asDouble())
    }

    @Test
    fun `images uploaded after the deadline are left out`() {
        image.uploadedAt = scene.timestamp!!.plusMillis(AGGREGATOR_UPLOAD_ACCEPTANCE_WINDOW + 1)
        scheduler.finalizeScenes()
        assertEquals(true, scene.finalized)
        assertEquals(0, storeAttempts())
    }
}
