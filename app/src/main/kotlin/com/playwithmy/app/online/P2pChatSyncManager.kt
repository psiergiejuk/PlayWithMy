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
import org.json.JSONArray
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
    private val onPeerSyncDone: (peerId: String) -> Unit = {},
    private val onPeerSyncBatchDone: (peerId: String, throughSeq: Long, canAck: Boolean) -> Unit =
        { peerId, _, canAck -> if (canAck) onPeerSyncDone(peerId) },
    private val onSyncAttemptEnded: (peerId: String) -> Unit = {}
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
    private val flushingPeers = mutableSetOf<String>()
    private val reflushRequested = mutableSetOf<String>()
    private val flushLock = Any()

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
        val seq: Long,
        val file: File,
        val out: FileOutputStream,
        var nextExpectedSeq: Int = 0,
        var failed: Boolean = false
    )

    private val incomingFilesLock = Any()
    private val incomingFiles = mutableMapOf<String, IncomingFileBuffer>()
    private val skippedDuplicateFiles = mutableSetOf<String>()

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

    fun hasActiveIncomingTransfer(): Boolean = synchronized(incomingFilesLock) {
        incomingFiles.isNotEmpty()
    }

    fun isTransferActiveForAnotherPeer(peerUserId: String): Boolean {
        val norm = peerUserId.uppercase()
        val cur = currentPeerId ?: return false
        if (cur == norm) return false
        val hasIncoming = synchronized(incomingFilesLock) { incomingFiles.isNotEmpty() }
        val hasOutgoing = synchronized(flushLock) { flushingPeers.isNotEmpty() }
        return hasIncoming || hasOutgoing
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
                        val wasConnected = _connectedPeerId.value == peer
                        if (wasConnected) {
                            _connectedPeerId.value = null
                        }
                        if (wasConnected ||
                            newState == PeerConnection.PeerConnectionState.FAILED ||
                            newState == PeerConnection.PeerConnectionState.CLOSED
                        ) {
                            connectStartedAtMs = 0L
                            onSyncAttemptEnded(peer)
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
            onClosed = {
                signalSocket = null
                if (_connectedPeerId.value != peer) {
                    connectStartedAtMs = 0L
                    onSyncAttemptEnded(peer)
                }
            }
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
                        val wasConnected = _connectedPeerId.value == peerId
                        if (wasConnected) {
                            _connectedPeerId.value = null
                        }
                        if (wasConnected && dc.state() == DataChannel.State.CLOSED) {
                            connectStartedAtMs = 0L
                            onSyncAttemptEnded(peerId)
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
                val sdpText = msg.optString("sdp")
                if (sdpText.isBlank()) return
                val sdp = SessionDescription(SessionDescription.Type.OFFER, sdpText)
                val acceptOffer = {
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
                if (pc.signalingState() != PeerConnection.SignalingState.STABLE) {
                    if (isHost) {
                        Log.w(TAG, "Ignoring colliding chat offer as host (state=${pc.signalingState()})")
                        return
                    }
                    val rollback = SessionDescription(SessionDescription.Type.ROLLBACK, "")
                    pc.setLocalDescription(SimpleSdp { acceptOffer() }, rollback)
                } else {
                    acceptOffer()
                }
            }
            "answer" -> {
                if (pc.signalingState() != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) return
                val sdpText = msg.optString("sdp")
                if (sdpText.isBlank()) return
                val sdp = SessionDescription(SessionDescription.Type.ANSWER, sdpText)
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
        val peer = peerId.uppercase()
        val dc = dataChannel ?: return
        if (currentPeerId != peer || dc.state() != DataChannel.State.OPEN) return

        val shouldStart = synchronized(flushLock) {
            if (flushingPeers.contains(peer)) {
                reflushRequested.add(peer)
                false
            } else {
                flushingPeers.add(peer)
                true
            }
        }
        if (!shouldStart) return

        scope.launch {
            try {
                while (currentPeerId == peer && dataChannel?.state() == DataChannel.State.OPEN) {
                    val pending = db.getPendingOutgoing(peer)
                    val sentIds = mutableListOf<String>()
                    var maxSentSeq = db.getLastOutgoingSeq(peer)
                    var sentAll = true

                    for (msg in pending) {
                        if (currentPeerId != peer || dataChannel?.state() != DataChannel.State.OPEN) {
                            sentAll = false
                            break
                        }
                        val ok = sendEntityOverDataChannel(msg)
                        if (!ok) {
                            sentAll = false
                            break
                        }
                        sentIds.add(msg.id)
                        val msgSeq = if (msg.seq > 0L) msg.seq else msg.timestamp
                        if (msgSeq > maxSentSeq) maxSentSeq = msgSeq
                    }

                    val hasReflush = synchronized(flushLock) { reflushRequested.remove(peer) }
                    if (sentAll && currentPeerId == peer && dataChannel?.state() == DataChannel.State.OPEN) {
                        if (hasReflush) continue
                        // Always send chat_sync_done even when pending is empty so stale server flags clear!
                        waitForBufferSpace()
                        if (dataChannel?.state() == DataChannel.State.OPEN) {
                            val donePacket = JSONObject()
                                .put("type", "chat_sync_done")
                                .put("throughSeq", maxSentSeq)
                                .put("remaining", 0)
                                .put("sentIds", JSONArray(sentIds))
                            sendRawJson(donePacket)
                        }
                    }
                    if (!hasReflush || !sentAll) break
                }
            } finally {
                synchronized(flushLock) {
                    flushingPeers.remove(peer)
                    reflushRequested.remove(peer)
                }
            }
        }
    }

    private suspend fun sendEntityOverDataChannel(msg: ChatMessageEntity): Boolean {
        val msgSeq = if (msg.seq > 0L) msg.seq else msg.timestamp
        val path = msg.localPath
        if (msg.type == ChatMessageType.TEXT || msg.type == ChatMessageType.GAME_RESULT || path.isNullOrBlank()) {
            val packet = JSONObject()
                .put("type", "chat_msg")
                .put("id", msg.id)
                .put("msgType", msg.type.name)
                .put("text", msg.text)
                .put("ts", msg.timestamp)
                .put("seq", msgSeq)
            return sendRawJson(packet)
        }

        val file = File(path)
        if (!file.exists()) {
            val fallback = JSONObject()
                .put("type", "chat_msg")
                .put("id", msg.id)
                .put("msgType", ChatMessageType.TEXT.name)
                .put("text", msg.text.ifBlank { msg.fileName ?: "File" })
                .put("ts", msg.timestamp)
                .put("seq", msgSeq)
            return sendRawJson(fallback)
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
            .put("seq", msgSeq)
        if (!sendRawJson(startPacket)) return false

        val buf = ByteArray(CHUNK_SIZE_BYTES)
        var seq = 0
        val readOk = runCatching {
            file.inputStream().use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    waitForBufferSpace()
                    if (dataChannel?.state() != DataChannel.State.OPEN) return@runCatching false
                    val b64 = Base64.encodeToString(buf, 0, read, Base64.NO_WRAP)
                    val chunkPacket = JSONObject()
                        .put("type", "chat_file_chunk")
                        .put("id", msg.id)
                        .put("seq", seq++)
                        .put("data", b64)
                    if (!sendRawJson(chunkPacket)) return@runCatching false
                }
                true
            }
        }.getOrDefault(false)
        if (!readOk) return false

        waitForBufferSpace()
        return sendRawJson(JSONObject().put("type", "chat_file_end").put("id", msg.id))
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
        val peer = peerId.uppercase()
        when (json.optString("type")) {
            "chat_msg" -> {
                val id = json.optString("id")
                if (id.isBlank()) return
                val msgType = runCatching { ChatMessageType.valueOf(json.optString("msgType", "TEXT")) }
                    .getOrDefault(ChatMessageType.TEXT)
                val ts = json.optLong("ts", System.currentTimeMillis())
                val msgSeq = json.optLong("seq", ts).let { if (it > 0L) it else ts }
                val entity = ChatMessageEntity(
                    id = id,
                    peerId = peer,
                    direction = ChatDirection.IN,
                    type = msgType,
                    text = json.optString("text", ""),
                    timestamp = ts,
                    status = ChatDeliveryStatus.DELIVERED,
                    isRead = false,
                    seq = msgSeq
                )
                val inserted = db.insertOrIgnoreMessage(entity)
                sendRawJson(JSONObject().put("type", "chat_ack").put("id", id))
                if (inserted) {
                    onIncomingMessage(entity)
                }
            }
            "chat_file_start" -> {
                val id = json.optString("id")
                if (id.isBlank()) return
                if (db.hasMessage(id)) {
                    synchronized(incomingFilesLock) {
                        skippedDuplicateFiles.add(id)
                    }
                    sendRawJson(JSONObject().put("type", "chat_ack").put("id", id))
                    return
                }
                val safeName = json.optString("fileName", "file.bin")
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val targetFile = File(db.getChatMediaDir(), "${id}_$safeName")
                val msgType = runCatching { ChatMessageType.valueOf(json.optString("msgType", "FILE")) }
                    .getOrDefault(ChatMessageType.FILE)
                val ts = json.optLong("ts", System.currentTimeMillis())
                val msgSeq = json.optLong("seq", ts).let { if (it > 0L) it else ts }
                synchronized(incomingFilesLock) {
                    skippedDuplicateFiles.remove(id)
                    incomingFiles.remove(id)?.let { old ->
                        runCatching { old.out.close() }
                        runCatching { old.file.delete() }
                    }
                    incomingFiles[id] = IncomingFileBuffer(
                        id = id,
                        peerId = peer,
                        msgType = msgType,
                        text = json.optString("text", ""),
                        fileName = json.optString("fileName", safeName),
                        mimeType = json.optString("mimeType", "application/octet-stream"),
                        fileSize = json.optLong("fileSize", 0L),
                        timestamp = ts,
                        seq = msgSeq,
                        file = targetFile,
                        out = FileOutputStream(targetFile)
                    )
                }
            }
            "chat_file_chunk" -> {
                val id = json.optString("id")
                val entry = synchronized(incomingFilesLock) {
                    if (skippedDuplicateFiles.contains(id)) return
                    incomingFiles[id]
                } ?: return
                if (entry.failed) return
                if (json.has("seq")) {
                    val chunkSeq = json.optInt("seq", -1)
                    if (chunkSeq != entry.nextExpectedSeq) {
                        entry.failed = true
                        Log.w(TAG, "File chunk seq mismatch for $id: expected=${entry.nextExpectedSeq}, got=$chunkSeq")
                        return
                    }
                    entry.nextExpectedSeq++
                }
                val b64 = json.optString("data")
                if (b64.isNotEmpty()) {
                    runCatching {
                        val bytes = Base64.decode(b64, Base64.NO_WRAP)
                        entry.out.write(bytes)
                    }.onFailure { err ->
                        Log.w(TAG, "Bad base64 chunk for $id: ${err.message}")
                    }
                }
            }
            "chat_file_end" -> {
                val id = json.optString("id")
                val entry = synchronized(incomingFilesLock) {
                    if (skippedDuplicateFiles.remove(id)) {
                        sendRawJson(JSONObject().put("type", "chat_ack").put("id", id))
                        return
                    }
                    incomingFiles.remove(id)
                } ?: return
                runCatching {
                    entry.out.flush()
                    entry.out.close()
                }
                val actualLen = entry.file.length()
                if (entry.failed || (entry.fileSize > 0L && actualLen != entry.fileSize)) {
                    Log.w(TAG, "Incomplete/corrupt file $id: expected=${entry.fileSize}, actual=$actualLen")
                    runCatching { entry.file.delete() }
                    return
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
                    fileSize = actualLen,
                    timestamp = entry.timestamp,
                    status = ChatDeliveryStatus.DELIVERED,
                    isRead = false,
                    seq = entry.seq
                )
                val inserted = db.insertOrIgnoreMessage(entity)
                sendRawJson(JSONObject().put("type", "chat_ack").put("id", id))
                if (inserted) {
                    onIncomingMessage(entity)
                } else {
                    runCatching { entry.file.delete() }
                }
            }
            "chat_ack" -> {
                val id = json.optString("id")
                if (id.isNotBlank()) {
                    db.markMessageDelivered(id)
                    onMessageDelivered(peer, id)
                }
            }
            "chat_sync_done" -> {
                val throughSeq = json.optLong("throughSeq", 0L)
                val remaining = json.optInt("remaining", 0)
                val sentIdsArr = json.optJSONArray("sentIds")
                val sentIds = mutableListOf<String>()
                if (sentIdsArr != null) {
                    for (i in 0 until sentIdsArr.length()) {
                        val sid = sentIdsArr.optString(i)
                        if (sid.isNotBlank()) sentIds.add(sid)
                    }
                }
                val allPresent = db.hasAllMessages(sentIds)
                val canAck = remaining == 0 && allPresent
                onPeerSyncBatchDone(peer, throughSeq, canAck)
            }
        }
    }

    @Synchronized
    fun disconnect() {
        signalSocket?.close(1000, "disconnect")
        signalSocket = null
        synchronized(incomingFilesLock) {
            incomingFiles.values.forEach {
                runCatching { it.out.close() }
                runCatching { it.file.delete() }
            }
            incomingFiles.clear()
            skippedDuplicateFiles.clear()
        }
        synchronized(flushLock) {
            flushingPeers.clear()
            reflushRequested.clear()
        }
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
