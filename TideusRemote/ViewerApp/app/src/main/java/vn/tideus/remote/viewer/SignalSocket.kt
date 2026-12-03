package vn.tideus.remote.viewer

import android.os.Handler
import android.os.Looper
import okhttp3.*
import okio.ByteString
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Keeps the Controller paired while the app remains open.
 * When Host is offline, the socket remains available and retries the pairing request.
 * If the signaling socket itself drops, it reconnects with bounded exponential backoff.
 */
class SignalSocket(
    private val serverUrl: String,
    private val credential: String,
    private val listener: (JSONObject) -> Unit
) {
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()
    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var socket: WebSocket? = null
    @Volatile private var stopped = false
    @Volatile private var paired = false
    private var retryCount = 0
    private var reconnectScheduled = false

    private val pairingHeartbeat = object : Runnable {
        override fun run() {
            if (stopped) return
            val active = socket
            if (active != null) {
                active.send(JSONObject().put("type", "ping").toString())
                // A rejected attempt because the Host is offline leaves this socket unpaired.
                // Re-send the same credential later; the server accepts it when the Host returns.
                if (!paired) {
                    active.send(JSONObject().put("type", "controller-connect")
                        .put("credential", credential).toString())
                }
            }
            handler.postDelayed(this, 8_000)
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
            socket = client.newWebSocket(
                Request.Builder().url(serverUrl).build(),
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        socket = webSocket
                        retryCount = 0
                        paired = false
                        webSocket.send(JSONObject().put("type", "controller-connect")
                            .put("credential", credential).toString())
                        handler.removeCallbacks(pairingHeartbeat)
                        handler.postDelayed(pairingHeartbeat, 8_000)
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        try {
                            val message = JSONObject(text)
                            when (message.optString("type")) {
                                "connected" -> paired = true
                                "host-offline" -> {
                                    paired = false
                                    // The server detaches this socket from the old Host identity.
                                    // Re-open it so the next pairing request can bind to a new Host session.
                                    scheduleReconnect()
                                }
                            }
                            listener(message)
                        } catch (_: Exception) {
                        }
                    }

                    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        paired = false
                        listener(JSONObject().put("type", "error")
                            .put("message", t.message ?: "Mất kết nối máy chủ"))
                        scheduleReconnect()
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        paired = false
                        scheduleReconnect()
                    }
                }
            )
        } catch (e: Exception) {
            paired = false
            listener(JSONObject().put("type", "error")
                .put("message", e.message ?: "Không mở được kết nối"))
            scheduleReconnect()
        }
    }

    @Synchronized
    private fun scheduleReconnect() {
        if (stopped || reconnectScheduled) return
        reconnectScheduled = true
        paired = false
        handler.removeCallbacks(pairingHeartbeat)
        socket?.close(1000, "Controller reconnect")
        socket = null
        val delay = (1_000L shl retryCount.coerceAtMost(5)).coerceAtMost(30_000L)
        retryCount++
        handler.postDelayed({
            reconnectScheduled = false
            openSocket()
        }, delay)
    }

    fun send(json: JSONObject) {
        socket?.send(json.toString())
    }

    fun close() {
        stopped = true
        paired = false
        handler.removeCallbacksAndMessages(null)
        socket?.close(1000, "Controller disconnected")
        socket = null
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }
}
