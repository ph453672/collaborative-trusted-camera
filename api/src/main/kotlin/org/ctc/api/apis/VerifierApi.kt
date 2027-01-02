package org.ctc.api.apis

import org.ctc.api.models.EncryptedLocationProofDTO
import org.ctc.api.models.ErrorResponseDTO
import org.ctc.api.models.LocationProofRequestDTO
import org.ctc.api.models.LocationProofResponseDTO
import org.ctc.api.models.VerificationResultDTO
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
interface VerifierApi {

    fun getDelegate(): VerifierApiDelegate = object: VerifierApiDelegate {}

    @Operation(
        tags = ["Verifier",],
        summary = "Start a location proof",
        operationId = "requestLocationProof",
        description = """Starts a location proof.""",
        responses = [
            ApiResponse(responseCode = "201", description = "Location proof registered", content = [Content(schema = Schema(implementation = LocationProofResponseDTO::class))]),
            ApiResponse(responseCode = "400", description = "Not in a group or invalid coordinates", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "401", description = "Not authenticated", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))])
        ],
        security = [ SecurityRequirement(name = "cc_auth", scopes = [ "user" ]) ]
    )
    @RequestMapping(
            method = [RequestMethod.POST],
            value = ["/api/location-proof"],
            produces = ["application/json"],
            consumes = ["application/json"]
    )
    fun requestLocationProof(@Parameter(description = "", required = true) @Valid @RequestBody locationProofRequestDTO: LocationProofRequestDTO): ResponseEntity<LocationProofResponseDTO> {
        return getDelegate().requestLocationProof(locationProofRequestDTO)
    }

    @Operation(
        tags = ["Verifier",],
        summary = "Submit location proofs",
        operationId = "submitLocationProof",
        description = """Submits encrypted location proofs""",
        responses = [
            ApiResponse(responseCode = "200", description = "Proof processed", content = [Content(schema = Schema(implementation = VerificationResultDTO::class))]),
            ApiResponse(responseCode = "400", description = "Invalid submission or missing data", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "401", description = "Not authenticated", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "404", description = "Proof not found or expired", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))])
        ],
        security = [ SecurityRequirement(name = "cc_auth", scopes = [ "user" ]) ]
    )
    @RequestMapping(
            method = [RequestMethod.POST],
            value = ["/api/location-proof/submit"],
            produces = ["application/json"],
            consumes = ["application/json"]
    )
    fun submitLocationProof(@Parameter(description = "", required = true) @Valid @RequestBody encryptedLocationProofDTO: EncryptedLocationProofDTO): ResponseEntity<VerificationResultDTO> {
        return getDelegate().submitLocationProof(encryptedLocationProofDTO)
    }
}
