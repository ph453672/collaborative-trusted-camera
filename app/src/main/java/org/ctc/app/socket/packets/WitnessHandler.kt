package org.ctc.app.socket.packets

import org.ctc.app.proofer.ProofScheduler
import org.ctc.app.socket.SocketMessageHandler
import org.ctc.app.witness.ProofRequestManager
import org.ctc.app.witness.WitnessSelection
import org.json.JSONObject

class WitnessHandler(
    private val proofRequestManager: ProofRequestManager,
    private val proofScheduler: ProofScheduler
) : SocketMessageHandler {
    override fun supports(type: String): Boolean = type == SELECTION || type == REQUEST || type == SCHEDULE

    override fun handle(payload: JSONObject) {
        if (payload.has("nextInMs")) {
            proofScheduler.nextIn(payload.getLong("nextInMs"))
            return
        }
        val tag = payload.optString("tag").toLongOrNull(16)
        if (tag != null) proofRequestManager.assigned(tag)
        else proofRequestManager.use(WitnessSelection.of(payload.optString("strategy", "server")))
    }

    private companion object {
        const val SELECTION = "witness_selection"
        const val REQUEST = "witness_request"
        const val SCHEDULE = "request_schedule"
    }
}
