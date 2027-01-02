package org.ctc.api.service.websocket

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.ctc.api.service.sync.TimeSyncService
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.stereotype.Component
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketMessage
import org.springframework.web.socket.WebSocketSession
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator
import org.springframework.web.socket.handler.TextWebSocketHandler
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

@Component
class WebSocketService(
    private val timeSyncService: TimeSyncService
) : TextWebSocketHandler() {
    private val userSessions = ConcurrentHashMap<UUID, MutableList<WebSocketSession>>()
    private val mapper = jacksonObjectMapper()
    private val connectedListeners = CopyOnWriteArrayList<(UUID) -> Unit>()
    private val messageListeners = ConcurrentHashMap<String, (UUID, JsonNode) -> Unit>()

    fun onConnected(listener: (UUID) -> Unit) {
        connectedListeners += listener
    }

    fun onMessage(type: String, listener: (UUID, JsonNode) -> Unit) {
        messageListeners[type] = listener
    }

    override fun afterConnectionEstablished(session: WebSocketSession) {
        val principal = session.principal
        if (principal is JwtAuthenticationToken) {
            val userId = UUID.fromString(principal.token.subject)
            val username = principal.token.getClaimAsString("preferred_username")
            println("WebSocket connected: $username ($userId)")
            timeSyncService.reset(userId)
            val safeSession = ConcurrentWebSocketSessionDecorator(session, SEND_TIMEOUT_MS, SEND_BUFFER_BYTES)
            userSessions.computeIfAbsent(userId) { CopyOnWriteArrayList() }.add(safeSession)
            connectedListeners.forEach { it(userId) }
        } else {
            println("WebSocket rejected: missing/invalid token")
            session.close(CloseStatus.NOT_ACCEPTABLE.withReason("Missing or invalid token"))
        }
    }

    override fun afterConnectionClosed(session: WebSocketSession, status: CloseStatus) {
        userSessions.forEach { (_, sessions) -> sessions.removeIf { it.id == session.id } }
        println("WebSocket disconnected: ${session.id}")
    }

    override fun handleMessage(session: WebSocketSession, message: WebSocketMessage<*>) {
        val payload = message.payload.toString().trim()
        if (payload == "ping") {
            return
        }

        val principal = session.principal
        val userId = if (principal is JwtAuthenticationToken) UUID.fromString(principal.token.subject) else null

        try {
            val node = mapper.readTree(payload)
            val type = node.get("type")?.asText() ?: return

            if (type == "time_sync_response" && userId != null) {
                val p = node.get("payload")
                val syncId = UUID.fromString(p.get("syncId").asText())
                val t1 = p.get("t1").asLong()
                val t2 = p.get("t2").asLong()
                val t3 = p.get("t3").asLong()

                timeSyncService.handleResponse(userId, syncId, t1, t2, t3)
                return
            }
            val listener = messageListeners[type]
            if (listener != null && userId != null) {
                listener(userId, node.get("payload"))
                return
            }
            println("Message from ${session.id}: $payload")
        } catch (_: Exception) {
            println("Message from ${session.id}: $payload")
        }
    }

    fun getConnectedUserIds(): Set<UUID> {
        return userSessions.filterValues { it.isNotEmpty() }.keys
    }

    fun sendToUser(userId: UUID, message: String) {
        val textMessage = TextMessage(message)
        val sessions = userSessions[userId] ?: return

        sessions.forEach { session ->
            try {
                if (session.isOpen) {
                    session.sendMessage(textMessage)
                }
            } catch (e: Exception) {
                println("Could not send to $userId: ${e.message}")
            }
        }
    }

    private companion object {
        const val SEND_TIMEOUT_MS = 5_000
        const val SEND_BUFFER_BYTES = 64 * 1024
    }
}
