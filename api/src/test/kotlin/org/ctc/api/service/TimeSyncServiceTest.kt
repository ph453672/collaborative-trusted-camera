package org.ctc.api.service

import org.ctc.api.persistence.entity.DeviceEntity
import org.ctc.api.persistence.repository.DeviceRepository
import org.ctc.api.persistence.repository.TimeSyncRepository
import org.ctc.api.service.sync.TimeSyncSample
import org.ctc.api.service.sync.TimeSyncService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.`when`
import java.time.Instant
import java.util.UUID
import kotlin.math.abs

class TimeSyncServiceTest {
    private val user = UUID.randomUUID()
    private val devices = mock(DeviceRepository::class.java).also {
        `when`(it.findByUser_Id(user)).thenReturn(DeviceEntity())
    }

    private fun service(maxSamples: Int = 0) =
        TimeSyncService(mock(TimeSyncRepository::class.java), devices, maxSamples, storeAll = false)

    private fun TimeSyncService.measure(rtt: Long, clockOffset: Long = 0) {
        val id = UUID.randomUUID()
        val sentAt = System.currentTimeMillis() - rtt
        val phoneTime = sentAt + rtt / 2 + clockOffset
        registerRequest(user, id, sentAt)
        handleResponse(user, id, sentAt, phoneTime, phoneTime)
    }

    @Test
    fun `fastest sample wins`() {
        val service = service()
        service.measure(rtt = 400, clockOffset = 900)
        service.measure(rtt = 60, clockOffset = -560)
        service.measure(rtt = 200, clockOffset = 300)
        assertEquals(-560.0, service.getBestEstimate(user)!!.offsetMillis, 25.0)
    }

    @Test
    fun `measuring ends after enough valid samples and starts again after a reconnect`() {
        val service = service(maxSamples = 10)
        repeat(10) {
            assertTrue(service.needsSample(user))
            service.measure(rtt = 5_000)
            assertTrue(service.needsSample(user))
            service.measure(rtt = 50)
        }
        assertFalse(service.needsSample(user))

        service.reset(user)
        assertTrue(service.needsSample(user))
        assertNull(service.getBestEstimate(user))
    }

    @Test
    fun `slow connections still take part, up to two seconds`() {
        val service = service()
        service.measure(rtt = 2_500)
        assertNull(service.getBestEstimate(user))
        service.measure(rtt = 1_500)
        assertEquals(1_500.0, service.getBestEstimate(user)!!.delayMillis, 50.0)
    }

    @Test
    fun `offset error stays within half of the round trip time`() {
        for (uplinkShare in listOf(0.0, 0.25, 0.75, 1.0)) {
            val service = service()
            val rtt = 800L
            val id = UUID.randomUUID()
            val sentAt = System.currentTimeMillis() - rtt
            val phoneTime = sentAt + (rtt * uplinkShare).toLong() + 5_000
            service.registerRequest(user, id, sentAt)
            service.handleResponse(user, id, sentAt, phoneTime, phoneTime)

            val estimate = service.getBestEstimate(user)!!
            assertTrue(abs(estimate.offsetMillis - 5_000) <= estimate.delayMillis / 2)
        }
    }

    @Test
    fun `phone can not fake a fast connection with a long processing time`() {
        val service = service()
        val id = UUID.randomUUID()
        val sentAt = System.currentTimeMillis() - 300
        service.registerRequest(user, id, sentAt)
        assertNull(service.handleResponse(user, id, sentAt, sentAt, sentAt + 10_000))
        assertNull(service.getBestEstimate(user))
    }

    private fun sample(rtt: Double, createdAt: Instant) =
        TimeSyncSample(UUID.randomUUID(), user, 0, 0, 0, 0, 0.0, rtt, createdAt)

    @Test
    fun `an old fast sample gets less certain than a fresh slower one`() {
        val now = Instant.now()
        val old = sample(rtt = 20.0, createdAt = now.minusSeconds(3_600))
        assertEquals(10.0, old.uncertaintyAt(old.createdAt), 0.001)
        assertEquals(190.0, old.uncertaintyAt(now), 0.001)
        assertTrue(sample(rtt = 60.0, createdAt = now).uncertaintyAt(now) < old.uncertaintyAt(now))
    }

    @Test
    fun `only samples that improve the estimate are stored`() {
        val repository = mock(TimeSyncRepository::class.java)
        val service = TimeSyncService(repository, devices, 0, storeAll = false)
        listOf(200L, 400L, 60L, 300L).forEach { service.measure(rtt = it) }
        assertEquals(2, mockingDetails(repository).invocations.count { it.method.name == "save" })
    }

    @Test
    fun `measuring never ends without a limit`() {
        val service = service(maxSamples = 0)
        repeat(50) { service.measure(rtt = 50) }
        assertTrue(service.needsSample(user))
    }
}
