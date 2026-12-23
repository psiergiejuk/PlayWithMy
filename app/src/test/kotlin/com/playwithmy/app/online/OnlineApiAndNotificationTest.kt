package com.playwithmy.app.online

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class OnlineApiAndNotificationTest {

    private lateinit var server: MockWebServer
    private lateinit var api: PlayWithMyApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = PlayWithMyApi(baseUrl = server.url("").toString().trimEnd('/'))
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun getMeAndListFriendsParseAvatarVersionAndPendingMessages() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"user_id":"ABC234","display_name":"Antek","status":"APPROVED","avatar_version":3}""")
        )
        val me = api.getMe("tok-123")
        assertEquals("ABC234", me.userId)
        assertEquals(3, me.avatarVersion)
        assertTrue(me.isRegistered)
        assertTrue(me.isApproved)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """[{"user_id":"XYZ789","display_name":"Babcia","online":true,"avatar_version":2,"pending_messages":4}]"""
                )
        )
        val friends = api.listFriends("tok-123")
        assertEquals(1, friends.size)
        assertEquals("XYZ789", friends[0].userId)
        assertTrue(friends[0].online)
        assertEquals(2, friends[0].avatarVersion)
        assertEquals(4, friends[0].pendingMessages)
    }

    @Test
    fun avatarUploadAndFetchWorkCorrectly() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"avatar_version":5}"""))
        val version = api.uploadAvatar("tok-123", "ZmFrZQ==")
        assertEquals(5, version)
        val putReq = server.takeRequest()
        assertEquals("PUT", putReq.method)
        assertEquals("/api/me/avatar", putReq.path)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"user_id":"XYZ789","avatar_version":5,"avatar_b64":"ZmFrZQ=="}""")
        )
        val dto = api.getUserAvatar("tok-123", "xyz789")
        assertEquals(5, dto.avatarVersion)
        assertEquals("ZmFrZQ==", dto.avatarBase64)
    }

    @Test
    fun chatNotifyPendingAckAndSyncRequestEndpoints(): Unit = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"flagged","pending_count":2}"""))
        api.notifyPendingChat("tok", "xyz789", 2)
        assertEquals("/api/chat/notify", server.takeRequest().path)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""[{"from_user_id":"XYZ789","from_display_name":"Babcia","pending_count":2,"online":true}]""")
        )
        val pending = api.listPendingChats("tok")
        assertEquals(1, pending.size)
        assertEquals("XYZ789", pending[0].fromUserId)
        assertEquals(2, pending[0].pendingCount)
        assertTrue(pending[0].online)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"room_id":"chat:ABC234:XYZ789","peer_online":true}""")
        )
        val sync = api.requestChatSync("tok", "xyz789")
        assertEquals("chat:ABC234:XYZ789", sync.roomId)
        assertTrue(sync.peerOnline)

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"cleared"}"""))
        val ack = api.ackPendingChat("tok", "xyz789")
        assertEquals("cleared", ack.status)
    }

    @Test
    fun apiErrorThrowsApiExceptionWithHttpCodeAndDetail() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"detail":"Account blocked"}"""))
        var caught: ApiException? = null
        try {
            api.getMe("bad-tok")
        } catch (e: ApiException) {
            caught = e
        }
        assertNotNull(caught)
        assertEquals(403, caught!!.code)
        assertEquals("Account blocked", caught.message)
    }

    @Test
    fun onlineProfileStateFlags() {
        val empty = OnlineProfile()
        assertFalse(empty.isRegistered)
        assertFalse(empty.isApproved)

        val pending = OnlineProfile(userId = "A1B2C3", displayName = "Jan", authToken = "tok", status = "PENDING")
        assertTrue(pending.isRegistered)
        assertFalse(pending.isApproved)

        val approved = pending.copy(status = "APPROVED")
        assertTrue(approved.isRegistered)
        assertTrue(approved.isApproved)
    }

    @Test
    fun inviteNotificationHelperCreatesNotificationChannels() {
        val context: Context = ApplicationProvider.getApplicationContext()
        InviteNotificationHelper.ensureChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertNotNull(manager.getNotificationChannel(InviteNotificationHelper.CHANNEL_ID))
        assertNotNull(manager.getNotificationChannel(InviteNotificationHelper.BG_SERVICE_CHANNEL_ID))
    }

    @Test
    fun registerAddRemoveFriendAndFullInviteApiFlow() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody("""{"user_id":"NEW123","display_name":"Zosia","auth_token":"tok-new","status":"PENDING"}""")
        )
        val reg = api.register("Zosia")
        assertEquals("NEW123", reg.userId)
        assertEquals("tok-new", reg.authToken)
        assertEquals("PENDING", reg.status)

        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody("""{"user_id":"FRD999","display_name":"Dziadek","online":false,"avatar_version":1,"pending_messages":0}""")
        )
        val added = api.addFriend("tok-new", "frd999")
        assertEquals("FRD999", added.userId)
        assertEquals("Dziadek", added.displayName)

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"removed"}"""))
        api.removeFriend("tok-new", "frd999")
        assertEquals("DELETE", server.takeRequest().method.also { /* register */ }.let {
            server.takeRequest() // addFriend
            server.takeRequest().method // removeFriend
        })

        val invJson = """{"invite_id":"inv-1","from_user_id":"NEW123","from_display_name":"Zosia","to_user_id":"FRD999","status":"PENDING","remaining_seconds":119}"""
        server.enqueue(MockResponse().setResponseCode(201).setBody(invJson))
        val sent = api.sendInvite("tok-new", "FRD999")
        assertEquals("inv-1", sent.inviteId)
        assertEquals(119, sent.remainingSeconds)

        server.enqueue(MockResponse().setResponseCode(200).setBody("[$invJson]"))
        val incoming = api.listIncomingInvites("tok-frd")
        assertEquals(1, incoming.size)
        assertEquals("Zosia", incoming[0].fromDisplayName)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(invJson.replace("PENDING", "ACCEPTED"))
        )
        val accepted = api.acceptInvite("tok-frd", "inv-1")
        assertEquals("ACCEPTED", accepted.status)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(invJson.replace("PENDING", "DECLINED"))
        )
        val declined = api.declineInvite("tok-frd", "inv-1")
        assertEquals("DECLINED", declined.status)
    }

    @Test
    fun apiArrayErrorThrowsApiException() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"detail":"Invalid token"}"""))
        var caught: ApiException? = null
        try {
            api.listFriends("bad")
        } catch (e: ApiException) {
            caught = e
        }
        assertNotNull(caught)
        assertEquals(401, caught!!.code)
        assertEquals("Invalid token", caught.message)
    }

    @Test
    @Config(sdk = [31])
    fun inviteAndChatNotificationsPostAndCancelCleanly() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowMgr = Shadows.shadowOf(manager)

        val invite = InviteDto(
            inviteId = "inv-42",
            fromUserId = "MAMA01",
            fromDisplayName = "Mama",
            toUserId = "ANTEK1",
            status = "PENDING",
            remainingSeconds = 120
        )
        InviteNotificationHelper.showInviteNotification(context, invite)
        assertEquals(1, shadowMgr.size())

        InviteNotificationHelper.cancelInviteNotification(context, "inv-42")
        assertEquals(0, shadowMgr.size())

        InviteNotificationHelper.showChatNotification(context, "MAMA01", "Mama", "Hej, gramy?")
        assertEquals(1, shadowMgr.size())

        InviteNotificationHelper.cancelChatNotification(context, "MAMA01")
        assertEquals(0, shadowMgr.size())
    }
}
