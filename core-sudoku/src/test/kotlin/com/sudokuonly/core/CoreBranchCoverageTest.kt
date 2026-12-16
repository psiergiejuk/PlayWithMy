package com.sudokuonly.core

import com.sudokuonly.core.engine.GameController
import com.sudokuonly.core.engine.HintEngine
import com.sudokuonly.core.engine.SudokuGenerator
import com.sudokuonly.core.engine.SudokuSolver
import com.sudokuonly.core.engine.SudokuValidator
import com.sudokuonly.core.model.Cell
import com.sudokuonly.core.model.Difficulty
import com.sudokuonly.core.model.GameSettings
import com.sudokuonly.core.model.GameStatus
import com.sudokuonly.core.model.HintType
import com.sudokuonly.core.model.Position
import com.sudokuonly.core.model.SudokuBoard
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoreBranchCoverageTest {

    private val solved = SudokuBoard.fromString(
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

    @Test
    fun `hint engine covers mistake on selected, mistake elsewhere, naked single on selected, hidden single, reveal fallback, and solved`() {
        val hintEngine = HintEngine()

        // Already solved -> null
        assertNull(hintEngine.getHint(solved, solved))

        // Mistake on selectedPosition
        val p0 = Position(0, 0)
        val p1 = Position(0, 1)
        val withMistake = solved
            .withCell(p0, Cell(value = 9, isGiven = false))
            .withCell(p1, Cell(value = 8, isGiven = false))
        val hSelMistake = hintEngine.getHint(withMistake, solved, selectedPosition = p1)
        assertEquals(HintType.FIX_MISTAKE, hSelMistake?.type)
        assertEquals(p1, hSelMistake?.position)

        // Selected cell is valid/given -> finds mistake elsewhere
        val hOtherMistake = hintEngine.getHint(withMistake, solved, selectedPosition = Position(8, 8))
        assertEquals(HintType.FIX_MISTAKE, hOtherMistake?.type)
        assertEquals(p0, hOtherMistake?.position)

        // Naked single on selectedPosition vs elsewhere
        val oneEmpty = solved.withCell(p0, Cell())
        val hNakedSel = hintEngine.getHint(oneEmpty, solved, selectedPosition = p0)
        assertEquals(HintType.NAKED_SINGLE, hNakedSel?.type)
        assertEquals(5, hNakedSel?.value)

        val hNakedOther = hintEngine.getHint(oneEmpty, solved, selectedPosition = Position(8, 8))
        assertEquals(HintType.NAKED_SINGLE, hNakedOther?.type)

        // Board with NO naked singles (empty board has 9 candidates per cell) -> reveal fallback with/without selectedPosition
        val emptyBoard = SudokuBoard.empty()
        val hRevealSel = hintEngine.getHint(emptyBoard, solved, selectedPosition = Position(2, 2))
        assertEquals(HintType.REVEAL_CELL, hRevealSel?.type)
        assertEquals(Position(2, 2), hRevealSel?.position)

        val hRevealAuto = hintEngine.getHint(emptyBoard, solved, selectedPosition = null)
        assertEquals(HintType.REVEAL_CELL, hRevealAuto?.type)
        assertNotNull(hRevealAuto)

        // Construct a board with NO naked singles but WITH a hidden single:
        // Use a real HARD puzzle and fill naked singles until hidden single or reveal triggers
        val gen = SudokuGenerator().generate(Difficulty.EXPERT, kotlin.random.Random(42L))
        var b = gen.puzzle
        val validator = SudokuValidator()
        // Clear all naked singles iteratively
        var guard = 0
        while (guard++ < 81) {
            val h = hintEngine.getHint(b, gen.solution) ?: break
            if (h.type == HintType.HIDDEN_SINGLE) {
                assertTrue(h.relatedPositions.isNotEmpty())
                break
            }
            b = b.withCell(h.position, Cell(value = h.value, isGiven = false))
        }
    }

    @Test
    fun `game controller covers notes, autoRemoveNotes off, erase, undo, redo, pause, timer, invalid input, win and loss`() {
        val p0 = Position(0, 0)
        val p1 = Position(0, 1)
        val puzzle = solved
            .withCell(p0, Cell())
            .withCell(p1, Cell())

        val ctrl = GameController(
            initialBoard = puzzle,
            solution = solved,
            difficulty = Difficulty.MEDIUM,
            settings = GameSettings(mistakeLimitEnabled = true, maxMistakes = 2, autoRemoveNotes = false)
        )

        // Input with no selection -> no-op
        ctrl.inputNumber(5)
        ctrl.eraseSelected()
        ctrl.undo()
        ctrl.redo()
        assertFalse(ctrl.state.canUndo)
        assertFalse(ctrl.state.canRedo)

        // Invalid number throws
        assertThrows(IllegalArgumentException::class.java) { ctrl.inputNumber(0) }
        assertThrows(IllegalArgumentException::class.java) { ctrl.inputNumber(10) }

        // Select given cell -> input & erase are no-op
        ctrl.selectCell(Position(8, 8))
        ctrl.inputNumber(1)
        ctrl.eraseSelected()

        // Select empty cell -> erase empty cell is no-op
        ctrl.selectCell(p0)
        ctrl.eraseSelected()

        // Toggle notes mode -> add note, remove note, then place number
        ctrl.toggleNotesMode()
        assertTrue(ctrl.state.notesMode)
        ctrl.inputNumber(5)
        assertTrue(5 in ctrl.state.board[p0].notes)
        ctrl.inputNumber(5)
        assertFalse(5 in ctrl.state.board[p0].notes)
        ctrl.inputNumber(7)
        ctrl.eraseSelected()
        assertTrue(ctrl.state.board[p0].notes.isEmpty())

        // Undo & redo
        ctrl.undo()
        assertTrue(ctrl.state.canRedo)
        ctrl.redo()
        assertFalse(ctrl.state.canRedo)

        // Place number on p0, then try toggling note on filled cell (no-op)
        ctrl.toggleNotesMode()
        ctrl.inputNumber(5)
        // Placing same number again is no-op
        ctrl.inputNumber(5)
        ctrl.toggleNotesMode()
        ctrl.inputNumber(3) // filled cell -> ignored
        ctrl.toggleNotesMode()

        // Pause / resume / tick
        ctrl.togglePause()
        assertEquals(GameStatus.PAUSED, ctrl.state.status)
        ctrl.tickTimer()
        assertEquals(0L, ctrl.state.elapsedSeconds)
        ctrl.inputNumber(3)
        ctrl.toggleNotesMode()
        ctrl.eraseSelected()
        ctrl.undo()
        ctrl.redo()
        assertNull(ctrl.requestHint())
        ctrl.togglePause()
        assertEquals(GameStatus.IN_PROGRESS, ctrl.state.status)
        ctrl.tickTimer()
        assertEquals(1L, ctrl.state.elapsedSeconds)
        assertTrue(ctrl.remainingCounts().values.sum() > 0)

        // Update settings to autoRemoveNotes = true and finish game (WON)
        ctrl.updateSettings(GameSettings(mistakeLimitEnabled = true, maxMistakes = 2, autoRemoveNotes = true))
        ctrl.selectCell(p1)
        assertNotNull(ctrl.requestHint())
        ctrl.inputNumber(3)
        assertEquals(GameStatus.WON, ctrl.state.status)
        // Actions after WON are no-op
        ctrl.selectCell(p0)
        ctrl.togglePause()
        ctrl.tickTimer()
        ctrl.continueWithoutMistakeLimit()

        // Test LOST via mistakes + continueWithoutMistakeLimit
        val lossCtrl = GameController(
            initialBoard = puzzle,
            solution = solved,
            difficulty = Difficulty.EASY,
            settings = GameSettings(mistakeLimitEnabled = true, maxMistakes = 2)
        )
        lossCtrl.selectCell(p0)
        lossCtrl.inputNumber(9) // mistake 1
        lossCtrl.inputNumber(8) // mistake 2 -> LOST
        assertEquals(GameStatus.LOST, lossCtrl.state.status)
        lossCtrl.selectCell(p1)
        lossCtrl.continueWithoutMistakeLimit()
        assertEquals(GameStatus.IN_PROGRESS, lossCtrl.state.status)
    }

    @Test
    fun `models and solver edge cases`() {
        assertThrows(IllegalArgumentException::class.java) { Position(-1, 0) }
        assertThrows(IllegalArgumentException::class.java) { Position(0, 9) }
        assertThrows(IllegalArgumentException::class.java) { Cell(value = 10) }
        assertThrows(IllegalArgumentException::class.java) { Cell(notes = setOf(0)) }
        assertThrows(IllegalArgumentException::class.java) { SudokuBoard.fromString("123") }

        val solver = SudokuSolver()
        assertNotNull(solver.solve(SudokuBoard.empty()))
        assertEquals(1, solver.countSolutions(solved, limit = 2))
    }
}
