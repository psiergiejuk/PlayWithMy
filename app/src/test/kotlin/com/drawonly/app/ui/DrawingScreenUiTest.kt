package com.drawonly.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.playwithmy.app.data.HubTheme
import com.playwithmy.app.ui.PlayWithMyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DrawingScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun selectingLineToolRevealsAngleAndVertexSnapControls() {
        composeRule.setContent {
            PlayWithMyTheme(HubTheme.LIGHT) {
                DrawingScreen(
                    isPl = true,
                    strokes = emptyList(),
                    canUndo = false,
                    canRedo = false,
                    onBack = {},
                    onCommitStroke = {},
                    onUndo = {},
                    onRedo = {},
                    onClear = {}
                )
            }
        }

        composeRule.onNodeWithText("Pisak").assertIsDisplayed()
        composeRule.onNodeWithText("Linia").assertIsDisplayed()
        composeRule.onNodeWithText("Zakreślacz").assertIsDisplayed()
        composeRule.onNodeWithText("Gumka").assertIsDisplayed()

        // Angle & vertex snap chips are hidden until Line tool is selected
        composeRule.onNodeWithText("90°").assertDoesNotExist()
        composeRule.onNodeWithText("Do punktów").assertDoesNotExist()

        composeRule.onNodeWithText("Linia").performClick()

        composeRule.onNodeWithText("Do punktów").assertIsDisplayed()
        composeRule.onNodeWithText("Dowolny kąt").assertIsDisplayed()
        composeRule.onNodeWithText("90°").assertIsDisplayed()
        composeRule.onNodeWithText("45°").assertIsDisplayed()
        composeRule.onNodeWithText("30°").assertIsDisplayed()

        // Toggling angle snap and vertex snap works cleanly
        composeRule.onNodeWithText("45°").performClick()
        composeRule.onNodeWithText("30°").performClick()
        composeRule.onNodeWithText("Do punktów").performClick()
    }

    @Test
    fun multiPageControlsClearAndExportMenuTriggerCallbacks() {
        var clearClicks = 0
        var newPageClicks = 0
        var nextPageClicks = 0

        val sampleStroke = DrawStroke(
            id = "s-1",
            tool = DrawTool.LINE,
            points = listOf(DrawPoint(0.2f, 0.2f), DrawPoint(0.8f, 0.2f))
        )

        composeRule.setContent {
            PlayWithMyTheme(HubTheme.LIGHT) {
                DrawingScreen(
                    isPl = true,
                    strokes = listOf(sampleStroke),
                    canUndo = true,
                    canRedo = false,
                    currentPageIndex = 0,
                    pageCount = 2,
                    allPagesStrokes = listOf(listOf(sampleStroke), emptyList()),
                    onBack = {},
                    onCommitStroke = {},
                    onUndo = {},
                    onRedo = {},
                    onClear = { clearClicks++ },
                    onNewPage = { newPageClicks++ },
                    onPreviousPage = {},
                    onNextPage = { nextPageClicks++ }
                )
            }
        }

        composeRule.onNodeWithText("Str. 1/2").assertIsDisplayed()
        composeRule.onNodeWithText("1 / 2").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Nowa strona").performClick()
        composeRule.onNodeWithContentDescription("Następna strona").performClick()
        composeRule.onNodeWithContentDescription("Wyczyść").performClick()

        assertEquals(1, newPageClicks)
        assertEquals(1, nextPageClicks)
        assertEquals(1, clearClicks)

        composeRule.onNodeWithContentDescription("Eksportuj").performClick()
        composeRule.onNodeWithText("Eksportuj PNG (bieżąca strona)").assertIsDisplayed()
        composeRule.onNodeWithText("Eksportuj PDF (2 strony)").assertIsDisplayed()
    }
}
