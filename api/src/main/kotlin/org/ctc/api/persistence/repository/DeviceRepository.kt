package org.ctc.api.persistence.repository

import org.ctc.api.persistence.entity.DeviceEntity
import org.springframework.data.jpa.repository.JpaRepository
import java.util.*

interface DeviceRepository : JpaRepository<DeviceEntity, UUID> {
    fun findByUser_Id(userId: UUID): DeviceEntity?

    fun countByGroup_Id(groupId: UUID): Int

    fun findAllByGroup_Id(groupId: UUID): List<DeviceEntity>

}