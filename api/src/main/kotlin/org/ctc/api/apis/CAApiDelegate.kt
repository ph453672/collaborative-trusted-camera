package org.ctc.api.apis

import org.ctc.api.models.ErrorResponseDTO
import org.ctc.api.models.PublicKeyChallengeDTO
import org.ctc.api.models.PublicKeyChallengeResponseDTO
import org.ctc.api.models.PublicKeyDTO
import org.ctc.api.models.X509CertificateDTO
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.context.request.NativeWebRequest

import java.util.Optional

@jakarta.annotation.Generated(value = ["org.openapitools.codegen.languages.KotlinSpringServerCodegen"], comments = "Generator version: 7.12.0")
interface CAApiDelegate {

    fun getRequest(): Optional<NativeWebRequest> = Optional.empty()

    fun getPublicKey(): ResponseEntity<PublicKeyDTO> {
        getRequest().ifPresent { request ->
            for (mediaType in MediaType.parseMediaTypes(request.getHeader("Accept"))) {
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"publicKeyBase64\" : \"publicKeyBase64\"}")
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


    fun requestPublicKeyChallenge(): ResponseEntity<PublicKeyChallengeDTO> {
        getRequest().ifPresent { request ->
            for (mediaType in MediaType.parseMediaTypes(request.getHeader("Accept"))) {
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"challengeId\" : \"046b6c7f-0b8a-43b9-b35d-6489e6daee91\",  \"nonce\" : \"nonce\",  \"expiresAt\" : \"2000-01-23T04:56:07.000+00:00\"}")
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


    fun submitPublicKeyChallenge(publicKeyChallengeResponseDTO: PublicKeyChallengeResponseDTO): ResponseEntity<X509CertificateDTO> {
        getRequest().ifPresent { request ->
            for (mediaType in MediaType.parseMediaTypes(request.getHeader("Accept"))) {
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"certificatePem\" : \"-----BEGIN CERTIFICATE-----\\nMIIBszCCAVmgAwIBAgIUO7z4...\\n-----END CERTIFICATE-----\\n\"}")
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
