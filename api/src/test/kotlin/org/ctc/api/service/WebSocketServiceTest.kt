package org.ctc.api.service

import org.ctc.api.service.sync.TimeSyncService
import org.ctc.api.service.websocket.WebSocketService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class WebSocketServiceTest {
    private val user = UUID.randomUUID()
    private val received = ConcurrentLinkedQueue<String>()
    private val writing = AtomicBoolean()
    private val service = WebSocketService(mock(TimeSyncService::class.java))

    private val session = mock(WebSocketSession::class.java) { call ->
        when (call.method.name) {
            "getId" -> "session"
            "isOpen" -> true
            "getPrincipal" -> JwtAuthenticationToken(
                Jwt.withTokenValue("token").header("alg", "none").subject(user.toString()).build()
            )
            "sendMessage" -> {
                check(writing.compareAndSet(false, true)) { "TEXT_PARTIAL_WRITING" }
                Thread.sleep(2)
                received += (call.arguments[0] as TextMessage).payload
                writing.set(false)
                null
            }
            else -> null
        }
    }

    @Test
    fun `no message is lost when several threads send at once`() {
        service.afterConnectionEstablished(session)
        (0 until 8).map { sender ->
            thread { repeat(10) { service.sendToUser(user, "$sender-$it") } }
        }.forEach { it.join() }

        assertEquals((0 until 8).flatMap { sender -> (0 until 10).map { "$sender-$it" } }.toSet(), received.toSet())
    }

    @Test
    fun `a closed connection is removed`() {
        service.afterConnectionEstablished(session)
        assertEquals(setOf(user), service.getConnectedUserIds())
        service.afterConnectionClosed(session, CloseStatus.NORMAL)
        assertEquals(emptySet<UUID>(), service.getConnectedUserIds())
    }
}
