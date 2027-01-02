package org.ctc.shared.utils

import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.InetSocketAddress

class FileUtilsTest {
    private lateinit var node: HttpServer
    private var status = 200
    private var answer = """{"Name":"f","Hash":"QmHash","Size":"3"}"""
    private var request = ""
    private var query = ""

    @BeforeEach
    fun start() {
        node = HttpServer.create(InetSocketAddress("localhost", 15001), 0)
        node.createContext("/api/v0/add") { exchange ->
            query = exchange.requestURI.query
            request = exchange.requestBody.readBytes().decodeToString()
            exchange.sendResponseHeaders(status, answer.length.toLong())
            exchange.responseBody.use { it.write(answer.toByteArray()) }
        }
        node.start()
    }

    @AfterEach
    fun stop() = node.stop(0)

    @Test
    fun `uploads and pins a file`() {
        assertEquals("QmHash", FileUtils.uploadJson("""{"id":1}""", "scene.json"))
        assertTrue(request.contains("""{"id":1}""") && request.contains("scene.json"))
        assertTrue(query.contains("pin=true") && query.contains("cid-version=0"))
    }

    @Test
    fun `a failed upload is an error, the server then tries again`() {
        status = 500
        assertThrows(IOException::class.java) { FileUtils.uploadFile(byteArrayOf(1), "photo.jpg") }
        status = 200
        answer = "{}"
        assertThrows(IOException::class.java) { FileUtils.uploadFile(byteArrayOf(1), "photo.jpg") }
        stop()
        assertThrows(IOException::class.java) { FileUtils.uploadFile(byteArrayOf(1), "photo.jpg") }
        start()
    }
}
