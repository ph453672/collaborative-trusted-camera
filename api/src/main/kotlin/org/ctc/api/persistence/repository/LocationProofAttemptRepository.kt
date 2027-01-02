package org.ctc.api.persistence.repository

import org.ctc.api.persistence.entity.LocationProofAttemptEntity
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface LocationProofAttemptRepository : JpaRepository<LocationProofAttemptEntity, UUID>
