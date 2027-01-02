package org.ctc.app.scene

import android.content.Context
import org.ctc.app.auth.AuthManager
import org.ctc.app.auth.TokenRefresher
import org.ctc.app.context
import org.ctc.app.jwt
import org.ctc.app.keycloak
import org.ctc.app.tokenStorage
import org.ctc.app.validToken
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
class SceneManagerTest {
    private val server = MockWebServer()
    private val storage = tokenStorage()
    private val auth = AuthManager(storage, server.keycloak(), TokenRefresher(storage, server.keycloak()))
    private val alice = UUID.randomUUID()

    private val published = mutableMapOf<UUID, String>()
    private val files = mutableMapOf<String, ByteArray>()
    private val downloads = CopyOnWriteArrayList<String>()
    private var offline = false
    private var now = Instant.parse("2027-01-01T12:00:00Z")
    private val manager = SceneManager(context, auth, { if (offline) throw IOException("offline") else published[it].orEmpty() }, { now }) { hash ->
        downloads += hash
        files[hash] ?: throw IOException("not found")
    }

    @Before
    fun logIn() = logIn(alice)

    @After
    fun stop() = server.shutdown()

    private fun logIn(user: UUID) = storage.storeAccessToken(validToken(jwt(user)))

    private fun publish(time: String = "2026-12-31T12:00:00Z", images: List<String> = listOf("QmA", "QmB")): UUID {
        val id = UUID.randomUUID()
        published[id] = "Qm${files.size}"
        files[published.getValue(id)] =
            """{"id":"$id","name":"N","description":"D","lat":52.1,"lon":7.5,"timestamp":"$time","images":[${images.joinToString { "\"$it\"" }}],"rootCertificate":"QmRoot","future":1}""".toByteArray()
        images.forEach { files[it] = it.toByteArray() }
        manager.addSceneId(id)
        return id
    }

    private fun lookUp() = runBlocking { manager.findPublished() }

    private fun download(id: UUID) = runBlocking { runCatching { manager.download(id) }.isSuccess }

    private fun states() = manager.getEntries().associate { it.id to it.state }

    @Test
    fun `loads the photos only after the download was asked for, and only once`() {
        val id = publish()
        lookUp()
        assertEquals(SceneState.PUBLISHED, states()[id])
        assertEquals("N", manager.getEntries().single().scene!!.name)
        assertNull(manager.getScene(id))
        assertEquals(1, downloads.size)

        assertTrue(download(id))
        assertEquals(SceneState.LOADED, states()[id])
        assertEquals(listOf("QmA", "QmB"), manager.getScene(id)!!.images)
        assertEquals("QmA", manager.getImageFile(id, "QmA").readText())
        downloads.clear()
        lookUp()
        assertTrue(download(id))
        assertTrue(downloads.isEmpty())
    }

    @Test
    fun `a scene that is not published yet changes its state with the time`() {
        val id = UUID.randomUUID()
        manager.addSceneId(id)
        lookUp()
        assertEquals(SceneEntry(id, SceneState.PUBLISHING, now, null), manager.getEntries().single())
        now = now.plusSeconds(6 * 60)
        assertEquals(SceneState.DELAYED, states()[id])
        now = now.plusSeconds(2 * 60 * 60)
        lookUp()
        assertEquals(SceneState.NOT_FOUND, states()[id])
        manager.removeScene(id)
        assertTrue(manager.getSceneIds().isEmpty())
    }

    @Test
    fun `a scene is only given up when the contract does not know it`() {
        val id = publish()
        val old = UUID.randomUUID()
        context.getSharedPreferences("scene_manager", Context.MODE_PRIVATE).edit().putStringSet("scene_ids", setOf("$old")).commit()
        now = now.plusSeconds(3 * 60 * 60)
        offline = true
        lookUp()
        assertEquals(mapOf(id to SceneState.UNREACHABLE, old to SceneState.UNREACHABLE), states())

        offline = false
        val scene = files.remove(published.getValue(id))!!
        lookUp()
        assertEquals("Published, but not loadable", mapOf(id to SceneState.UNREACHABLE, old to SceneState.NOT_FOUND), states())

        files[published.getValue(id)] = scene
        lookUp()
        assertEquals(mapOf(id to SceneState.PUBLISHED, old to SceneState.NOT_FOUND), states())
    }

