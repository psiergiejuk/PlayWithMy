package com.playwithmy.app.online

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class FriendDto(
    val userId: String,
    val displayName: String,
    val online: Boolean,
    val avatarVersion: Int = 0,
    val pendingMessages: Int = 0,
    val pendingSeq: Long = 0L
)

data class AvatarDto(
    val userId: String,
    val avatarVersion: Int,
    val avatarBase64: String?
)

data class ChatPendingDto(
    val fromUserId: String,
    val fromDisplayName: String,
    val pendingCount: Int,
    val online: Boolean,
    val latestSeq: Long = 0L
)

data class ChatAckResult(
    val status: String = "cleared",
    val pendingCount: Int = 0,
    val ackedSeq: Long = 0L
)

data class ChatSyncDto(
    val roomId: String,
    val peerOnline: Boolean
)

data class InviteDto(
    val inviteId: String,
    val fromUserId: String,
    val fromDisplayName: String,
    val toUserId: String,
    val status: String,
    val remainingSeconds: Int
)

class ApiException(val code: Int, override val message: String) : Exception(message)

class PlayWithMyApi(
    private val baseUrl: String = DEFAULT_BASE_URL
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val wsBaseUrl: String
        get() = baseUrl.replace("https://", "wss://").replace("http://", "ws://")

    suspend fun register(displayName: String): OnlineProfile = withContext(Dispatchers.IO) {
        val body = JSONObject().put("display_name", displayName).toString()
        val req = Request.Builder()
            .url("$baseUrl/api/register")
            .post(body.toRequestBody(jsonMediaType))
            .build()
        val json = executeJsonObject(req)
        OnlineProfile(
            userId = json.getString("user_id"),
            displayName = json.getString("display_name"),
            authToken = json.getString("auth_token"),
            status = json.getString("status")
        )
    }

    suspend fun getMe(token: String): OnlineProfile = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/me")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        val json = executeJsonObject(req)
        OnlineProfile(
            userId = json.getString("user_id"),
            displayName = json.getString("display_name"),
            authToken = token,
            status = json.getString("status"),
            avatarVersion = json.optInt("avatar_version", 0)
        )
    }

    suspend fun uploadAvatar(token: String, avatarBase64: String): Int = withContext(Dispatchers.IO) {
        val body = JSONObject().put("avatar_b64", avatarBase64).toString()
        val req = Request.Builder()
            .url("$baseUrl/api/me/avatar")
            .header("Authorization", "Bearer $token")
            .put(body.toRequestBody(jsonMediaType))
            .build()
        executeJsonObject(req).optInt("avatar_version", 0)
    }

    suspend fun getUserAvatar(token: String, userId: String): AvatarDto = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/users/${userId.trim().uppercase()}/avatar")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        val json = executeJsonObject(req)
        AvatarDto(
            userId = json.getString("user_id"),
            avatarVersion = json.optInt("avatar_version", 0),
            avatarBase64 = if (json.isNull("avatar_b64")) null else json.optString("avatar_b64").takeIf { it.isNotBlank() }
        )
    }

    suspend fun notifyPendingChat(
        token: String,
        toUserId: String,
        count: Int = 1,
        latestSeq: Long? = null
    ) = withContext(Dispatchers.IO) {
        val jsonBody = JSONObject()
            .put("to_user_id", toUserId.trim().uppercase())
            .put("count", count.coerceAtLeast(1))
        if (latestSeq != null && latestSeq > 0L) {
            jsonBody.put("latest_seq", latestSeq)
        }
        val req = Request.Builder()
            .url("$baseUrl/api/chat/notify")
            .header("Authorization", "Bearer $token")
            .post(jsonBody.toString().toRequestBody(jsonMediaType))
            .build()
        executeJsonObject(req)
        Unit
    }

    suspend fun listPendingChats(token: String): List<ChatPendingDto> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/chat/pending")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        val arr = executeJsonArray(req)
        List(arr.length()) { i ->
            val obj = arr.getJSONObject(i)
            ChatPendingDto(
                fromUserId = obj.getString("from_user_id"),
                fromDisplayName = obj.optString("from_display_name", ""),
                pendingCount = obj.optInt("pending_count", 1),
                online = obj.optBoolean("online", false),
                latestSeq = obj.optLong("latest_seq", 0L)
            )
        }
    }

    suspend fun ackPendingChat(
        token: String,
        fromUserId: String,
        throughSeq: Long? = null
    ): ChatAckResult = withContext(Dispatchers.IO) {
        val jsonBody = JSONObject().put("from_user_id", fromUserId.trim().uppercase())
        if (throughSeq != null && throughSeq > 0L) {
            jsonBody.put("through_seq", throughSeq)
        }
        val req = Request.Builder()
            .url("$baseUrl/api/chat/ack")
            .header("Authorization", "Bearer $token")
            .post(jsonBody.toString().toRequestBody(jsonMediaType))
            .build()
        val obj = executeJsonObject(req)
        ChatAckResult(
            status = obj.optString("status", "cleared"),
            pendingCount = obj.optInt("pending_count", 0),
            ackedSeq = obj.optLong("acked_seq", 0L)
        )
    }

    suspend fun requestChatSync(token: String, peerUserId: String): ChatSyncDto = withContext(Dispatchers.IO) {
        val body = JSONObject().put("peer_user_id", peerUserId.trim().uppercase()).toString()
        val req = Request.Builder()
            .url("$baseUrl/api/chat/sync-request")
            .header("Authorization", "Bearer $token")
            .post(body.toRequestBody(jsonMediaType))
            .build()
        val obj = executeJsonObject(req)
        ChatSyncDto(
            roomId = obj.getString("room_id"),
            peerOnline = obj.optBoolean("peer_online", false)
        )
    }

    suspend fun listFriends(token: String): List<FriendDto> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/friends")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        val arr = executeJsonArray(req)
        List(arr.length()) { i ->
            val obj = arr.getJSONObject(i)
            FriendDto(
                userId = obj.getString("user_id"),
                displayName = obj.getString("display_name"),
                online = obj.optBoolean("online", false),
                avatarVersion = obj.optInt("avatar_version", 0),
                pendingMessages = obj.optInt("pending_messages", 0),
                pendingSeq = obj.optLong("pending_seq", 0L)
            )
        }
    }

    suspend fun addFriend(token: String, friendId: String): FriendDto = withContext(Dispatchers.IO) {
        val body = JSONObject().put("friend_id", friendId.trim().uppercase()).toString()
        val req = Request.Builder()
            .url("$baseUrl/api/friends")
            .header("Authorization", "Bearer $token")
            .post(body.toRequestBody(jsonMediaType))
            .build()
        val obj = executeJsonObject(req)
        FriendDto(
            userId = obj.getString("user_id"),
            displayName = obj.getString("display_name"),
            online = obj.optBoolean("online", false),
            avatarVersion = obj.optInt("avatar_version", 0),
            pendingMessages = obj.optInt("pending_messages", 0),
            pendingSeq = obj.optLong("pending_seq", 0L)
        )
    }

    suspend fun removeFriend(token: String, friendId: String) = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/friends/${friendId.trim().uppercase()}")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        executeJsonObject(req)
        Unit
    }

    suspend fun sendInvite(token: String, toUserId: String): InviteDto = withContext(Dispatchers.IO) {
        val body = JSONObject().put("to_user_id", toUserId.trim().uppercase()).toString()
        val req = Request.Builder()
            .url("$baseUrl/api/invites")
            .header("Authorization", "Bearer $token")
            .post(body.toRequestBody(jsonMediaType))
            .build()
        parseInvite(executeJsonObject(req))
    }

    suspend fun listIncomingInvites(token: String): List<InviteDto> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/invites/incoming")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        val arr = executeJsonArray(req)
        List(arr.length()) { i -> parseInvite(arr.getJSONObject(i)) }
    }

    suspend fun acceptInvite(token: String, inviteId: String): InviteDto = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/invites/$inviteId/accept")
            .header("Authorization", "Bearer $token")
            .post("{}".toRequestBody(jsonMediaType))
            .build()
        parseInvite(executeJsonObject(req))
    }

    suspend fun declineInvite(token: String, inviteId: String): InviteDto = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/invites/$inviteId/decline")
            .header("Authorization", "Bearer $token")
            .post("{}".toRequestBody(jsonMediaType))
            .build()
        parseInvite(executeJsonObject(req))
    }

    fun connectUserSocket(
        token: String,
        onEvent: (JSONObject) -> Unit,
        onClosed: () -> Unit = {}
    ): WebSocket {
        val req = Request.Builder()
            .url("$wsBaseUrl/ws/user")
            .header("Authorization", "Bearer $token")
            .build()
        return client.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (text == "pong") return
                    runCatching { JSONObject(text) }.getOrNull()?.let(onEvent)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    onClosed()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    onClosed()
                }
            }
        )
    }

    fun connectSignalSocket(
        token: String,
        inviteId: String,
        onSignal: (JSONObject) -> Unit,
        onOpen: () -> Unit = {},
        onClosed: () -> Unit = {}
    ): WebSocket = connectRawSignalSocket("$wsBaseUrl/ws/signal/$inviteId", token, onSignal, onOpen, onClosed)

    fun connectChatSignalSocket(
        token: String,
        roomId: String,
        onSignal: (JSONObject) -> Unit,
        onOpen: () -> Unit = {},
        onClosed: () -> Unit = {}
    ): WebSocket = connectRawSignalSocket("$wsBaseUrl/ws/chat-signal/$roomId", token, onSignal, onOpen, onClosed)

    private fun connectRawSignalSocket(
        url: String,
        token: String,
        onSignal: (JSONObject) -> Unit,
        onOpen: () -> Unit = {},
        onClosed: () -> Unit = {}
    ): WebSocket {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .build()
        return client.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    onOpen()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    runCatching { JSONObject(text) }.getOrNull()?.let(onSignal)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    onClosed()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    onClosed()
                }
            }
        )
    }

    private fun parseInvite(obj: JSONObject) = InviteDto(
        inviteId = obj.getString("invite_id"),
        fromUserId = obj.getString("from_user_id"),
        fromDisplayName = obj.optString("from_display_name", ""),
        toUserId = obj.getString("to_user_id"),
        status = obj.getString("status"),
        remainingSeconds = obj.optInt("remaining_seconds", 0)
    )

    private fun executeJsonObject(request: Request): JSONObject {
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val detail = runCatching { JSONObject(raw).optString("detail", raw) }.getOrDefault(raw)
                throw ApiException(resp.code, detail.ifBlank { "HTTP ${resp.code}" })
            }
            return JSONObject(raw)
        }
    }

    private fun executeJsonArray(request: Request): JSONArray {
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val detail = runCatching { JSONObject(raw).optString("detail", raw) }.getOrDefault(raw)
                throw ApiException(resp.code, detail.ifBlank { "HTTP ${resp.code}" })
            }
            return JSONArray(raw)
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://playwithmy.alwaysdata.net"
    }
}
