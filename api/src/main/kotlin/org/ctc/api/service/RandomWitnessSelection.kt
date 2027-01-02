package org.ctc.api.service

import org.ctc.api.service.websocket.WebSocketService
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@ConditionalOnProperty("app.verifier.witness-selection", havingValue = "random")
class RandomWitnessSelection(
    webSocketService: WebSocketService,
    private val schedule: RequestSchedule
) : WitnessSelection {
    init {
        webSocketService.onConnected {
            webSocketService.sendToUser(it, """{"type":"witness_selection","payload":{"strategy":"random"}}""")
        }
    }

    override fun requestCreated(prover: UUID, proofId: UUID, lat: Double, lon: Double) =
        schedule.requestCreated(prover, lat, lon)

    override fun accepts(prover: UUID, witness: UUID) = true
}
