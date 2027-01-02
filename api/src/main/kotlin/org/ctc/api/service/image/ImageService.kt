package org.ctc.api.service.image

import org.ctc.api.UserAuthenticationService
import org.ctc.api.error.exceptions.FileStorageFailedException
import org.ctc.api.error.exceptions.NoFileUploadedException
import org.ctc.api.error.exceptions.NotAuthenticatedException
import org.ctc.api.error.exceptions.NotInSceneException
import org.ctc.api.error.exceptions.PhotoAlreadyUploadedException
import org.ctc.api.error.exceptions.SceneNotFoundException
import org.ctc.api.error.exceptions.UploadWindowClosedException
import org.ctc.api.persistence.entity.DeviceEntity
import org.ctc.api.persistence.entity.ImageEntity
import org.ctc.api.persistence.entity.SceneEntity
import org.ctc.api.persistence.repository.CaptureContextRepository
import org.ctc.api.persistence.repository.DeviceRepository
import org.ctc.api.persistence.repository.ImageRepository
import org.ctc.api.persistence.repository.SceneRepository
import org.ctc.api.service.C2paService
import org.ctc.api.service.image.validation.ImageValidationStrategy
import org.ctc.shared.constants.SystemConstants.AGGREGATOR_UPLOAD_ACCEPTANCE_WINDOW
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import java.time.Clock
import java.time.Instant
import java.util.UUID

@Service
class ImageService(
    private val authenticationService: UserAuthenticationService,
    private val imageRepository: ImageRepository,
    private val validations: List<ImageValidationStrategy>,
    private val sceneRepository: SceneRepository,
    private val deviceRepository: DeviceRepository,
    private val captureContextRepository: CaptureContextRepository,
    private val c2paService: C2paService,
    private val clock: Clock = Clock.systemUTC()
) {

    fun handleImageUpload(file: MultipartFile, sceneId: UUID): ImageEntity {
        if (file.isEmpty) {
            throw NoFileUploadedException()
        }

        val userId = requireAuthenticatedUser()
        val scene = sceneRepository.findById(sceneId).orElseThrow { SceneNotFoundException() }
        requireOpen(scene)
        val device = deviceRepository.findByUser_Id(userId) ?: throw NotInSceneException()
        captureContextRepository.findByScene_IdAndDevice_Id(sceneId, device.id!!) ?: throw NotInSceneException()

        val imageBytes = try {
            file.bytes
        } catch (_: Exception) {
            throw FileStorageFailedException()
        }

        imageRepository.findByScene_IdAndDevice_Id(sceneId, device.id!!)?.let { return sameOrConflict(it, imageBytes) }

        val report = c2paService.read(imageBytes) ?: throw FileStorageFailedException()

        val allValid = validations.sortedBy { it.order }.all { validation ->
            val result = validation.validate(report, userId, sceneId)
            if (!result) println("[Validation Failed] ${validation.name}")
            result
        }

        if (!allValid) {
            throw FileStorageFailedException()
        }

        return store(scene, device, imageBytes)
    }

    private fun requireOpen(scene: SceneEntity) {
        val deadline = scene.timestamp!!.plusMillis(AGGREGATOR_UPLOAD_ACCEPTANCE_WINDOW)
        if (scene.finalized == true || clock.instant().isAfter(deadline)) {
            throw UploadWindowClosedException()
        }
    }

    private fun store(scene: SceneEntity, device: DeviceEntity, imageBytes: ByteArray): ImageEntity {
        requireOpen(scene)
        val entity = ImageEntity().apply {
            id = UUID.randomUUID()
            this.scene = scene
            this.device = device
            uploadedAt = clock.instant()
            data = imageBytes
        }
        return try {
            imageRepository.saveAndFlush(entity)
        } catch (e: DataIntegrityViolationException) {
            val existing = imageRepository.findByScene_IdAndDevice_Id(scene.id!!, device.id!!) ?: throw e
            sameOrConflict(existing, imageBytes)
        }
    }

    private fun sameOrConflict(existing: ImageEntity, imageBytes: ByteArray): ImageEntity =
        if (existing.data.contentEquals(imageBytes)) existing else throw PhotoAlreadyUploadedException()

    private fun requireAuthenticatedUser(): UUID {
        return authenticationService.getUserId() ?: throw NotAuthenticatedException()
    }
}
