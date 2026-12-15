package com.playwithmy.app.online

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.playwithmy.app.data.HubLanguage
import com.playwithmy.app.data.HubRepository
import com.playwithmy.app.data.HubSettings
import com.playwithmy.app.data.HubTheme
import com.playwithmy.app.ui.hubStringsFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class OnlineRepositoryAndHubTest {

    @Test
    fun onlineRepositoryPersistsProfileStatusBgSyncAndClear() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val repo = OnlineRepository(context)
        repo.clearProfile()

        val initial = repo.getProfileOnce()
        assertFalse(initial.isRegistered)
        assertFalse(repo.activeBgSyncFlow.first())

        repo.saveProfile(
            OnlineProfile(
                userId = "ABC123",
                displayName = "Tomek",
                authToken = "secret-tok",
                status = "PENDING",
                avatarVersion = 2
            )
        )
        val saved = repo.getProfileOnce()
        assertEquals("ABC123", saved.userId)
        assertEquals("Tomek", saved.displayName)
        assertEquals(2, saved.avatarVersion)
        assertTrue(saved.isRegistered)
        assertFalse(saved.isApproved)

        repo.updateStatus("APPROVED")
        assertTrue(repo.getProfileOnce().isApproved)

        repo.setActiveBgSync(true)
        assertTrue(repo.activeBgSyncFlow.first())
        assertTrue(repo.getActiveBgSyncOnce())

        repo.clearProfile()
        assertFalse(repo.getProfileOnce().isRegistered)
    }

    @Test
    fun localDbTracksPendingOutgoingPeersAndCountsAccurately() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = LocalOnlineDb(context)

        assertEquals(0, db.getTotalPendingOutgoingCount())
        assertTrue(db.getPeersWithPendingOutgoing().isEmpty())

        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "m1",
                peerId = "peerA",
                direction = ChatDirection.OUT,
                type = ChatMessageType.TEXT,
                text = "Hej",
                timestamp = 1000L,
                status = ChatDeliveryStatus.PENDING,
                isRead = true
            )
        )
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "m2",
                peerId = "peerA",
                direction = ChatDirection.OUT,
                type = ChatMessageType.TEXT,
                text = "Co tam?",
                timestamp = 2000L,
                status = ChatDeliveryStatus.PENDING,
                isRead = true
            )
        )
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "m3",
                peerId = "peerB",
                direction = ChatDirection.OUT,
                type = ChatMessageType.TEXT,
                text = "Cześć",
                timestamp = 3000L,
                status = ChatDeliveryStatus.PENDING,
                isRead = true
            )
        )
        db.insertOrIgnoreMessage(
            ChatMessageEntity(
                id = "m4",
                peerId = "peerB",
                direction = ChatDirection.IN,
                type = ChatMessageType.TEXT,
                text = "Przychodząca",
                timestamp = 4000L,
                status = ChatDeliveryStatus.DELIVERED,
                isRead = false
            )
        )

        assertEquals(3, db.getTotalPendingOutgoingCount())
        val byPeer = db.getPeersWithPendingOutgoing()
        assertEquals(2, byPeer["PEERA"])
        assertEquals(1, byPeer["PEERB"])

        db.markMessageDelivered("m1")
        db.markMessageDelivered("m2")
        assertEquals(1, db.getTotalPendingOutgoingCount())
        assertEquals(mapOf("PEERB" to 1), db.getPeersWithPendingOutgoing())

        db.markMessageDelivered("m3")
        assertEquals(0, db.getTotalPendingOutgoingCount())
        assertTrue(db.getPeersWithPendingOutgoing().isEmpty())
    }

    @Test
    fun hubRepositoryAndStringsSupportAllLanguagesAndThemes() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val hubRepo = HubRepository(context)

        hubRepo.updateSettings(HubSettings(language = HubLanguage.EN, theme = HubTheme.DARK))
        val updated = hubRepo.settingsFlow.first()
        assertEquals(HubLanguage.EN, updated.language)
        assertEquals(HubTheme.DARK, updated.theme)

        for (lang in HubLanguage.entries) {
            val s = hubStringsFor(lang)
            assertTrue(s.sudokuTitle.isNotBlank())
            assertTrue(s.wordsTitle.isNotBlank())
            assertTrue(s.fourTitle.isNotBlank())
            assertTrue(s.checkersTitle.isNotBlank())
            assertTrue(s.drawTitle.isNotBlank())
            assertTrue(s.wowTitle.isNotBlank())
            assertTrue(s.tictactoeTitle.isNotBlank())
            assertTrue(s.battleshipTitle.isNotBlank())
            for (theme in HubTheme.entries) {
                assertTrue(s.themeName(theme).isNotBlank())
            }
            for (l in HubLanguage.entries) {
                assertTrue(s.languageName(l).isNotBlank())
            }
        }
    }
}
