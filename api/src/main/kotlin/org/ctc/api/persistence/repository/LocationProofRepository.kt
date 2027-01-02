package org.ctc.api.persistence.repository

import org.ctc.api.persistence.entity.LocationProofEntity
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.*

interface LocationProofRepository : JpaRepository<LocationProofEntity, UUID> {
    fun findAllByWitness_User_IdAndProofTimestampAfter(
        witnessUserId: UUID,
        cutoff: Instant
    ): List<LocationProofEntity>
}