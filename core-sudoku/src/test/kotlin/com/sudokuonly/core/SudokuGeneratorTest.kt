package com.sudokuonly.core

import com.sudokuonly.core.engine.SudokuGenerator
import com.sudokuonly.core.engine.SudokuSolver
import com.sudokuonly.core.engine.SudokuValidator
import com.sudokuonly.core.model.Difficulty
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import kotlin.random.Random

class SudokuGeneratorTest {

    private val validator = SudokuValidator()
    private val solver = SudokuSolver(validator)
    private val generator = SudokuGenerator(solver)

    @ParameterizedTest
    @EnumSource(Difficulty::class)
    fun `generates valid unique puzzle within clue range for every difficulty`(difficulty: Difficulty) {
        val generated = generator.generate(difficulty, Random(42L + difficulty.ordinal))

        assertEquals(difficulty, generated.difficulty)
        assertTrue(validator.isSolved(generated.solution), "Solution must be completely solved and valid")
        assertTrue(
            generated.puzzle.filledCount() in difficulty.clueRange,
            "Expected clue count in ${difficulty.clueRange}, got ${generated.puzzle.filledCount()}"
        )
        assertTrue(solver.hasUniqueSolution(generated.puzzle), "Generated puzzle must have a unique solution")

        // All non-empty puzzle cells must be marked as given and match the solution
        for (r in 0..8) {
            for (c in 0..8) {
                val cell = generated.puzzle[r, c]
                if (cell.isFilled) {
                    assertTrue(cell.isGiven, "Initial clue at ($r, $c) must be marked as given")
                    assertEquals(generated.solution[r, c].value, cell.value)
                }
            }
        }
    }

    @Test
    fun `generation is deterministic when given the same seed`() {
        val first = generator.generate(Difficulty.MEDIUM, Random(12345L))
        val second = generator.generate(Difficulty.MEDIUM, Random(12345L))

        assertEquals(first.puzzle.toCompactString(), second.puzzle.toCompactString())
        assertEquals(first.solution.toCompactString(), second.solution.toCompactString())
    }
}
