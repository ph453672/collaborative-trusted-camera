package org.ctc.api.persistence.repository

import org.ctc.api.persistence.entity.CaptureContextEntity
import org.ctc.api.persistence.entity.DeviceEntity
import org.springframework.data.jpa.repository.JpaRepository
import java.util.*

interface CaptureContextRepository : JpaRepository<CaptureContextEntity, UUID> {
    fun findByScene_IdAndDevice_Id(sceneId: UUID, deviceId: UUID): CaptureContextEntity?
}
