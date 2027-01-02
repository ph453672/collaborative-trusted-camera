package org.ctc.api.service

import org.ctc.api.error.exceptions.CaptureAlreadyRunningException
import org.ctc.api.error.exceptions.GroupNotFoundException
import org.ctc.api.error.exceptions.NoSynchronizedPhoneException
import org.ctc.api.error.exceptions.PublicKeyNotFoundException
import org.ctc.api.persistence.entity.CaptureContextEntity
import org.ctc.api.persistence.entity.DeviceEntity
import org.ctc.api.persistence.entity.SceneEntity
import org.ctc.api.persistence.repository.CaptureContextRepository
import org.ctc.api.persistence.repository.DeviceRepository
import org.ctc.api.persistence.repository.SceneRepository
import org.ctc.api.service.sync.TimeSyncEstimate
import org.ctc.api.service.sync.TimeSyncService
import org.ctc.api.service.websocket.WebSocketService
import org.ctc.shared.constants.SystemConstants.COORDINATOR_CAPTURE_TIME_OFFSET
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Instant
import java.util.UUID

@Service
class TriggerService(
    private val sceneRepository: SceneRepository,
    private val webSocketService: WebSocketService,
    private val groupService: GroupService,
    private val timeSyncService: TimeSyncService,
    private val captureContextRepository: CaptureContextRepository,
    private val deviceRepository: DeviceRepository
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class Member(val userId: UUID, val device: DeviceEntity, val estimate: TimeSyncEstimate)

    @Synchronized
    fun trigger(userId: UUID, groupId: UUID): Instant {
        val now = Instant.now()
        val targetTime = now.plusMillis(COORDINATOR_CAPTURE_TIME_OFFSET)

        val recent = sceneRepository.findTopByGroup_IdOrderByTimestampDesc(groupId)
        if (recent?.timestamp?.isAfter(now) == true) {
            throw CaptureAlreadyRunningException()
        }

        val callerDevice = deviceRepository.findByUser_Id(userId) ?: throw PublicKeyNotFoundException()
        if (callerDevice.group?.id != groupId) {
            throw GroupNotFoundException()
        }

        val members = reachableMembers(groupId, targetTime)
        if (members.isEmpty()) throw NoSynchronizedPhoneException()

        val scene = SceneEntity().apply {
            id = UUID.randomUUID()
            group = groupService.getGroupById(groupId)
            timestamp = targetTime
            finalized = false
        }
        sceneRepository.save(scene)

        members.forEach { member ->
            scope.launch {
                try {
                    send(member, scene)
                } catch (e: Exception) {
                    log.error("Trigger of scene {} not sent to {}", scene.id, member.userId, e)
                }
            }
        }
        return targetTime
    }

    private fun reachableMembers(groupId: UUID, targetTime: Instant): List<Member> {
        val connected = webSocketService.getConnectedUserIds()
        return deviceRepository.findAllByGroup_Id(groupId).mapNotNull { device ->
            val userId = device.user?.id?.takeIf { it in connected } ?: return@mapNotNull null
            timeSyncService.getBestEstimate(userId, targetTime)?.let { Member(userId, device, it) }
        }
    }

    private fun send(member: Member, scene: SceneEntity) {
        val estimate = member.estimate
        val localTimeMs = scene.timestamp!!.toEpochMilli() + estimate.offsetMillis

        captureContextRepository.save(
            CaptureContextEntity().apply {
                id = UUID.randomUUID()
                device = member.device
                this.scene = scene
                expectedLocalTimestamp = Instant.ofEpochMilli(localTimeMs.toLong())
                clockOffset = estimate.offsetMillis
                rtt = estimate.delayMillis
            }
        )
        log.info(
            "Trigger: user={} target={} offset={} ms delay={} ms age={} ms",
            member.userId, scene.timestamp, estimate.offsetMillis.toInt(), estimate.delayMillis.toInt(), estimate.ageMillis
        )
        webSocketService.sendToUser(
            member.userId,
            """{"type":"capture","payload":{"sceneId":"${scene.id}","captureTime":$localTimeMs}}"""
        )
    }

    fun getSceneById(sceneId: UUID): SceneEntity? = sceneRepository.findById(sceneId).orElse(null)
}
