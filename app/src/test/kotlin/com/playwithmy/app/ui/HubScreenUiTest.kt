package com.playwithmy.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.playwithmy.app.data.HubLanguage
import com.playwithmy.app.data.HubTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class HubScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun hubDisplaysAllEightGamesAndRoutesClicksCorrectly() {
        val selected = mutableListOf<PlayWithMyGame>()
        var lobbyOpened = false

        composeRule.setContent {
            PlayWithMyTheme(HubTheme.LIGHT) {
                PlayWithMyHubScreen(
                    strings = hubStringsFor(HubLanguage.PL),
                    onSelectGame = { selected.add(it) },
                    onOpenOnlineLobby = { lobbyOpened = true },
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNodeWithText("Sudoku").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Wykreślanki").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Czwórki").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Warcaby").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Rysowanie").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Słowa ze Słów").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Kółko i Krzyżyk").performScrollTo().performClick()
        composeRule.onNodeWithText("Statki").performScrollTo().performClick()
        composeRule.onNodeWithText("Szachy").performScrollTo().performClick()
        composeRule.onNodeWithText("Skoczki").performScrollTo().performClick()
        composeRule.onNodeWithText("Graj z rodziną (Online P2P)").performScrollTo().performClick()

        assertEquals(listOf(PlayWithMyGame.TICTACTOE, PlayWithMyGame.BATTLESHIP, PlayWithMyGame.CHESS, PlayWithMyGame.JUMP), selected)
        assertTrue(lobbyOpened)
    }

    @Test
    fun hubRendersEnglishLocalizationCleanly() {
        composeRule.setContent {
            PlayWithMyTheme(HubTheme.DARK) {
                PlayWithMyHubScreen(
                    strings = hubStringsFor(HubLanguage.EN),
                    onSelectGame = {},
                    onOpenOnlineLobby = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNodeWithText("Tic-Tac-Toe").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Battleship").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Chess").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Jump Bros").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Drawing").performScrollTo().assertIsDisplayed()
    }
}
