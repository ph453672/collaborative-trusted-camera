package org.ctc.api.service

import org.ctc.api.UserAuthenticationService
import org.ctc.api.error.exceptions.*
import org.ctc.api.persistence.entity.GroupEntity
import org.ctc.api.persistence.repository.DeviceRepository
import org.ctc.api.persistence.repository.GroupRepository
import jakarta.transaction.Transactional
import org.springframework.stereotype.Service
import java.util.*

@Service
class GroupService(
    private val userAuth: UserAuthenticationService,
    private val groupRepository: GroupRepository,
    private val deviceRepository: DeviceRepository
) {
    @Transactional
    fun createGroup(
        name: String?,
        description: String?,
        lat: Double?,
        lon: Double?
    ): GroupEntity {
        val userId = requireAuthenticatedUser()

        if (name.isNullOrBlank()) throw GroupNameEmptyException()
        if (name.length > MAX_NAME_LENGTH) throw GroupNameTooLongException()
        if (description.isNullOrBlank()) throw GroupDescriptionEmptyException()
        if (lat == null || lon == null) throw GroupLocationEmptyException()

        val device = deviceRepository.findByUser_Id(userId)
            ?: throw PublicKeyNotFoundException()

        val group = GroupEntity().apply {
            id = UUID.randomUUID()
            this.name = name
            this.description = description
            this.lat = lat
            this.lon = lon
        }

        val savedGroup = groupRepository.save(group)

        device.group = savedGroup
        deviceRepository.save(device)

        return savedGroup
    }

    @Transactional
    fun joinGroup(groupId: UUID): GroupEntity {
        val userId = requireAuthenticatedUser()

        val group = groupRepository.findById(groupId)
            .orElseThrow { GroupNotFoundException() }

        val device = deviceRepository.findByUser_Id(userId)
            ?: throw PublicKeyNotFoundException()

        device.group = group
        deviceRepository.save(device)

        return group
    }

    @Transactional
    fun leaveGroup() {
        val userId = requireAuthenticatedUser()

        val device = deviceRepository.findByUser_Id(userId)
            ?: throw PublicKeyNotFoundException()

        device.group = null
        deviceRepository.save(device)
    }

    @Transactional
    fun getCurrentGroup(): GroupEntity {
        val userId = requireAuthenticatedUser()

        val device = deviceRepository.findByUser_Id(userId)
            ?: throw PublicKeyNotFoundException()

        return device.group ?: throw NoGroupAssignedException()
    }

    fun getGroupById(groupId: UUID): GroupEntity {
        return groupRepository.findById(groupId)
            .orElseThrow { GroupNotFoundException() }
    }

    fun getUserIdsByGroupId(groupId: UUID): List<UUID> {
        return deviceRepository.findAllByGroup_Id(groupId)
            .mapNotNull { it.user?.id }
    }

    fun getMemberCount(groupId: UUID): Int {
        return getUserIdsByGroupId(groupId).size
    }

    private fun requireAuthenticatedUser(): UUID {
        return userAuth.getUserId() ?: throw NotAuthenticatedException()
    }

    private companion object {
        const val MAX_NAME_LENGTH = 255
    }

}