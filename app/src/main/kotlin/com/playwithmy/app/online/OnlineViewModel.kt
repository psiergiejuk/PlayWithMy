package com.playwithmy.app.online

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.playwithmy.app.ui.PlayWithMyGame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.WebSocket
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

enum class OnlinePlayMode {
    VS_FRIEND,
    COOP,
    USERS_VS_CPU
}

enum class OnlineDifficulty {
    EASY,
    MEDIUM,
    HARD,
    EXPERT
}

data class ActiveOnlineGame(
    val game: PlayWithMyGame,
    val mode: OnlinePlayMode,
    val isHost: Boolean,
    val difficulty: OnlineDifficulty = OnlineDifficulty.MEDIUM
)

class OnlineViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = OnlineRepository(application.applicationContext)
    internal var api = PlayWithMyApi()
    private val localDb = LocalOnlineDb.getInstance(application.applicationContext)

    val profile: StateFlow<OnlineProfile> = repository.profileFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = OnlineProfile()
    )

    val activeBgSyncEnabled: StateFlow<Boolean> = repository.activeBgSyncFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = false
    )

    private val _friends = MutableStateFlow<List<FriendDto>>(emptyList())
    val friends: StateFlow<List<FriendDto>> = _friends.asStateFlow()

    private val _incomingInvites = MutableStateFlow<List<InviteDto>>(emptyList())
    val incomingInvites: StateFlow<List<InviteDto>> = _incomingInvites.asStateFlow()

    private val _outgoingInvite = MutableStateFlow<InviteDto?>(null)
    val outgoingInvite: StateFlow<InviteDto?> = _outgoingInvite.asStateFlow()

    private val _peerUserId = MutableStateFlow("")
    val peerUserId: StateFlow<String> = _peerUserId.asStateFlow()

    private val _peerName = MutableStateFlow("")
    val peerName: StateFlow<String> = _peerName.asStateFlow()

    private val _avatarPaths = MutableStateFlow<Map<String, String>>(emptyMap())
    val avatarPaths: StateFlow<Map<String, String>> = _avatarPaths.asStateFlow()

    private val _chatSummaries = MutableStateFlow<Map<String, ChatPeerSummary>>(emptyMap())
    val chatSummaries: StateFlow<Map<String, ChatPeerSummary>> = _chatSummaries.asStateFlow()

    private val _activeChatPeerId = MutableStateFlow<String?>(null)
    val activeChatPeerId: StateFlow<String?> = _activeChatPeerId.asStateFlow()

    private val _activeChatMessages = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
    val activeChatMessages: StateFlow<List<ChatMessageEntity>> = _activeChatMessages.asStateFlow()

    private val _activePeerStats = MutableStateFlow(PeerGameStatsSummary())
    val activePeerStats: StateFlow<PeerGameStatsSummary> = _activePeerStats.asStateFlow()

    private val _isHost = MutableStateFlow(false)
    val isHost: StateFlow<Boolean> = _isHost.asStateFlow()

    private val _activeOnlineGame = MutableStateFlow<ActiveOnlineGame?>(null)
    val activeOnlineGame: StateFlow<ActiveOnlineGame?> = _activeOnlineGame.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _acceptingInviteId = MutableStateFlow<String?>(null)
    val acceptingInviteId: StateFlow<String?> = _acceptingInviteId.asStateFlow()

    private val _p2pMessages = MutableSharedFlow<JSONObject>(extraBufferCapacity = 128)
    val p2pMessages: SharedFlow<JSONObject> = _p2pMessages.asSharedFlow()

    val p2pManager = WebRtcP2pManager(
        context = application.applicationContext,
        api = api,
        onDataMessage = { json -> handleIncomingP2pJson(json) }
    )

    val chatSyncManager = P2pChatSyncManager(
        context = application.applicationContext,
        api = api,
        db = localDb,
        onIncomingMessage = { entity -> handleIncomingChatEntity(entity) },
        onMessageDelivered = { peerId, _ ->
            refreshChatState(peerId)
            BackgroundSyncCoordinator.onPendingQueueChanged(getApplication())
        },
        onPeerSyncBatchDone = { peerId, throughSeq, canAck ->
            handlePeerSyncBatchDone(peerId, throughSeq, canAck)
        },
        onSyncAttemptEnded = { peerId ->
            handleSyncAttemptEnded(peerId)
        }
    )

    private var userSocket: WebSocket? = null
    private val userSocketGen = AtomicLong(0L)
    @Volatile
    private var userSocketOpen: Boolean = false
    @Volatile
    private var userSocketCreatedAtMs: Long = 0L
    @Volatile
    private var lastUserSocketActivityMs: Long = 0L
    @Volatile
    private var activeSessionInviteId: String? = null
    private var userSocketKeepAliveJob: Job? = null
    private var userSocketReconnectJob: Job? = null
    private var userSocketReconnectAttempt: Int = 0
    private var countdownJob: Job? = null
    private var incomingExpiryJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val pendingSyncQueue = java.util.ArrayDeque<String>()
    private val syncQueueLock = Any()
    private var hasCompletedInitialForeground = false

    init {
        p2pManager.apiProvider = { api }
        BackgroundSyncCoordinator.setViewModelActive(application.applicationContext, true)
        InviteNotificationHelper.ensureChannel(application.applicationContext)
        registerNetworkCallback()
        startIncomingInvitesExpiryTicker()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { localDb.getChatSummaries() }
                .onSuccess { _chatSummaries.value = it }
        }
        viewModelScope.launch {
            p2pManager.connectionState.collect { st ->
                when (st) {
                    P2pConnectionState.FAILED -> {
                        activeSessionInviteId = null
                        val wasInGame = _activeOnlineGame.value != null
                        _activeOnlineGame.value = null
                        val detail = p2pManager.lastError.value
                        _statusMessage.value = when {
                            !detail.isNullOrBlank() -> detail
                            wasInGame -> "Utracono połączenie P2P / P2P connection lost"
                            else -> "Nie udało się zestawić połączenia P2P / Failed to establish P2P connection"
                        }
                    }
                    P2pConnectionState.DISCONNECTED -> {
                        activeSessionInviteId = null
                        if (_activeOnlineGame.value != null) {
                            _activeOnlineGame.value = null
                            _statusMessage.value = "Utracono połączenie P2P / P2P connection lost"
                        }
                    }
                    P2pConnectionState.IDLE -> {
                        activeSessionInviteId = null
                    }
                    else -> Unit
                }
            }
        }
        viewModelScope.launch {
            repository.profileFlow.collect { current ->
                if (current.isRegistered && current.isApproved) {
                    runCatching { openUserSocketIfNeeded(current.authToken) }
                    loadCachedAvatar(current.userId)
                    BackgroundSyncCoordinator.ensureDefaultWorkScheduled(getApplication())
                    val pendingCount = withContext(Dispatchers.IO) {
                        runCatching { localDb.getTotalPendingOutgoingCount() }.getOrDefault(0)
                    }
                    if (pendingCount > 0) {
                        BackgroundSyncCoordinator.ensurePendingDeliveryService(getApplication())
                    }
                    _activeChatPeerId.value?.let { openPeer ->
                        viewModelScope.launch(Dispatchers.IO) {
                            runCatching { triggerP2pChatSync(current.authToken, current.userId, openPeer) }
                        }
                    }
                }
            }
        }
    }

    fun onAppBackgrounded() {
        BackgroundSyncCoordinator.setViewModelActive(getApplication(), false)
    }

    fun onAppForegrounded() {
        BackgroundSyncCoordinator.setViewModelActive(getApplication(), true)
        BackgroundSyncCoordinator.setActiveChatPeerId(_activeChatPeerId.value)
        if (!hasCompletedInitialForeground) {
            hasCompletedInitialForeground = true
            return
        }
        _activeChatPeerId.value?.let { openPeer ->
            InviteNotificationHelper.cancelChatNotification(getApplication(), openPeer)
        }
        ensureConnected()
    }

    fun ensureConnected() {
        viewModelScope.launch {
            val current = repository.getProfileOnce()
            if (!current.isRegistered) return@launch
            refreshAll()
        }
    }

    fun register(displayName: String) {
        if (_isBusy.value) return
        _isBusy.value = true
        _statusMessage.value = null
        viewModelScope.launch {
            runCatching { api.register(displayName.trim()) }
                .onSuccess { created ->
                    repository.saveProfile(created)
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Registration failed"
                }
            _isBusy.value = false
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            val current = profile.value.takeIf { it.isRegistered } ?: repository.getProfileOnce()
            if (!current.isRegistered) return@launch
            _isBusy.value = true
            _statusMessage.value = null
            runCatching { api.getMe(current.authToken) }
                .onSuccess { fresh ->
                    repository.saveProfile(fresh)
                    if (fresh.isApproved) {
                        ensureHealthyUserSocket(fresh.authToken)
                        syncAvatarIfNeeded(fresh.authToken, fresh.userId, fresh.avatarVersion)
                        val pendingOutgoingByPeer = withContext(Dispatchers.IO) {
                            localDb.getPeersWithPendingOutgoing()
                        }
                        runCatching { api.listFriends(fresh.authToken) }
                            .onSuccess { list ->
                                _friends.value = list
                                val toSync = withContext(Dispatchers.IO) {
                                    val queue = mutableListOf<String>()
                                    list.forEach { f ->
                                        val fid = f.userId.uppercase()
                                        syncAvatarIfNeeded(fresh.authToken, fid, f.avatarVersion)
                                        val hasOutgoing = (pendingOutgoingByPeer[fid] ?: 0) > 0
                                        if (f.pendingMessages == 0) {
                                            localDb.markPeerServerCleared(fid)
                                            if (localDb.getUnreadCount(fid) == 0) {
                                                InviteNotificationHelper.cancelChatNotification(getApplication(), fid)
                                            }
                                        }
                                        if (f.online && (f.pendingMessages > 0 || hasOutgoing)) {
                                            queue.add(fid)
                                        }
                                    }
                                    queue
                                }
                                enqueuePeerSyncs(toSync, fresh.authToken, fresh.userId)
                            }
                        runCatching { api.listIncomingInvites(fresh.authToken) }
                            .onSuccess { freshInvites ->
                                val freshIds = freshInvites.map { it.inviteId }.toSet()
                                _incomingInvites.value
                                    .filter { it.inviteId !in freshIds }
                                    .forEach { expired ->
                                        InviteNotificationHelper.cancelInviteNotification(getApplication(), expired.inviteId)
                                    }
                                _incomingInvites.value = freshInvites
                            }
                        _chatSummaries.value = withContext(Dispatchers.IO) { localDb.getChatSummaries() }
                    }
                }
                .onFailure { err ->
                    if (err is ApiException && err.code == 403) {
                        handleAccountBlocked()
                    } else if (err is ApiException && err.code == 401) {
                        handleAccountRemovedOrInvalid()
                    } else {
                        _statusMessage.value = err.message ?: "Connection error"
                    }
                }
            _isBusy.value = false
        }
    }

    fun addFriend(friendId: String) {
        val token = profile.value.authToken
        if (token.isBlank() || friendId.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            _statusMessage.value = null
            runCatching { api.addFriend(token, friendId) }
                .onSuccess {
                    _friends.value = runCatching { api.listFriends(token) }.getOrDefault(_friends.value)
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Could not add friend"
                }
            _isBusy.value = false
        }
    }

    fun removeFriend(friendId: String) {
        val token = profile.value.authToken
        if (token.isBlank()) return
        val normalized = friendId.uppercase()
        viewModelScope.launch {
            runCatching { api.removeFriend(token, friendId) }
                .onSuccess {
                    _friends.value = _friends.value.filterNot { it.userId.equals(normalized, ignoreCase = true) }
                    withContext(Dispatchers.IO) {
                        localDb.deletePendingOutgoingForPeer(normalized)
                        _chatSummaries.value = localDb.getChatSummaries()
                    }
                    if (_activeChatPeerId.value == normalized) closeChat()
                    if (_peerUserId.value.equals(normalized, ignoreCase = true)) disconnectP2p()
                    BackgroundSyncCoordinator.onPendingQueueChanged(getApplication())
                }
        }
    }

    fun sendInvite(friend: FriendDto) {
        val token = profile.value.authToken
        if (token.isBlank() || _isBusy.value || _outgoingInvite.value != null) return
        viewModelScope.launch {
            _isBusy.value = true
            _statusMessage.value = null
            ensureHealthyUserSocket(token)
            runCatching { api.sendInvite(token, friend.userId) }
                .onSuccess { invite ->
                    _outgoingInvite.value = invite
                    _peerUserId.value = friend.userId
                    _peerName.value = friend.displayName
                    startOutgoingCountdown(invite)
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Failed to send invite"
                }
            _isBusy.value = false
        }
    }

    fun acceptInvite(invite: InviteDto) {
        if (_acceptingInviteId.value != null || p2pManager.connectionState.value == P2pConnectionState.CONNECTING) return
        _acceptingInviteId.value = invite.inviteId
        InviteNotificationHelper.cancelInviteNotification(getApplication(), invite.inviteId)
        viewModelScope.launch {
            try {
                val token = profile.value.authToken.ifBlank { repository.getProfileOnce().authToken }
                if (token.isBlank()) {
                    _statusMessage.value = "Brak autoryzacji — spróbuj ponownie / Missing auth token"
                    return@launch
                }
                _statusMessage.value = null
                runCatching { api.acceptInvite(token, invite.inviteId) }
                    .onSuccess {
                        _incomingInvites.value = _incomingInvites.value.filterNot { it.inviteId == invite.inviteId }
                        _peerUserId.value = invite.fromUserId
                        _peerName.value = invite.fromDisplayName.ifBlank { invite.fromUserId }
                        _isHost.value = false
                        activeSessionInviteId = invite.inviteId
                        p2pManager.startSession(
                            authToken = token,
                            inviteId = invite.inviteId,
                            asHost = false
                        )
                    }
                    .onFailure { err ->
                        _statusMessage.value = err.message ?: "Invite expired or unavailable"
                        _incomingInvites.value = _incomingInvites.value.filterNot { it.inviteId == invite.inviteId }
                    }
            } finally {
                _acceptingInviteId.value = null
            }
        }
    }

    fun declineInvite(invite: InviteDto) {
        val token = profile.value.authToken
        if (token.isBlank()) return
        InviteNotificationHelper.cancelInviteNotification(getApplication(), invite.inviteId)
        viewModelScope.launch {
            runCatching { api.declineInvite(token, invite.inviteId) }
            _incomingInvites.value = _incomingInvites.value.filterNot { it.inviteId == invite.inviteId }
        }
    }

    fun launchOnlineGame(
        game: PlayWithMyGame,
        mode: OnlinePlayMode,
        difficulty: OnlineDifficulty = OnlineDifficulty.MEDIUM
    ) {
        val msg = JSONObject()
            .put("type", "launch_game")
            .put("game", game.name)
            .put("mode", mode.name)
            .put("difficulty", difficulty.name)
        p2pManager.sendJson(msg)
        _activeOnlineGame.value = ActiveOnlineGame(
            game = game,
            mode = mode,
            isHost = _isHost.value,
            difficulty = difficulty
        )
    }

    fun returnToSharedLobby(notifyPeer: Boolean = true) {
        if (notifyPeer) {
            p2pManager.sendJson(JSONObject().put("type", "return_lobby"))
        }
        _activeOnlineGame.value = null
    }

    fun sendP2pMessage(payload: JSONObject): Boolean = p2pManager.sendJson(payload)

    /** Gameplay messages (input/snapshot): fast unreliable channel, with a fallback. */
    fun sendP2pGameMessage(payload: JSONObject): Boolean = p2pManager.sendGameJson(payload)

    fun disconnectP2p() {
        runCatching { p2pManager.sendJson(JSONObject().put("type", "bye")) }
        countdownJob?.cancel()
        activeSessionInviteId = null
        _outgoingInvite.value = null
        _activeOnlineGame.value = null
        _peerName.value = ""
        p2pManager.disconnect()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun ensureHealthyUserSocket(token: String) {
        val currentWs = userSocket
        if (currentWs == null) {
            openUserSocketIfNeeded(token, forceReconnect = false)
            return
        }
        val now = System.currentTimeMillis()
        val ageMs = now - userSocketCreatedAtMs
        if (ageMs < 5_000L) return
        val staleMs = now - lastUserSocketActivityMs
        if (!userSocketOpen || staleMs > 30_000L) {
            openUserSocketIfNeeded(token, forceReconnect = true)
        }
    }

    private fun openUserSocketIfNeeded(token: String, forceReconnect: Boolean = false) {
        if (!forceReconnect && userSocket != null) return
        val gen = userSocketGen.incrementAndGet()
        if (forceReconnect) {
            userSocketKeepAliveJob?.cancel()
            val old = userSocket
            userSocket = null
            userSocketOpen = false
            runCatching { old?.close(1000, "reconnect") }
        }
        userSocketReconnectJob?.cancel()
        val now = System.currentTimeMillis()
        userSocketCreatedAtMs = now
        lastUserSocketActivityMs = now
        val ws = api.connectUserSocket(
            token = token,
            onOpen = {
                if (userSocketGen.get() == gen) {
                    userSocketOpen = true
                    lastUserSocketActivityMs = System.currentTimeMillis()
                    userSocketReconnectAttempt = 0
                }
            },
            onPong = {
                if (userSocketGen.get() == gen) {
                    userSocketOpen = true
                    lastUserSocketActivityMs = System.currentTimeMillis()
                }
            },
            onEvent = { event ->
                if (userSocketGen.get() == gen) {
                    userSocketOpen = true
                    lastUserSocketActivityMs = System.currentTimeMillis()
                    userSocketReconnectAttempt = 0
                }
                handleUserSocketEvent(event, token)
            },
            onClosed = {
                if (userSocketGen.get() == gen) {
                    userSocket = null
                    userSocketOpen = false
                    userSocketKeepAliveJob?.cancel()
                    scheduleUserSocketReconnect()
                }
            }
        )
        if (userSocketGen.get() != gen) {
            runCatching { ws.close(1000, "superseded") }
            return
        }
        userSocket = ws
        userSocketKeepAliveJob?.cancel()
        userSocketKeepAliveJob = viewModelScope.launch(Dispatchers.IO) {
            while (userSocketGen.get() == gen) {
                delay(25_000L)
                if (userSocketGen.get() != gen) break
                val sent = runCatching { ws.send("ping") }.getOrDefault(false)
                if (!sent) {
                    if (userSocketGen.get() == gen) {
                        userSocket = null
                        userSocketOpen = false
                        scheduleUserSocketReconnect()
                    }
                    break
                }
            }
        }
    }

    private fun scheduleUserSocketReconnect() {
        if (userSocketReconnectJob?.isActive == true) return
        val current = profile.value
        if (!current.isRegistered || !current.isApproved) return
        userSocketReconnectAttempt = (userSocketReconnectAttempt + 1).coerceAtMost(4)
        val backoffMs = (3_000L * (1 shl (userSocketReconnectAttempt - 1))).coerceAtMost(24_000L)
        userSocketReconnectJob = viewModelScope.launch(Dispatchers.IO) {
            delay(backoffMs)
            val fresh = profile.value
            if (fresh.isRegistered && fresh.isApproved && userSocket == null) {
                openUserSocketIfNeeded(fresh.authToken)
                refreshAll()
            }
        }
    }

    internal fun handleUserSocketEvent(event: JSONObject, token: String) {
        when (event.optString("type")) {
            "invite_received" -> {
                val obj = event.optJSONObject("invite") ?: return
                val invite = InviteDto(
                    inviteId = obj.getString("invite_id"),
                    fromUserId = obj.getString("from_user_id"),
                    fromDisplayName = obj.optString("from_display_name", ""),
                    toUserId = obj.getString("to_user_id"),
                    status = obj.getString("status"),
                    remainingSeconds = obj.optInt("remaining_seconds", 120)
                )
                _incomingInvites.value = listOf(invite) + _incomingInvites.value.filterNot { it.inviteId == invite.inviteId }
                InviteNotificationHelper.showInviteNotification(getApplication(), invite)
            }
            "invite_accepted" -> {
                val inviteId = event.optString("invite_id")
                val byUserId = event.optString("by_user_id")
                val byName = event.optString("by_display_name")
                viewModelScope.launch {
                    startHostSessionForAcceptedInvite(
                        token = token,
                        inviteId = inviteId,
                        byUserId = byUserId,
                        byName = byName
                    )
                }
            }
            "invite_declined" -> {
                countdownJob?.cancel()
                _outgoingInvite.value = null
                _statusMessage.value = "Zaproszenie zostało odrzucone / Invite declined"
            }
            "chat_pending" -> {
                val fromId = event.optString("from_user_id").uppercase()
                val fromName = event.optString("from_display_name", fromId).ifBlank { fromId }
                val pendingCount = event.optInt("pending_count", 1).coerceAtLeast(1)
                val latestSeq = event.optLong("latest_seq", 0L)
                val myId = profile.value.userId
                if (fromId.isNotBlank() && myId.isNotBlank()) {
                    _friends.value = _friends.value.map { f ->
                        if (f.userId.equals(fromId, ignoreCase = true)) {
                            f.copy(pendingMessages = pendingCount, pendingSeq = maxOf(f.pendingSeq, latestSeq))
                        } else {
                            f
                        }
                    }
                    viewModelScope.launch(Dispatchers.IO) {
                        triggerP2pChatSync(token, myId, fromId)
                        if (_activeChatPeerId.value != fromId) {
                            // Give silent P2P pull a short head start so we show the real message (or skip if already acked)
                            delay(3_500L)
                            if (_activeChatPeerId.value != fromId &&
                                localDb.shouldNotifyPendingFlag(fromId, latestSeq, pendingCount)
                            ) {
                                InviteNotificationHelper.showChatNotification(
                                    context = getApplication(),
                                    peerId = fromId,
                                    peerName = fromName,
                                    previewText = "Nowa wiadomość P2P / New P2P message"
                                )
                                localDb.markPendingFlagNotified(fromId, latestSeq, pendingCount)
                            }
                        }
                    }
                }
            }
            "chat_acked" -> {
                val fromId = event.optString("from_user_id").uppercase()
                val ackedSeq = event.optLong("acked_seq", 0L)
                val pendingCount = event.optInt("pending_count", 0)
                if (fromId.isNotBlank()) {
                    _friends.value = _friends.value.map { f ->
                        if (f.userId.equals(fromId, ignoreCase = true)) {
                            f.copy(
                                pendingMessages = pendingCount,
                                pendingSeq = if (pendingCount == 0) 0L else f.pendingSeq
                            )
                        } else {
                            f
                        }
                    }
                    viewModelScope.launch(Dispatchers.IO) {
                        if (pendingCount == 0) {
                            localDb.markPeerServerAcked(fromId, ackedSeq)
                            if (_activeChatPeerId.value == fromId || localDb.getUnreadCount(fromId) == 0) {
                                InviteNotificationHelper.cancelChatNotification(getApplication(), fromId)
                            }
                        }
                    }
                }
            }
            "chat_sync_request" -> {
                val roomId = event.optString("room_id")
                val fromId = event.optString("from_user_id").uppercase()
                val myId = profile.value.userId
                if (roomId.isNotBlank() && fromId.isNotBlank() && myId.isNotBlank()) {
                    if (chatSyncManager.isTransferActiveForAnotherPeer(fromId)) {
                        queuePeerForLaterSync(fromId)
                    } else {
                        chatSyncManager.connectForPeer(
                            authToken = token,
                            myUserId = myId,
                            peerUserId = fromId,
                            roomId = roomId
                        )
                    }
                }
            }
        }
    }

    internal fun handleIncomingP2pJson(json: JSONObject) {
        when (json.optString("type")) {
            "launch_game" -> {
                val game = runCatching { PlayWithMyGame.valueOf(json.getString("game")) }.getOrNull() ?: return
                val mode = runCatching { OnlinePlayMode.valueOf(json.getString("mode")) }.getOrNull() ?: return
                val diff = runCatching {
                    OnlineDifficulty.valueOf(json.optString("difficulty", "MEDIUM"))
                }.getOrDefault(OnlineDifficulty.MEDIUM)
                _activeOnlineGame.value = ActiveOnlineGame(
                    game = game,
                    mode = mode,
                    isHost = _isHost.value,
                    difficulty = diff
                )
            }
            "return_lobby" -> {
                _activeOnlineGame.value = null
                _statusMessage.value = "Znajomy wrócił do wspólnego salonu / Friend returned to lobby"
            }
            "bye" -> {
                countdownJob?.cancel()
                _outgoingInvite.value = null
                _activeOnlineGame.value = null
                _peerName.value = ""
                p2pManager.disconnect()
                _statusMessage.value = "Znajomy zakończył połączenie / Friend disconnected"
            }
            else -> {
                _p2pMessages.tryEmit(json)
            }
        }
    }

    private fun startHostSessionForAcceptedInvite(
        token: String,
        inviteId: String,
        byUserId: String = "",
        byName: String = ""
    ) {
        if (inviteId.isBlank() || activeSessionInviteId == inviteId) return
        activeSessionInviteId = inviteId
        countdownJob?.cancel()
        _outgoingInvite.value = null
        if (byUserId.isNotBlank()) _peerUserId.value = byUserId
        if (byName.isNotBlank()) _peerName.value = byName
        _isHost.value = true
        p2pManager.startSession(
            authToken = token,
            inviteId = inviteId,
            asHost = true
        )
    }

    private fun startOutgoingCountdown(invite: InviteDto) {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            var remaining = invite.remainingSeconds
            var elapsed = 0
            var pollSupported = true
            while (remaining > 0 && _outgoingInvite.value?.inviteId == invite.inviteId) {
                delay(1_000L)
                if (_outgoingInvite.value?.inviteId != invite.inviteId) return@launch
                remaining--
                elapsed++
                _outgoingInvite.value = _outgoingInvite.value?.copy(remainingSeconds = remaining)

                // Fallback poll every 2s in case the /ws/user invite_accepted push was missed
                if (pollSupported && elapsed % 2 == 0) {
                    val token = profile.value.authToken.ifBlank { repository.getProfileOnce().authToken }
                    if (token.isNotBlank()) {
                        val pollResult = runCatching { api.getInviteStatus(token, invite.inviteId) }
                        val err = pollResult.exceptionOrNull()
                        if (err is ApiException && (err.code == 404 || err.code == 405)) {
                            pollSupported = false
                        } else {
                            val fresh = pollResult.getOrNull()
                            when (fresh?.status) {
                                "ACCEPTED" -> {
                                    startHostSessionForAcceptedInvite(
                                        token = token,
                                        inviteId = invite.inviteId
                                    )
                                    return@launch
                                }
                                "DECLINED" -> {
                                    _outgoingInvite.value = null
                                    _statusMessage.value = "Zaproszenie zostało odrzucone / Invite declined"
                                    return@launch
                                }
                                "EXPIRED" -> {
                                    _outgoingInvite.value = null
                                    _statusMessage.value = "Zaproszenie wygasło (2 min) / Invite expired"
                                    return@launch
                                }
                            }
                        }
                    }
                }
            }
            if (_outgoingInvite.value?.inviteId == invite.inviteId) {
                _outgoingInvite.value = null
                _statusMessage.value = "Zaproszenie wygasło (2 min) / Invite expired"
            }
        }
    }

    fun openChat(peerId: String) {
        val normalized = peerId.uppercase()
        _activeChatPeerId.value = normalized
        BackgroundSyncCoordinator.setActiveChatPeerId(normalized)
        InviteNotificationHelper.cancelChatNotification(getApplication(), normalized)
        viewModelScope.launch(Dispatchers.IO) {
            localDb.markPeerRead(normalized)
            refreshChatState(normalized)
            _activePeerStats.value = localDb.getPeerStatsSummary(normalized)
            val current = profile.value.takeIf { it.isRegistered } ?: repository.getProfileOnce()
            if (current.isApproved) {
                triggerP2pChatSync(current.authToken, current.userId, normalized)
            }
        }
    }

    fun closeChat() {
        _activeChatPeerId.value = null
        BackgroundSyncCoordinator.setActiveChatPeerId(null)
    }

    fun sendChatText(peerId: String, rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val normalized = peerId.uppercase()
        viewModelScope.launch(Dispatchers.IO) {
            val nowMs = System.currentTimeMillis()
            val seq = localDb.nextOutgoingSeq(normalized, nowMs)
            val msg = ChatMessageEntity(
                id = UUID.randomUUID().toString(),
                peerId = normalized,
                direction = ChatDirection.OUT,
                type = ChatMessageType.TEXT,
                text = text,
                timestamp = nowMs,
                status = ChatDeliveryStatus.PENDING,
                isRead = true,
                seq = seq
            )
            enqueueAndDeliverChat(normalized, msg)
        }
    }

    fun sendChatMedia(peerId: String, uri: Uri) {
        val normalized = peerId.uppercase()
        viewModelScope.launch(Dispatchers.IO) {
            val cr = getApplication<Application>().contentResolver
            val mime = cr.getType(uri) ?: "application/octet-stream"
            val fileName = queryDisplayName(uri) ?: "attachment_${System.currentTimeMillis()}"
            val msgId = UUID.randomUUID().toString()
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destFile = File(localDb.getChatMediaDir(), "${msgId}_$safeName")

            val copied = runCatching {
                cr.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { output ->
                        val buf = ByteArray(16 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_CHAT_MEDIA_BYTES) {
                                return@runCatching -1L
                            }
                            output.write(buf, 0, read)
                        }
                        total
                    }
                } ?: 0L
            }.getOrDefault(0L)

            if (copied < 0L) {
                runCatching { destFile.delete() }
                _statusMessage.value = "Plik jest za duży (maks. 25 MB) / File too large (max 25 MB)"
                return@launch
            }
            if (copied == 0L || !destFile.exists()) {
                runCatching { destFile.delete() }
                _statusMessage.value = "Nie udało się odczytać pliku / Could not read file"
                return@launch
            }

            val msgType = when {
                mime.startsWith("image/") -> ChatMessageType.IMAGE
                mime.startsWith("video/") -> ChatMessageType.VIDEO
                else -> ChatMessageType.FILE
            }

            val nowMs = System.currentTimeMillis()
            val seq = localDb.nextOutgoingSeq(normalized, nowMs)
            val msg = ChatMessageEntity(
                id = msgId,
                peerId = normalized,
                direction = ChatDirection.OUT,
                type = msgType,
                text = "",
                localPath = destFile.absolutePath,
                fileName = fileName,
                mimeType = mime,
                fileSize = destFile.length(),
                timestamp = nowMs,
                status = ChatDeliveryStatus.PENDING,
                isRead = true,
                seq = seq
            )
            enqueueAndDeliverChat(normalized, msg)
        }
    }

    private fun enqueueAndDeliverChat(peerId: String, msg: ChatMessageEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            localDb.insertOrIgnoreMessage(msg)
            refreshChatState(peerId)
            val current = profile.value.takeIf { it.isRegistered } ?: repository.getProfileOnce()
            if (!current.isApproved) return@launch

            if (chatSyncManager.connectedPeerId.value == peerId) {
                chatSyncManager.flushPendingOutgoing(peerId)
            } else {
                val pending = localDb.getPendingOutgoing(peerId)
                val maxSeq = pending.maxOfOrNull { if (it.seq > 0L) it.seq else it.timestamp } ?: msg.seq
                runCatching {
                    api.notifyPendingChat(
                        token = current.authToken,
                        toUserId = peerId,
                        count = pending.size.coerceAtLeast(1),
                        latestSeq = maxSeq.takeIf { it > 0L }
                    )
                }
                BackgroundSyncCoordinator.ensurePendingDeliveryService(getApplication())
                triggerP2pChatSync(current.authToken, current.userId, peerId)
            }
        }
    }

    private fun enqueuePeerSyncs(peerIds: List<String>, token: String, myUserId: String) {
        if (peerIds.isEmpty()) return
        val nextPeer = synchronized(syncQueueLock) {
            for (pid in peerIds) {
                val norm = pid.uppercase()
                if (!pendingSyncQueue.contains(norm)) {
                    pendingSyncQueue.addLast(norm)
                }
            }
            pendingSyncQueue.pollFirst()
        } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            triggerP2pChatSync(token, myUserId, nextPeer)
        }
    }

    private fun queuePeerForLaterSync(peerId: String) {
        val norm = peerId.uppercase()
        synchronized(syncQueueLock) {
            if (!pendingSyncQueue.contains(norm)) {
                pendingSyncQueue.addLast(norm)
            }
        }
    }

    internal fun getQueuedSyncPeersSnapshot(): List<String> = synchronized(syncQueueLock) {
        pendingSyncQueue.toList()
    }

    private fun advancePeerSyncQueue(finishedPeerId: String) {
        val normFinished = finishedPeerId.uppercase()
        val nextPeer = synchronized(syncQueueLock) {
            pendingSyncQueue.remove(normFinished)
            pendingSyncQueue.pollFirst()
        } ?: return
        val current = profile.value
        if (current.isApproved) {
            viewModelScope.launch(Dispatchers.IO) {
                triggerP2pChatSync(current.authToken, current.userId, nextPeer)
            }
        }
    }

    private fun handlePeerSyncBatchDone(peerId: String, throughSeq: Long, canAck: Boolean) {
        val normalized = peerId.uppercase()
        viewModelScope.launch(Dispatchers.IO) {
            if (!canAck) {
                advancePeerSyncQueue(normalized)
                return@launch
            }
            val current = profile.value.takeIf { it.isRegistered } ?: repository.getProfileOnce()
            val token = current.authToken
            if (token.isBlank()) {
                advancePeerSyncQueue(normalized)
                return@launch
            }
            val friendHasFlag = _friends.value.any {
                it.userId.equals(normalized, ignoreCase = true) && it.pendingMessages > 0
            }
            if (!friendHasFlag && throughSeq <= 0L) {
                advancePeerSyncQueue(normalized)
                return@launch
            }
            val ackRes = runCatching {
                api.ackPendingChat(token, normalized, throughSeq.takeIf { it > 0L })
            }.getOrNull()
            if (ackRes != null) {
                _friends.value = _friends.value.map { f ->
                    if (f.userId.equals(normalized, ignoreCase = true)) {
                        f.copy(
                            pendingMessages = ackRes.pendingCount,
                            pendingSeq = if (ackRes.pendingCount == 0) 0L else f.pendingSeq
                        )
                    } else {
                        f
                    }
                }
                if (ackRes.pendingCount == 0) {
                    localDb.markPeerServerAcked(normalized, maxOf(throughSeq, ackRes.ackedSeq))
                    if (_activeChatPeerId.value == normalized || localDb.getUnreadCount(normalized) == 0) {
                        InviteNotificationHelper.cancelChatNotification(getApplication(), normalized)
                    }
                    advancePeerSyncQueue(normalized)
                } else {
                    // Newer messages arrived on server while syncing — immediately sync again
                    triggerP2pChatSync(token, current.userId, normalized)
                }
            } else {
                advancePeerSyncQueue(normalized)
            }
        }
    }

    internal fun handleSyncAttemptEnded(peerId: String) {
        val norm = peerId.uppercase()
        viewModelScope.launch(Dispatchers.IO) {
            val remainingPending = runCatching { localDb.getPendingOutgoing(norm) }.getOrDefault(emptyList())
            if (remainingPending.isNotEmpty()) {
                val current = profile.value.takeIf { it.isRegistered } ?: repository.getProfileOnce()
                if (current.isApproved) {
                    val maxSeq = remainingPending.maxOf { if (it.seq > 0L) it.seq else it.timestamp }
                    runCatching {
                        api.notifyPendingChat(
                            token = current.authToken,
                            toUserId = norm,
                            count = remainingPending.size,
                            latestSeq = maxSeq.takeIf { it > 0L }
                        )
                    }
                    BackgroundSyncCoordinator.ensurePendingDeliveryService(getApplication())
                }
            }
            advancePeerSyncQueue(norm)
        }
    }

    private suspend fun triggerP2pChatSync(token: String, myUserId: String, peerUserId: String) {
        val norm = peerUserId.uppercase()
        val sync = runCatching { api.requestChatSync(token, norm) }.getOrNull()
        if (sync != null && sync.peerOnline) {
            chatSyncManager.connectForPeer(
                authToken = token,
                myUserId = myUserId,
                peerUserId = norm,
                roomId = sync.roomId
            )
        } else {
            advancePeerSyncQueue(norm)
        }
    }

    private fun handleIncomingChatEntity(entity: ChatMessageEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val isViewingThisChat = _activeChatPeerId.value == entity.peerId.uppercase()
            if (isViewingThisChat) {
                localDb.markPeerRead(entity.peerId)
                InviteNotificationHelper.cancelChatNotification(getApplication(), entity.peerId)
            }
            refreshChatState(entity.peerId)
            if (!isViewingThisChat) {
                val senderName = _friends.value.firstOrNull {
                    it.userId.equals(entity.peerId, ignoreCase = true)
                }?.displayName ?: entity.peerId
                val preview = when (entity.type) {
                    ChatMessageType.TEXT, ChatMessageType.GAME_RESULT -> entity.text
                    ChatMessageType.IMAGE -> "📷 Zdjęcie / Photo"
                    ChatMessageType.VIDEO -> "🎬 Wideo / Video"
                    ChatMessageType.FILE -> "📎 ${entity.fileName ?: "Plik"}"
                }
                InviteNotificationHelper.showChatNotification(
                    context = getApplication(),
                    peerId = entity.peerId,
                    peerName = senderName,
                    previewText = preview
                )
            }
        }
    }

    private fun refreshChatState(peerId: String) {
        val normalized = peerId.uppercase()
        _chatSummaries.value = localDb.getChatSummaries()
        if (_activeChatPeerId.value == normalized) {
            _activeChatMessages.value = localDb.getMessagesForPeer(normalized)
        }
    }

    fun uploadMyAvatar(uri: Uri) {
        val current = profile.value
        if (!current.isRegistered) return
        viewModelScope.launch(Dispatchers.IO) {
            val jpegBytes = compressAvatarToJpeg(uri)
            if (jpegBytes == null) {
                _statusMessage.value = "Nie udało się wczytać zdjęcia / Could not load image"
                return@launch
            }
            val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            runCatching { api.uploadAvatar(current.authToken, b64) }
                .onSuccess { newVersion ->
                    val path = localDb.saveAvatarBytes(current.userId, newVersion, jpegBytes)
                    repository.saveProfile(current.copy(avatarVersion = newVersion))
                    _avatarPaths.value = _avatarPaths.value + (current.userId.uppercase() to path)
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Avatar upload failed"
                }
        }
    }

    private fun loadCachedAvatar(userId: String) {
        if (userId.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            localDb.getCachedAvatar(userId)?.let { (_, path) ->
                _avatarPaths.value = _avatarPaths.value + (userId.uppercase() to path)
            }
        }
    }

    private fun syncAvatarIfNeeded(token: String, userId: String, serverVersion: Int) {
        if (serverVersion <= 0) return
        viewModelScope.launch(Dispatchers.IO) {
            val cached = localDb.getCachedAvatar(userId)
            if (cached != null && cached.first >= serverVersion) {
                _avatarPaths.value = _avatarPaths.value + (userId.uppercase() to cached.second)
                return@launch
            }
            runCatching { api.getUserAvatar(token, userId) }
                .onSuccess { dto ->
                    val b64 = dto.avatarBase64 ?: return@onSuccess
                    val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: return@onSuccess
                    val path = localDb.saveAvatarBytes(userId, dto.avatarVersion, bytes)
                    _avatarPaths.value = _avatarPaths.value + (userId.uppercase() to path)
                }
        }
    }

    fun recordOnlineGameResult(
        game: PlayWithMyGame,
        mode: OnlinePlayMode,
        outcome: OnlineGameOutcome,
        durationSeconds: Long,
        detailCount: Int
    ) {
        val pid = _peerUserId.value.uppercase()
        if (pid.isBlank()) return
        val pname = _peerName.value.ifBlank { pid }
        viewModelScope.launch(Dispatchers.IO) {
            val stat = OnlineGameStatEntity(
                id = UUID.randomUUID().toString(),
                peerId = pid,
                peerName = pname,
                game = game.name,
                mode = mode.name,
                outcome = outcome,
                durationSeconds = durationSeconds,
                detailCount = detailCount,
                timestamp = System.currentTimeMillis()
            )
            localDb.insertGameResult(stat)
            if (_activeChatPeerId.value == pid) {
                _activePeerStats.value = localDb.getPeerStatsSummary(pid)
            }
        }
    }

    fun setActiveBgSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setActiveBgSync(enabled)
            BackgroundSyncCoordinator.applySyncMode(getApplication(), enabled)
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        val cr = getApplication<Application>().contentResolver
        return runCatching {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun compressAvatarToJpeg(uri: Uri): ByteArray? = runCatching {
        val cr = getApplication<Application>().contentResolver
        val raw = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
        val size = minOf(raw.width, raw.height)
        val x = (raw.width - size) / 2
        val y = (raw.height - size) / 2
        val square = Bitmap.createBitmap(raw, x, y, size, size)
        val scaled = Bitmap.createScaledBitmap(square, 256, 256, true)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
        if (scaled !== square) scaled.recycle()
        if (square !== raw) square.recycle()
        raw.recycle()
        out.toByteArray()
    }.getOrNull()

    internal fun handleAccountBlocked() {
        closeUserSocketOnly()
        disconnectP2p()
        viewModelScope.launch {
            repository.updateStatus("BLOCKED")
            _friends.value = emptyList()
            _incomingInvites.value = emptyList()
            _statusMessage.value = "Konto zostało zablokowane przez administratora / Account blocked by admin"
        }
    }

    internal fun handleAccountRemovedOrInvalid() {
        closeUserSocketOnly()
        disconnectP2p()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                localDb.deleteAllPendingOutgoing()
                _chatSummaries.value = localDb.getChatSummaries()
            }
            synchronized(syncQueueLock) { pendingSyncQueue.clear() }
            repository.clearProfile()
            _friends.value = emptyList()
            _incomingInvites.value = emptyList()
            _activeChatPeerId.value = null
            BackgroundSyncCoordinator.setActiveChatPeerId(null)
            _statusMessage.value = "Konto zostało usunięte lub sesja wygasła — zarejestruj się ponownie / Account removed — please register again"
        }
    }

    private fun closeUserSocketOnly() {
        userSocketGen.incrementAndGet()
        userSocketKeepAliveJob?.cancel()
        userSocketReconnectJob?.cancel()
        userSocket?.close(1000, "closed")
        userSocket = null
        userSocketOpen = false
    }

    private fun registerNetworkCallback() {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val current = profile.value
                if (current.isRegistered && current.isApproved) {
                    userSocketReconnectAttempt = 0
                    ensureHealthyUserSocket(current.authToken)
                    refreshAll()
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    private fun startIncomingInvitesExpiryTicker() {
        incomingExpiryJob?.cancel()
        incomingExpiryJob = viewModelScope.launch {
            while (true) {
                delay(1_000L)
                val current = _incomingInvites.value
                if (current.isEmpty()) continue
                val updated = mutableListOf<InviteDto>()
                for (inv in current) {
                    val next = inv.remainingSeconds - 1
                    if (next > 0) {
                        updated.add(inv.copy(remainingSeconds = next))
                    } else {
                        InviteNotificationHelper.cancelInviteNotification(getApplication(), inv.inviteId)
                    }
                }
                if (updated != current) {
                    _incomingInvites.value = updated
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        userSocketGen.incrementAndGet()
        countdownJob?.cancel()
        incomingExpiryJob?.cancel()
        userSocketKeepAliveJob?.cancel()
        userSocketReconnectJob?.cancel()
        networkCallback?.let { cb ->
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            runCatching { cm?.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
        userSocket?.close(1000, "ViewModel cleared")
        userSocket = null
        chatSyncManager.release()
        p2pManager.release()
        BackgroundSyncCoordinator.setViewModelActive(getApplication(), false)
    }

    companion object {
        private const val MAX_CHAT_MEDIA_BYTES = 25L * 1024L * 1024L
    }
}