    @Test
    fun `an interrupted download is not taken for a photo`() {
        val id = publish()
        val photo = files.remove("QmB")!!
        lookUp()
        assertFalse(download(id))
        assertEquals(SceneState.PUBLISHED, states()[id])
        assertFalse(manager.getImageFile(id, "QmB").exists())

        files["QmB"] = photo
        downloads.clear()
        assertTrue(download(id))
        assertEquals("What is there is not loaded again", listOf("QmB"), downloads.toList())
        assertEquals(SceneState.LOADED, states()[id])
    }

    @Test
    fun `an empty answer is not taken for a photo`() {
        val id = publish()
        files["QmB"] = ByteArray(0)
        lookUp()
        assertFalse(download(id))
        assertNull(manager.getScene(id))
    }

    @Test
    fun `one broken scene does not stop the others`() {
        val broken = publish()
        files[published.getValue(broken)] = "<html>".toByteArray()
        val fine = publish(images = listOf("QmC"))
        lookUp()
        assertEquals(mapOf(broken to SceneState.PUBLISHING, fine to SceneState.PUBLISHED), states())
    }

    @Test
    fun `a hash can not leave the folder`() {
        val id = publish(images = listOf("../../evil"))
        lookUp()
        download(id)
        assertEquals(SceneState.PUBLISHING, states()[id])
        assertTrue(context.filesDir.walk().none { "evil" in it.name })
    }

    @Test
    fun `the newest scene comes first`() {
        val old = publish("2026-01-01T00:00:00Z", listOf("Qm1x"))
        val new = publish("2026-12-31T00:00:00Z", listOf("Qm2x"))
        val unpublished = UUID.randomUUID().also(manager::addSceneId)
        lookUp()
        assertEquals(listOf(unpublished, new, old), manager.getEntries().map { it.id })
    }

    @Test
    fun `uploads that finish together are all remembered`() {
        val ids = List(40) { UUID.randomUUID() }
        ids.map { thread { manager.addSceneId(it) } }.forEach { it.join() }
        assertEquals(ids.toSet(), manager.getSceneIds().toSet())
    }

    @Test
    fun `every user has a list of their own`() {
        val scene = publish()
        logIn(UUID.randomUUID())
        assertTrue(manager.getSceneIds().isEmpty())
        logIn(alice)
        assertEquals(listOf(scene), manager.getSceneIds())
    }

    @Test
    fun `scenes from before the split go to the next user`() {
        val old = UUID.randomUUID()
        context.getSharedPreferences("scene_manager", Context.MODE_PRIVATE).edit().putStringSet("scene_ids", setOf("$old", "broken")).commit()
        assertEquals(listOf(old), manager.getSceneIds())
        logIn(UUID.randomUUID())
        assertTrue(manager.getSceneIds().isEmpty())
    }

    @Test
    fun `without a login there is nothing to see and nothing breaks`() {
        storage.removeAccessToken()
        manager.addSceneId(UUID.randomUUID())
        manager.deleteAllScenes()
        lookUp()
        assertTrue(manager.getEntries().isEmpty())
    }

    @Test
    fun `deleting removes the list and the files of this user only`() {
        val mine = publish()
        lookUp()
        logIn(UUID.randomUUID())
        val other = publish(images = listOf("QmZ"))
        lookUp()
        assertTrue(download(other))
        manager.deleteAllScenes()
        assertFalse(manager.getImageFile(other, "QmZ").exists())
        logIn(alice)
        assertEquals(mapOf(mine to SceneState.PUBLISHED), states())
    }
}
