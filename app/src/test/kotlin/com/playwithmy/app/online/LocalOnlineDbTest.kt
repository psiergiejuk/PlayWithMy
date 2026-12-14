package com.playwithmy.app.online

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LocalOnlineDbTest {

    private lateinit var context: Context
    private lateinit var db: LocalOnlineDb

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("playwithmy_online.db")
        db = LocalOnlineDb(context)
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase("playwithmy_online.db")
    }

    @Test
    fun insertAndQueryChatMessagesInChronologicalOrder() {
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "m2",
                peerId = "abc123",
                direction = ChatDirection.IN,
                type = ChatMessageType.TEXT,
                text = "Gramy w Warcaby?",
                timestamp = 2000L,
                status = ChatDeliveryStatus.DELIVERED,
                isRead = false
            )
        )
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "m1",
                peerId = "ABC123",
                direction = ChatDirection.OUT,
                type = ChatMessageType.TEXT,
                text = "Cześć!",
                timestamp = 1000L,
                status = ChatDeliveryStatus.PENDING,
                isRead = true
            )
        )

        val msgs = db.getMessagesForPeer("abc123")
        assertEquals(2, msgs.size)
        assertEquals("m1", msgs[0].id)
        assertEquals("Cześć!", msgs[0].text)
        assertEquals("m2", msgs[1].id)
        assertEquals("Gramy w Warcaby?", msgs[1].text)
    }

    @Test
    fun duplicateMessageIdIsIgnoredIdempotently() {
        val original = ChatMessageEntity(
            id = "dup-1",
            peerId = "PEER01",
            direction = ChatDirection.IN,
            type = ChatMessageType.TEXT,
            text = "Original",
            timestamp = 1000L,
            status = ChatDeliveryStatus.DELIVERED,
            isRead = false
        )
        db.insertOrIgnoreMessage(original)
        db.insertOrIgnoreMessage(original.copy(text = "Modified"))

        val msgs = db.getMessagesForPeer("PEER01")
        assertEquals(1, msgs.size)
        assertEquals("Original", msgs.first().text)
    }

    @Test
    fun pendingOutgoingQueueAndDeliveryAckLifecycle() {
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "out-1",
                peerId = "FRD001",
                direction = ChatDirection.OUT,
                type = ChatMessageType.TEXT,
                text = "Msg 1",
                timestamp = 100L,
                status = ChatDeliveryStatus.PENDING
            )
        )
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "out-2",
                peerId = "FRD001",
                direction = ChatDirection.OUT,
                type = ChatMessageType.IMAGE,
                text = "",
                localPath = "/tmp/pic.jpg",
                fileName = "pic.jpg",
                mimeType = "image/jpeg",
                fileSize = 42_000L,
                timestamp = 200L,
                status = ChatDeliveryStatus.PENDING
            )
        )

        val pendingBefore = db.getPendingOutgoing("FRD001")
        assertEquals(2, pendingBefore.size)
        assertEquals("pic.jpg", pendingBefore[1].fileName)
        assertEquals(42_000L, pendingBefore[1].fileSize)

        db.markMessageDelivered("out-1")
        val pendingAfter = db.getPendingOutgoing("FRD001")
        assertEquals(1, pendingAfter.size)
        assertEquals("out-2", pendingAfter[0].id)
    }

    @Test
    fun unreadCountAndMarkPeerReadAndChatSummaries() {
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "in-1",
                peerId = "BABCIA",
                direction = ChatDirection.IN,
                type = ChatMessageType.TEXT,
                text = "Pierwsza",
                timestamp = 1000L,
                status = ChatDeliveryStatus.DELIVERED,
                isRead = false
            )
        )
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "in-2",
                peerId = "BABCIA",
                direction = ChatDirection.IN,
                type = ChatMessageType.VIDEO,
                text = "",
                fileName = "clip.mp4",
                timestamp = 3000L,
                status = ChatDeliveryStatus.DELIVERED,
                isRead = false
            )
        )

        val summaryBefore = db.getChatSummaries()["BABCIA"]
        assertNotNull(summaryBefore)
        assertEquals(2, summaryBefore!!.unreadCount)
        assertEquals(ChatMessageType.VIDEO, summaryBefore.lastType)
        assertEquals(3000L, summaryBefore.lastTimestamp)

        db.markPeerRead("BABCIA")
        val summaryAfter = db.getChatSummaries()["BABCIA"]
        assertEquals(0, summaryAfter!!.unreadCount)
    }

    @Test
    fun onlineGameStatsSummaryTracksWinsLossesDrawsCoopAndRecentOrder() {
        db.insertGameResult(
            OnlineGameStatEntity(
                id = "g1",
                peerId = "MAMA01",
                peerName = "Mama",
                game = "FOUR",
                mode = "VS_FRIEND",
                outcome = OnlineGameOutcome.WIN,
                durationSeconds = 95L,
                detailCount = 14,
                timestamp = 1000L
            )
        )
        db.insertGameResult(
            OnlineGameStatEntity(
                id = "g2",
                peerId = "MAMA01",
                peerName = "Mama",
                game = "CHECKERS",
                mode = "VS_FRIEND",
                outcome = OnlineGameOutcome.LOSS,
                durationSeconds = 240L,
                detailCount = 32,
                timestamp = 2000L
            )
        )
        db.insertGameResult(
            OnlineGameStatEntity(
                id = "g3",
                peerId = "MAMA01",
                peerName = "Mama",
                game = "FOUR",
                mode = "VS_FRIEND",
                outcome = OnlineGameOutcome.DRAW,
                durationSeconds = 180L,
                detailCount = 42,
                timestamp = 3000L
            )
        )
        db.insertGameResult(
            OnlineGameStatEntity(
                id = "g4",
                peerId = "MAMA01",
                peerName = "Mama",
                game = "SUDOKU",
                mode = "COOP",
                outcome = OnlineGameOutcome.COMPLETED,
                durationSeconds = 410L,
                detailCount = 2,
                timestamp = 4000L
            )
        )

        val stats = db.getPeerStatsSummary("mama01")
        assertEquals(4, stats.totalGames)
        assertEquals(1, stats.wins)
        assertEquals(1, stats.losses)
        assertEquals(1, stats.draws)
        assertEquals(1, stats.coopCompleted)
        // Most recent first
        assertEquals("g4", stats.recent[0].id)
        assertEquals("g1", stats.recent[3].id)
    }

    @Test
    fun avatarCachePersistsFileAndUpdatesVersion() {
        assertNull(db.getCachedAvatar("USER99"))

        val bytes1 = byteArrayOf(1, 2, 3, 4)
        val path1 = db.saveAvatarBytes("user99", 1, bytes1)
        assertTrue(File(path1).exists())
        assertArrayEquals(bytes1, File(path1).readBytes())
        assertEquals(1, db.getCachedAvatar("USER99")?.first)

        val bytes2 = byteArrayOf(9, 8, 7, 6, 5)
        val path2 = db.saveAvatarBytes("USER99", 2, bytes2)
        assertEquals(2, db.getCachedAvatar("USER99")?.first)
        assertArrayEquals(bytes2, File(path2).readBytes())
    }
}
