package com.sudokuonly.core.engine

import com.sudokuonly.core.model.Cell
import com.sudokuonly.core.model.SudokuBoard
import kotlin.random.Random

class SudokuSolver(
    private val validator: SudokuValidator = SudokuValidator(),
) {
    private companion object {
        const val FULL_MASK = 0b1111111110 // bits 1..9
    }

    fun solve(board: SudokuBoard): SudokuBoard? {
        val state = SolverState.fromBoard(board) ?: return null
        if (!state.solveFirst()) return null
        return state.toBoard(board)
    }

    fun countSolutions(board: SudokuBoard, limit: Int = 2): Int {
        require(limit >= 1) { "Limit must be >= 1" }
        val state = SolverState.fromBoard(board) ?: return 0
        return state.countSolutions(limit)
    }

    fun hasUniqueSolution(board: SudokuBoard): Boolean = countSolutions(board, limit = 2) == 1

    internal fun countSolutions(grid: IntArray, limit: Int = 2): Int {
        val state = SolverState.fromArray(grid) ?: return 0
        return state.countSolutions(limit)
    }

    internal fun generateFullGrid(random: Random): IntArray {
        val state = SolverState()
        val solved = state.solveRandomized(random)
        check(solved) { "Failed to generate a full valid Sudoku grid" }
        return state.grid.copyOf()
    }

    private class SolverState {
        val grid = IntArray(81)
        val rowMask = IntArray(9)
        val colMask = IntArray(9)
        val boxMask = IntArray(9)

        private fun boxIndex(r: Int, c: Int): Int = (r / 3) * 3 + (c / 3)

        fun place(idx: Int, digit: Int): Boolean {
            val r = idx / 9
            val c = idx % 9
            val b = boxIndex(r, c)
            val bit = 1 shl digit
            if ((rowMask[r] and bit) != 0 || (colMask[c] and bit) != 0 || (boxMask[b] and bit) != 0) {
                return false
            }
            grid[idx] = digit
            rowMask[r] = rowMask[r] or bit
            colMask[c] = colMask[c] or bit
            boxMask[b] = boxMask[b] or bit
            return true
        }

        private fun remove(idx: Int, digit: Int) {
            val r = idx / 9
            val c = idx % 9
            val b = boxIndex(r, c)
            val bit = (1 shl digit).inv()
            grid[idx] = 0
            rowMask[r] = rowMask[r] and bit
            colMask[c] = colMask[c] and bit
            boxMask[b] = boxMask[b] and bit
        }

        private fun candidatesMask(idx: Int): Int {
            val r = idx / 9
            val c = idx % 9
            val b = boxIndex(r, c)
            return FULL_MASK and (rowMask[r] or colMask[c] or boxMask[b]).inv()
        }

        /**
         * Finds the empty cell with the fewest legal candidates (MRV heuristic).
         * Returns -1 if all cells are filled, or -2 if a dead end (0 candidates) is found.
         */
        private fun selectNextCell(): Int {
            var bestIdx = -1
            var bestCount = 10
            for (i in 0 until 81) {
                if (grid[i] == 0) {
                    val count = Integer.bitCount(candidatesMask(i))
                    if (count == 0) return -2
                    if (count < bestCount) {
                        bestCount = count
                        bestIdx = i
                        if (count == 1) break
                    }
                }
            }
            return bestIdx
        }

        fun solveFirst(): Boolean {
            val idx = selectNextCell()
            if (idx == -1) return true
            if (idx == -2) return false

            var mask = candidatesMask(idx)
            while (mask != 0) {
                val digit = Integer.numberOfTrailingZeros(mask)
                mask = mask and (mask - 1)
                place(idx, digit)
                if (solveFirst()) return true
                remove(idx, digit)
            }
            return false
        }

        fun solveRandomized(random: Random): Boolean {
            val idx = selectNextCell()
            if (idx == -1) return true
            if (idx == -2) return false

            val candidates = IntArray(9)
            var count = 0
            var mask = candidatesMask(idx)
            while (mask != 0) {
                candidates[count++] = Integer.numberOfTrailingZeros(mask)
                mask = mask and (mask - 1)
            }
            // Fisher-Yates shuffle on candidates[0 until count]
            for (i in count - 1 downTo 1) {
                val j = random.nextInt(i + 1)
                val tmp = candidates[i]
                candidates[i] = candidates[j]
                candidates[j] = tmp
            }

            for (i in 0 until count) {
                val digit = candidates[i]
                place(idx, digit)
                if (solveRandomized(random)) return true
                remove(idx, digit)
            }
            return false
        }

        fun countSolutions(limit: Int): Int {
            val idx = selectNextCell()
            if (idx == -1) return 1
            if (idx == -2) return 0

            var total = 0
            var mask = candidatesMask(idx)
            while (mask != 0) {
                val digit = Integer.numberOfTrailingZeros(mask)
                mask = mask and (mask - 1)
                place(idx, digit)
                total += countSolutions(limit - total)
                remove(idx, digit)
                if (total >= limit) return total
            }
            return total
        }

        fun toBoard(original: SudokuBoard): SudokuBoard {
            val cells = List(9) { r ->
                List(9) { c ->
                    val orig = original[r, c]
                    Cell(value = grid[r * 9 + c], isGiven = orig.isGiven, notes = emptySet())
                }
            }
            return SudokuBoard(cells)
        }

        companion object {
            fun fromBoard(board: SudokuBoard): SolverState? {
                val state = SolverState()
                for (r in 0..8) {
                    for (c in 0..8) {
                        val value = board[r, c].value
                        if (value != 0 && !state.place(r * 9 + c, value)) {
                            return null
                        }
                    }
                }
                return state
            }

            fun fromArray(grid: IntArray): SolverState? {
                val state = SolverState()
                for (i in 0 until 81) {
                    val value = grid[i]
                    if (value != 0 && !state.place(i, value)) {
                        return null
                    }
                }
                return state
            }
        }
    }
}
