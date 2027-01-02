package org.ctc.api.apis

import org.ctc.api.UserAuthenticationService
import org.ctc.api.models.EncryptedLocationProofDTO
import org.ctc.api.models.LocationProofRequestDTO
import org.ctc.api.models.LocationProofResponseDTO
import org.ctc.api.models.VerificationResultDTO
import org.ctc.api.service.LocationProofService
import org.ctc.api.service.WitnessSelection
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException
import java.time.ZoneOffset
import java.util.*

@Service
class VerifierApiDelegateImpl(
    private val locationProofService: LocationProofService,
    private val witnessSelection: WitnessSelection,
    private val authenticationService: UserAuthenticationService
) : VerifierApiDelegate {

    override fun requestLocationProof(locationProofRequestDTO: LocationProofRequestDTO): ResponseEntity<LocationProofResponseDTO> {
        val userId = authenticationService.getUserId() ?: throw ResponseStatusException(
            HttpStatus.FORBIDDEN,
            "User not authenticated"
        )

        val proofId: UUID = locationProofService.processProofRequest(
            userId = userId,
            lat = locationProofRequestDTO.lat,
            lon = locationProofRequestDTO.lon
        )

        witnessSelection.requestCreated(userId, proofId, locationProofRequestDTO.lat, locationProofRequestDTO.lon)

        val response = LocationProofResponseDTO(proofId = proofId)
        return ResponseEntity.status(201).body(response)
    }

    override fun submitLocationProof(
        encryptedLocationProofDTO: EncryptedLocationProofDTO
    ): ResponseEntity<VerificationResultDTO> {
        val userId = authenticationService.getUserId() ?: throw ResponseStatusException(
            HttpStatus.FORBIDDEN,
            "User not authenticated"
        )

        return try {
            val validUntil = locationProofService.processProofSubmit(userId, encryptedLocationProofDTO.encryptedData)
            val validUntilOffset = validUntil.atOffset(ZoneOffset.UTC)
            ResponseEntity.ok(VerificationResultDTO(true, validUntilOffset))
        } catch (e: IllegalArgumentException) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, e.message)
        } catch (e: Exception) {
            throw ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not process the proof", e)
        }
    }
}