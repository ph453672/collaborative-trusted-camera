package org.ctc.app.socket

import org.json.JSONObject

interface SocketMessageHandler {
    fun supports(type: String): Boolean
    fun handle(payload: JSONObject)
}
