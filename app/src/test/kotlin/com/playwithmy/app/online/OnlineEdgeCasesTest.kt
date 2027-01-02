package com.playwithmy.app.online

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import android.util.Base64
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class OnlineEdgeCasesTest {

    @Test
    fun p2pChatFileTransferChunkedSanitizesFilenameAndSavesContent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = LocalOnlineDb.getInstance(context)
        val received = mutableListOf<ChatMessageEntity>()

        val mgr = P2pChatSyncManager(
            context = context,
            api = PlayWithMyApi(),
            db = db,
            onIncomingMessage = { received.add(it) },
            onMessageDelivered = { _, _ -> },
            onPeerSyncDone = {}
        )

        val part1 = "Hello P2P ".toByteArray(StandardCharsets.UTF_8)
        val part2 = "zażółć gęślą jaźń!".toByteArray(StandardCharsets.UTF_8)

        mgr.handleIncomingPacket(
            "PEERF",
            JSONObject()
                .put("type", "chat_file_start")
                .put("id", "file-1")
                .put("msgType", "FILE")
                .put("text", "Załącznik")
                .put("fileName", "../evil path/test.txt")
                .put("mimeType", "text/plain")
                .put("fileSize", (part1.size + part2.size).toLong())
                .put("ts", 5000L)
        )
        mgr.handleIncomingPacket(
            "PEERF",
            JSONObject()
                .put("type", "chat_file_chunk")
                .put("id", "file-1")
                .put("seq", 0)
                .put("data", Base64.encodeToString(part1, Base64.NO_WRAP))
        )
        mgr.handleIncomingPacket(
            "PEERF",
            JSONObject()
                .put("type", "chat_file_chunk")
                .put("id", "file-1")
                .put("seq", 1)
                .put("data", Base64.encodeToString(part2, Base64.NO_WRAP))
        )
        mgr.handleIncomingPacket(
            "PEERF",
            JSONObject().put("type", "chat_file_end").put("id", "file-1")
        )

        assertEquals(1, received.size)
        val saved = received.first()
        assertNotNull(saved.localPath)
        val savedFile = File(saved.localPath!!)
        assertTrue(savedFile.exists())
        // Path traversal characters must be sanitized in actual file name on disk
        assertFalse(savedFile.name.contains("/"))
        assertFalse(savedFile.name.contains(" "))
        assertEquals("Hello P2P zażółć gęślą jaźń!", savedFile.readText(StandardCharsets.UTF_8))
    }

    @Test
    fun p2pChatMalformedBase64OrphanChunksBlankIdsAndUnknownTypesDoNotCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = LocalOnlineDb.getInstance(context)
        val received = mutableListOf<ChatMessageEntity>()
        val delivered = mutableListOf<String>()

        val mgr = P2pChatSyncManager(
            context = context,
            api = PlayWithMyApi(),
            db = db,
            onIncomingMessage = { received.add(it) },
            onMessageDelivered = { _, id -> delivered.add(id) },
            onPeerSyncDone = {}
        )

        // Blank IDs must be silently ignored
        mgr.handleIncomingPacket("PEERX", JSONObject().put("type", "chat_msg").put("id", ""))
        mgr.handleIncomingPacket("PEERX", JSONObject().put("type", "chat_file_start").put("id", ""))
        mgr.handleIncomingPacket("PEERX", JSONObject().put("type", "chat_ack").put("id", ""))

        // Orphan chunk and end without start must be ignored
        mgr.handleIncomingPacket("PEERX", JSONObject().put("type", "chat_file_chunk").put("id", "ghost").put("data", "AA=="))
        mgr.handleIncomingPacket("PEERX", JSONObject().put("type", "chat_file_end").put("id", "ghost"))

        // Unknown packet type ignored
        mgr.handleIncomingPacket("PEERX", JSONObject().put("type", "totally_unknown_event"))

        // Unknown msgType falls back to TEXT
        mgr.handleIncomingPacket(
            "PEERX",
            JSONObject()
                .put("type", "chat_msg")
                .put("id", "fallback-1")
                .put("msgType", "FUTURE_TYPE")
                .put("text", "Fallback text")
        )
        assertEquals(1, received.size)
        assertEquals(ChatMessageType.TEXT, received.first().type)

        // Malformed Base64 inside an active file transfer must NOT throw
        mgr.handleIncomingPacket(
            "PEERX",
            JSONObject()
                .put("type", "chat_file_start")
                .put("id", "bad-b64")
                .put("msgType", "UNKNOWN_MEDIA")
                .put("fileName", "corrupt.bin")
        )
        mgr.handleIncomingPacket(
            "PEERX",
            JSONObject()
                .put("type", "chat_file_chunk")
                .put("id", "bad-b64")
                .put("data", "!!!NOT_VALID_BASE64!!!")
        )
        mgr.handleIncomingPacket(
            "PEERX",
            JSONObject()
                .put("type", "chat_file_chunk")
                .put("id", "bad-b64")
                .put("data", "")
        )
        mgr.handleIncomingPacket("PEERX", JSONObject().put("type", "chat_file_end").put("id", "bad-b64"))

        assertEquals(2, received.size)
        assertEquals(ChatMessageType.FILE, received.last().type)
        assertTrue(delivered.isEmpty())
    }

    @Test
    fun p2pChatInterruptedFileTransferCleansUpOnDisconnect() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = LocalOnlineDb.getInstance(context)
        val received = mutableListOf<ChatMessageEntity>()

        val mgr = P2pChatSyncManager(
            context = context,
            api = PlayWithMyApi(),
            db = db,
            onIncomingMessage = { received.add(it) },
            onMessageDelivered = { _, _ -> },
            onPeerSyncDone = {}
        )

        mgr.handleIncomingPacket(
            "PEERI",
            JSONObject()
                .put("type", "chat_file_start")
                .put("id", "interrupted-1")
                .put("fileName", "half.bin")
        )
        mgr.handleIncomingPacket(
            "PEERI",
            JSONObject()
                .put("type", "chat_file_chunk")
                .put("id", "interrupted-1")
                .put("data", Base64.encodeToString(byteArrayOf(1, 2, 3), Base64.NO_WRAP))
        )

        // Connection drops before chat_file_end
        mgr.disconnect()

        // Late chat_file_end after disconnect must be ignored
        mgr.handleIncomingPacket("PEERI", JSONObject().put("type", "chat_file_end").put("id", "interrupted-1"))
        assertTrue(received.isEmpty())
        assertTrue(db.getMessagesForPeer("PEERI").isEmpty())
    }

    @Test
    fun p2pChatDuplicateMessageIdIsIdempotentInDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = LocalOnlineDb.getInstance(context)
        val mgr = P2pChatSyncManager(
            context = context,
            api = PlayWithMyApi(),
            db = db,
            onIncomingMessage = {},
            onMessageDelivered = { _, _ -> },
            onPeerSyncDone = {}
        )

        val packet = JSONObject()
            .put("type", "chat_msg")
            .put("id", "dup-msg-1")
            .put("msgType", "TEXT")
            .put("text", "Hej!")
            .put("ts", 777L)

        mgr.handleIncomingPacket("PEERD", packet)
        mgr.handleIncomingPacket("PEERD", packet)

        assertEquals(1, db.getMessagesForPeer("PEERD").size)
    }

    @Test
    fun onlineViewModelHandlesInviteEventsBlockedAndRemovedAccountCleanly() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = OnlineViewModel(app)

        // 1. Incoming invite added & deduplicated
        val inviteEvent = JSONObject()
            .put("type", "invite_received")
            .put(
                "invite",
                JSONObject()
                    .put("invite_id", "inv-1")
                    .put("from_user_id", "FRIEND1")
                    .put("from_display_name", "Ania")
                    .put("to_user_id", "ME1")
                    .put("status", "PENDING")
                    .put("remaining_seconds", 120)
            )
        vm.handleUserSocketEvent(inviteEvent, "tok")
        vm.handleUserSocketEvent(inviteEvent, "tok")
        assertEquals(1, vm.incomingInvites.value.size)
        assertEquals("inv-1", vm.incomingInvites.value.first().inviteId)

        // 2. Invite declined sets status message and clears outgoing invite
        vm.handleUserSocketEvent(JSONObject().put("type", "invite_declined"), "tok")
        assertNull(vm.outgoingInvite.value)
        assertNotNull(vm.statusMessage.value)
        vm.clearStatusMessage()
        assertNull(vm.statusMessage.value)

        // 3. Launch game & return to lobby
        vm.launchOnlineGame(PlayWithMyGame.TICTACTOE, OnlinePlayMode.VS_FRIEND)
        assertNotNull(vm.activeOnlineGame.value)
        vm.returnToSharedLobby(notifyPeer = false)
        assertNull(vm.activeOnlineGame.value)

        // 4. Account blocked clears active state and sets informative status message
        vm.launchOnlineGame(PlayWithMyGame.BATTLESHIP, OnlinePlayMode.VS_FRIEND)
        vm.handleAccountBlocked()
        repeat(20) {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.statusMessage.value?.contains("zablokowane", ignoreCase = true) == true) return@repeat
            delay(25L)
        }
        assertNull(vm.activeOnlineGame.value)
        assertTrue(vm.friends.value.isEmpty())
        assertTrue(vm.incomingInvites.value.isEmpty())
        assertTrue(vm.statusMessage.value?.contains("zablokowane", ignoreCase = true) == true)

        // 5. Account removed/401 clears active state and sets informative status message
        vm.handleAccountRemovedOrInvalid()
        repeat(20) {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.statusMessage.value?.contains("usunięte", ignoreCase = true) == true) return@repeat
            delay(25L)
        }
        assertNull(vm.activeOnlineGame.value)
        assertTrue(vm.friends.value.isEmpty())
        assertTrue(vm.statusMessage.value?.contains("usunięte", ignoreCase = true) == true)
    }

    @Test
    fun localOnlineDbOrdersNewest200MessagesDeterministicallyAndPreventsClockSkewDrift() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = LocalOnlineDb(context)

        // 1. Insert 205 messages -> getMessagesForPeer(limit = 200) must return messages #6..#205 ascending
        for (i in 1..205) {
            db.insertOrIgnoreMessage(
                ChatMessageEntity(
                    id = String.format("m-%03d", i),
                    peerId = "LIMITPEER",
                    direction = if (i % 2 == 0) ChatDirection.IN else ChatDirection.OUT,
                    type = ChatMessageType.TEXT,
                    text = "Msg $i",
                    timestamp = i.toLong(),
                    status = ChatDeliveryStatus.DELIVERED,
                    isRead = true,
                    seq = i.toLong()
                )
            )
        }
        val latest200 = db.getMessagesForPeer("LIMITPEER", limit = 200)
        assertEquals(200, latest200.size)
        assertEquals("m-006", latest200.first().id)
        assertEquals("m-205", latest200.last().id)

        // 2. Duplicate max timestamps produce one deterministic chat summary (tie broken by id DESC)
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "tie-a",
                peerId = "TIEPEER",
                direction = ChatDirection.IN,
                type = ChatMessageType.TEXT,
                text = "First",
                timestamp = 5000L,
                status = ChatDeliveryStatus.DELIVERED,
                isRead = true
            )
        )
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "tie-z",
                peerId = "TIEPEER",
                direction = ChatDirection.IN,
                type = ChatMessageType.TEXT,
                text = "Second",
                timestamp = 5000L,
                status = ChatDeliveryStatus.DELIVERED,
                isRead = true
            )
        )
        val summary = db.getChatSummaries()["TIEPEER"]
        assertNotNull(summary)
        assertEquals("Second", summary!!.lastText)

        // 3. Clock skew: incoming msg has future seq=9000; local reply with skewed clock nowMs=1000 still sorts AFTER it
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "skew-in",
                peerId = "SKEWPEER",
                direction = ChatDirection.IN,
                type = ChatMessageType.TEXT,
                text = "From future clock",
                timestamp = 9000L,
                status = ChatDeliveryStatus.DELIVERED,
                isRead = false,
                seq = 9000L
            )
        )
        val replySeq = db.nextOutgoingSeq("SKEWPEER", nowMs = 1000L)
        assertEquals(9001L, replySeq)
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "skew-out",
                peerId = "SKEWPEER",
                direction = ChatDirection.OUT,
                type = ChatMessageType.TEXT,
                text = "Reply",
                timestamp = 1000L,
                status = ChatDeliveryStatus.PENDING,
                isRead = true,
                seq = replySeq
            )
        )
        val skewed = db.getMessagesForPeer("SKEWPEER")
        assertEquals(listOf("skew-in", "skew-out"), skewed.map { it.id })
    }

    @Test
    fun localOnlineDbSuppressesDuplicateAndAlreadyFetchedNotifications() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = LocalOnlineDb(context)
        val peer = "NOTIFPEER"
        db.deletePendingOutgoingForPeer(peer)

        // First flag notifies
        assertTrue(db.shouldNotifyPendingFlag(peer, latestSeq = 100L, pendingCount = 2))
        db.markPendingFlagNotified(peer, latestSeq = 100L, pendingCount = 2)
        // Repeated poll for same seq must NOT re-notify
        assertFalse(db.shouldNotifyPendingFlag(peer, latestSeq = 100L, pendingCount = 2))
        // After server ack, same seq stays suppressed; newer seq notifies
        db.markPeerServerAcked(peer, ackedSeq = 100L)
        assertFalse(db.shouldNotifyPendingFlag(peer, latestSeq = 100L, pendingCount = 1))
        assertTrue(db.shouldNotifyPendingFlag(peer, latestSeq = 200L, pendingCount = 1))
        // If message seq=200 was already received over P2P, delayed chat_pending must NOT notify
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "already-in-200",
                peerId = peer,
                direction = ChatDirection.IN,
                type = ChatMessageType.TEXT,
                text = "Already fetched",
                timestamp = 200L,
                status = ChatDeliveryStatus.DELIVERED,
                isRead = false,
                seq = 200L
            )
        )
        assertFalse(db.shouldNotifyPendingFlag(peer, latestSeq = 200L, pendingCount = 1))
    }

    @Test
    fun p2pChatDeduplicatesCallbackValidatesSyncBatchAndRejectsTruncatedFiles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = LocalOnlineDb(context)
        val incoming = mutableListOf<ChatMessageEntity>()
        val syncEvents = mutableListOf<Triple<String, Long, Boolean>>()

        val mgr = P2pChatSyncManager(
            context = context,
            api = PlayWithMyApi(),
            db = db,
            onIncomingMessage = { incoming.add(it) },
            onMessageDelivered = { _, _ -> },
            onPeerSyncBatchDone = { peer, seq, canAck -> syncEvents.add(Triple(peer, seq, canAck)) }
        )

        // Duplicate message ID only triggers onIncomingMessage ONCE
        val pkt = JSONObject()
            .put("type", "chat_msg")
            .put("id", "cb-dup-1")
            .put("msgType", "TEXT")
            .put("text", "Hej!")
            .put("ts", 100L)
            .put("seq", 100L)
        mgr.handleIncomingPacket("SYNCCHECK", pkt)
        mgr.handleIncomingPacket("SYNCCHECK", pkt)
        assertEquals(1, incoming.size)

        // Truncated file (expected 10 bytes, got 3) must NOT be saved or trigger onIncomingMessage
        mgr.handleIncomingPacket(
            "SYNCCHECK",
            JSONObject()
                .put("type", "chat_file_start")
                .put("id", "trunc-1")
                .put("msgType", "FILE")
                .put("fileName", "trunc.bin")
                .put("fileSize", 10L)
                .put("ts", 101L)
                .put("seq", 101L)
        )
        mgr.handleIncomingPacket(
            "SYNCCHECK",
            JSONObject()
                .put("type", "chat_file_chunk")
                .put("id", "trunc-1")
                .put("seq", 0)
                .put("data", Base64.encodeToString(byteArrayOf(1, 2, 3), Base64.NO_WRAP))
        )
        mgr.handleIncomingPacket("SYNCCHECK", JSONObject().put("type", "chat_file_end").put("id", "trunc-1"))
        assertFalse(db.hasMessage("trunc-1"))
        assertEquals(1, incoming.size)

        // chat_sync_done referencing missing trunc-1 must report canAck = false
        mgr.handleIncomingPacket(
            "SYNCCHECK",
            JSONObject()
                .put("type", "chat_sync_done")
                .put("throughSeq", 101L)
                .put("remaining", 0)
                .put("sentIds", JSONArray(listOf("cb-dup-1", "trunc-1")))
        )
        assertEquals(Triple("SYNCCHECK", 101L, false), syncEvents.last())

        // chat_sync_done referencing only present cb-dup-1 reports canAck = true
        mgr.handleIncomingPacket(
            "SYNCCHECK",
            JSONObject()
                .put("type", "chat_sync_done")
                .put("throughSeq", 100L)
                .put("remaining", 0)
                .put("sentIds", JSONArray(listOf("cb-dup-1")))
        )
        assertEquals(Triple("SYNCCHECK", 100L, true), syncEvents.last())
    }

    @Test
    fun appBackgroundedAndForegroundedHandoffViewModelAndActiveChatState() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = OnlineViewModel(app)
        try {
            vm.openChat("peer_bg")
            assertTrue(BackgroundSyncCoordinator.isViewModelActive())
            assertEquals("PEER_BG", BackgroundSyncCoordinator.getActiveChatPeerId())

            // ON_STOP: hand off to background sync and stop suppressing chat notifications
            vm.onAppBackgrounded()
            assertFalse(BackgroundSyncCoordinator.isViewModelActive())
            assertNull(BackgroundSyncCoordinator.getActiveChatPeerId())

            // ON_START: restore ViewModel ownership and active chat peer
            vm.onAppForegrounded()
            assertTrue(BackgroundSyncCoordinator.isViewModelActive())
            assertEquals("PEER_BG", BackgroundSyncCoordinator.getActiveChatPeerId())
        } finally {
            vm.closeChat()
        }
    }

    @Test
    fun onPendingQueueChangedDoesNotColdStartStoppedServiceWhenQueueEmpty() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = LocalOnlineDb.getInstance(app)
        db.deleteAllPendingOutgoing()
        OnlineSyncForegroundService.isRunning = false
        shadowOf(app).clearStartedServices()

        BackgroundSyncCoordinator.onPendingQueueChanged(app)
        assertNull(
            "Must not cold-start OnlineSyncForegroundService when pending queue is empty",
            shadowOf(app).nextStartedService
        )
    }

    @Test
    fun halfOpenDisconnectNotifiesServerWhenPendingOutgoingRemains() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = LocalOnlineDb.getInstance(app)
        db.deletePendingOutgoingForPeer("PEER_HALF")

        var notifiedPath: String? = null
        var notifiedBody: String? = null
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.path == "/api/chat/notify") {
                    notifiedPath = request.path
                    notifiedBody = request.body.readUtf8()
                    return MockResponse().setResponseCode(200)
                        .setBody("""{"status":"flagged","pending_count":1,"latest_seq":999,"acked_seq":0}""")
                }
                return MockResponse().setResponseCode(200).setBody("""{"status":"ok"}""")
            }
        }
        server.start()
        val prevFactory = BackgroundSyncCoordinator.apiFactory
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            val repo = OnlineRepository(app)
            repo.saveProfile(
                OnlineProfile(
                    userId = "MEHALF",
                    displayName = "Tester",
                    authToken = "tok-half",
                    status = "APPROVED"
                )
            )
            val vm = OnlineViewModel(app)
            // Point ViewModel's private api field to MockWebServer
            val apiField = OnlineViewModel::class.java.getDeclaredField("api")
            apiField.isAccessible = true
            apiField.set(vm, PlayWithMyApi(baseUrl = baseUrl))

            db.insertOrIgnoreMessage(
                ChatMessageEntity(
                    id = "half-open-msg-1",
                    peerId = "PEER_HALF",
                    direction = ChatDirection.OUT,
                    type = ChatMessageType.TEXT,
                    text = "Czy dotarło?",
                    timestamp = 999L,
                    status = ChatDeliveryStatus.PENDING,
                    isRead = true,
                    seq = 999L
                )
            )

            vm.handleSyncAttemptEnded("PEER_HALF")

            val deadline = System.currentTimeMillis() + 3_000L
            while (notifiedPath == null && System.currentTimeMillis() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(25L)
            }
            assertEquals("/api/chat/notify", notifiedPath)
            assertTrue(notifiedBody?.contains("PEER_HALF") == true)
            assertTrue(notifiedBody?.contains("999") == true)
        } finally {
            BackgroundSyncCoordinator.apiFactory = prevFactory
            db.deletePendingOutgoingForPeer("PEER_HALF")
            server.shutdown()
        }
    }

    @Test
    fun activeIncomingTransferBlocksOtherPeerSyncRequestAndQueuesIt() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = OnlineRepository(app)
        repo.saveProfile(
            OnlineProfile(
                userId = "MEQUEUE",
                displayName = "Tester",
                authToken = "tok-q",
                status = "APPROVED"
            )
        )
        val vm = OnlineViewModel(app)
        // Wait for profileFlow emission
        val deadline = System.currentTimeMillis() + 2_000L
        while (vm.profile.value.userId != "MEQUEUE" && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            delay(20L)
        }

        // Simulate active incoming file transfer from PEER_A
        val curPeerField = P2pChatSyncManager::class.java.getDeclaredField("currentPeerId")
        curPeerField.isAccessible = true
        curPeerField.set(vm.chatSyncManager, "PEER_A")

        vm.chatSyncManager.handleIncomingPacket(
            "PEER_A",
            JSONObject()
                .put("type", "chat_file_start")
                .put("id", "in-progress-file-1")
                .put("msgType", "IMAGE")
                .put("fileName", "photo.jpg")
                .put("fileSize", 1024L)
                .put("ts", 500L)
                .put("seq", 500L)
        )

        assertTrue(vm.chatSyncManager.hasActiveIncomingTransfer())
        assertTrue(vm.chatSyncManager.isTransferActiveForAnotherPeer("PEER_B"))
        assertFalse(vm.chatSyncManager.isTransferActiveForAnotherPeer("PEER_A"))

        // Incoming chat_sync_request from PEER_B must NOT disconnect PEER_A; it must queue PEER_B
        vm.handleUserSocketEvent(
            JSONObject()
                .put("type", "chat_sync_request")
                .put("room_id", "chat:MEQUEUE:PEER_B")
                .put("from_user_id", "PEER_B"),
            token = "tok-q"
        )

        assertTrue(vm.chatSyncManager.hasActiveIncomingTransfer())
        assertTrue(vm.getQueuedSyncPeersSnapshot().contains("PEER_B"))
        vm.chatSyncManager.disconnect()
    }

    @Test
    fun expiredIncomingInviteCancelsSystemNotification() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(nm)
        nm.cancelAll()

        val vm = OnlineViewModel(app)
        val inviteId = "expiring-inv-1"
        vm.handleUserSocketEvent(
            JSONObject()
                .put("type", "invite_received")
                .put(
                    "invite",
                    JSONObject()
                        .put("invite_id", inviteId)
                        .put("from_user_id", "FR001")
                        .put("from_display_name", "Kasia")
                        .put("to_user_id", "ME001")
                        .put("status", "PENDING")
                        .put("remaining_seconds", 1)
                ),
            token = "tok"
        )
        assertEquals(1, vm.incomingInvites.value.size)
        assertNotNull(
            "Invite notification should be posted on invite_received",
            shadowNm.getNotification(inviteId.hashCode())
        )

        // Advance Robolectric MainLooper clock so 1s expiry ticker fires and cancels the notification
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1_500L))

        assertTrue("Expired invite should be removed", vm.incomingInvites.value.isEmpty())
        assertNull(
            "Notification for expired invite must be cancelled",
            shadowNm.getNotification(inviteId.hashCode())
        )
    }

    @Test
    fun acceptInviteIsNotBlockedByBackgroundRefreshBusyFlag() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        var acceptCalls = 0
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return if (request.path == "/api/invites/inv-busy-1/accept" && request.method == "POST") {
                    acceptCalls++
                    MockResponse().setResponseCode(200).setBody(
                        """{"invite_id":"inv-busy-1","from_user_id":"FR0001","from_display_name":"Kasia","to_user_id":"MEBUSY","status":"ACCEPTED","remaining_seconds":90}"""
                    )
                } else {
                    MockResponse().setResponseCode(404).setBody("""{"detail":"Not found"}""")
                }
            }
        }
        server.start()
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            val repo = OnlineRepository(app)
            repo.saveProfile(
                OnlineProfile(
                    userId = "MEBUSY",
                    displayName = "Odbierający",
                    authToken = "tok-busy",
                    status = "APPROVED"
                )
            )
            val vm = OnlineViewModel(app)
            vm.api = PlayWithMyApi(baseUrl = baseUrl)

            // Simulate refreshAll() holding _isBusy = true while user taps Accept
            val busyField = OnlineViewModel::class.java.getDeclaredField("_isBusy")
            busyField.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            (busyField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<Boolean>).value = true

            val inv = InviteDto("inv-busy-1", "FR0001", "Kasia", "MEBUSY", "PENDING", 90)
            vm.acceptInvite(inv)

            val deadline = System.currentTimeMillis() + 3_000L
            while ((acceptCalls == 0 || vm.peerUserId.value != "FR0001") && System.currentTimeMillis() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(25L)
            }
            assertEquals("acceptInvite must call /accept even while refreshAll holds isBusy", 1, acceptCalls)
            assertEquals("FR0001", vm.peerUserId.value)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun outgoingInvitePollingFallbackDetectsDeclinedWithoutWs() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when {
                    request.path == "/api/invites" && request.method == "POST" -> {
                        MockResponse().setResponseCode(201).setBody(
                            """{"invite_id":"inv-poll-1","from_user_id":"MEPOLL","from_display_name":"Host","to_user_id":"FRPOLL","status":"PENDING","remaining_seconds":120}"""
                        )
                    }
                    request.path == "/api/invites/inv-poll-1" && request.method == "GET" -> {
                        MockResponse().setResponseCode(200).setBody(
                            """{"invite_id":"inv-poll-1","from_user_id":"MEPOLL","from_display_name":"Host","to_user_id":"FRPOLL","status":"DECLINED","remaining_seconds":118}"""
                        )
                    }
                    else -> MockResponse().setResponseCode(404).setBody("""{"detail":"Not found"}""")
                }
            }
        }
        server.start()
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            val repo = OnlineRepository(app)
            repo.saveProfile(
                OnlineProfile(
                    userId = "MEPOLL",
                    displayName = "Host",
                    authToken = "tok-poll",
                    status = "APPROVED"
                )
            )
            val vm = OnlineViewModel(app)
            vm.api = PlayWithMyApi(baseUrl = baseUrl)

            val deadlineProfile = System.currentTimeMillis() + 2_000L
            while (vm.profile.value.userId != "MEPOLL" && System.currentTimeMillis() < deadlineProfile) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(20L)
            }

            vm.sendInvite(FriendDto("FRPOLL", "Gość", online = true))
            val deadlineSent = System.currentTimeMillis() + 2_000L
            while (vm.outgoingInvite.value == null && System.currentTimeMillis() < deadlineSent) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(20L)
            }
            assertNotNull(vm.outgoingInvite.value)

            // Advance MainLooper clock past 2 seconds so the polling fallback runs without any WS message
            val deadlinePoll = System.currentTimeMillis() + 4_000L
            while (vm.outgoingInvite.value != null && System.currentTimeMillis() < deadlinePoll) {
                shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1_100L))
                delay(25L)
            }
            assertNull("Outgoing invite should clear once poll sees DECLINED", vm.outgoingInvite.value)
            assertTrue(vm.statusMessage.value?.contains("odrzucone", ignoreCase = true) == true)
        } finally {
            server.shutdown()
        }
    }
}
