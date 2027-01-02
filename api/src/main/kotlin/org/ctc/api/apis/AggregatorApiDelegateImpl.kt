package org.ctc.api.apis

import org.ctc.api.models.ImageUploadResponseDTO
import org.ctc.api.service.image.ImageService
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import java.util.UUID

@Service
class AggregatorApiDelegateImpl(
    private val imageService: ImageService
) : AggregatorApiDelegate {

    override fun uploadImage(
        sceneId: UUID,
        file: MultipartFile
    ): ResponseEntity<ImageUploadResponseDTO> {
        imageService.handleImageUpload(file, sceneId)

        val response = ImageUploadResponseDTO(accepted = true)
        return ResponseEntity.ok(response)
    }
}
