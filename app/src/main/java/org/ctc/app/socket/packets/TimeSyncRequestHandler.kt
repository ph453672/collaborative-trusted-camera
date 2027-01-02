package org.ctc.app.socket.packets

import org.ctc.camera.CaptureClock
import org.ctc.app.socket.SocketMessageHandler
import org.json.JSONObject

class TimeSyncRequestHandler(
    private val send: (String) -> Unit,
    private val clock: () -> Long = { CaptureClock.now() }
) : SocketMessageHandler {

    override fun supports(type: String): Boolean {
        return type.equals("time_sync_request", ignoreCase = true)
    }

    override fun handle(payload: JSONObject) {
        val syncIdStr = payload.optString("syncId", "")
        val t1 = payload.optLong("t1", Long.MIN_VALUE)
        val t2 = clock()
        val t3 = clock()

        val resPayload = JSONObject()
            .put("syncId", syncIdStr)
            .put("t1", t1)
            .put("t2", t2)
            .put("t3", t3)

        val response = JSONObject()
            .put("type", "time_sync_response")
            .put("payload", resPayload)

        send(response.toString())
    }
}