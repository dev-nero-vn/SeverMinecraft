package vn.tideus.remote.host

import android.os.Handler
import android.os.Looper
import okhttp3.*
import okio.ByteString
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SignalSocket(
    private val url: String,
    private val deviceId: String,
    private val token: String,
    private val listener: (JSONObject) -> Unit
) {
    private val client = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build()
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var socket: WebSocket? = null
    @Volatile private var stopped = false
    private var retryCount = 0
    private var reconnectScheduled = false
    private val heartbeat = object : Runnable {
        override fun run() {
            if (stopped) return
            socket?.send(JSONObject().put("type", "ping").toString())
            handler.postDelayed(this, 25_000)
        }
    }

    fun connect() {
        stopped = false
        openSocket()
    }

    private fun openSocket() {
        if (stopped) return
        reconnectScheduled = false
        try {
            socket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    retryCount = 0
                    webSocket.send(JSONObject().put("type", "host-register")
                        .put("deviceId", deviceId).put("token", token)
                        .put("name", android.os.Build.MODEL ?: "Android Host").toString())
                    handler.removeCallbacks(heartbeat)
                    handler.post(heartbeat)
                }
                override fun onMessage(webSocket: WebSocket, text: String) {
                    try { listener(JSONObject(text)) } catch (_: Exception) {}
                }
                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {}
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    listener(JSONObject().put("type", "error").put("message", t.message ?: "Mất kết nối máy chủ"))
                    scheduleReconnect()
                }
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { scheduleReconnect() }
            })
        } catch (e: Exception) {
            listener(JSONObject().put("type", "error").put("message", e.message ?: "Không mở được kết nối"))
            scheduleReconnect()
        }
    }

    @Synchronized private fun scheduleReconnect() {
        if (stopped || reconnectScheduled) return
        reconnectScheduled = true
        handler.removeCallbacks(heartbeat)
        val delay = (1000L shl retryCount.coerceAtMost(5)).coerceAtMost(30_000L)
        retryCount++
        handler.postDelayed({ openSocket() }, delay)
    }

    fun send(json: JSONObject) { socket?.send(json.toString()) }

    fun close() {
        stopped = true
        handler.removeCallbacksAndMessages(null)
        socket?.close(1000, "Host stopped")
        socket = null
        client.dispatcher.executorService.shutdown()
    }
}