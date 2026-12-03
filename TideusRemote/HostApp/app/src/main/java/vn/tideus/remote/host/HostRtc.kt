package vn.tideus.remote.host

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import org.json.JSONObject
import org.webrtc.*

class HostRtc(
    private val context: Context,
    projectionPermission: Intent,
    signalingUrl: String,
    deviceId: String,
    token: String,
    private val onStatus: (String) -> Unit
) {
    private val egl = EglBase.create()
    private val factory: PeerConnectionFactory
    private val videoSource: VideoSource
    private val videoTrack: VideoTrack
    private val capturer: ScreenCapturerAndroid
    private val surfaceHelper: SurfaceTextureHelper
    private val signal: SignalSocket
    @Volatile private var peer: PeerConnection? = null
    @Volatile private var dataChannel: DataChannel? = null
    @Volatile private var stopped = false
    private val peerLock = Any()
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    @Volatile private var remoteDescriptionReady = false

    init {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
        videoSource = factory.createVideoSource(true)
        surfaceHelper = SurfaceTextureHelper.create("TideusCapture", egl.eglBaseContext)
            ?: throw IllegalStateException("Không tạo được bộ lấy hình")
        capturer = ScreenCapturerAndroid(projectionPermission, object : MediaProjection.Callback() {
            override fun onStop() { stop() }
        })
        capturer.initialize(surfaceHelper, context, videoSource.capturerObserver)
        capturer.startCapture(720, 1440, 20)
        videoTrack = factory.createVideoTrack("tideus_screen", videoSource)
        signal = SignalSocket(signalingUrl, deviceId, token) { onSignal(it) }
    }

    fun start() = signal.connect()

    private fun onSignal(message: JSONObject) {
        when (message.optString("type")) {
            "registered" -> onStatus("Host trực tuyến · Đang chờ Controller")
            "viewer-joined" -> {
                onStatus("Controller đã kết nối")
                createPeerAndOffer()
            }
            "viewer-left" -> {
                closePeer()
                onStatus("Controller đã ngắt · Host vẫn chạy nền")
            }
            "signal" -> handleSignal(message.optJSONObject("payload") ?: return)
            "host-replaced" -> onStatus("Host đang được kết nối từ một phiên khác")
            "error" -> onStatus("Lỗi kết nối: ${message.optString("message")}")
        }
    }

    private fun createPeerAndOffer() {
        synchronized(peerLock) {
            if (stopped || peer != null) return
            remoteDescriptionReady = false
            pendingRemoteCandidates.clear()
            val config = PeerConnection.RTCConfiguration(listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
            ))
            val created = factory.createPeerConnection(config, object : PeerConnection.Observer {
                override fun onSignalingChange(state: PeerConnection.SignalingState) {}
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) { onStatus("WebRTC: $state") }
                override fun onStandardizedIceConnectionChange(state: PeerConnection.IceConnectionState) {}
                override fun onConnectionChange(state: PeerConnection.PeerConnectionState) {}
                override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {}
                override fun onIceCandidate(candidate: IceCandidate) {
                    signal.send(JSONObject().put("type", "signal").put("payload",
                        JSONObject().put("kind", "candidate").put("sdpMid", candidate.sdpMid)
                            .put("sdpMLineIndex", candidate.sdpMLineIndex).put("candidate", candidate.sdp)))
                }
                override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) {}
                override fun onAddStream(stream: MediaStream) {}
                override fun onRemoveStream(stream: MediaStream) {}
                override fun onDataChannel(channel: DataChannel) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(receiver: RtpReceiver, mediaStreams: Array<out MediaStream>) {}
            }) ?: throw IllegalStateException("Không tạo được PeerConnection")
            peer = created
            created.addTrack(videoTrack, listOf("tideus_stream"))
            dataChannel = created.createDataChannel("tideus_control", DataChannel.Init()).also { channel ->
                channel.registerObserver(object : DataChannel.Observer {
                    override fun onBufferedAmountChange(previousAmount: Long) {}
                    override fun onStateChange() {}
                    override fun onMessage(buffer: DataChannel.Buffer) {
                        if (buffer.binary) return
                        try {
                            val bytes = ByteArray(buffer.data.remaining())
                            buffer.data.get(bytes)
                            val command = JSONObject(String(bytes, Charsets.UTF_8))
                            if (!context.getSharedPreferences("host", Context.MODE_PRIVATE)
                                    .getBoolean("allow_control", true)) return
                            when (command.optString("kind")) {
                                "tap" -> RemoteControlService.instance?.sendTap(command.optDouble("x").toFloat(),
                                    command.optDouble("y").toFloat(), command.optBoolean("longPress", false))
                                "swipe" -> RemoteControlService.instance?.sendSwipe(command.optDouble("x1").toFloat(),
                                    command.optDouble("y1").toFloat(), command.optDouble("x2").toFloat(),
                                    command.optDouble("y2").toFloat(), command.optLong("duration", 180))
                                "system" -> RemoteControlService.instance?.sendSystemAction(command.optString("action"))
                                "text" -> RemoteControlService.instance?.sendText(command.optString("value"))
                            }
                        } catch (_: Exception) {}
                    }
                })
            }
            created.createOffer(object : SimpleSdpObserver() {
                override fun onCreateSuccess(description: SessionDescription) {
                    created.setLocalDescription(object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            signal.send(JSONObject().put("type", "signal").put("payload",
                                JSONObject().put("kind", "offer").put("sdpType", "offer").put("sdp", description.description)))
                        }
                        override fun onSetFailure(error: String) { onStatus("Không tạo được SDP: $error") }
                    }, description)
                }
                override fun onCreateFailure(error: String) { onStatus("Không tạo được offer: $error") }
            }, MediaConstraints())
        }
    }

    private fun handleSignal(payload: JSONObject) {
        val current = peer ?: return
        when (payload.optString("kind")) {
            "answer" -> {
                val sdp = SessionDescription(SessionDescription.Type.ANSWER, payload.optString("sdp"))
                current.setRemoteDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        synchronized(pendingRemoteCandidates) {
                            remoteDescriptionReady = true
                            pendingRemoteCandidates.forEach { current.addIceCandidate(it) }
                            pendingRemoteCandidates.clear()
                        }
                    }
                    override fun onSetFailure(error: String) { onStatus("Lỗi nhận answer: $error") }
                }, sdp)
            }
            "candidate" -> {
                val candidate = IceCandidate(payload.optString("sdpMid"), payload.optInt("sdpMLineIndex"), payload.optString("candidate"))
                synchronized(pendingRemoteCandidates) {
                    if (remoteDescriptionReady) current.addIceCandidate(candidate)
                    else pendingRemoteCandidates.add(candidate)
                }
            }
        }
    }

    private fun closePeer() {
        synchronized(peerLock) {
            try { dataChannel?.close() } catch (_: Exception) {}
            dataChannel = null
            try { peer?.close(); peer?.dispose() } catch (_: Exception) {}
            peer = null
            synchronized(pendingRemoteCandidates) {
                pendingRemoteCandidates.clear()
                remoteDescriptionReady = false
            }
        }
    }

    fun stop() {
        if (stopped) return
        stopped = true
        closePeer()
        try { capturer.stopCapture() } catch (_: Exception) {}
        try { capturer.dispose() } catch (_: Exception) {}
        try { surfaceHelper.dispose() } catch (_: Exception) {}
        try { videoTrack.dispose(); videoSource.dispose() } catch (_: Exception) {}
        try { factory.dispose(); egl.release() } catch (_: Exception) {}
        try { signal.close() } catch (_: Exception) {}
    }
}

open class SimpleSdpObserver : SdpObserver {
    override fun onCreateSuccess(description: SessionDescription) {}
    override fun onSetSuccess() {}
    override fun onCreateFailure(error: String) {}
    override fun onSetFailure(error: String) {}
}