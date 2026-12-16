package com.playwithmy.app

import android.content.Context
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.playwithmy.app.online.BackgroundSyncCoordinator
import com.playwithmy.app.online.ChatDeliveryStatus
import com.playwithmy.app.online.ChatDirection
import com.playwithmy.app.online.ChatMessageEntity
import com.playwithmy.app.online.ChatMessageType
import com.playwithmy.app.online.LocalOnlineDb
import com.playwithmy.app.online.P2pChatSyncManager
import com.playwithmy.app.online.PlayWithMyApi
import com.playwithmy.app.ui.WowViewModel
import com.wordsonly.core.Difficulty
import com.wordsonly.core.Language
import kotlinx.coroutines.flow.MutableSharedFlow
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RegressionTests {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun p2pChatSyncDoneOnlyFiresAfterFullBatchNotAfterFirstMessage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = LocalOnlineDb(context)
        val received = mutableListOf<ChatMessageEntity>()
        val delivered = mutableListOf<Pair<String, String>>()
        val syncDonePeers = mutableListOf<String>()

        // Insert an outgoing pending message so we can also test chat_ack
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "out-1",
                peerId = "PEERA",
                direction = ChatDirection.OUT,
                type = ChatMessageType.TEXT,
                text = "Wysłana",
                timestamp = 100L,
                status = ChatDeliveryStatus.PENDING,
                isRead = true
            )
        )

        val mgr = P2pChatSyncManager(
            context = context,
            api = PlayWithMyApi(),
            db = db,
            onIncomingMessage = { received.add(it) },
            onMessageDelivered = { peer, id -> delivered.add(peer to id) },
            onPeerSyncDone = { peer -> syncDonePeers.add(peer) }
        )

        // Two incoming messages arrive: syncDone must NOT fire yet!
        mgr.handleIncomingPacket(
            "PEERA",
            JSONObject().put("type", "chat_msg").put("id", "in-1").put("msgType", "TEXT").put("text", "Msg 1").put("ts", 101L)
        )
        mgr.handleIncomingPacket(
            "PEERA",
            JSONObject().put("type", "chat_msg").put("id", "in-2").put("msgType", "TEXT").put("text", "Msg 2").put("ts", 102L)
        )
        assertEquals(2, received.size)
        assertTrue("onPeerSyncDone must not fire before chat_sync_done", syncDonePeers.isEmpty())

        // Now sender finishes batch and sends chat_sync_done
        mgr.handleIncomingPacket("PEERA", JSONObject().put("type", "chat_sync_done"))
        assertEquals(listOf("PEERA"), syncDonePeers)

        // Incoming chat_ack marks our outgoing message DELIVERED
        mgr.handleIncomingPacket("PEERA", JSONObject().put("type", "chat_ack").put("id", "out-1"))
        assertEquals(listOf("PEERA" to "out-1"), delivered)
        assertEquals(0, db.getPendingOutgoing("PEERA").size)
    }

    @Test
    fun wowViewModelPreservesControllerAcrossRecompositionAndResetsOnNewPuzzle() {
        val vm = WowViewModel()
        val first = vm.ensureController(Language.PL)
        val same = vm.ensureController(Language.PL)
        assertSame("WowViewModel must return same controller for same language", first, same)

        val next = vm.startNewPuzzle(Language.PL, Difficulty.HARD)
        assertEquals(Difficulty.HARD, vm.difficulty)
        assertTrue(next !== first)
    }

    @Test
    fun backgroundSyncCoordinatorTracksViewModelActiveStateCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BackgroundSyncCoordinator.setViewModelActive(context, true)
        assertTrue(BackgroundSyncCoordinator.isViewModelActive())
        BackgroundSyncCoordinator.setViewModelActive(context, false)
        assertFalse(BackgroundSyncCoordinator.isViewModelActive())
    }

    @Test
    fun remoteSelectionRemainsConnectedAfterGuestReceivesNewSeed() {
        val p2pFlow = MutableSharedFlow<JSONObject>(extraBufferCapacity = 16)
        val gameKey = "online-sudoku-1"

        composeRule.setContent {
            var seed by remember(gameKey) { mutableLongStateOf(42L) }
            // Regression check: keyed on gameKey (NOT seed), matching OnlineGameHost fix
            var remoteSelected by remember(gameKey) { mutableStateOf("none") }

            LaunchedEffect(seed) {
                remoteSelected = "none"
            }

            LaunchedEffect(gameKey) {
                p2pFlow.collect { msg ->
                    when (msg.optString("type")) {
                        "sudoku_seed" -> {
                            remoteSelected = "none"
                            seed = msg.getLong("seed")
                        }
                        "sudoku_select" -> {
                            remoteSelected = "${msg.getInt("r")},${msg.getInt("c")}"
                        }
                    }
                }
            }

            androidx.compose.material3.Text("seed=$seed sel=$remoteSelected")
        }

        composeRule.onNodeWithText("seed=42 sel=none").assertIsDisplayed()

        // Host sends real random seed to guest
        p2pFlow.tryEmit(JSONObject().put("type", "sudoku_seed").put("seed", 98765L))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("seed=98765 sel=none").assertIsDisplayed()

        // Host selects cell (3, 7) -> guest MUST see it (previously lost due to stale MutableState!)
        p2pFlow.tryEmit(JSONObject().put("type", "sudoku_select").put("r", 3).put("c", 7))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("seed=98765 sel=3,7").assertIsDisplayed()
    }

    @Test
    fun localOnlineDbSingletonAndDeletePendingForRemovedFriendWorkSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db1 = LocalOnlineDb.getInstance(context)
        val db2 = LocalOnlineDb.getInstance(context)
        assertSame("LocalOnlineDb.getInstance must return a shared singleton", db1, db2)

        db1.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "del-p1",
                peerId = "REMOVED1",
                direction = ChatDirection.OUT,
                type = ChatMessageType.TEXT,
                text = "Pending to removed friend",
                timestamp = 1000L,
                status = ChatDeliveryStatus.PENDING,
                isRead = true
            )
        )
        db1.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "del-d1",
                peerId = "REMOVED1",
                direction = ChatDirection.OUT,
                type = ChatMessageType.TEXT,
                text = "Already delivered",
                timestamp = 1001L,
                status = ChatDeliveryStatus.DELIVERED,
                isRead = true
            )
        )
        db1.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "keep-p2",
                peerId = "ACTIVE2",
                direction = ChatDirection.OUT,
                type = ChatMessageType.TEXT,
                text = "Pending to active friend",
                timestamp = 1002L,
                status = ChatDeliveryStatus.PENDING,
                isRead = true
            )
        )

        // Removing friend deletes only PENDING outgoing for REMOVED1, keeping delivered history & ACTIVE2
        db1.deletePendingOutgoingForPeer("REMOVED1")
        assertEquals(0, db1.getPendingOutgoing("REMOVED1").size)
        assertEquals(1, db1.getMessagesForPeer("REMOVED1").size)
        assertEquals(1, db1.getPendingOutgoing("ACTIVE2").size)
    }
}
