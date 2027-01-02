package org.ctc.api.persistence.repository

import org.ctc.api.persistence.entity.ImageEntity
import org.springframework.data.jpa.repository.JpaRepository
import java.util.*

interface ImageRepository : JpaRepository<ImageEntity, UUID> {
    fun findAllByScene_Id(sceneId: UUID): List<ImageEntity>
    fun findByScene_IdAndDevice_Id(sceneId: UUID, deviceId: UUID): ImageEntity?
}