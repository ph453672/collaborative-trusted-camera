package org.ctc.api.persistence.repository

import org.ctc.api.persistence.entity.LocationProofRequestEntity
import org.ctc.api.persistence.entity.SceneEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.util.*

interface LocationProofRequestRepository
    : JpaRepository<LocationProofRequestEntity, UUID> {

    @Query(
        """
        select distinct r
        from LocationProofRequestEntity r
        left join fetch r.locationProofs
        where r.prover.id = :deviceId
        """
    )
    fun findAllByProverDeviceIdWithProofs(deviceId: UUID): List<LocationProofRequestEntity>
}