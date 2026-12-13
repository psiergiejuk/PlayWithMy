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
    val online: Boolean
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
            status = json.getString("status")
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
                online = obj.optBoolean("online", false)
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
            online = obj.optBoolean("online", false)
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
            .url("$wsBaseUrl/ws/user?token=$token")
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
    ): WebSocket {
        val req = Request.Builder()
            .url("$wsBaseUrl/ws/signal/$inviteId?token=$token")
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
