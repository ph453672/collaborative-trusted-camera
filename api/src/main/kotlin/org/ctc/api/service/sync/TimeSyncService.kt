package org.ctc.api.service.sync

import org.ctc.api.persistence.entity.TimeSyncEntity
import org.ctc.api.persistence.repository.DeviceRepository
import org.ctc.api.persistence.repository.TimeSyncRepository
import org.ctc.shared.constants.SystemConstants.SYNCHRONIZER_MAX_SYNC_RTT
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Service
class TimeSyncService(
    private val timeSyncRepository: TimeSyncRepository,
    private val deviceRepository: DeviceRepository,
    @Value("\${app.sync.samples}") private val maxSamples: Int,
    @Value("\${app.sync.store-all}") private val storeAll: Boolean
) {
    private data class Pending(val userId: UUID, val t1: Long)
    private data class Session(val samples: Int = 0, val best: TimeSyncSample? = null)

    private val pending = ConcurrentHashMap<UUID, Pending>()
    private val sessions = ConcurrentHashMap<UUID, Session>()

    fun reset(userId: UUID) {
        pending.values.removeIf { it.userId == userId }
        sessions[userId] = Session()
    }

    fun registerRequest(userId: UUID, syncId: UUID, t1: Long) {
        pending.values.removeIf { it.userId == userId && t1 - it.t1 > 2 * SYNCHRONIZER_MAX_SYNC_RTT }
        pending[syncId] = Pending(userId, t1)
    }

    fun handleResponse(
        userId: UUID,
        syncId: UUID,
        t1Echo: Long,
        t2: Long,
        t3: Long
    ): TimeSyncSample? {
        val pend = pending.remove(syncId) ?: return null
        if (pend.userId != userId) return null
        val device = deviceRepository.findByUser_Id(userId) ?: return null

        val t4 = Instant.now().toEpochMilli()
        val t1 = pend.t1

        val offset = ((t2 - t1) + (t3 - t4)) / 2.0
        val rtt = (t4 - t1) - (t3 - t2).toDouble()

        if (rtt < 0 || rtt > SYNCHRONIZER_MAX_SYNC_RTT) {
            return null
        }

        val sample = TimeSyncSample(
            syncId = syncId,
            userId = userId,
            t1 = t1, t2 = t2, t3 = t3, t4 = t4,
            offsetMillis = offset,
            rttMillis = rtt,
            createdAt = Instant.now()
        )

        val session = sessions.compute(userId) { _, old ->
            val current = old ?: Session()
            current.copy(samples = current.samples + 1, best = moreCertain(current.best, sample))
        }

        if (storeAll || session?.best == sample) {
            timeSyncRepository.save(TimeSyncEntity.from(sample, device))
        }
        return sample
    }

    private fun moreCertain(best: TimeSyncSample?, new: TimeSyncSample): TimeSyncSample =
        if (best != null && best.uncertaintyAt(new.createdAt) < new.uncertaintyAt(new.createdAt)) best else new

    fun needsSample(userId: UUID): Boolean =
        maxSamples == UNLIMITED || (sessions[userId]?.samples ?: 0) < maxSamples

    fun getBestEstimate(userId: UUID, at: Instant = Instant.now()): TimeSyncEstimate? {
        val best = sessions[userId]?.best ?: return null

        return TimeSyncEstimate(
            userId = userId,
            offsetMillis = best.offsetMillis,
            delayMillis = 2 * best.uncertaintyAt(at),
            sampleCreatedAt = best.createdAt,
            ageMillis = Instant.now().toEpochMilli() - best.createdAt.toEpochMilli()
        )
    }

    private companion object {
        const val UNLIMITED = 0
    }
}
