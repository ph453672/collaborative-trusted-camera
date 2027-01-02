package org.ctc.api.service

import org.ctc.api.error.exceptions.CaptureAlreadyRunningException
import org.ctc.api.persistence.entity.CaptureContextEntity
import org.ctc.api.persistence.entity.DeviceEntity
import org.ctc.api.persistence.entity.GroupEntity
import org.ctc.api.persistence.entity.SceneEntity
import org.ctc.api.persistence.entity.UserEntity
import org.ctc.api.persistence.repository.CaptureContextRepository
import org.ctc.api.persistence.repository.DeviceRepository
import org.ctc.api.persistence.repository.SceneRepository
import org.ctc.api.service.sync.TimeSyncEstimate
import org.ctc.api.service.sync.TimeSyncService
import org.ctc.api.service.websocket.WebSocketService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class TriggerServiceTest {
    private val group = GroupEntity().apply { id = UUID.randomUUID() }
    private val alice = phone()
    private val bob = phone()

    private val connected = mutableSetOf(alice.user!!.id!!, bob.user!!.id!!)
    private val scenes = CopyOnWriteArrayList<SceneEntity>()
    private val triggered = CopyOnWriteArrayList<UUID>()

    @Volatile
    private var databaseFails = false

    private val sceneRepository = mock(SceneRepository::class.java).also { repo ->
        `when`(repo.findTopByGroup_IdOrderByTimestampDesc(group.id!!)).thenAnswer {
            scenes.lastOrNull().also { Thread.sleep(50) }
        }
        `when`(repo.save(any(SceneEntity::class.java))).thenAnswer { call -> (call.arguments[0] as SceneEntity).also(scenes::add) }
    }
    private val devices = mock(DeviceRepository::class.java).also { repo ->
        for (phone in listOf(alice, bob)) `when`(repo.findByUser_Id(phone.user!!.id!!)).thenReturn(phone)
        `when`(repo.findAllByGroup_Id(group.id!!)).thenReturn(listOf(alice, bob))
    }
    private val contexts = mock(CaptureContextRepository::class.java).also { repo ->
        `when`(repo.save(any(CaptureContextEntity::class.java))).thenAnswer { call ->
            check(!databaseFails) { "Database not available" }
            call.arguments[0]
        }
    }
    private val sockets = mock(WebSocketService::class.java) { call ->
        when (call.method.name) {
            "getConnectedUserIds" -> connected.toSet()
            "sendToUser" -> {
                triggered += call.arguments[0] as UUID
                null
            }
            else -> null
        }
    }
    private val timeSync = mock(TimeSyncService::class.java) { call ->
        if (call.method.name == "getBestEstimate") {
            TimeSyncEstimate(call.arguments[0] as UUID, offsetMillis = 7.0, delayMillis = 20.0, sampleCreatedAt = Instant.now(), ageMillis = 0)
        } else {
            null
        }
    }
    private val groups = mock(GroupService::class.java).also { `when`(it.getGroupById(group.id!!)).thenReturn(group) }

    private val service = TriggerService(sceneRepository, sockets, groups, timeSync, contexts, devices)

    private fun phone() = DeviceEntity().also {
        it.id = UUID.randomUUID()
        it.user = UserEntity().apply { id = UUID.randomUUID() }
        it.group = group
    }

    private fun trigger(phone: DeviceEntity = alice) = service.trigger(phone.user!!.id!!, group.id!!)

    private fun awaitTriggered(count: Int) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (triggered.size < count && System.nanoTime() < deadline) Thread.sleep(10)
        assertEquals(count, triggered.size)
    }

    private fun countdownIsOver() = scenes.forEach { it.timestamp = Instant.now().minusSeconds(1) }

    @Test
    fun `every phone of the group is triggered`() {
        trigger()
        awaitTriggered(2)
        assertEquals(connected, triggered.toSet())
    }

    @Test
    fun `an error while sending does not stop later triggers`() {
        databaseFails = true
        trigger()
        Thread.sleep(200)
        assertTrue(triggered.isEmpty())

        databaseFails = false
        countdownIsOver()
        trigger()
        awaitTriggered(2)
    }

    @Test
    fun `two members who press together start one scene`() {
        val start = CountDownLatch(1)
        val rejected = CopyOnWriteArrayList<Exception>()
        val presses = listOf(alice, bob).map { phone ->
            thread {
                start.await()
                try {
                    trigger(phone)
                } catch (e: Exception) {
                    rejected += e
                }
            }
        }
        start.countDown()
        presses.forEach { it.join() }

        assertEquals(1, scenes.size)
        assertTrue(rejected.single() is CaptureAlreadyRunningException)
        awaitTriggered(2)
    }

    @Test
    fun `phones without a connection are left out`() {
        connected -= bob.user!!.id!!
        trigger()
        awaitTriggered(1)
        assertEquals(alice.user!!.id, triggered.single())
    }

    @Test
    fun `without any reachable phone nobody waits for a countdown`() {
        connected.clear()
        val error = assertThrows(Exception::class.java) { trigger() }
        assertEquals("NoSynchronizedPhoneException", error.javaClass.simpleName)
        assertTrue(scenes.isEmpty())
    }
}
