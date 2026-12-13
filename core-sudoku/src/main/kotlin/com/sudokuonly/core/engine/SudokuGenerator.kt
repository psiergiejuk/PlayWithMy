package com.sudokuonly.core.engine

import com.sudokuonly.core.model.Cell
import com.sudokuonly.core.model.Difficulty
import com.sudokuonly.core.model.GeneratedPuzzle
import com.sudokuonly.core.model.SudokuBoard
import kotlin.random.Random

class SudokuGenerator(
    private val solver: SudokuSolver = SudokuSolver(),
) {
    private companion object {
        const val MAX_ATTEMPTS = 25
    }

    fun generate(
        difficulty: Difficulty,
        random: Random = Random.Default,
    ): GeneratedPuzzle {
        val targetClues = random.nextInt(difficulty.clueRange.first, difficulty.clueRange.last + 1)

        var bestPuzzleGrid: IntArray? = null
        var bestSolutionGrid: IntArray? = null
        var bestClues = 81

        repeat(MAX_ATTEMPTS) {
            val solutionGrid = solver.generateFullGrid(random)
            val puzzleGrid = solutionGrid.copyOf()
            var clues = 81

            val indices = IntArray(81) { it }
            for (i in 80 downTo 1) {
                val j = random.nextInt(i + 1)
                val tmp = indices[i]
                indices[i] = indices[j]
                indices[j] = tmp
            }

            for (idx in indices) {
                if (clues <= targetClues) break
                val backup = puzzleGrid[idx]
                puzzleGrid[idx] = 0

                if (solver.countSolutions(puzzleGrid, limit = 2) == 1) {
                    clues--
                } else {
                    puzzleGrid[idx] = backup
                }
            }

            if (clues in difficulty.clueRange) {
                return GeneratedPuzzle(
                    puzzle = gridToBoard(puzzleGrid, markNonZeroAsGiven = true),
                    solution = gridToBoard(solutionGrid, markNonZeroAsGiven = true),
                    difficulty = difficulty,
                )
            }

            if (clues < bestClues) {
                bestClues = clues
                bestPuzzleGrid = puzzleGrid
                bestSolutionGrid = solutionGrid
            }
        }

        // Fallback to the closest valid unique puzzle found
        return GeneratedPuzzle(
            puzzle = gridToBoard(bestPuzzleGrid!!, markNonZeroAsGiven = true),
            solution = gridToBoard(bestSolutionGrid!!, markNonZeroAsGiven = true),
            difficulty = difficulty,
        )
    }

    private fun gridToBoard(grid: IntArray, markNonZeroAsGiven: Boolean): SudokuBoard {
        val cells = List(9) { r ->
            List(9) { c ->
                val value = grid[r * 9 + c]
                Cell(value = value, isGiven = markNonZeroAsGiven && value != 0)
            }
        }
        return SudokuBoard(cells)
    }
}
