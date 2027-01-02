package org.ctc.api.models

import java.util.Objects
import com.fasterxml.jackson.annotation.JsonProperty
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

data class VerificationResultDTO(

    @Schema(example = "null", required = true, description = "Whether the user was verified")
    @get:JsonProperty("verified", required = true) val verified: kotlin.Boolean,

    @Schema(example = "null", required = true, description = "Time until which the verification is valid")
    @get:JsonProperty("verifiesUntil", required = true) val verifiesUntil: java.time.OffsetDateTime
    ) {

}

