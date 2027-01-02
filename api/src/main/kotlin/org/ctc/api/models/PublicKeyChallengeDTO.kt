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

data class PublicKeyChallengeDTO(

    @Schema(example = "null", required = true, description = "")
    @get:JsonProperty("challengeId", required = true) val challengeId: java.util.UUID,

    @Schema(example = "null", required = true, description = "Random challenge")
    @get:JsonProperty("nonce", required = true) val nonce: kotlin.String,

    @Schema(example = "null", required = true, description = "Expiry of the challenge")
    @get:JsonProperty("expiresAt", required = true) val expiresAt: java.time.OffsetDateTime
    ) {

}

