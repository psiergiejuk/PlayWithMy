package com.sudokuonly.core

import com.sudokuonly.core.engine.GameController
import com.sudokuonly.core.model.Cell
import com.sudokuonly.core.model.Difficulty
import com.sudokuonly.core.model.GameSettings
import com.sudokuonly.core.model.GameStatus
import com.sudokuonly.core.model.Position
import com.sudokuonly.core.model.SudokuBoard
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GameControllerTest {

    private val solution = SudokuBoard.fromString(
        "534678912" +
            "672195348" +
            "198342567" +
            "859761423" +
            "426853791" +
            "713924856" +
            "961537284" +
            "287419635" +
            "345286179"
    )

    private val almostSolved = solution
        .withCell(Position(0, 2), Cell(value = 0, isGiven = false)) // solution = 4
        .withCell(Position(0, 3), Cell(value = 0, isGiven = false)) // solution = 6

    @Test
    fun `cannot overwrite a given cell`() {
        val controller = GameController(almostSolved, solution, Difficulty.EASY)
        controller.selectCell(Position(0, 0)) // given 5

        controller.inputNumber(9)

        assertEquals(5, controller.state.board[0, 0].value)
        assertEquals(0, controller.state.mistakes)
    }

    @Test
    fun `entering correct final numbers transitions status to WON`() {
        val controller = GameController(almostSolved, solution, Difficulty.EASY)

        controller.selectCell(Position(0, 2))
        controller.inputNumber(4)
        assertEquals(GameStatus.IN_PROGRESS, controller.state.status)

        controller.selectCell(Position(0, 3))
        controller.inputNumber(6)
        assertEquals(GameStatus.WON, controller.state.status)
    }

    @Test
    fun `entering wrong numbers increments mistakes and triggers LOST at limit`() {
        val settings = GameSettings(mistakeLimitEnabled = true, maxMistakes = 2)
        val controller = GameController(almostSolved, solution, Difficulty.EASY, settings)
        controller.selectCell(Position(0, 2))

        controller.inputNumber(9) // mistake 1
        assertEquals(1, controller.state.mistakes)
        assertEquals(GameStatus.IN_PROGRESS, controller.state.status)

        controller.inputNumber(8) // mistake 2 -> LOST
        assertEquals(2, controller.state.mistakes)
        assertEquals(GameStatus.LOST, controller.state.status)
    }

    @Test
    fun `unlimited mistakes setting never triggers LOST`() {
        val settings = GameSettings(mistakeLimitEnabled = false, maxMistakes = 1)
        val controller = GameController(almostSolved, solution, Difficulty.EASY, settings)
        controller.selectCell(Position(0, 2))

        controller.inputNumber(9)
        controller.inputNumber(8)

        assertEquals(2, controller.state.mistakes)
        assertEquals(GameStatus.IN_PROGRESS, controller.state.status)
    }

    @Test
    fun `notes mode toggles candidates and auto-removes peer notes when digit is placed`() {
        val settings = GameSettings(autoRemoveNotes = true)
        val controller = GameController(almostSolved, solution, Difficulty.EASY, settings)

        controller.toggleNotesMode()
        assertTrue(controller.state.notesMode)

        controller.selectCell(Position(0, 3))
        controller.inputNumber(4)
        controller.inputNumber(6)
        assertEquals(setOf(4, 6), controller.state.board[0, 3].notes)

        // Toggle notes off and place 4 in peer cell (0, 2)
        controller.toggleNotesMode()
        controller.selectCell(Position(0, 2))
        controller.inputNumber(4)

        // Note '4' should be automatically removed from (0, 3), leaving only '6'
        assertEquals(setOf(6), controller.state.board[0, 3].notes)
    }

    @Test
    fun `undo and redo restore previous and next board states`() {
        val controller = GameController(almostSolved, solution, Difficulty.EASY)
        controller.selectCell(Position(0, 2))

        assertFalse(controller.state.canUndo)
        controller.inputNumber(4)
        assertTrue(controller.state.canUndo)
        assertEquals(4, controller.state.board[0, 2].value)

        controller.undo()
        assertEquals(0, controller.state.board[0, 2].value)
        assertTrue(controller.state.canRedo)

        controller.redo()
        assertEquals(4, controller.state.board[0, 2].value)
    }

    @Test
    fun `pause stops timer from ticking`() {
        val controller = GameController(almostSolved, solution, Difficulty.EASY)

        controller.tickTimer()
        assertEquals(1L, controller.state.elapsedSeconds)

        controller.togglePause()
        assertEquals(GameStatus.PAUSED, controller.state.status)

        controller.tickTimer()
        assertEquals(1L, controller.state.elapsedSeconds)

        controller.togglePause()
        assertEquals(GameStatus.IN_PROGRESS, controller.state.status)
    }

    @Test
    fun `remainingCounts tracks how many instances of each digit are left`() {
        val controller = GameController(almostSolved, solution, Difficulty.EASY)

        val remaining = controller.remainingCounts()

        assertEquals(1, remaining[4])
        assertEquals(1, remaining[6])
        assertEquals(0, remaining[5])
    }

    @Test
    fun `requestHint increments hintsUsed and returns a hint`() {
        val controller = GameController(almostSolved, solution, Difficulty.EASY)

        val hint = controller.requestHint()

        assertNotNull(hint)
        assertEquals(1, controller.state.hintsUsed)
    }
}
