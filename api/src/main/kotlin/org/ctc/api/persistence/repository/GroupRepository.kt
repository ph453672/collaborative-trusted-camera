package org.ctc.api.persistence.repository

import org.ctc.api.persistence.entity.GroupEntity
import org.springframework.data.jpa.repository.JpaRepository
import java.util.*

interface GroupRepository : JpaRepository<GroupEntity, UUID>