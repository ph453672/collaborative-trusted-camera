package org.ctc.api.persistence.repository

import org.ctc.api.persistence.entity.TimeSyncEntity
import org.springframework.data.jpa.repository.JpaRepository
import java.util.*

interface TimeSyncRepository : JpaRepository<TimeSyncEntity, UUID>