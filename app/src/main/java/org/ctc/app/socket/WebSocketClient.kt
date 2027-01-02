package org.ctc.app.socket

import android.os.Handler
import android.os.Looper
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

class WebSocketClient(
    private val client: OkHttpClient,
    private val wsUrl: String
) {
    private val handler = Handler(Looper.getMainLooper())
    private val reconnect = Runnable { open() }
    private var strategies: List<SocketMessageHandler> = emptyList()
    private var wanted = false

    @Volatile
    private var current: Connection? = null

    fun setStrategies(strategies: List<SocketMessageHandler>) {
        this.strategies = strategies
    }

    @Synchronized
    fun connect() {
        wanted = true
        open()
    }

    @Synchronized
    fun disconnect() {
        wanted = false
        handler.removeCallbacks(reconnect)
        current?.end()
        current = null
        Log.d(TAG, "Disconnected")
    }

    fun send(message: String) {
        if (current?.send(message) != true) Log.w(TAG, "Send failed: not connected")
    }

    @Synchronized
    private fun open() {
        if (!wanted || current != null) return
        val connection = Connection()
        current = connection
        connection.socket = client.newWebSocket(Request.Builder().url(wsUrl).build(), connection)
    }

    @Synchronized
    private fun lost(connection: Connection) {
        if (connection !== current) return
        current = null
        handler.removeCallbacks(reconnect)
        handler.postDelayed(reconnect, RECONNECT_MS)
    }

    private inner class Connection : WebSocketListener() {
        lateinit var socket: WebSocket

        @Volatile
        private var open = false

        fun send(message: String): Boolean = open && socket.send(message)

        fun end() {
            if (open) socket.close(NORMAL_CLOSURE, "Client disconnect") else socket.cancel()
        }

        override fun onOpen(webSocket: WebSocket, response: Response) {
            Log.d(TAG, "Connected to $wsUrl")
            socket = webSocket
            open = true
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (this !== current) return
            try {
                val json = JSONObject(text)
                val type = json.optString("type", "")
                val payload = json.optJSONObject("payload") ?: JSONObject()
                strategies.firstOrNull { it.supports(type) }?.handle(payload) ?: Log.w(TAG, "No strategy for type: $type")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to handle message: $text", e)
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            Log.w(TAG, "Connection failed: ${t.message}")
            close()
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(NORMAL_CLOSURE, null)
            close()
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            Log.w(TAG, "Closed: $code $reason")
            close()
        }

        private fun close() {
            open = false
            lost(this)
        }
    }

    private companion object {
        const val TAG = "WebSocket"
        const val NORMAL_CLOSURE = 1000
        const val RECONNECT_MS = 5_000L
    }
}
