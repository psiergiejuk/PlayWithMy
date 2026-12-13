package com.playwithmy.app.online

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.playwithmy.app.ui.PlayWithMyGame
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
import okhttp3.WebSocket
import org.json.JSONObject

enum class OnlinePlayMode {
    VS_FRIEND,
    COOP,
    USERS_VS_CPU
}

data class ActiveOnlineGame(
    val game: PlayWithMyGame,
    val mode: OnlinePlayMode,
    val isHost: Boolean
)

class OnlineViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = OnlineRepository(application.applicationContext)
    private val api = PlayWithMyApi()

    val profile: StateFlow<OnlineProfile> = repository.profileFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = OnlineProfile()
    )

    private val _friends = MutableStateFlow<List<FriendDto>>(emptyList())
    val friends: StateFlow<List<FriendDto>> = _friends.asStateFlow()

    private val _incomingInvites = MutableStateFlow<List<InviteDto>>(emptyList())
    val incomingInvites: StateFlow<List<InviteDto>> = _incomingInvites.asStateFlow()

    private val _outgoingInvite = MutableStateFlow<InviteDto?>(null)
    val outgoingInvite: StateFlow<InviteDto?> = _outgoingInvite.asStateFlow()

    private val _peerName = MutableStateFlow("")
    val peerName: StateFlow<String> = _peerName.asStateFlow()

    private val _isHost = MutableStateFlow(false)
    val isHost: StateFlow<Boolean> = _isHost.asStateFlow()

    private val _activeOnlineGame = MutableStateFlow<ActiveOnlineGame?>(null)
    val activeOnlineGame: StateFlow<ActiveOnlineGame?> = _activeOnlineGame.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _p2pMessages = MutableSharedFlow<JSONObject>(extraBufferCapacity = 32)
    val p2pMessages: SharedFlow<JSONObject> = _p2pMessages.asSharedFlow()

    val p2pManager = WebRtcP2pManager(
        context = application.applicationContext,
        api = api,
        onDataMessage = { json -> handleIncomingP2pJson(json) }
    )

    private var userSocket: WebSocket? = null
    private var countdownJob: Job? = null

    fun ensureConnected() {
        val current = profile.value
        if (!current.isRegistered) return
        viewModelScope.launch {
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
        val current = profile.value
        if (!current.isRegistered) return
        viewModelScope.launch {
            _isBusy.value = true
            _statusMessage.value = null
            runCatching { api.getMe(current.authToken) }
                .onSuccess { fresh ->
                    repository.saveProfile(fresh)
                    if (fresh.isApproved) {
                        openUserSocketIfNeeded(fresh.authToken)
                        runCatching { api.listFriends(fresh.authToken) }
                            .onSuccess { _friends.value = it }
                        runCatching { api.listIncomingInvites(fresh.authToken) }
                            .onSuccess { _incomingInvites.value = it }
                    }
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Connection error"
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
        viewModelScope.launch {
            runCatching { api.removeFriend(token, friendId) }
                .onSuccess {
                    _friends.value = _friends.value.filterNot { it.userId == friendId }
                }
        }
    }

    fun sendInvite(friend: FriendDto) {
        val token = profile.value.authToken
        if (token.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            _statusMessage.value = null
            runCatching { api.sendInvite(token, friend.userId) }
                .onSuccess { invite ->
                    _outgoingInvite.value = invite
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
        val token = profile.value.authToken
        if (token.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            _statusMessage.value = null
            runCatching { api.acceptInvite(token, invite.inviteId) }
                .onSuccess {
                    _incomingInvites.value = _incomingInvites.value.filterNot { it.inviteId == invite.inviteId }
                    _peerName.value = invite.fromDisplayName.ifBlank { invite.fromUserId }
                    _isHost.value = false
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
            _isBusy.value = false
        }
    }

    fun declineInvite(invite: InviteDto) {
        val token = profile.value.authToken
        if (token.isBlank()) return
        viewModelScope.launch {
            runCatching { api.declineInvite(token, invite.inviteId) }
            _incomingInvites.value = _incomingInvites.value.filterNot { it.inviteId == invite.inviteId }
        }
    }

    fun launchOnlineGame(game: PlayWithMyGame, mode: OnlinePlayMode) {
        val msg = JSONObject()
            .put("type", "launch_game")
            .put("game", game.name)
            .put("mode", mode.name)
        p2pManager.sendJson(msg)
        _activeOnlineGame.value = ActiveOnlineGame(game = game, mode = mode, isHost = _isHost.value)
    }

    fun returnToSharedLobby(notifyPeer: Boolean = true) {
        if (notifyPeer) {
            p2pManager.sendJson(JSONObject().put("type", "return_lobby"))
        }
        _activeOnlineGame.value = null
    }

    fun sendP2pMessage(payload: JSONObject): Boolean = p2pManager.sendJson(payload)

    fun disconnectP2p() {
        countdownJob?.cancel()
        _outgoingInvite.value = null
        _activeOnlineGame.value = null
        _peerName.value = ""
        p2pManager.disconnect()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun openUserSocketIfNeeded(token: String) {
        if (userSocket != null) return
        userSocket = api.connectUserSocket(
            token = token,
            onEvent = { event -> handleUserSocketEvent(event, token) },
            onClosed = { userSocket = null }
        )
    }

    private fun handleUserSocketEvent(event: JSONObject, token: String) {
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
            }
            "invite_accepted" -> {
                val inviteId = event.optString("invite_id")
                val byName = event.optString("by_display_name")
                countdownJob?.cancel()
                _outgoingInvite.value = null
                if (byName.isNotBlank()) _peerName.value = byName
                _isHost.value = true
                p2pManager.startSession(
                    authToken = token,
                    inviteId = inviteId,
                    asHost = true
                )
            }
            "invite_declined" -> {
                countdownJob?.cancel()
                _outgoingInvite.value = null
                _statusMessage.value = "Zaproszenie zostało odrzucone / Invite declined"
            }
        }
    }

    private fun handleIncomingP2pJson(json: JSONObject) {
        when (json.optString("type")) {
            "launch_game" -> {
                val game = runCatching { PlayWithMyGame.valueOf(json.getString("game")) }.getOrNull() ?: return
                val mode = runCatching { OnlinePlayMode.valueOf(json.getString("mode")) }.getOrNull() ?: return
                _activeOnlineGame.value = ActiveOnlineGame(game = game, mode = mode, isHost = _isHost.value)
            }
            "return_lobby" -> {
                _activeOnlineGame.value = null
            }
            else -> {
                _p2pMessages.tryEmit(json)
            }
        }
    }

    private fun startOutgoingCountdown(invite: InviteDto) {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            var remaining = invite.remainingSeconds
            while (remaining > 0 && _outgoingInvite.value?.inviteId == invite.inviteId) {
                delay(1_000L)
                remaining--
                _outgoingInvite.value = _outgoingInvite.value?.copy(remainingSeconds = remaining)
            }
            if (_outgoingInvite.value?.inviteId == invite.inviteId) {
                _outgoingInvite.value = null
                _statusMessage.value = "Zaproszenie wygasło (2 min) / Invite expired"
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        countdownJob?.cancel()
        userSocket?.close(1000, "ViewModel cleared")
        userSocket = null
        p2pManager.release()
    }
}
