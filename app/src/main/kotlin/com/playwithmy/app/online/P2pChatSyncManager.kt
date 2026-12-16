package com.playwithmy.app.online

import android.content.Context
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.WebSocket
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

/**
 * Lightweight data-only WebRTC P2P manager for direct friend-to-friend chat & media transfer.
 * Zero message content or files ever touch the signaling server.
 */
class P2pChatSyncManager(
    private val context: Context,
    private val api: PlayWithMyApi,
    private val db: LocalOnlineDb,
    private val onIncomingMessage: (ChatMessageEntity) -> Unit,
    private val onMessageDelivered: (peerId: String, messageId: String) -> Unit,
    private val onPeerSyncDone: (peerId: String) -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var dataChannel: DataChannel? = null
    private var signalSocket: WebSocket? = null
    private var currentPeerId: String? = null
    private var currentRoomId: String? = null
    private var connectStartedAtMs: Long = 0L
    private var isHost: Boolean = false
    private val pendingIce = mutableListOf<IceCandidate>()
    private val iceLock = Any()

    private val _connectedPeerId = MutableStateFlow<String?>(null)
    val connectedPeerId: StateFlow<String?> = _connectedPeerId.asStateFlow()

    private data class IncomingFileBuffer(
        val id: String,
        val peerId: String,
        val msgType: ChatMessageType,
        val text: String,
        val fileName: String,
        val mimeType: String,
        val fileSize: Long,
        val timestamp: Long,
        val file: File,
        val out: FileOutputStream
    )

    private val incomingFiles = mutableMapOf<String, IncomingFileBuffer>()

    private fun ensureFactory(): PeerConnectionFactory? {
        factory?.let { return it }
        return runCatching {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                    .createInitializationOptions()
            )
            PeerConnectionFactory.builder().createPeerConnectionFactory().also { factory = it }
        }.onFailure { err ->
            Log.w(TAG, "WebRTC init unavailable: ${err.message}")
        }.getOrNull()
    }

    @Synchronized
    fun connectForPeer(
        authToken: String,
        myUserId: String,
        peerUserId: String,
        roomId: String
    ) {
        val peer = peerUserId.uppercase()
        if (currentPeerId == peer && dataChannel?.state() == DataChannel.State.OPEN) {
            flushPendingOutgoing(peer)
            return
        }
        val elapsedSinceStart = System.currentTimeMillis() - connectStartedAtMs
        if (currentPeerId == peer && signalSocket != null && elapsedSinceStart < CONNECT_TIMEOUT_MS) {
            return
        }

        disconnect()
        currentPeerId = peer
        currentRoomId = roomId
        connectStartedAtMs = System.currentTimeMillis()
        isHost = myUserId.uppercase() < peer

        val pcFactory = ensureFactory() ?: return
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
                    signalSocket?.send(msg.toString())
                }

                override fun onDataChannel(dc: DataChannel) {
                    attachDataChannel(dc, peer)
                }

                override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                    if (newState == PeerConnection.PeerConnectionState.DISCONNECTED ||
                        newState == PeerConnection.PeerConnectionState.FAILED ||
                        newState == PeerConnection.PeerConnectionState.CLOSED
                    ) {
                        if (_connectedPeerId.value == peer) {
                            _connectedPeerId.value = null
                        }
                    }
                }

                override fun onSignalingChange(s: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) = Unit
                override fun onIceConnectionReceivingChange(b: Boolean) = Unit
                override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) = Unit
                override fun onAddStream(s: MediaStream?) = Unit
                override fun onRemoveStream(s: MediaStream?) = Unit
                override fun onAddTrack(r: RtpReceiver?, s: Array<out MediaStream>?) = Unit
                override fun onRenegotiationNeeded() = Unit
            }
        ) ?: return

        peerConnection = pc

        if (isHost) {
            val dc = pc.createDataChannel("playwithmy-chat", DataChannel.Init())
            attachDataChannel(dc, peer)
        }

        signalSocket = api.connectChatSignalSocket(
            token = authToken,
            roomId = roomId,
            onSignal = { msg -> handleSignal(msg) },
            onClosed = { signalSocket = null }
        )
    }

    private fun attachDataChannel(dc: DataChannel, peerId: String) {
        dataChannel = dc
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit

            override fun onStateChange() {
                when (dc.state()) {
                    DataChannel.State.OPEN -> {
                        _connectedPeerId.value = peerId
                        signalSocket?.close(1000, "Chat P2P open")
                        signalSocket = null
                        flushPendingOutgoing(peerId)
                    }
                    DataChannel.State.CLOSED, DataChannel.State.CLOSING -> {
                        if (_connectedPeerId.value == peerId) {
                            _connectedPeerId.value = null
                        }
                    }
                    else -> Unit
                }
            }

            override fun onMessage(buffer: DataChannel.Buffer) {
                val bytes = ByteArray(buffer.data.remaining())
                buffer.data.get(bytes)
                val text = String(bytes, StandardCharsets.UTF_8)
                val json = runCatching { JSONObject(text) }.getOrNull() ?: return
                handleIncomingPacket(peerId, json)
            }
        })
    }

    private fun handleSignal(msg: JSONObject) {
        val pc = peerConnection ?: return
        when (msg.optString("type")) {
            "peer_joined" -> {
                if (isHost && pc.localDescription == null) {
                    pc.createOffer(object : SdpObserver {
                        override fun onCreateSuccess(offer: SessionDescription) {
                            pc.setLocalDescription(SimpleSdp {
                                signalSocket?.send(
                                    JSONObject().put("type", "offer").put("sdp", offer.description).toString()
                                )
                            }, offer)
                        }
                        override fun onSetSuccess() = Unit
                        override fun onCreateFailure(e: String?) { Log.w(TAG, "chat offer fail: $e") }
                        override fun onSetFailure(e: String?) { Log.w(TAG, "chat local offer fail: $e") }
                    }, MediaConstraints())
                }
            }
            "offer" -> {
                val sdp = SessionDescription(SessionDescription.Type.OFFER, msg.getString("sdp"))
                pc.setRemoteDescription(SimpleSdp {
                    drainIce(pc)
                    pc.createAnswer(object : SdpObserver {
                        override fun onCreateSuccess(answer: SessionDescription) {
                            pc.setLocalDescription(SimpleSdp {
                                signalSocket?.send(
                                    JSONObject().put("type", "answer").put("sdp", answer.description).toString()
                                )
                            }, answer)
                        }
                        override fun onSetSuccess() = Unit
                        override fun onCreateFailure(e: String?) { Log.w(TAG, "chat answer fail: $e") }
                        override fun onSetFailure(e: String?) { Log.w(TAG, "chat local answer fail: $e") }
                    }, MediaConstraints())
                }, sdp)
            }
            "answer" -> {
                val sdp = SessionDescription(SessionDescription.Type.ANSWER, msg.getString("sdp"))
                pc.setRemoteDescription(SimpleSdp { drainIce(pc) }, sdp)
            }
            "ice" -> {
                val candidate = IceCandidate(
                    msg.optString("sdpMid"),
                    msg.optInt("sdpMLineIndex"),
                    msg.optString("candidate")
                )
                if (pc.remoteDescription == null) {
                    synchronized(iceLock) { pendingIce.add(candidate) }
                } else {
                    pc.addIceCandidate(candidate)
                }
            }
        }
    }

    private fun drainIce(pc: PeerConnection) {
        val list = synchronized(iceLock) {
            val copy = pendingIce.toList()
            pendingIce.clear()
            copy
        }
        list.forEach { pc.addIceCandidate(it) }
    }

    fun flushPendingOutgoing(peerId: String) {
        val dc = dataChannel ?: return
        if (currentPeerId != peerId.uppercase() || dc.state() != DataChannel.State.OPEN) return

        scope.launch {
            val pending = db.getPendingOutgoing(peerId)
            var sentAll = true
            for (msg in pending) {
                if (dataChannel?.state() != DataChannel.State.OPEN) {
                    sentAll = false
                    break
                }
                sendEntityOverDataChannel(msg)
            }
            if (sentAll && pending.isNotEmpty() && dataChannel?.state() == DataChannel.State.OPEN) {
                waitForBufferSpace()
                sendRawJson(JSONObject().put("type", "chat_sync_done"))
            }
        }
    }

    private suspend fun sendEntityOverDataChannel(msg: ChatMessageEntity) {
        val path = msg.localPath
        if (msg.type == ChatMessageType.TEXT || msg.type == ChatMessageType.GAME_RESULT || path.isNullOrBlank()) {
            val packet = JSONObject()
                .put("type", "chat_msg")
                .put("id", msg.id)
                .put("msgType", msg.type.name)
                .put("text", msg.text)
                .put("ts", msg.timestamp)
            sendRawJson(packet)
            return
        }

        val file = File(path)
        if (!file.exists()) {
            val fallback = JSONObject()
                .put("type", "chat_msg")
                .put("id", msg.id)
                .put("msgType", ChatMessageType.TEXT.name)
                .put("text", msg.text.ifBlank { msg.fileName ?: "File" })
                .put("ts", msg.timestamp)
            sendRawJson(fallback)
            return
        }

        val startPacket = JSONObject()
            .put("type", "chat_file_start")
            .put("id", msg.id)
            .put("msgType", msg.type.name)
            .put("text", msg.text)
            .put("fileName", msg.fileName ?: file.name)
            .put("mimeType", msg.mimeType ?: "application/octet-stream")
            .put("fileSize", file.length())
            .put("ts", msg.timestamp)
        if (!sendRawJson(startPacket)) return

        val buf = ByteArray(CHUNK_SIZE_BYTES)
        var seq = 0
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                waitForBufferSpace()
                if (dataChannel?.state() != DataChannel.State.OPEN) return
                val b64 = Base64.encodeToString(buf, 0, read, Base64.NO_WRAP)
                val chunkPacket = JSONObject()
                    .put("type", "chat_file_chunk")
                    .put("id", msg.id)
                    .put("seq", seq++)
                    .put("data", b64)
                if (!sendRawJson(chunkPacket)) return
            }
        }

        waitForBufferSpace()
        sendRawJson(JSONObject().put("type", "chat_file_end").put("id", msg.id))
    }

    private suspend fun waitForBufferSpace() {
        var tries = 0
        while ((dataChannel?.bufferedAmount() ?: 0L) > MAX_BUFFERED_BYTES && tries < 200) {
            delay(25L)
            tries++
        }
    }

    private fun sendRawJson(json: JSONObject): Boolean {
        val dc = dataChannel ?: return false
        if (dc.state() != DataChannel.State.OPEN) return false
        val bytes = json.toString().toByteArray(StandardCharsets.UTF_8)
        return dc.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))
    }

    internal fun handleIncomingPacket(peerId: String, json: JSONObject) {
        when (json.optString("type")) {
            "chat_msg" -> {
                val id = json.optString("id")
                if (id.isBlank()) return
                val msgType = runCatching { ChatMessageType.valueOf(json.optString("msgType", "TEXT")) }
                    .getOrDefault(ChatMessageType.TEXT)
                val entity = ChatMessageEntity(
                    id = id,
                    peerId = peerId,
                    direction = ChatDirection.IN,
                    type = msgType,
                    text = json.optString("text", ""),
                    timestamp = json.optLong("ts", System.currentTimeMillis()),
                    status = ChatDeliveryStatus.DELIVERED,
                    isRead = false
                )
                db.insertOrIgnoreMessage(entity)
                sendRawJson(JSONObject().put("type", "chat_ack").put("id", id))
                onIncomingMessage(entity)
            }
            "chat_file_start" -> {
                val id = json.optString("id")
                if (id.isBlank()) return
                val safeName = json.optString("fileName", "file.bin")
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val targetFile = File(db.getChatMediaDir(), "${id}_$safeName")
                val msgType = runCatching { ChatMessageType.valueOf(json.optString("msgType", "FILE")) }
                    .getOrDefault(ChatMessageType.FILE)
                incomingFiles[id]?.let { runCatching { it.out.close() } }
                incomingFiles[id] = IncomingFileBuffer(
                    id = id,
                    peerId = peerId,
                    msgType = msgType,
                    text = json.optString("text", ""),
                    fileName = json.optString("fileName", safeName),
                    mimeType = json.optString("mimeType", "application/octet-stream"),
                    fileSize = json.optLong("fileSize", 0L),
                    timestamp = json.optLong("ts", System.currentTimeMillis()),
                    file = targetFile,
                    out = FileOutputStream(targetFile)
                )
            }
            "chat_file_chunk" -> {
                val id = json.optString("id")
                val entry = incomingFiles[id] ?: return
                val b64 = json.optString("data")
                if (b64.isNotEmpty()) {
                    runCatching {
                        val bytes = Base64.decode(b64, Base64.NO_WRAP)
                        entry.out.write(bytes)
                    }
                }
            }
            "chat_file_end" -> {
                val id = json.optString("id")
                val entry = incomingFiles.remove(id) ?: return
                runCatching {
                    entry.out.flush()
                    entry.out.close()
                }
                val entity = ChatMessageEntity(
                    id = entry.id,
                    peerId = entry.peerId,
                    direction = ChatDirection.IN,
                    type = entry.msgType,
                    text = entry.text,
                    localPath = entry.file.absolutePath,
                    fileName = entry.fileName,
                    mimeType = entry.mimeType,
                    fileSize = entry.file.length(),
                    timestamp = entry.timestamp,
                    status = ChatDeliveryStatus.DELIVERED,
                    isRead = false
                )
                db.insertOrIgnoreMessage(entity)
                sendRawJson(JSONObject().put("type", "chat_ack").put("id", id))
                onIncomingMessage(entity)
            }
            "chat_ack" -> {
                val id = json.optString("id")
                if (id.isNotBlank()) {
                    db.markMessageDelivered(id)
                    onMessageDelivered(peerId, id)
                }
            }
            "chat_sync_done" -> {
                onPeerSyncDone(peerId)
            }
        }
    }

    @Synchronized
    fun disconnect() {
        signalSocket?.close(1000, "disconnect")
        signalSocket = null
        incomingFiles.values.forEach { runCatching { it.out.close() } }
        incomingFiles.clear()
        runCatching { dataChannel?.close() }
        dataChannel = null
        runCatching { peerConnection?.close() }
        peerConnection = null
        synchronized(iceLock) { pendingIce.clear() }
        currentPeerId = null
        currentRoomId = null
        connectStartedAtMs = 0L
        _connectedPeerId.value = null
    }

    fun release() {
        disconnect()
        runCatching { factory?.dispose() }
        factory = null
    }

    private class SimpleSdp(private val onSet: () -> Unit) : SdpObserver {
        override fun onCreateSuccess(p0: SessionDescription?) = Unit
        override fun onSetSuccess() = onSet()
        override fun onCreateFailure(e: String?) { Log.w(TAG, "sdp createFail: $e") }
        override fun onSetFailure(e: String?) { Log.w(TAG, "sdp setFail: $e") }
    }

    companion object {
        private const val TAG = "P2pChatSyncManager"
        private const val CHUNK_SIZE_BYTES = 12 * 1024
        private const val MAX_BUFFERED_BYTES = 512 * 1024L
        private const val CONNECT_TIMEOUT_MS = 20_000L
    }
}
