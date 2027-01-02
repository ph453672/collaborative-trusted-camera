package org.ctc.api.models

import java.util.Objects
import com.fasterxml.jackson.annotation.JsonProperty
import org.ctc.api.models.EncryptedLocationProofDTO
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import jakarta.validation.Valid
import io.swagger.v3.oas.annotations.media.Schema

data class EncryptedLocationProofBatchDTO(

    @field:Valid
    @Schema(example = "null", required = true, description = "List of encrypted location proofs")
    @get:JsonProperty("proofs", required = true) val proofs: kotlin.collections.List<EncryptedLocationProofDTO>
    ) {

}

