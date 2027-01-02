package org.ctc.api.service

import org.ctc.api.service.websocket.WebSocketService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import java.util.UUID

class RandomWitnessSelectionTest {
    private val sent = mutableListOf<String>()
    private var connected: (UUID) -> Unit = {}

    private val socket = mock(WebSocketService::class.java) { call ->
        when (call.method.name) {
            "onConnected" -> connected = call.getArgument(0)
            "sendToUser" -> sent += call.getArgument<String>(1)
        }
        null
    }
    private val selection = RandomWitnessSelection(socket, RequestSchedule(socket))

    @Test
    fun `leaves the choice to the witnesses and accepts all of them`() {
        connected(UUID.randomUUID())
        assertEquals("""{"type":"witness_selection","payload":{"strategy":"random"}}""", sent.single())
        assertTrue(selection.accepts(UUID.randomUUID(), UUID.randomUUID()))
    }

    @Test
    fun `only suggests the time of the next request`() {
        selection.requestCreated(UUID.randomUUID(), UUID.randomUUID(), 51.96, 7.6)
        assertEquals("""{"type":"request_schedule","payload":{"nextInMs":60000}}""", sent.single())
    }
}
