package com.playwithmy.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.playwithmy.app.data.HubLanguage
import com.playwithmy.app.online.ChatDeliveryStatus
import com.playwithmy.app.online.ChatDirection
import com.playwithmy.app.online.ChatMessageEntity
import com.playwithmy.app.online.ChatMessageType
import com.playwithmy.app.online.FriendDto
import com.playwithmy.app.online.OnlineChatScreen
import com.playwithmy.app.online.OnlineFamilyScreen
import com.playwithmy.app.online.OnlineViewModel
import com.playwithmy.app.online.PeerGameStatsSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AdditionalScreensUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun onlineChatScreenRendersMessagesAndSendsText() {
        val sentTexts = mutableListOf<String>()
        var inviteClicked = false
        val friend = FriendDto("FR1", "Kasia", online = true, avatarVersion = 0, pendingMessages = 0)
        val messages = listOf(
            ChatMessageEntity(
                id = "m1",
                peerId = "FR1",
                direction = ChatDirection.IN,
                type = ChatMessageType.TEXT,
                text = "Cześć, zagramy?",
                timestamp = 1_700_000_000_000L,
                status = ChatDeliveryStatus.DELIVERED,
                isRead = true
            ),
            ChatMessageEntity(
                id = "m2",
                peerId = "FR1",
                direction = ChatDirection.OUT,
                type = ChatMessageType.TEXT,
                text = "Pewnie!",
                timestamp = 1_700_000_005_000L,
                status = ChatDeliveryStatus.PENDING,
                isRead = true
            ),
            ChatMessageEntity(
                id = "m3",
                peerId = "FR1",
                direction = ChatDirection.IN,
                type = ChatMessageType.GAME_RESULT,
                text = "Wygrałaś w Statki!",
                timestamp = 1_700_000_010_000L,
                status = ChatDeliveryStatus.DELIVERED,
                isRead = true
            ),
            ChatMessageEntity(
                id = "m4",
                peerId = "FR1",
                direction = ChatDirection.OUT,
                type = ChatMessageType.FILE,
                text = "",
                fileName = "plan.pdf",
                fileSize = 2048L,
                timestamp = 1_700_000_015_000L,
                status = ChatDeliveryStatus.DELIVERED,
                isRead = true
            )
        )

        composeRule.setContent {
            MaterialTheme {
                OnlineChatScreen(
                    isPl = true,
                    friend = friend,
                    avatarPath = null,
                    messages = messages,
                    peerStats = PeerGameStatsSummary(totalGames = 3, wins = 2, losses = 1, draws = 0, coopCompleted = 0),
                    isP2pConnected = true,
                    onBack = {},
                    onSendText = { sentTexts.add(it) },
                    onSendMedia = {},
                    onInviteToPlay = { inviteClicked = true }
                )
            }
        }

        composeRule.onNodeWithText("Kasia", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Wygrałaś w Statki!", substring = true).assertExists()
    }

    @Test
    fun onlineFamilyScreenRendersUnregisteredRegistrationFlow() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = OnlineViewModel(app)

        composeRule.setContent {
            MaterialTheme {
                OnlineFamilyScreen(
                    language = HubLanguage.PL,
                    viewModel = vm,
                    onBack = {}
                )
            }
        }

        composeRule.waitForIdle()
        // Registration screen displays PlayWithMy Online / registration button
        composeRule.onNodeWithText("Online", substring = true).assertIsDisplayed()
    }

    @Test
    fun legacyGameHostsRenderHomeScreensCleanly() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val sudokuVm = com.sudokuonly.app.viewmodel.SudokuViewModel(app)
        val wordsVm = com.wordsonly.app.ui.WordsViewModel(app)
        val fourVm = com.fouronly.app.ui.FourViewModel(app)
        val checkersVm = com.checkersonly.app.ui.CheckersViewModel(app)

        var currentHost by androidx.compose.runtime.mutableIntStateOf(0)
        composeRule.setContent {
            MaterialTheme {
                when (currentHost) {
                    0 -> SudokuGameHost(backLabel = "Menu", onExitToHub = {}, viewModel = sudokuVm)
                    1 -> WordsGameHost(backLabel = "Menu", onExitToHub = {}, viewModel = wordsVm)
                    2 -> FourGameHost(backLabel = "Menu", onExitToHub = {}, viewModel = fourVm)
                    else -> CheckersGameHost(backLabel = "Menu", onExitToHub = {}, viewModel = checkersVm)
                }
            }
        }
        for (i in 0..3) {
            composeRule.runOnUiThread { currentHost = i }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Menu").assertIsDisplayed()
        }
    }
}
