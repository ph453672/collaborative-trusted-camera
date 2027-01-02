package org.ctc.api.mapper

import org.ctc.api.models.GroupInfoDTO
import org.ctc.api.persistence.entity.GroupEntity
import org.ctc.api.service.GroupService
import org.springframework.core.convert.converter.Converter
import org.springframework.stereotype.Component

@Component
class GroupEntityToGroupInfoDTOConverter(
    private val groupService: GroupService
) : Converter<GroupEntity, GroupInfoDTO> {

    override fun convert(source: GroupEntity): GroupInfoDTO {
        val memberCount = groupService.getMemberCount(source.id!!)

        return GroupInfoDTO(
            id = source.id!!,
            name = source.name!!,
            description = source.description,
            createdBy = source.id!!,
            createdAt = 0L,
            memberCount = memberCount
        )
    }
}
