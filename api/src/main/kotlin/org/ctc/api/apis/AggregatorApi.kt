package org.ctc.api.apis

import org.ctc.api.models.ErrorResponseDTO
import org.ctc.api.models.ImageUploadResponseDTO
import io.swagger.v3.oas.annotations.*
import io.swagger.v3.oas.annotations.enums.*
import io.swagger.v3.oas.annotations.media.*
import io.swagger.v3.oas.annotations.responses.*
import io.swagger.v3.oas.annotations.security.*
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity

import org.springframework.web.bind.annotation.*
import org.springframework.validation.annotation.Validated
import org.springframework.web.context.request.NativeWebRequest
import org.springframework.beans.factory.annotation.Autowired

import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import jakarta.validation.Valid

import kotlin.collections.List
import kotlin.collections.Map

@RestController
@Validated
interface AggregatorApi {

    fun getDelegate(): AggregatorApiDelegate = object: AggregatorApiDelegate {}

    @Operation(
        tags = ["Aggregator",],
        summary = "Upload a photo",
        operationId = "uploadImage",
        description = """Uploads a photo of a logged-in user""",
        responses = [
            ApiResponse(responseCode = "200", description = "Upload successful", content = [Content(schema = Schema(implementation = ImageUploadResponseDTO::class))]),
            ApiResponse(responseCode = "400", description = "Invalid request", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "401", description = "Not authenticated", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "500", description = "Internal error", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))])
        ],
        security = [ SecurityRequirement(name = "cc_auth", scopes = [ "user" ]) ]
    )
    @RequestMapping(
            method = [RequestMethod.POST],
            value = ["/api/image"],
            produces = ["application/json"],
            consumes = ["multipart/form-data"]
    )
    fun uploadImage(@NotNull @Parameter(description = "Scene ID of the photo", required = true) @Valid @RequestParam(value = "sceneId", required = true) sceneId: java.util.UUID,@Parameter(description = "Image file") @Valid @RequestPart("file", required = true) file: org.springframework.web.multipart.MultipartFile): ResponseEntity<ImageUploadResponseDTO> {
        return getDelegate().uploadImage(sceneId, file)
    }
}
