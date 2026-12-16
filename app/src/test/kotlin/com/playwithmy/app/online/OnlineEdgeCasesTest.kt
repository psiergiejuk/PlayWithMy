package com.playwithmy.app.online

import android.app.Application
import android.content.Context
import android.os.Looper
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.playwithmy.app.ui.PlayWithMyGame
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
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
}
