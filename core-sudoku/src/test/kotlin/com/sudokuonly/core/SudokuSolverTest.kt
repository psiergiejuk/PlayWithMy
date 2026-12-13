package com.sudokuonly.core

import com.sudokuonly.core.engine.SudokuSolver
import com.sudokuonly.core.engine.SudokuValidator
import com.sudokuonly.core.model.Cell
import com.sudokuonly.core.model.Position
import com.sudokuonly.core.model.SudokuBoard
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SudokuSolverTest {

    private val validator = SudokuValidator()
    private val solver = SudokuSolver(validator)

    private val classicPuzzle = SudokuBoard.fromString(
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

    private val classicSolution =
        "534678912" +
            "672195348" +
            "198342567" +
            "859761423" +
            "426853791" +
            "713924856" +
            "961537284" +
            "287419635" +
            "345286179"

    private val hardPuzzle = SudokuBoard.fromString(
        "8........" +
            "..36....." +
            ".7..9.2.." +
            ".5...7..." +
            "....457.." +
            "...1...3." +
            "..1....68" +
            "..85...1." +
            ".9....4.."
    )

    @Test
    fun `solves classic puzzle to exact expected solution`() {
        val solved = solver.solve(classicPuzzle)

        assertNotNull(solved)
        assertEquals(classicSolution, solved!!.toCompactString())
        assertTrue(validator.isSolved(solved))
    }

    @Test
    fun `solves very hard puzzle cleanly`() {
        val solved = solver.solve(hardPuzzle)

        assertNotNull(solved)
        assertTrue(validator.isSolved(solved!!))
        assertTrue(solver.hasUniqueSolution(hardPuzzle))
    }

    @Test
    fun `returns null for unsolvable puzzle with conflicting givens`() {
        val invalid = classicPuzzle.withCell(Position(0, 2), Cell(value = 5, isGiven = true))

        assertNull(solver.solve(invalid))
        assertEquals(0, solver.countSolutions(invalid, limit = 2))
        assertFalse(solver.hasUniqueSolution(invalid))
    }

    @Test
    fun `detects multiple solutions on under-constrained board`() {
        val empty = SudokuBoard.empty()

        assertEquals(2, solver.countSolutions(empty, limit = 2))
        assertFalse(solver.hasUniqueSolution(empty))
    }
}
