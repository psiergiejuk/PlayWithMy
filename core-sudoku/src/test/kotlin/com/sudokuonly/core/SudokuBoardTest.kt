package com.sudokuonly.core

import com.sudokuonly.core.model.Cell
import com.sudokuonly.core.model.Position
import com.sudokuonly.core.model.SudokuBoard
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SudokuBoardTest {

    @Test
    fun `position computes box coordinates accurately`() {
        assertEquals(0, Position(0, 0).boxIndex)
        assertEquals(4, Position(4, 4).boxIndex)
        assertEquals(8, Position(8, 8).boxIndex)
        assertEquals(2, Position(1, 7).boxIndex)
    }

    @Test
    fun `position rejects out-of-bounds coordinates`() {
        assertThrows(IllegalArgumentException::class.java) { Position(-1, 0) }
        assertThrows(IllegalArgumentException::class.java) { Position(0, 9) }
    }

    @Test
    fun `cell rejects invalid value or notes`() {
        assertThrows(IllegalArgumentException::class.java) { Cell(value = 10) }
        assertThrows(IllegalArgumentException::class.java) { Cell(notes = setOf(0, 1)) }
    }

    @Test
    fun `board parses compact string with dots and digits`() {
        val raw =
            "53..7...." +
                "6..195..." +
                ".98....6." +
                "8...6...3" +
                "4..8.3..1" +
                "7...2...6" +
                ".6....28." +
                "...419..5" +
                "....8..79"

        val board = SudokuBoard.fromString(raw)

        assertEquals(5, board[0, 0].value)
        assertTrue(board[0, 0].isGiven)
        assertEquals(0, board[0, 2].value)
        assertFalse(board[0, 2].isGiven)
        assertEquals(30, board.filledCount())
        assertEquals(raw.replace('.', '0'), board.toCompactString())
    }

    @Test
    fun `withCell returns new immutable board without mutating original`() {
        val original = SudokuBoard.empty()
        val pos = Position(2, 3)

        val updated = original.withCell(pos, Cell(value = 7, notes = emptySet()))

        assertEquals(0, original[pos].value)
        assertEquals(7, updated[pos].value)
    }
}
