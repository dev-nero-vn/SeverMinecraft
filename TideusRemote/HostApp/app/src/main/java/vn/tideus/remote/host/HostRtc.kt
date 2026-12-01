package vn.tideus.remote.host

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import org.json.JSONObject
import org.webrtc.*

class HostRtc(
    private val context: Context,
    private val projectionPermission: Intent,
    private val signalingUrl: String,
    private val onRoomCreated: (String) -> Unit
) {
    private val egl = EglBase.create()
    private val factory: PeerConnectionFactory
    private val peer: PeerConnection
    private val signal: SignalSocket
    private var capturer: ScreenCapturerAndroid? = null
    private var surfaceHelper: SurfaceTextureHelper? = null
    private var dataChannel: DataChannel? = null
    private var stopped = false
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    @Volatile private var remoteDescriptionReady = false

    init {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions()
        )
        val encoder = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
        val decoder = DefaultVideoDecoderFactory(egl.eglBaseContext)
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoder)
            .setVideoDecoderFactory(decoder)
            .createPeerConnectionFactory()

        val config = PeerConnection.RTCConfiguration(listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
        ))
        peer = factory.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {}
            override fun onStandardizedIceConnectionChange(state: PeerConnection.IceConnectionState) {}
            override fun onConnectionChange(state: PeerConnection.PeerConnectionState) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {}
            override fun onIceCandidate(candidate: IceCandidate) {
                signalSend(JSONObject().put("kind", "candidate")
                    .put("sdpMid", candidate.sdpMid)
                    .put("sdpMLineIndex", candidate.sdpMLineIndex)
                    .put("candidate", candidate.sdp))
            }
            override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) {}
            override fun onAddStream(stream: MediaStream) {}
            override fun onRemoveStream(stream: MediaStream) {}
            override fun onDataChannel(channel: DataChannel) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver, mediaStreams: Array<out MediaStream>) {}
        }) ?: throw IllegalStateException("Không tạo được PeerConnection")

        val videoSource = factory.createVideoSource(true)
        val captureHelper = SurfaceTextureHelper.create("TideusCapture", egl.eglBaseContext)
            ?: throw IllegalStateException("Không tạo được SurfaceTextureHelper")
        surfaceHelper = captureHelper
        capturer = ScreenCapturerAndroid(projectionPermission, object : MediaProjection.Callback() {
            override fun onStop() { stop() }
        })
        capturer!!.initialize(captureHelper, context, videoSource.capturerObserver)
        capturer!!.startCapture(540, 960, 15)
        val videoTrack = factory.createVideoTrack("tideus_screen", videoSource)
        peer.addTrack(videoTrack, listOf("tideus_stream"))

        dataChannel = peer.createDataChannel("tideus_control", DataChannel.Init())
        dataChannel?.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) {}
            override fun onStateChange() {}
            override fun onMessage(buffer: DataChannel.Buffer) {
                if (buffer.isBinary) return
                try {
                    val bytes = ByteArray(buffer.data.remaining())
                    buffer.data.get(bytes)
                    val command = JSONObject(String(bytes, Charsets.UTF_8))
                    if (!context.getSharedPreferences("host", Context.MODE_PRIVATE)
                            .getBoolean("allow_control", false)) return
                    when (command.optString("kind")) {
                        "tap" -> RemoteControlService.instance?.sendTap(
                            command.optDouble("x").toFloat(), command.optDouble("y").toFloat(),
                            command.optBoolean("longPress", false)
                        )
                        "swipe" -> RemoteControlService.instance?.sendSwipe(
                            command.optDouble("x1").toFloat(), command.optDouble("y1").toFloat(),
                            command.optDouble("x2").toFloat(), command.optDouble("y2").toFloat(),
                            command.optLong("duration", 180)
                        )
                        "system" -> RemoteControlService.instance?.sendSystemAction(command.optString("action"))
                    }
                } catch (_: Exception) {}
            }
        })
        signal = SignalSocket(signalingUrl) { message -> onSignal(message) }
    }

    fun start() = signal.connect("host")

    private fun onSignal(message: JSONObject) {
        when (message.optString("type")) {
            "created" -> onRoomCreated(message.optString("room"))
            "viewer-joined" -> createOffer()
            "signal" -> {
                val payload = message.optJSONObject("payload") ?: return
                when (payload.optString("kind")) {
                    "answer" -> {
                        val sdp = SessionDescription(SessionDescription.Type.ANSWER, payload.optString("sdp"))
                        peer.setRemoteDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                synchronized(pendingRemoteCandidates) {
                                    remoteDescriptionReady = true
                                    pendingRemoteCandidates.forEach { peer.addIceCandidate(it) }
                                    pendingRemoteCandidates.clear()
                                }
                            }
                        }, sdp)
                    }
                    "candidate" -> {
                        val candidate = IceCandidate(payload.optString("sdpMid"), payload.optInt("sdpMLineIndex"), payload.optString("candidate"))
                        synchronized(pendingRemoteCandidates) {
                            if (remoteDescriptionReady) peer.addIceCandidate(candidate) else pendingRemoteCandidates.add(candidate)
                        }
                    }
                }
            }
            "error" -> {}
        }
    }

    private fun createOffer() {
        peer.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(description: SessionDescription) {
                peer.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        signalSend(JSONObject().put("kind", "offer").put("sdpType", "offer").put("sdp", description.description))
                    }
                }, description)
            }
        }, MediaConstraints())
    }

    private fun signalSend(payload: JSONObject) {
        signal.send(JSONObject().put("type", "signal").put("payload", payload))
    }

    fun stop() {
        if (stopped) return
        stopped = true
        try { capturer?.stopCapture() } catch (_: Exception) {}
        try { capturer?.dispose() } catch (_: Exception) {}
        try { surfaceHelper?.dispose() } catch (_: Exception) {}
        try { dataChannel?.close() } catch (_: Exception) {}
        try { peer.close(); peer.dispose() } catch (_: Exception) {}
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
