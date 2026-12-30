package com.playwithmy.app.online

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.WebSocket
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

enum class P2pConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    DISCONNECTED,
    FAILED
}

class WebRtcP2pManager(
    private val context: Context,
    private val api: PlayWithMyApi,
    private val onDataMessage: (JSONObject) -> Unit
) {
    val eglBase: EglBase = EglBase.create()

    private val _connectionState = MutableStateFlow(P2pConnectionState.IDLE)
    val connectionState: StateFlow<P2pConnectionState> = _connectionState.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _micEnabled = MutableStateFlow(false)
    val micEnabled: StateFlow<Boolean> = _micEnabled.asStateFlow()

    private val _cameraEnabled = MutableStateFlow(false)
    val cameraEnabled: StateFlow<Boolean> = _cameraEnabled.asStateFlow()

    private val _remoteCameraEnabled = MutableStateFlow(false)
    val remoteCameraEnabled: StateFlow<Boolean> = _remoteCameraEnabled.asStateFlow()

    private val pendingIceCandidates = mutableListOf<IceCandidate>()
    private val iceLock = Any()
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var connectTimeoutJob: Job? = null

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var dataChannel: DataChannel? = null

    /**
     * A separate, UNRELIABLE (no retransmission) and unordered channel only for gameplay.
     * Thanks to this, a lost packet does not block the queue (head-of-line) and chat/files do not choke the game.
     */
    private var gameChannel: DataChannel? = null
    private var signalSocket: WebSocket? = null
    private var isHost: Boolean = false

    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var audioSender: RtpSender? = null

    private var videoCapturer: CameraVideoCapturer? = null
    private var cameraPausedInBackground: Boolean = false
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var videoSender: RtpSender? = null

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                .createInitializationOptions()
        )
        val created = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
        factory = created
        return created
    }

    fun startSession(
        authToken: String,
        inviteId: String,
        asHost: Boolean
    ) {
        disconnect()
        isHost = asHost
        _connectionState.value = P2pConnectionState.CONNECTING
        connectTimeoutJob = managerScope.launch {
            delay(CONNECT_TIMEOUT_MS)
            if (_connectionState.value == P2pConnectionState.CONNECTING) {
                Log.w(TAG, "P2P connection timed out after ${CONNECT_TIMEOUT_MS}ms")
                _connectionState.value = P2pConnectionState.FAILED
                signalSocket?.close(1000, "Connect timeout")
                signalSocket = null
            }
        }

        val pcFactory = ensureFactory()
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer()
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }

        val pc = pcFactory.createPeerConnection(
            rtcConfig,
            object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate) {
                    val msg = JSONObject()
                        .put("type", "ice")
                        .put("sdpMid", candidate.sdpMid)
                        .put("sdpMLineIndex", candidate.sdpMLineIndex)
                        .put("candidate", candidate.sdp)
                    sendSignalOrP2p(msg)
                }

                override fun onDataChannel(dc: DataChannel) {
                    if (dc.label() == GAME_CHANNEL_LABEL) attachGameChannel(dc) else attachDataChannel(dc)
                }

                override fun onTrack(transceiver: org.webrtc.RtpTransceiver?) {
                    val track = transceiver?.receiver?.track()
                    if (track is VideoTrack) {
                        _remoteVideoTrack.value = track
                        _remoteCameraEnabled.value = true
                    }
                }

                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                    val track = receiver?.track()
                    if (track is VideoTrack) {
                        _remoteVideoTrack.value = track
                        _remoteCameraEnabled.value = true
                    }
                }

                override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                    when (newState) {
                        PeerConnection.PeerConnectionState.CONNECTED -> {
                            _connectionState.value = P2pConnectionState.CONNECTED
                            // P2P established: close signaling WebSocket to alwaysdata.net!
                            signalSocket?.close(1000, "P2P connected")
                            signalSocket = null
                        }
                        PeerConnection.PeerConnectionState.FAILED -> {
                            _connectionState.value = P2pConnectionState.FAILED
                        }
                        PeerConnection.PeerConnectionState.DISCONNECTED,
                        PeerConnection.PeerConnectionState.CLOSED -> {
                            if (_connectionState.value == P2pConnectionState.CONNECTED) {
                                _connectionState.value = P2pConnectionState.DISCONNECTED
                            }
                        }
                        else -> Unit
                    }
                }

                override fun onSignalingChange(s: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) = Unit
                override fun onIceConnectionReceivingChange(b: Boolean) = Unit
                override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) = Unit
                override fun onAddStream(s: MediaStream?) = Unit
                override fun onRemoveStream(s: MediaStream?) = Unit
                override fun onRenegotiationNeeded() = Unit
            }
        ) ?: run {
            _connectionState.value = P2pConnectionState.FAILED
            return
        }

        peerConnection = pc

        if (asHost) {
            val dc = pc.createDataChannel("playwithmy-game", DataChannel.Init())
            attachDataChannel(dc)
            runCatching {
                val rtInit = DataChannel.Init().apply {
                    ordered = false
                    maxRetransmits = 0
                }
                attachGameChannel(pc.createDataChannel(GAME_CHANNEL_LABEL, rtInit))
            }.onFailure { Log.w(TAG, "game channel failed: ${it.message}") }
        }

        signalSocket = api.connectSignalSocket(
            token = authToken,
            inviteId = inviteId,
            onSignal = { msg -> handleSignalingMessage(msg) },
            onClosed = {
                if (_connectionState.value == P2pConnectionState.CONNECTING) {
                    _connectionState.value = P2pConnectionState.FAILED
                }
            }
        )
    }

    private fun attachDataChannel(dc: DataChannel) {
        dataChannel = dc
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit

            override fun onStateChange() {
                when (dc.state()) {
                    DataChannel.State.OPEN -> {
                        connectTimeoutJob?.cancel()
                        _connectionState.value = P2pConnectionState.CONNECTED
                        signalSocket?.close(1000, "DataChannel open")
                        signalSocket = null
                    }
                    DataChannel.State.CLOSED -> {
                        if (_connectionState.value == P2pConnectionState.CONNECTED) {
                            _connectionState.value = P2pConnectionState.DISCONNECTED
                        }
                    }
                    else -> Unit
                }
            }

            override fun onMessage(buffer: DataChannel.Buffer) {
                dispatchIncoming(buffer, allowSignaling = true)
            }
        })
    }

    /** Fast game channel: the same messages, but they may arrive in a different order and may be lost. */
    private fun attachGameChannel(dc: DataChannel) {
        gameChannel = dc
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit

            override fun onStateChange() {
                if (dc.state() == DataChannel.State.CLOSED && gameChannel === dc) {
                    gameChannel = null
                }
            }

            override fun onMessage(buffer: DataChannel.Buffer) {
                // signaling goes only through the main channel
                dispatchIncoming(buffer, allowSignaling = false)
            }
        })
    }

    private fun dispatchIncoming(buffer: DataChannel.Buffer, allowSignaling: Boolean) {
        val bytes = ByteArray(buffer.data.remaining())
        buffer.data.get(bytes)
        val text = String(bytes, StandardCharsets.UTF_8)
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return
        val type = json.optString("type")
        if (allowSignaling && (type == "offer" || type == "answer" || type == "ice")) {
            // P2P renegotiation for toggling camera/mic without server!
            handleSignalingMessage(json)
        } else if (type == "media_state") {
            if (json.has("camera")) {
                _remoteCameraEnabled.value = json.optBoolean("camera", false)
            }
        } else {
            onDataMessage(json)
        }
    }

    private fun handleSignalingMessage(msg: JSONObject) {
        val pc = peerConnection ?: return
        when (msg.optString("type")) {
            "peer_joined" -> {
                if (isHost && pc.localDescription == null) {
                    createAndSendOffer(pc)
                }
            }
            "offer" -> {
                val sdp = SessionDescription(SessionDescription.Type.OFFER, msg.getString("sdp"))
                val acceptOffer = {
                    pc.setRemoteDescription(SimpleSdpObserver("setRemoteOffer") {
                        drainPendingIceCandidates(pc)
                        pc.createAnswer(object : SdpObserver {
                            override fun onCreateSuccess(answer: SessionDescription) {
                                pc.setLocalDescription(SimpleSdpObserver("setLocalAnswer") {
                                    sendSignalOrP2p(
                                        JSONObject()
                                            .put("type", "answer")
                                            .put("sdp", answer.description)
                                    )
                                }, answer)
                            }
                            override fun onSetSuccess() = Unit
                            override fun onCreateFailure(e: String?) {
                                Log.w(TAG, "createAnswer failed: $e")
                            }
                            override fun onSetFailure(e: String?) {
                                Log.w(TAG, "setLocalAnswer failed: $e")
                            }
                        }, MediaConstraints())
                    }, sdp)
                }

                if (pc.signalingState() != PeerConnection.SignalingState.STABLE) {
                    if (isHost) {
                        // Impolite peer ignores colliding offer; polite peer will accept ours.
                        Log.w(TAG, "Ignoring colliding offer as host (state=${pc.signalingState()})")
                        return
                    }
                    // Polite peer rolls back local description before accepting remote offer.
                    val rollback = SessionDescription(SessionDescription.Type.ROLLBACK, "")
                    pc.setLocalDescription(SimpleSdpObserver("rollback") {
                        acceptOffer()
                    }, rollback)
                } else {
                    acceptOffer()
                }
            }
            "answer" -> {
                if (pc.signalingState() != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) {
                    Log.w(TAG, "Ignoring unexpected answer in state=${pc.signalingState()}")
                    return
                }
                val sdp = SessionDescription(SessionDescription.Type.ANSWER, msg.getString("sdp"))
                pc.setRemoteDescription(SimpleSdpObserver("setRemoteAnswer") {
                    drainPendingIceCandidates(pc)
                }, sdp)
            }
            "ice" -> {
                val candidate = IceCandidate(
                    msg.optString("sdpMid"),
                    msg.optInt("sdpMLineIndex"),
                    msg.optString("candidate")
                )
                if (pc.remoteDescription == null) {
                    synchronized(iceLock) { pendingIceCandidates.add(candidate) }
                } else {
                    pc.addIceCandidate(candidate)
                }
            }
        }
    }

    private fun drainPendingIceCandidates(pc: PeerConnection) {
        val toAdd = synchronized(iceLock) {
            val copy = pendingIceCandidates.toList()
            pendingIceCandidates.clear()
            copy
        }
        toAdd.forEach { pc.addIceCandidate(it) }
    }

    private fun createAndSendOffer(pc: PeerConnection) {
        pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(offer: SessionDescription) {
                pc.setLocalDescription(SimpleSdpObserver("setLocalOffer") {
                    sendSignalOrP2p(
                        JSONObject()
                            .put("type", "offer")
                            .put("sdp", offer.description)
                    )
                }, offer)
            }
            override fun onSetSuccess() = Unit
            override fun onCreateFailure(e: String?) {
                Log.w(TAG, "createOffer failed: $e")
            }
            override fun onSetFailure(e: String?) {
                Log.w(TAG, "setLocalOffer failed: $e")
            }
        }, MediaConstraints())
    }

    private fun sendSignalOrP2p(msg: JSONObject) {
        val dc = dataChannel
        if (dc != null && dc.state() == DataChannel.State.OPEN) {
            sendJson(msg)
        } else {
            signalSocket?.send(msg.toString())
        }
    }

    fun sendJson(payload: JSONObject): Boolean {
        val dc = dataChannel ?: return false
        if (dc.state() != DataChannel.State.OPEN) return false
        val bytes = payload.toString().toByteArray(StandardCharsets.UTF_8)
        return dc.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))
    }

    /**
     * Sends a gameplay message: first through the fast unreliable channel, and when it is not available
     * (older version on the other side), through the main channel.
     */
    fun sendGameJson(payload: JSONObject): Boolean {
        val dc = gameChannel
        if (dc != null && dc.state() == DataChannel.State.OPEN) {
            val bytes = payload.toString().toByteArray(StandardCharsets.UTF_8)
            if (dc.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))) return true
        }
        return sendJson(payload)
    }


    fun setMicEnabled(enabled: Boolean) {
        val pc = peerConnection ?: return
        val pcFactory = ensureFactory()
        if (enabled) {
            if (localAudioTrack == null) {
                val role = if (isHost) "host" else "guest"
                val source = pcFactory.createAudioSource(MediaConstraints())
                val track = pcFactory.createAudioTrack("pwm-audio-$role", source)
                audioSource = source
                localAudioTrack = track
                audioSender = pc.addTrack(track, listOf("pwm-stream-$role"))
                createAndSendOffer(pc)
            }
            localAudioTrack?.setEnabled(true)
            _micEnabled.value = true
            configureCommunicationAudio(enable = true)
        } else {
            localAudioTrack?.setEnabled(false)
            _micEnabled.value = false
            configureCommunicationAudio(enable = false)
        }
    }

    fun pauseCameraForBackground() {
        if (_cameraEnabled.value && videoCapturer != null && !cameraPausedInBackground) {
            cameraPausedInBackground = true
            runCatching { videoCapturer?.stopCapture() }
        }
    }

    fun resumeCameraForForeground() {
        if (_cameraEnabled.value && videoCapturer != null && cameraPausedInBackground) {
            cameraPausedInBackground = false
            runCatching { videoCapturer?.startCapture(320, 240, 15) }
        }
    }

    @Suppress("DEPRECATION")
    private fun configureCommunicationAudio(enable: Boolean) {
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            if (enable) {
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val speaker = am.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    }
                    if (speaker != null) am.setCommunicationDevice(speaker)
                } else {
                    am.isSpeakerphoneOn = true
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    am.clearCommunicationDevice()
                } else {
                    am.isSpeakerphoneOn = false
                }
                am.mode = AudioManager.MODE_NORMAL
            }
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        val pc = peerConnection ?: return
        val pcFactory = ensureFactory()
        if (enabled) {
            if (_localVideoTrack.value == null) {
                val enumerator = Camera2Enumerator(context.applicationContext)
                val deviceName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                    ?: enumerator.deviceNames.firstOrNull()
                    ?: return
                val capturer = enumerator.createCapturer(deviceName, null) ?: return
                val helper = SurfaceTextureHelper.create("PwmCaptureThread", eglBase.eglBaseContext)
                val source = pcFactory.createVideoSource(capturer.isScreencast)
                capturer.initialize(helper, context.applicationContext, source.capturerObserver)
                capturer.startCapture(320, 240, 15)

                val role = if (isHost) "host" else "guest"
                val track = pcFactory.createVideoTrack("pwm-video-$role", source)
                videoCapturer = capturer
                surfaceTextureHelper = helper
                videoSource = source
                _localVideoTrack.value = track
                videoSender = pc.addTrack(track, listOf("pwm-stream-$role"))
                createAndSendOffer(pc)
            } else {
                _localVideoTrack.value?.setEnabled(true)
            }
            _cameraEnabled.value = true
            sendJson(JSONObject().put("type", "media_state").put("camera", true))
        } else {
            _localVideoTrack.value?.setEnabled(false)
            _cameraEnabled.value = false
            sendJson(JSONObject().put("type", "media_state").put("camera", false))
        }
    }

    fun disconnect() {
        connectTimeoutJob?.cancel()
        connectTimeoutJob = null
        signalSocket?.close(1000, "disconnect")
        signalSocket = null

        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null
        cameraPausedInBackground = false
        configureCommunicationAudio(enable = false)

        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null

        runCatching { _localVideoTrack.value?.dispose() }
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null

        runCatching { videoSource?.dispose() }
        videoSource = null

        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null

        audioSender = null
        videoSender = null

        runCatching { dataChannel?.close() }
        dataChannel = null

        runCatching { peerConnection?.close() }
        peerConnection = null

        synchronized(iceLock) { pendingIceCandidates.clear() }
        _micEnabled.value = false
        _cameraEnabled.value = false
        _remoteCameraEnabled.value = false
        _connectionState.value = P2pConnectionState.IDLE
    }

    fun release() {
        disconnect()
        runCatching { factory?.dispose() }
        factory = null
        runCatching { eglBase.release() }
    }

    private class SimpleSdpObserver(
        private val label: String,
        private val onSet: () -> Unit
    ) : SdpObserver {
        override fun onCreateSuccess(p0: SessionDescription?) = Unit
        override fun onSetSuccess() = onSet()
        override fun onCreateFailure(e: String?) {
            Log.w(TAG, "$label createFailure: $e")
        }
        override fun onSetFailure(e: String?) {
            Log.w(TAG, "$label setFailure: $e")
        }
    }

    companion object {
        private const val TAG = "WebRtcP2pManager"
        private const val GAME_CHANNEL_LABEL = "playwithmy-game-rt"
        private const val CONNECT_TIMEOUT_MS = 25_000L
    }
}
