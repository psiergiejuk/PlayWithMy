package com.tictactoeonly.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.playwithmy.app.data.HubTheme
import com.playwithmy.app.ui.PlayWithMyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TicTacToeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun controllerDetectsWinDrawUndoAndTracksScore() {
        val ctrl = TicTacToeController(mode = TttMode.TWO_PLAYERS)
        assertTrue(ctrl.playCell(0)) // X
        assertFalse(ctrl.playCell(0)) // already occupied
        assertTrue(ctrl.playCell(3)) // O
        assertTrue(ctrl.playCell(1)) // X
        assertTrue(ctrl.playCell(4)) // O
        assertTrue(ctrl.playCell(2)) // X wins top row [0, 1, 2]

        assertEquals(TttStatus.X_WON, ctrl.state.status)
        assertEquals(listOf(0, 1, 2), ctrl.state.winningLine)
        assertEquals(1, ctrl.state.xWins)
        assertEquals(0, ctrl.state.oWins)
        assertFalse(ctrl.playCell(8)) // game over

        // New round keeps score and resets board
        ctrl.newRound()
        assertEquals(TttStatus.IN_PROGRESS, ctrl.state.status)
        assertEquals(1, ctrl.state.xWins)
        assertTrue(ctrl.state.cells.all { it == null })

        // Play to draw: X O X / X X O / O X O
        val drawMoves = listOf(0, 1, 2, 5, 3, 6, 4, 8, 7)
        drawMoves.forEach { assertTrue(ctrl.playCell(it)) }
        assertEquals(TttStatus.DRAW, ctrl.state.status)
        assertEquals(1, ctrl.state.draws)

        // Undo reverts last move
        assertTrue(ctrl.undo())
        assertEquals(TttStatus.IN_PROGRESS, ctrl.state.status)
        assertEquals(null, ctrl.state.cells[7])
    }

    @Test
    fun expertAiBlocksWinsAndNeverLoses() {
        val ai = TicTacToeAi(Random(123))

        // Must take immediate winning move for O at index 5
        val winBoard = listOf(
            TttMark.X, TttMark.X, null,
            TttMark.O, TttMark.O, null,
            TttMark.X, null, null
        )
        assertEquals(5, ai.chooseMove(winBoard, TttMark.O, TttDifficulty.EXPERT))

        // Must block X's immediate winning threat at index 2
        val blockBoard = listOf(
            TttMark.X, TttMark.X, null,
            TttMark.O, null, null,
            null, null, null
        )
        assertEquals(2, ai.chooseMove(blockBoard, TttMark.O, TttDifficulty.EXPERT))

        // Exhaustive check: Expert AI playing O never loses against any X opening
        for (opening in 0..8) {
            val rng = Random(opening + 10)
            val ctrl = TicTacToeController(mode = TttMode.VS_AI, difficulty = TttDifficulty.EXPERT, ai = TicTacToeAi(rng))
            ctrl.playCell(opening)
            while (!ctrl.state.isGameOver) {
                if (ctrl.state.currentTurn == TttMark.O) {
                    assertNotNull(ctrl.playAiTurn())
                } else {
                    val empty = ctrl.state.cells.indices.filter { ctrl.state.cells[it] == null }
                    ctrl.playCell(empty.random(rng))
                }
            }
            assertNotEquals("Expert AI (O) must never lose!", TttStatus.X_WON, ctrl.state.status)
        }
    }

    @Test
    fun uiAllowsClickingCellsSwitchingModeDifficultyAndReset() {
        var clickedCell = -1
        var selectedMode: TttMode? = null
        var selectedDiff: TttDifficulty? = null
        var resetClicks = 0

        composeRule.setContent {
            PlayWithMyTheme(HubTheme.LIGHT) {
                TicTacToeScreen(
                    isPl = true,
                    state = TttState(mode = TttMode.VS_AI, difficulty = TttDifficulty.MEDIUM),
                    onBack = {},
                    onCellClick = { clickedCell = it },
                    onUndo = {},
                    onNewRound = { resetClicks++ },
                    onSelectMode = { selectedMode = it },
                    onSelectDifficulty = { selectedDiff = it }
                )
            }
        }

        composeRule.onNodeWithText("Kółko i Krzyżyk").assertIsDisplayed()
        composeRule.onNodeWithText("Komputer").assertIsDisplayed()
        composeRule.onNodeWithText("2 graczy").assertIsDisplayed()
        composeRule.onNodeWithText("Ekspert").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("cell_4").performScrollTo().performClick()
        assertEquals(4, clickedCell)

        composeRule.onNodeWithText("Ekspert").performScrollTo().performClick()
        assertEquals(TttDifficulty.EXPERT, selectedDiff)

        composeRule.onNodeWithText("2 graczy").performScrollTo().performClick()
        assertEquals(TttMode.TWO_PLAYERS, selectedMode)

        composeRule.onNodeWithContentDescription("Nowa runda").performClick()
        assertEquals(1, resetClicks)
    }

    @Test
    fun rulesDetectAllEightWinningLinesAndFullBoardAiReturnsNull() {
        for (line in TicTacToeRules.WIN_LINES) {
            val boardX = MutableList<TttMark?>(9) { null }
            line.forEach { boardX[it] = TttMark.X }
            val (statusX, winLineX) = TicTacToeRules.evaluate(boardX)
            assertEquals(TttStatus.X_WON, statusX)
            assertEquals(line, winLineX)

            val boardO = MutableList<TttMark?>(9) { null }
            line.forEach { boardO[it] = TttMark.O }
            val (statusO, winLineO) = TicTacToeRules.evaluate(boardO)
            assertEquals(TttStatus.O_WON, statusO)
            assertEquals(line, winLineO)
        }

        val ai = TicTacToeAi(Random(99))
        val fullBoard = List(9) { if (it % 2 == 0) TttMark.X else TttMark.O }
        for (diff in TttDifficulty.entries) {
            assertEquals(null, ai.chooseMove(fullBoard, TttMark.O, diff))
        }

        // Every difficulty returns a valid empty cell on a fresh board
        val emptyBoard = List<TttMark?>(9) { null }
        for (diff in TttDifficulty.entries) {
            val move = ai.chooseMove(emptyBoard, TttMark.X, diff)
            assertNotNull(move)
            assertTrue(move!! in 0..8)
        }
    }

    @Test
    fun vsAiUndoRollsBackBothPlayerAndAiMovesAndModeResetWorks() {
        val ctrl = TicTacToeController(mode = TttMode.VS_AI, difficulty = TttDifficulty.MEDIUM, ai = TicTacToeAi(Random(3)))
        assertFalse(ctrl.undo())
        assertTrue(ctrl.playCell(4)) // X
        assertNotNull(ctrl.playAiTurn()) // O
        assertEquals(2, ctrl.state.moveHistory.size)
        assertEquals(TttMark.X, ctrl.state.currentTurn)

        // Undo in VS_AI removes both AI's reply and X's move
        assertTrue(ctrl.undo())
        assertEquals(0, ctrl.state.moveHistory.size)
        assertEquals(TttMark.X, ctrl.state.currentTurn)

        ctrl.setDifficulty(TttDifficulty.EXPERT)
        assertEquals(TttDifficulty.EXPERT, ctrl.state.difficulty)

        ctrl.setMode(TttMode.TWO_PLAYERS)
        assertEquals(TttMode.TWO_PLAYERS, ctrl.state.mode)

        // ViewModel holds controller state cleanly
        val vm = TicTacToeViewModel()
        assertTrue(vm.controller.playCell(0))
        assertEquals(TttMark.X, vm.controller.state.cells[0])
    }

    @Test
    fun uiDisplaysWinBannerPlayAgainButtonAndEnglishLabels() {
        var playAgainClicks = 0
        val wonState = TttState(
            cells = listOf(
                TttMark.X, TttMark.X, TttMark.X,
                TttMark.O, TttMark.O, null,
                null, null, null
            ),
            status = TttStatus.X_WON,
            winningLine = listOf(0, 1, 2),
            xWins = 2,
            oWins = 1,
            draws = 1,
            mode = TttMode.VS_AI,
            difficulty = TttDifficulty.HARD
        )

        composeRule.setContent {
            PlayWithMyTheme(HubTheme.DARK) {
                TicTacToeScreen(
                    isPl = false,
                    state = wonState,
                    onBack = {},
                    onCellClick = {},
                    onNewRound = { playAgainClicks++ }
                )
            }
        }

        composeRule.onNodeWithText("Tic-Tac-Toe").assertIsDisplayed()
        composeRule.onNodeWithText("You (X) wins!").assertIsDisplayed()
        composeRule.onNodeWithText("Play again").performScrollTo().performClick()
        assertEquals(1, playAgainClicks)
    }
}
