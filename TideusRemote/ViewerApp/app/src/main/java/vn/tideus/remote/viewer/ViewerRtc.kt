package vn.tideus.remote.viewer

import android.content.Context
import org.json.JSONObject
import org.webrtc.*
import java.nio.ByteBuffer

class ViewerRtc(
    private val context: Context,
    serverUrl: String,
    credential: String,
    private val renderer: SurfaceViewRenderer,
    private val egl: EglBase,
    private val status: (String) -> Unit
) {
    private val factory: PeerConnectionFactory
    private val peer: PeerConnection
    private val signal: SignalSocket
    @Volatile private var control: DataChannel? = null
    @Volatile private var stopped = false
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    @Volatile private var remoteDescriptionReady = false

    init {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
        val config = PeerConnection.RTCConfiguration(listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
        ))
        peer = factory.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) { status("WebRTC: $state") }
            override fun onStandardizedIceConnectionChange(state: PeerConnection.IceConnectionState) {}
            override fun onConnectionChange(state: PeerConnection.PeerConnectionState) { status("Kết nối: $state") }
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {}
            override fun onIceCandidate(candidate: IceCandidate) {
                sendSignal(JSONObject().put("kind", "candidate").put("sdpMid", candidate.sdpMid)
                    .put("sdpMLineIndex", candidate.sdpMLineIndex).put("candidate", candidate.sdp))
            }
            override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) {}
            override fun onAddStream(stream: MediaStream) { stream.videoTracks.forEach { it.addSink(renderer) } }
            override fun onRemoveStream(stream: MediaStream) {}
            override fun onDataChannel(channel: DataChannel) { attachControl(channel) }
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver, mediaStreams: Array<out MediaStream>) {
                (receiver.track() as? VideoTrack)?.addSink(renderer)
            }
        }) ?: throw IllegalStateException("Không tạo được PeerConnection")
        signal = SignalSocket(serverUrl, credential) { onSignal(it) }
    }

    fun connect() { signal.connect(); status("Đang tìm Host đã ghép...") }

    private fun onSignal(message: JSONObject) {
        when (message.optString("type")) {
            "connected" -> status("Đã kết nối Host · ${message.optString("name", "Android")}")
            "host-offline" -> {
                status("Host đang ngoại tuyến · Controller sẽ tự thử ghép lại")
                synchronized(pendingRemoteCandidates) {
                    remoteDescriptionReady = false
                    pendingRemoteCandidates.clear()
                }
                control = null
            }
            "host-replaced" -> status("Host đang đăng nhập ở một phiên khác")
            "signal" -> {
                val payload = message.optJSONObject("payload") ?: return
                when (payload.optString("kind")) {
                    "offer" -> {
                        val desc = SessionDescription(SessionDescription.Type.OFFER, payload.optString("sdp"))
                        peer.setRemoteDescription(object : BaseSdpObserver() {
                            override fun onSetSuccess() {
                                synchronized(pendingRemoteCandidates) {
                                    remoteDescriptionReady = true
                                    pendingRemoteCandidates.forEach { peer.addIceCandidate(it) }
                                    pendingRemoteCandidates.clear()
                                }
                                peer.createAnswer(object : BaseSdpObserver() {
                                    override fun onCreateSuccess(description: SessionDescription) {
                                        peer.setLocalDescription(object : BaseSdpObserver() {
                                            override fun onSetSuccess() {
                                                sendSignal(JSONObject().put("kind", "answer").put("sdpType", "answer").put("sdp", description.description))
                                            }
                                        }, description)
                                    }
                                }, MediaConstraints())
                            }
                            override fun onSetFailure(error: String) { status("Không nhận được màn hình Host: $error") }
                        }, desc)
                    }
                    "candidate" -> {
                        val candidate = IceCandidate(payload.optString("sdpMid"), payload.optInt("sdpMLineIndex"), payload.optString("candidate"))
                        synchronized(pendingRemoteCandidates) {
                            if (remoteDescriptionReady) peer.addIceCandidate(candidate) else pendingRemoteCandidates.add(candidate)
                        }
                    }
                }
            }
            "error" -> status("Không thể kết nối: ${message.optString("message")}")
        }
    }

    private fun attachControl(channel: DataChannel) {
        control = channel
        channel.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) {}
            override fun onStateChange() { status("Điều khiển: ${channel.state()}") }
            override fun onMessage(buffer: DataChannel.Buffer) {}
        })
    }

    private fun sendControl(command: JSONObject) {
        val channel = control ?: return
        if (channel.state() != DataChannel.State.OPEN) return
        val bytes = ByteBuffer.wrap(command.toString().toByteArray(Charsets.UTF_8))
        channel.send(DataChannel.Buffer(bytes, false))
    }

    fun sendTap(x: Float, y: Float, longPress: Boolean = false) {
        sendControl(JSONObject().put("kind", "tap").put("x", x).put("y", y).put("longPress", longPress))
    }
    fun sendSwipe(x1: Float, y1: Float, x2: Float, y2: Float, duration: Long) {
        sendControl(JSONObject().put("kind", "swipe").put("x1", x1).put("y1", y1)
            .put("x2", x2).put("y2", y2).put("duration", duration))
    }
    fun sendSystemAction(action: String) {
        if (action in setOf("back", "home", "recents", "volume_up", "volume_down", "mute", "power_menu", "screen_off", "screen_on")) {
            sendControl(JSONObject().put("kind", "system").put("action", action))
        }
    }
    fun sendText(value: String) {
        if (value.length <= 4000) sendControl(JSONObject().put("kind", "text").put("value", value))
    }
    private fun sendSignal(payload: JSONObject) { signal.send(JSONObject().put("type", "signal").put("payload", payload)) }

    fun stop() {
        if (stopped) return
        stopped = true
        try { control?.close() } catch (_: Exception) {}
        try { peer.close(); peer.dispose() } catch (_: Exception) {}
        try { factory.dispose() } catch (_: Exception) {}
        try { signal.close() } catch (_: Exception) {}
    }
}

open class BaseSdpObserver : SdpObserver {
    override fun onCreateSuccess(description: SessionDescription) {}
    override fun onSetSuccess() {}
    override fun onCreateFailure(error: String) {}
    override fun onSetFailure(error: String) {}
}