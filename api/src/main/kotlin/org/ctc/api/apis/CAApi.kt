package org.ctc.api.apis

import org.ctc.api.models.ErrorResponseDTO
import org.ctc.api.models.PublicKeyChallengeDTO
import org.ctc.api.models.PublicKeyChallengeResponseDTO
import org.ctc.api.models.PublicKeyDTO
import org.ctc.api.models.X509CertificateDTO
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
interface CAApi {

    fun getDelegate(): CAApiDelegate = object: CAApiDelegate {}

    @Operation(
        tags = ["CA",],
        summary = "Get certificate",
        operationId = "getPublicKey",
        description = """""",
        responses = [
            ApiResponse(responseCode = "200", description = "Certificate found", content = [Content(schema = Schema(implementation = PublicKeyDTO::class))]),
            ApiResponse(responseCode = "401", description = "Not authenticated", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "404", description = "No certificate available", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))])
        ],
        security = [ SecurityRequirement(name = "cc_auth", scopes = [ "user" ]) ]
    )
    @RequestMapping(
            method = [RequestMethod.GET],
            value = ["/api/cert"],
            produces = ["application/json"]
    )
    fun getPublicKey(): ResponseEntity<PublicKeyDTO> {
        return getDelegate().getPublicKey()
    }

    @Operation(
        tags = ["CA",],
        summary = "Certificate registration (step 1 of 2)",
        operationId = "requestPublicKeyChallenge",
        description = """""",
        responses = [
            ApiResponse(responseCode = "201", description = "Challenge created", content = [Content(schema = Schema(implementation = PublicKeyChallengeDTO::class))]),
            ApiResponse(responseCode = "401", description = "Not authenticated", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))])
        ],
        security = [ SecurityRequirement(name = "cc_auth", scopes = [ "user" ]) ]
    )
    @RequestMapping(
            method = [RequestMethod.POST],
            value = ["/api/cert/challenge"],
            produces = ["application/json"]
    )
    fun requestPublicKeyChallenge(): ResponseEntity<PublicKeyChallengeDTO> {
        return getDelegate().requestPublicKeyChallenge()
    }

    @Operation(
        tags = ["CA",],
        summary = "Certificate registration (step 2 of 2)",
        operationId = "submitPublicKeyChallenge",
        description = """""",
        responses = [
            ApiResponse(responseCode = "200", description = "Certificate issued and returned", content = [Content(schema = Schema(implementation = X509CertificateDTO::class))]),
            ApiResponse(responseCode = "400", description = "Invalid signature or expired challenge", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "401", description = "Not authenticated", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "403", description = "Device is not trusted", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "404", description = "Unknown challenge ID", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))])
        ],
        security = [ SecurityRequirement(name = "cc_auth", scopes = [ "user" ]) ]
    )
    @RequestMapping(
            method = [RequestMethod.POST],
            value = ["/api/cert/challenge/submit"],
            produces = ["application/json"],
            consumes = ["application/json"]
    )
    fun submitPublicKeyChallenge(@Parameter(description = "", required = true) @Valid @RequestBody publicKeyChallengeResponseDTO: PublicKeyChallengeResponseDTO): ResponseEntity<X509CertificateDTO> {
        return getDelegate().submitPublicKeyChallenge(publicKeyChallengeResponseDTO)
    }
}
