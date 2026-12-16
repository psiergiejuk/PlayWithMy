package com.playwithmy.app.online

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.drawonly.app.ui.DrawingScreen
import com.playwithmy.app.data.HubTheme
import com.playwithmy.app.ui.PlayWithMyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DockedCallPanelUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun portraitDockedCallPanelSitsAboveDrawingScreenWithoutOverlap() {
        var micToggles = 0
        var cameraToggles = 0
        var disconnects = 0
        var exportOpened = false

        composeRule.setContent {
            PlayWithMyTheme(HubTheme.LIGHT) {
                Box(modifier = Modifier.size(width = 411.dp, height = 800.dp)) {
                    DockedCallContainer(
                        showCallPanel = true,
                        callPanel = { isSidePanel ->
                            DockedCallPanel(
                                peerName = "Anna",
                                eglBaseContext = null,
                                remoteVideoTrack = null,
                                localVideoTrack = null,
                                micEnabled = true,
                                cameraEnabled = false,
                                isSidePanel = isSidePanel,
                                onToggleMic = { micToggles++ },
                                onToggleCamera = { cameraToggles++ },
                                onDisconnect = { disconnects++ }
                            )
                        }
                    ) {
                        DrawingScreen(
                            isPl = true,
                            strokes = emptyList(),
                            canUndo = true,
                            canRedo = true,
                            isOnlineCoop = true,
                            onBack = {},
                            onCommitStroke = {},
                            onUndo = {},
                            onRedo = {},
                            onClear = {},
                            onNewPage = { exportOpened = true }
                        )
                    }
                }
            }
        }

        val callBounds = composeRule.onNodeWithTag("docked_call_panel").getUnclippedBoundsInRoot()
        val contentBounds = composeRule.onNodeWithTag("docked_call_content").getUnclippedBoundsInRoot()
        val exportBounds = composeRule.onNodeWithContentDescription("Eksportuj").getUnclippedBoundsInRoot()
        val newPageBounds = composeRule.onNodeWithContentDescription("Nowa strona").getUnclippedBoundsInRoot()

        assertTrue(
            "Call panel bottom (${callBounds.bottom}) must be <= game content top (${contentBounds.top})",
            callBounds.bottom <= contentBounds.top
        )
        assertTrue(
            "Export button top (${exportBounds.top}) must be >= call panel bottom (${callBounds.bottom})",
            exportBounds.top >= callBounds.bottom
        )
        assertTrue(
            "New page button top (${newPageBounds.top}) must be >= call panel bottom (${callBounds.bottom})",
            newPageBounds.top >= callBounds.bottom
        )

        composeRule.onNodeWithText("Anna").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Mic").performClick()
        composeRule.onNodeWithContentDescription("Camera").performClick()
        composeRule.onNodeWithContentDescription("Disconnect").performClick()
        composeRule.onNodeWithContentDescription("Nowa strona").performClick()

        assertEquals(1, micToggles)
        assertEquals(1, cameraToggles)
        assertEquals(1, disconnects)
        assertTrue(exportOpened)
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp-land")
    fun landscapeDockedCallPanelSitsBesideDrawingScreenWithoutOverlap() {
        var micToggles = 0

        composeRule.setContent {
            PlayWithMyTheme(HubTheme.LIGHT) {
                Box(modifier = Modifier.size(width = 800.dp, height = 400.dp)) {
                    DockedCallContainer(
                        showCallPanel = true,
                        callPanel = { isSidePanel ->
                            DockedCallPanel(
                                peerName = "Tomek",
                                eglBaseContext = null,
                                remoteVideoTrack = null,
                                localVideoTrack = null,
                                micEnabled = false,
                                cameraEnabled = true,
                                isSidePanel = isSidePanel,
                                onToggleMic = { micToggles++ },
                                onToggleCamera = {},
                                onDisconnect = {}
                            )
                        }
                    ) {
                        DrawingScreen(
                            isPl = true,
                            strokes = emptyList(),
                            canUndo = true,
                            canRedo = true,
                            isOnlineCoop = true,
                            onBack = {},
                            onCommitStroke = {},
                            onUndo = {},
                            onRedo = {},
                            onClear = {}
                        )
                    }
                }
            }
        }

        val callBounds = composeRule.onNodeWithTag("docked_call_panel").getUnclippedBoundsInRoot()
        val contentBounds = composeRule.onNodeWithTag("docked_call_content").getUnclippedBoundsInRoot()
        val exportBounds = composeRule.onNodeWithContentDescription("Eksportuj").getUnclippedBoundsInRoot()

        assertTrue(
            "Game content right (${contentBounds.right}) must be <= call panel left (${callBounds.left})",
            contentBounds.right <= callBounds.left
        )
        assertTrue(
            "Export button right (${exportBounds.right}) must be <= call panel left (${callBounds.left})",
            exportBounds.right <= callBounds.left
        )

        composeRule.onNodeWithText("Tomek").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Mic").performClick()
        assertEquals(1, micToggles)
    }

    @Test
    fun hiddenCallPanelDoesNotRenderPanelNode() {
        composeRule.setContent {
            PlayWithMyTheme(HubTheme.LIGHT) {
                Box(modifier = Modifier.size(width = 411.dp, height = 800.dp)) {
                    DockedCallContainer(
                        showCallPanel = false,
                        callPanel = { isSidePanel ->
                            DockedCallPanel(
                                peerName = "Anna",
                                eglBaseContext = null,
                                remoteVideoTrack = null,
                                localVideoTrack = null,
                                micEnabled = true,
                                cameraEnabled = false,
                                isSidePanel = isSidePanel,
                                onToggleMic = {},
                                onToggleCamera = {},
                                onDisconnect = {}
                            )
                        }
                    ) {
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
            }
        }

        composeRule.onNodeWithTag("docked_call_panel").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Eksportuj").assertIsDisplayed()
    }
}
