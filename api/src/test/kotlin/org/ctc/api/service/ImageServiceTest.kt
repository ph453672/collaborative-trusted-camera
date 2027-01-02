package org.ctc.api.service

import org.ctc.shared.c2pa.C2paReport
import org.ctc.api.UserAuthenticationService
import org.ctc.api.error.exceptions.FileStorageFailedException
import org.ctc.api.error.exceptions.NotInSceneException
import org.ctc.api.error.exceptions.PhotoAlreadyUploadedException
import org.ctc.api.error.exceptions.SceneNotFoundException
import org.ctc.api.error.exceptions.UploadWindowClosedException
import org.ctc.api.persistence.entity.CaptureContextEntity
import org.ctc.api.persistence.entity.DeviceEntity
import org.ctc.api.persistence.entity.ImageEntity
import org.ctc.api.persistence.entity.SceneEntity
import org.ctc.api.persistence.repository.CaptureContextRepository
import org.ctc.api.persistence.repository.DeviceRepository
import org.ctc.api.persistence.repository.ImageRepository
import org.ctc.api.persistence.repository.SceneRepository
import org.ctc.api.service.image.ImageService
import org.ctc.api.service.image.validation.ImageValidationStrategy
import org.ctc.shared.constants.SystemConstants.AGGREGATOR_UPLOAD_ACCEPTANCE_WINDOW
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.mock.web.MockMultipartFile
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Optional
import java.util.UUID

class ImageServiceTest {
    private val userId = UUID.randomUUID()
    private val photo = byteArrayOf(1, 2, 3)
    private val device = DeviceEntity().apply { id = UUID.randomUUID() }
    private val captureTime = Instant.parse("2026-12-27T12:00:00Z")
    private val scene = SceneEntity().apply {
        id = UUID.randomUUID()
        timestamp = captureTime
        finalized = false
    }
    private val images = mock(ImageRepository::class.java).also { repo ->
        `when`(repo.saveAndFlush(any(ImageEntity::class.java))).thenAnswer { it.arguments[0] }
    }
    private val contexts = mock(CaptureContextRepository::class.java).also {
        `when`(it.findByScene_IdAndDevice_Id(scene.id!!, device.id!!)).thenReturn(CaptureContextEntity())
    }
    private val c2pa = mock(C2paService::class.java).also {
        `when`(it.read(photo)).thenReturn(C2paReport("{}"))
    }
    private var valid = true

    private fun service(now: Instant = captureTime.plusSeconds(5)) = ImageService(
        mock(UserAuthenticationService::class.java).also { `when`(it.getUserId()).thenReturn(userId) },
        images,
        listOf(object : ImageValidationStrategy {
            override fun validate(report: C2paReport, userId: UUID, sceneId: UUID) = valid
            override val name = "test"
            override val order = 0
        }),
        mock(SceneRepository::class.java).also { `when`(it.findById(scene.id!!)).thenReturn(Optional.of(scene)) },
        mock(DeviceRepository::class.java).also { `when`(it.findByUser_Id(userId)).thenReturn(device) },
        contexts,
        c2pa,
        Clock.fixed(now, ZoneOffset.UTC)
    )

    private fun upload(bytes: ByteArray = photo, sceneId: UUID = scene.id!!, now: Instant = captureTime.plusSeconds(5)) =
        service(now).handleImageUpload(MockMultipartFile("file", bytes), sceneId)

    private fun stored(bytes: ByteArray) = ImageEntity().apply { data = bytes; this.scene = this@ImageServiceTest.scene }

    @Test
    fun `stores the first valid photo of a member`() {
        val image = upload()
        assertEquals(device, image.device)
        assertEquals(captureTime.plusSeconds(5), image.uploadedAt)
        verify(images).saveAndFlush(image)
    }

    @Test
    fun `rejects invalid photos`() {
        valid = false
        assertThrows(FileStorageFailedException::class.java) { upload() }
        verify(images, never()).saveAndFlush(any(ImageEntity::class.java))
    }

    @Test
    fun `rejects unknown scenes`() {
        assertThrows(SceneNotFoundException::class.java) { upload(sceneId = UUID.randomUUID()) }
    }

    @Test
    fun `rejects devices that did not receive the trigger`() {
        `when`(contexts.findByScene_IdAndDevice_Id(scene.id!!, device.id!!)).thenReturn(null)
        assertThrows(NotInSceneException::class.java) { upload() }
        verifyNoInteractions(c2pa)
    }

    @Test
    fun `accepts uploads until the deadline only`() {
        val deadline = captureTime.plusMillis(AGGREGATOR_UPLOAD_ACCEPTANCE_WINDOW)
        upload(now = deadline)
        assertThrows(UploadWindowClosedException::class.java) { upload(now = deadline.plusMillis(1)) }
    }

    @Test
    fun `rejects uploads to published scenes`() {
        scene.finalized = true
        assertThrows(UploadWindowClosedException::class.java) { upload() }
    }

    @Test
    fun `a repeated upload of the same photo returns the stored one`() {
        val existing = stored(photo.copyOf())
        `when`(images.findByScene_IdAndDevice_Id(scene.id!!, device.id!!)).thenReturn(existing)
        assertSame(existing, upload())
        verify(images, never()).saveAndFlush(any(ImageEntity::class.java))
    }

    @Test
    fun `a second, different photo of the same device is rejected`() {
        `when`(images.findByScene_IdAndDevice_Id(scene.id!!, device.id!!)).thenReturn(stored(byteArrayOf(9)))
        assertThrows(PhotoAlreadyUploadedException::class.java) { upload() }
    }

    @Test
    fun `concurrent uploads of the same device store only one photo`() {
        `when`(images.saveAndFlush(any(ImageEntity::class.java))).thenThrow(DataIntegrityViolationException("duplicate"))
        `when`(images.findByScene_IdAndDevice_Id(scene.id!!, device.id!!)).thenReturn(null, stored(byteArrayOf(9)))
        assertThrows(PhotoAlreadyUploadedException::class.java) { upload() }
    }
}
