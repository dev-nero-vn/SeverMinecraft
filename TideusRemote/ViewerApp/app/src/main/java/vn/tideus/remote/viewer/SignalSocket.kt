package vn.tideus.remote.viewer

import okhttp3.*
import okio.ByteString
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SignalSocket(private val url: String, private val room: String, private val listener: (JSONObject) -> Unit) {
    private val client = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build()
    private var socket: WebSocket? = null
    fun connect() {
        socket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(JSONObject().put("type", "join").put("room", room).put("role", "viewer").toString())
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                try { listener(JSONObject(text)) } catch (_: Exception) {}
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {}
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                listener(JSONObject().put("type", "error").put("message", t.message ?: "Lỗi WebSocket"))
            }
        })
    }
    fun send(json: JSONObject) { socket?.send(json.toString()) }
    fun close() { socket?.close(1000, "Viewer disconnected"); socket = null; client.dispatcher.executorService.shutdown() }
}
