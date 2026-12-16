package com.playwithmy.app.online

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.playwithmy.app.ui.PlayWithMyGame
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class OnlineMockServerBranchTest {

    private lateinit var server: MockWebServer
    private lateinit var api: PlayWithMyApi

    @Volatile
    private var meStatusCode = 200
    @Volatile
    private var meStatus = "APPROVED"
    @Volatile
    private var addFriendCode = 201
    @Volatile
    private var sendInviteCode = 201
    @Volatile
    private var acceptInviteCode = 200
    @Volatile
    private var registerCode = 201

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val method = request.method.orEmpty()
                return when {
                    path == "/api/register" && method == "POST" -> {
                        if (registerCode != 201) {
                            MockResponse().setResponseCode(registerCode).setBody("""{"detail":"Bad name"}""")
                        } else {
                            MockResponse().setResponseCode(201).setBody(
                                """{"user_id":"ME1234","display_name":"Ania","auth_token":"tok-abc","status":"PENDING"}"""
                            )
                        }
                    }
                    path == "/api/me" && method == "GET" -> {
                        if (meStatusCode != 200) {
                            MockResponse().setResponseCode(meStatusCode).setBody("""{"detail":"Err"}""")
                        } else {
                            MockResponse().setResponseCode(200).setBody(
                                """{"user_id":"ME1234","display_name":"Ania","status":"$meStatus","avatar_version":1}"""
                            )
                        }
                    }
                    path == "/api/friends" && method == "GET" -> {
                        MockResponse().setResponseCode(200).setBody(
                            """[{"user_id":"FR0001","display_name":"Kasia","online":true,"avatar_version":1,"pending_messages":1}]"""
                        )
                    }
                    path == "/api/friends" && method == "POST" -> {
                        if (addFriendCode != 201) {
                            MockResponse().setResponseCode(addFriendCode).setBody("""{"detail":"Not found"}""")
                        } else {
                            MockResponse().setResponseCode(201).setBody(
                                """{"user_id":"FR0002","display_name":"Tomek","online":false,"avatar_version":0,"pending_messages":0}"""
                            )
                        }
                    }
                    path.startsWith("/api/friends/") && method == "DELETE" -> {
                        MockResponse().setResponseCode(200).setBody("""{"status":"removed"}""")
                    }
                    path == "/api/invites/incoming" && method == "GET" -> {
                        MockResponse().setResponseCode(200).setBody(
                            """[{"invite_id":"inv-99","from_user_id":"FR0001","from_display_name":"Kasia","to_user_id":"ME1234","status":"PENDING","remaining_seconds":90}]"""
                        )
                    }
                    path == "/api/invites" && method == "POST" -> {
                        if (sendInviteCode != 201) {
                            MockResponse().setResponseCode(sendInviteCode).setBody("""{"detail":"Not a friend"}""")
                        } else {
                            MockResponse().setResponseCode(201).setBody(
                                """{"invite_id":"inv-out-1","from_user_id":"ME1234","from_display_name":"Ania","to_user_id":"FR0001","status":"PENDING","remaining_seconds":120}"""
                            )
                        }
                    }
                    path.endsWith("/accept") && method == "POST" -> {
                        if (acceptInviteCode != 200) {
                            MockResponse().setResponseCode(acceptInviteCode).setBody("""{"detail":"Expired"}""")
                        } else {
                            MockResponse().setResponseCode(200).setBody(
                                """{"invite_id":"inv-99","from_user_id":"FR0001","from_display_name":"Kasia","to_user_id":"ME1234","status":"ACCEPTED","remaining_seconds":60}"""
                            )
                        }
                    }
                    path.endsWith("/decline") && method == "POST" -> {
                        MockResponse().setResponseCode(200).setBody(
                            """{"invite_id":"inv-99","from_user_id":"FR0001","from_display_name":"Kasia","to_user_id":"ME1234","status":"DECLINED","remaining_seconds":0}"""
                        )
                    }
                    path == "/api/chat/pending" && method == "GET" -> {
                        MockResponse().setResponseCode(200).setBody(
                            """[{"from_user_id":"FR0001","from_display_name":"Kasia","pending_count":2,"online":true}]"""
                        )
                    }
                    path == "/api/chat/notify" && method == "POST" -> {
                        MockResponse().setResponseCode(200).setBody("""{"status":"flagged","pending_count":1}""")
                    }
                    path == "/api/chat/ack" && method == "POST" -> {
                        MockResponse().setResponseCode(200).setBody("""{"status":"cleared"}""")
                    }
                    path == "/api/chat/sync-request" && method == "POST" -> {
                        MockResponse().setResponseCode(200).setBody("""{"room_id":"chat:FR0001:ME1234","peer_online":true}""")
                    }
                    path.endsWith("/avatar") && method == "GET" -> {
                        MockResponse().setResponseCode(200).setBody("""{"user_id":"FR0001","avatar_version":1,"avatar_b64":null}""")
                    }
                    path == "/api/me/avatar" && method == "PUT" -> {
                        MockResponse().setResponseCode(200).setBody("""{"avatar_version":2}""")
                    }
                    path == "/api/me/fcm" && method == "PUT" -> {
                        MockResponse().setResponseCode(200).setBody("""{"status":"updated"}""")
                    }
                    else -> MockResponse().setResponseCode(404).setBody("""{"detail":"Not found"}""")
                }
            }
        }
        server.start()
        val baseUrl = server.url("/").toString().trimEnd('/')
        api = PlayWithMyApi(baseUrl = baseUrl)
        BackgroundSyncCoordinator.apiFactory = { api }
    }

    @After
    fun tearDown() {
        BackgroundSyncCoordinator.apiFactory = { PlayWithMyApi() }
        server.shutdown()
    }

    private suspend fun drainMain(times: Int = 25) {
        repeat(times) {
            shadowOf(Looper.getMainLooper()).idle()
            delay(20L)
        }
    }

    @Test
    fun onlineViewModelFullLifecycleAndErrorBranchesWithMockServer() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = OnlineViewModel(app)
        vm.api = api

        // Register server error + double-tap busy guard
        registerCode = 400
        vm.register("Ania")
        vm.register("Ania") // busy guard
        drainMain(15)
        assertNotNull(vm.statusMessage.value)

        // Register success -> PENDING -> refreshAll -> APPROVED
        registerCode = 201
        meStatus = "APPROVED"
        meStatusCode = 200
        vm.register("Ania")
        drainMain(20)
        assertEquals("ME1234", vm.profile.value.userId)

        vm.refreshAll()
        drainMain(25)
        assertEquals("APPROVED", vm.profile.value.status)
        assertTrue(vm.friends.value.isNotEmpty())
        assertTrue(vm.incomingInvites.value.isNotEmpty())

        // Add friend error + success + blank guard
        vm.addFriend("  ")
        addFriendCode = 404
        vm.addFriend("NOPE99")
        drainMain(15)
        addFriendCode = 201
        vm.addFriend("FR0002")
        drainMain(20)

        // Send invite error + success + double-tap guard
        val friend = FriendDto("FR0001", "Kasia", online = true, avatarVersion = 1, pendingMessages = 0)
        sendInviteCode = 403
        vm.sendInvite(friend)
        drainMain(15)
        sendInviteCode = 201
        vm.sendInvite(friend)
        vm.sendInvite(friend) // double-tap guard
        drainMain(20)

        // Decline invite & accept invite error
        val inv = InviteDto("inv-99", "FR0001", "Kasia", "ME1234", "PENDING", 90)
        vm.declineInvite(inv)
        drainMain(15)
        acceptInviteCode = 410
        vm.acceptInvite(inv)
        drainMain(15)

        // Open chat, send blank & valid text, close chat
        vm.openChat("FR0001")
        vm.sendChatText("FR0001", "   ")
        vm.sendChatText("FR0001", "Cześć Kasia!")
        drainMain(15)
        assertTrue(LocalOnlineDb.getInstance(app).getMessagesForPeer("FR0001").isNotEmpty())
        vm.closeChat()

        // Record game result & toggle active bg sync
        vm.recordOnlineGameResult(PlayWithMyGame.TICTACTOE, OnlinePlayMode.VS_FRIEND, OnlineGameOutcome.WIN, 45L, 5)
        vm.setActiveBgSyncEnabled(true)
        vm.setActiveBgSyncEnabled(false)
        drainMain(10)

        // Incoming P2P JSON branches: launch_game (valid & invalid), return_lobby, bye
        vm.handleIncomingP2pJson(
            JSONObject()
                .put("type", "launch_game")
                .put("game", PlayWithMyGame.BATTLESHIP.name)
                .put("mode", OnlinePlayMode.VS_FRIEND.name)
                .put("difficulty", OnlineDifficulty.HARD.name)
        )
        assertEquals(PlayWithMyGame.BATTLESHIP, vm.activeOnlineGame.value?.game)
        vm.handleIncomingP2pJson(JSONObject().put("type", "launch_game").put("game", "INVALID_GAME"))
        vm.handleIncomingP2pJson(JSONObject().put("type", "return_lobby"))
        assertNull(vm.activeOnlineGame.value)
        vm.handleIncomingP2pJson(JSONObject().put("type", "bye"))
        assertNotNull(vm.statusMessage.value)

        // Remove friend cleans pending outgoing
        vm.removeFriend("FR0001")
        drainMain(15)

        // HTTP 403 on refreshAll -> handleAccountBlocked
        meStatusCode = 403
        vm.refreshAll()
        drainMain(20)
        assertTrue(vm.statusMessage.value?.contains("zablokowane", ignoreCase = true) == true)

        // HTTP 401 on refreshAll -> handleAccountRemovedOrInvalid
        meStatusCode = 401
        vm.refreshAll()
        drainMain(20)
        assertTrue(vm.statusMessage.value?.contains("usunięte", ignoreCase = true) == true)
    }

    @Test
    fun backgroundSyncCoordinatorAndApiCoverBranchesInPlAndEn() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = OnlineRepository(ctx)
        repo.saveProfile(OnlineProfile(userId = "ME1234", displayName = "Ania", authToken = "tok-abc", status = "APPROVED"))

        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale("pl", "PL"))
            BackgroundSyncCoordinator.pollOnce(ctx)
            Locale.setDefault(Locale.ENGLISH)
            BackgroundSyncCoordinator.pollOnce(ctx)
        } finally {
            Locale.setDefault(prevLocale)
        }

        // Queue change with 0 pending vs >0 pending + applySyncMode
        val db = LocalOnlineDb.getInstance(ctx)
        db.deletePendingOutgoingForPeer("FR0001")
        BackgroundSyncCoordinator.onPendingQueueChanged(ctx)
        BackgroundSyncCoordinator.applySyncMode(ctx, true)
        BackgroundSyncCoordinator.applySyncMode(ctx, false)

        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "bg-p1",
                peerId = "FR0001",
                direction = ChatDirection.OUT,
                type = ChatMessageType.TEXT,
                text = "Pending bg",
                timestamp = 999L,
                status = ChatDeliveryStatus.PENDING,
                isRead = true
            )
        )
        BackgroundSyncCoordinator.onPendingQueueChanged(ctx)
        BackgroundSyncCoordinator.setViewModelActive(ctx, false)
        db.deletePendingOutgoingForPeer("FR0001")

        // Exercise remaining PlayWithMyApi methods
        assertEquals(2, api.uploadAvatar("tok-abc", "Zm9v"))
        assertNotNull(api.getUserAvatar("tok-abc", "FR0001"))
        api.notifyPendingChat("tok-abc", "FR0001", 1)
        api.ackPendingChat("tok-abc", "FR0001")
        assertTrue(api.requestChatSync("tok-abc", "FR0001").peerOnline)
        api.removeFriend("tok-abc", "FR0001")
        assertEquals("DECLINED", api.declineInvite("tok-abc", "inv-99").status)
    }
}
