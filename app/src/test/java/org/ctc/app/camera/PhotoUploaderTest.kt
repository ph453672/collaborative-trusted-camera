package org.ctc.app.camera

import org.ctc.app.api.AggregatorApi
import org.ctc.app.api
import org.ctc.app.json
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class PhotoUploaderTest {
    private val server = MockWebServer()
    private val uploader = PhotoUploader(server.api<AggregatorApi>(), retryMs = 1)
    private val scene = UUID.randomUUID()
    private val photo = File.createTempFile("photo", ".jpg").apply { writeText("signed photo") }

    @After
    fun stop() = server.shutdown()

    private fun upload() = runBlocking { uploader.upload(scene, photo) }

    private val accepted = json("""{"accepted":true}""")

    @Test
    fun `sends the photo with its scene`() {
        server.enqueue(accepted)
        assertNull(upload())
        val request = server.takeRequest()
        assertEquals("$scene", request.requestUrl!!.queryParameter("sceneId"))
        assertTrue(request.body.readUtf8().contains("signed photo"))
    }

    @Test
    fun `survives a restart of the server and a lost connection`() {
        server.enqueue(json("", 502))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        server.enqueue(accepted)
        assertNull(upload())
    }

    @Test
    fun `tells the reason if the server rejects the photo and does not ask again`() {
        server.enqueue(json("""{"code":204,"message":"The upload window of this scene is closed."}""", 410))
        assertEquals("The upload window of this scene is closed.", upload())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `gives up after four attempts`() {
        repeat(6) { server.enqueue(json("", 500)) }
        assertEquals("Server response: 500", upload())
        assertEquals(4, server.requestCount)
    }
}
