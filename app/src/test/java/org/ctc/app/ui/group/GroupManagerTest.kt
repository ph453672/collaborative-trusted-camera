package org.ctc.app.ui.group

import org.ctc.app.api.CoordinatorApi
import org.ctc.app.api
import org.ctc.app.json
import org.ctc.app.location.LocationManager
import org.ctc.app.waitUntil
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowSystemClock
import java.io.IOException
import java.time.Duration
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
class GroupManagerTest {
    private val server = MockWebServer()
    private val requests = CopyOnWriteArrayList<String>()
    private val groups = mutableMapOf<String, String>()

    @Volatile
    private var membership: String? = null

    @Volatile
    private var leaveDelay = 0L

    @Volatile
    private var position: Pair<Double, Double>? = 52.1 to 7.5

    private val location = mock(LocationManager::class.java) { call -> if (call.method.name == "getLocation") position else null }
    private val manager: GroupManager
    private val changes = CopyOnWriteArrayList<GroupInfo?>()

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path!!
                requests += "${request.method} $path"
                val id = path.substringAfterLast('/')
                return when {
                    path == "/api/group" -> UUID.randomUUID().toString().let { new ->
                        groups[new] = "New"
                        membership = new
                        group(new)
                    }
                    path == "/api/group/leave" -> {
                        Thread.sleep(leaveDelay)
                        membership = null
                        MockResponse().setResponseCode(204)
                    }
                    id !in groups -> json("""{"message":"Group not found"}""", 404)
                    request.method == "POST" -> {
                        membership = id
                        group(id)
                    }
                    else -> group(id)
                }
            }
        }
        manager = GroupManager(server.api<CoordinatorApi>(), location)
        manager.addOnGroupChangedListener(changes::add)
    }

    @After
    fun stop() = server.shutdown()

    private fun group(id: String) = json("""{"id":"$id","name":"${groups[id]}","description":"D","createdBy":"$id","createdAt":0,"memberCount":1}""")

    private fun existingGroup(name: String = "Group"): UUID = UUID.randomUUID().also { groups["$it"] = name }

    @Test
    fun `joining and leaving reaches server and listeners`() {
        val group = manager.joinGroup(existingGroup())
        assertEquals(group, manager.currentGroup.value)
        manager.leaveGroup(group)
        waitUntil { changes.size == 2 }
        assertEquals(listOf(group, null), changes)
        assertNull(membership)
    }

    @Test
    fun `a new group starts at the current position`() {
        assertEquals("New", manager.createGroup("New", "D").name)
        position = null
        assertThrows(IOException::class.java) { manager.createGroup("New", "D") }
    }

    @Test
    fun `a problem keeps the current group and names the reason`() {
        val group = manager.joinGroup(existingGroup())
        val error = assertThrows(IOException::class.java) { manager.joinGroup(UUID.randomUUID()) }
        assertEquals("Group not found", error.message)
        assertEquals(group, manager.currentGroup.value)
    }

    @Test
    fun `leaving slowly does not throw the user out of the next group`() {
        val first = manager.joinGroup(existingGroup("First"))
        leaveDelay = 300
        manager.leaveGroup(first)
        waitUntil { requests.any { it.contains("leave") } }
        val second = manager.joinGroup(existingGroup("Second"))
        Thread.sleep(500)
        assertEquals(second, manager.currentGroup.value)
        assertEquals("${second.id}", membership)
    }

    @Test
    fun `a late goodbye to an older group is ignored`() {
        val first = manager.joinGroup(existingGroup("First"))
        val second = manager.joinGroup(existingGroup("Second"))
        manager.leaveGroup(first)
        Thread.sleep(200)
        assertEquals(second, manager.currentGroup.value)
        assertEquals("${second.id}", membership)
    }

    @Test
    fun `visible groups are loaded once and sorted`() {
        val seen = setOf(existingGroup("B"), existingGroup("A"))
        waitUntil {
            manager.updateVisibleGroups(seen)
            manager.visibleGroups.value.size == 2
        }
        assertEquals(listOf("A", "B"), manager.visibleGroups.value.map { it.name })
        repeat(50) { manager.updateVisibleGroups(seen) }
        assertEquals(2, requests.size)
        manager.updateVisibleGroups(emptySet())
        assertEquals(emptyList<GroupInfo>(), manager.visibleGroups.value)
    }

    @Test
    fun `an unknown group does not flood the server`() {
        ShadowSystemClock.advanceBy(Duration.ofMinutes(1))
        val unknown = setOf(UUID.randomUUID())
        repeat(200) {
            manager.updateVisibleGroups(unknown)
            Thread.sleep(2)
        }
        assertEquals(1, requests.size)
        ShadowSystemClock.advanceBy(11, TimeUnit.SECONDS)
        manager.updateVisibleGroups(unknown)
        waitUntil { requests.size == 2 }
    }

    @Test
    fun `many threads at once do no harm`() {
        val ids = List(20) { existingGroup("G$it") }
        val problems = CopyOnWriteArrayList<Throwable>()
        List(6) { index ->
            thread {
                runCatching {
                    repeat(40) {
                        manager.updateVisibleGroups(ids.shuffled().take(10).toSet())
                        manager.addOnGroupChangedListener { }
                        if (index == 0) manager.joinGroup(ids.random())
                        if (index == 1) manager.reset()
                    }
                }.onFailure(problems::add)
            }
        }.forEach { it.join() }
        assertEquals(emptyList<Throwable>(), problems)
    }
}
