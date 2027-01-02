package org.ctc.app.socket

import org.ctc.app.waitUntil
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import android.os.Looper
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
class WebSocketClientTest {
    private val server = MockWebServer()
    private val opened = CopyOnWriteArrayList<WebSocket>()
    private val received = CopyOnWriteArrayList<String>()
    private val handled = CopyOnWriteArrayList<String>()

    private val client = WebSocketClient(OkHttpClient(), server.url("/ws").toString()).apply {
        setStrategies(listOf(object : SocketMessageHandler {
            override fun supports(type: String) = type == "note"
            override fun handle(payload: JSONObject) {
                if (payload.has("fail")) throw IllegalStateException("broken handler")
                handled += payload.getString("text")
            }
        }))
    }

    @After
    fun stop() {
        client.disconnect()
        runCatching { server.shutdown() }
    }

    private fun acceptNext() = server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            opened += webSocket
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            received += text
        }
    }))

    private fun connect() {
        acceptNext()
        client.connect()
        waitUntil { opened.isNotEmpty() }
    }

    private fun passTime(seconds: Long) {
        Thread.sleep(200)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
        Thread.sleep(200)
    }

    @Test
    fun `messages reach the handler of their type, broken ones do no harm`() {
        connect()
        for (text in listOf("no json", "{}", """{"type":"unknown"}""", """{"type":"note","payload":{"fail":1}}""")) opened[0].send(text)
        opened[0].send("""{"type":"note","payload":{"text":"hello"}}""")
        waitUntil { handled.isNotEmpty() }
        assertEquals(listOf("hello"), handled)
    }

    @Test
    fun `sends only while connected`() {
        client.send("too early")
        connect()
        waitUntil {
            client.send("in time")
            received.isNotEmpty()
        }
        assertEquals(setOf("in time"), received.toSet())
    }

    @Test
    fun `connecting twice opens one connection`() {
        connect()
        acceptNext()
        client.connect()
        passTime(20)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `connects again after a lost connection`() {
        connect()
        acceptNext()
        opened[0].close(1011, "restart")
        passTime(6)
        waitUntil { opened.size == 2 }
        opened[1].send("""{"type":"note","payload":{"text":"again"}}""")
        waitUntil { handled == listOf("again") }
    }

    @Test
    fun `tries again until the server is back`() {
        repeat(2) { server.enqueue(MockResponse().setResponseCode(502)) }
        client.connect()
        waitUntil { server.requestCount == 1 }
        passTime(6)
        waitUntil { server.requestCount == 2 }
        acceptNext()
        passTime(6)
        waitUntil { opened.size == 1 }
    }

    @Test
    fun `stays silent after the logout`() {
        connect()
        acceptNext()
        client.disconnect()
        passTime(60)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `a logout while connecting ends the attempt`() {
        acceptNext()
        client.connect()
        client.disconnect()
        acceptNext()
        passTime(60)
        val attempts = server.requestCount
        assertEquals(true, attempts <= 1)
        assertEquals(emptyList<String>(), handled)
    }

    @Test
    fun `the end of the old connection does not touch the new one`() {
        connect()
        client.disconnect()
        acceptNext()
        client.connect()
        waitUntil { opened.size == 2 }
        opened[0].close(1000, null)
        passTime(20)
        assertEquals(2, server.requestCount)
        opened[1].send("""{"type":"note","payload":{"text":"still here"}}""")
        waitUntil { handled == listOf("still here") }
    }
}
