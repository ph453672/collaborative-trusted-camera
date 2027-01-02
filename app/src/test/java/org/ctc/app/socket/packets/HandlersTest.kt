package org.ctc.app.socket.packets

import org.ctc.app.camera.CameraManager
import org.ctc.app.proofer.ProofScheduler
import org.ctc.app.witness.ProofRequestManager
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.invocation.InvocationOnMock
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class HandlersTest {
    private val calls = mutableListOf<String>()
    private var cameraOpen = true

    private fun record(call: InvocationOnMock): Any? {
        if (call.method.name == "hasController") return cameraOpen
        calls += call.method.name + call.arguments.toList()
        return null
    }

    private val camera = mock(CameraManager::class.java, ::record)
    private val requests = mock(ProofRequestManager::class.java, ::record)
    private val scheduler = mock(ProofScheduler::class.java, ::record)
    private val trigger = TriggerHandler(camera)
    private val witness = WitnessHandler(requests, scheduler)

    @Test
    fun `time sync answers with the clock of the phone`() {
        val sent = mutableListOf<JSONObject>()
        val handler = TimeSyncRequestHandler({ sent += JSONObject(it) }, clock = { 5_000L })
        assertTrue(handler.supports("time_sync_request"))
        handler.handle(JSONObject("""{"syncId":"abc","t1":4000}"""))
        val payload = sent.single().getJSONObject("payload")
        assertEquals("time_sync_response", sent.single().getString("type"))
        assertEquals("abc", payload.getString("syncId"))
        assertEquals(listOf(4_000L, 5_000L, 5_000L), listOf("t1", "t2", "t3").map(payload::getLong))
    }

    @Test
    fun `a trigger starts the countdown, also with a time in fractions`() {
        val scene = UUID.randomUUID()
        assertTrue(trigger.supports("capture") && !trigger.supports("witness_request"))
        trigger.handle(JSONObject("""{"sceneId":"$scene","captureTime":1798751600123.5}"""))
        assertEquals(listOf("triggerCountdown[1798751600123, $scene]"), calls)
    }

    @Test
    fun `incomplete triggers and triggers without a camera are ignored`() {
        trigger.handle(JSONObject("""{"sceneId":"none","captureTime":1}"""))
        trigger.handle(JSONObject("""{"captureTime":1}"""))
        trigger.handle(JSONObject("""{"sceneId":"${UUID.randomUUID()}"}"""))
        cameraOpen = false
        trigger.handle(JSONObject("""{"sceneId":"${UUID.randomUUID()}","captureTime":1}"""))
        assertTrue("$calls", calls.isEmpty())
    }

    @Test
    fun `the server leads the witness`() {
        assertTrue(listOf("witness_selection", "witness_request", "request_schedule").all(witness::supports))
        assertFalse(witness.supports("capture"))
        witness.handle(JSONObject("{}"))
        witness.handle(JSONObject("""{"strategy":"random"}"""))
        witness.handle(JSONObject("""{"tag":"00ff"}"""))
        witness.handle(JSONObject("""{"nextInMs":45000}"""))
        assertEquals(listOf("use[SERVER]", "use[RANDOM]", "assigned[255]", "nextIn[45000]"), calls)
    }
}
