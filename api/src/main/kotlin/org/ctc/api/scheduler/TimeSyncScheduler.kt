package org.ctc.api.scheduler

import org.ctc.api.service.sync.TimeSyncService
import org.ctc.api.service.websocket.WebSocketService
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.*

@Component
class TimeSyncScheduler(
    private val webSocketService: WebSocketService,
    private val timeSyncService: TimeSyncService
) {
    @Scheduled(fixedRateString = "\${app.sync.interval-ms}")
    fun broadcastTimeSync() {
        val users = webSocketService.getConnectedUserIds().filter(timeSyncService::needsSample)
        if (users.isEmpty()) {
            return
        }

        val t1 = Instant.now().toEpochMilli()
        for (userId in users) {
            val syncId = UUID.randomUUID()
            timeSyncService.registerRequest(userId, syncId, t1)

            val msg = """
              {
                "type": "time_sync_request",
                "payload": {
                  "syncId": "$syncId",
                  "t1": $t1
                }
              }
            """.trimIndent()

            webSocketService.sendToUser(userId, msg)
        }
    }
}

