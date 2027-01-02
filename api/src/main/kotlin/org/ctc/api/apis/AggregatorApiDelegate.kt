package org.ctc.api.apis

import org.ctc.api.models.ErrorResponseDTO
import org.ctc.api.models.ImageUploadResponseDTO
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.context.request.NativeWebRequest

import java.util.Optional

@jakarta.annotation.Generated(value = ["org.openapitools.codegen.languages.KotlinSpringServerCodegen"], comments = "Generator version: 7.12.0")
interface AggregatorApiDelegate {

    fun getRequest(): Optional<NativeWebRequest> = Optional.empty()

    fun uploadImage(sceneId: java.util.UUID,
        file: org.springframework.web.multipart.MultipartFile): ResponseEntity<ImageUploadResponseDTO> {
        getRequest().ifPresent { request ->
            for (mediaType in MediaType.parseMediaTypes(request.getHeader("Accept"))) {
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"accepted\" : false,  \"reason\" : \"Invalid scene ID or expired session\"}")
                    break
                }
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
            }
        }
        return ResponseEntity(HttpStatus.NOT_IMPLEMENTED)

    }

}
