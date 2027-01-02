package org.ctc.api.persistence.repository

import org.ctc.api.persistence.entity.SceneEntity
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.*

interface SceneRepository : JpaRepository<SceneEntity, UUID> {
    fun findAllByFinalizedFalseAndTimestampBefore(cutoff: Instant): List<SceneEntity>
    fun findTopByGroup_IdOrderByTimestampDesc(groupId: UUID): SceneEntity?
}