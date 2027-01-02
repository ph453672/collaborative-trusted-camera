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

data class PublicKeyChallengeResponseDTO(

    @Schema(example = "null", required = true, description = "")
    @get:JsonProperty("challengeId", required = true) val challengeId: java.util.UUID,

    @Schema(example = "null", required = true, description = "Signature of the nonce")
    @get:JsonProperty("signatureBase64", required = true) val signatureBase64: kotlin.String,

    @Schema(example = "null", required = true, description = "Android key attestation, certificates as Base64 DER, app key first")
    @get:JsonProperty("certificateChain", required = true) val certificateChain: kotlin.collections.List<kotlin.String>
    ) {

}

