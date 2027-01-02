package org.ctc.api.apis

import org.ctc.api.models.EncryptedLocationProofDTO
import org.ctc.api.models.ErrorResponseDTO
import org.ctc.api.models.LocationProofRequestDTO
import org.ctc.api.models.LocationProofResponseDTO
import org.ctc.api.models.VerificationResultDTO
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.context.request.NativeWebRequest

import java.util.Optional

@jakarta.annotation.Generated(value = ["org.openapitools.codegen.languages.KotlinSpringServerCodegen"], comments = "Generator version: 7.12.0")
interface VerifierApiDelegate {

    fun getRequest(): Optional<NativeWebRequest> = Optional.empty()

    fun requestLocationProof(locationProofRequestDTO: LocationProofRequestDTO): ResponseEntity<LocationProofResponseDTO> {
        getRequest().ifPresent { request ->
            for (mediaType in MediaType.parseMediaTypes(request.getHeader("Accept"))) {
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"proofId\" : \"c3f2e760-95a9-420b-a028-0ff8d0457d91\"}")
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


    fun submitLocationProof(encryptedLocationProofDTO: EncryptedLocationProofDTO): ResponseEntity<VerificationResultDTO> {
        getRequest().ifPresent { request ->
            for (mediaType in MediaType.parseMediaTypes(request.getHeader("Accept"))) {
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"verified\" : true,  \"verifiesUntil\" : \"2025-07-15T10:45:00Z\"}")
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
