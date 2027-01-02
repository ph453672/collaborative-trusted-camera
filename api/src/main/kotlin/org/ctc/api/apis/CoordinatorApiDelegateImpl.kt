package org.ctc.api.apis

import org.ctc.api.UserAuthenticationService
import org.ctc.api.models.CreateGroupDTO
import org.ctc.api.models.GroupInfoDTO
import org.ctc.api.service.GroupService
import org.ctc.api.service.TriggerService
import org.springframework.core.convert.ConversionService
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Service
import java.util.*

@Service
class CoordinatorApiDelegateImpl(
    private val userAuth: UserAuthenticationService,
    private val groupService: GroupService,
    private val conversionService: ConversionService,
    private val triggerService: TriggerService,
) : CoordinatorApiDelegate {

    override fun createGroup(createGroupDTO: CreateGroupDTO): ResponseEntity<GroupInfoDTO> {
        val userId = userAuth.getUserId() ?: throw IllegalStateException("User not authenticated")

        val group = groupService.createGroup(
            createGroupDTO.name,
            createGroupDTO.description,
            createGroupDTO.location?.latitude,
            createGroupDTO.location?.longitude
        )
        val dto = conversionService.convert(group, GroupInfoDTO::class.java)
        return ResponseEntity.ok(dto)
    }

    override fun getCurrentGroup(): ResponseEntity<GroupInfoDTO> {
        userAuth.getUserId() ?: throw IllegalStateException("User not authenticated")
        
        val dto = conversionService.convert(groupService.getCurrentGroup(), GroupInfoDTO::class.java)
        return ResponseEntity.ok(dto)
    }

    override fun joinGroup(groupId: UUID): ResponseEntity<GroupInfoDTO> {
        val dto = conversionService.convert(groupService.joinGroup(groupId), GroupInfoDTO::class.java)
        return ResponseEntity.ok(dto)
    }

    override fun getGroupById(groupId: UUID): ResponseEntity<GroupInfoDTO> {
        userAuth.getUserId() ?: throw IllegalStateException("User not authenticated")

        val group = groupService.getGroupById(groupId)
        val dto = conversionService.convert(group, GroupInfoDTO::class.java)
        return ResponseEntity.ok(dto)
    }

    override fun leaveGroup(): ResponseEntity<Unit> {
        userAuth.getUserId() ?: throw IllegalStateException("User not authenticated")

        groupService.leaveGroup()
        return ResponseEntity.noContent().build()
    }

    override fun triggerPhoto(): ResponseEntity<Unit> {
        val userId = userAuth.getUserId() ?: throw IllegalStateException("User not authenticated")
        val group = groupService.getCurrentGroup()

        triggerService.trigger(userId, group.id!!)
        return ResponseEntity.noContent().build()
    }
}