package com.sudokuonly.core

import com.sudokuonly.core.engine.SudokuValidator
import com.sudokuonly.core.model.Cell
import com.sudokuonly.core.model.Position
import com.sudokuonly.core.model.SudokuBoard
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SudokuValidatorTest {

    private val validator = SudokuValidator()

    private val validSolvedBoard = SudokuBoard.fromString(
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

    private val validPartialBoard = SudokuBoard.fromString(
        "53..7...." +
            "6..195..." +
            ".98....6." +
            "8...6...3" +
            "4..8.3..1" +
            "7...2...6" +
            ".6....28." +
            "...419..5" +
            "....8..79"
    )

    @Test
    fun `valid solved board has no conflicts and isSolved returns true`() {
        assertTrue(validator.findConflicts(validSolvedBoard).isEmpty())
        assertTrue(validator.isBoardValid(validSolvedBoard))
        assertTrue(validator.isSolved(validSolvedBoard))
    }

    @Test
    fun `valid partial board is valid but not solved`() {
        assertTrue(validator.isBoardValid(validPartialBoard))
        assertFalse(validator.isSolved(validPartialBoard))
    }

    @Test
    fun `detects row conflict and returns both conflicting positions`() {
        val board = validPartialBoard.withCell(Position(0, 2), Cell(value = 5))

        val conflicts = validator.findConflicts(board)

        assertTrue(Position(0, 0) in conflicts)
        assertTrue(Position(0, 2) in conflicts)
        assertFalse(validator.isBoardValid(board))
    }

    @Test
    fun `detects column conflict`() {
        val board = validPartialBoard.withCell(Position(2, 0), Cell(value = 6))

        val conflicts = validator.findConflicts(board)

        assertTrue(Position(1, 0) in conflicts)
        assertTrue(Position(2, 0) in conflicts)
    }

    @Test
    fun `detects 3x3 box conflict`() {
        val board = validPartialBoard.withCell(Position(1, 1), Cell(value = 9))

        val conflicts = validator.findConflicts(board)

        assertTrue(Position(1, 1) in conflicts)
        assertTrue(Position(2, 1) in conflicts)
    }

    @Test
    fun `isValidPlacement checks row, column, and 3x3 box`() {
        assertTrue(validator.isValidPlacement(validPartialBoard, Position(0, 2), 4))
        assertFalse(validator.isValidPlacement(validPartialBoard, Position(0, 2), 5)) // row
        assertFalse(validator.isValidPlacement(validPartialBoard, Position(0, 2), 8)) // box
    }

    @Test
    fun `getCandidates returns exact allowed digits for an empty cell`() {
        // Row 0 has: 5, 3, 7; Col 2 has: 8; Box 0 has: 5, 3, 6, 9, 8
        // Remaining for (0, 2): 1, 2, 4
        val candidates = validator.getCandidates(validPartialBoard, Position(0, 2))
        assertEquals(setOf(1, 2, 4), candidates)
    }
}
