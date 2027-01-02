package org.ctc.api.persistence.entity

import java.time.Instant
import java.util.UUID

data class ChallengeEntity(
    val id: UUID,
    val nonce: String,
    val expiresAt: Instant,
    val createdBy: UUID,
    val createdAt: Instant
)