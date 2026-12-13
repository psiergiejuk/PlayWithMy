package com.fouronly.core

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class ConnectFourAi(
    private val random: Random = Random.Default
) {

    fun chooseMove(
        board: ConnectFourBoard,
        aiPlayer: Player,
        difficulty: AiDifficulty
    ): Int? {
        val validCols = board.availableColumns()
        if (validCols.isEmpty()) return null

        val rows = board.rows
        val cols = board.cols
        val grid = IntArray(rows * cols)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                grid[r * cols + c] = when (board.cellAt(r, c)) {
                    Player.PLAYER_1 -> 1
                    Player.PLAYER_2 -> 2
                    null -> 0
                }
            }
        }

        val aiCode = if (aiPlayer == Player.PLAYER_1) 1 else 2
        val oppCode = if (aiCode == 1) 2 else 1
        val colOrder = centerFirstOrder(cols).filter { grid[it] == 0 }

        if (difficulty == AiDifficulty.EASY) {
            // Easy AI occasionally spots an immediate win, otherwise plays randomly
            val winningCol = findImmediateWin(grid, rows, cols, colOrder, aiCode)
            if (winningCol != null && random.nextFloat() < 0.45f) return winningCol
            return validCols[random.nextInt(validCols.size)]
        }

        // Immediate winning move
        findImmediateWin(grid, rows, cols, colOrder, aiCode)?.let { return it }

        // Immediate block of opponent winning threat
        findImmediateWin(grid, rows, cols, colOrder, oppCode)?.let { return it }

        var bestScore = Int.MIN_VALUE
        var bestCol = colOrder.first()
        var alpha = Int.MIN_VALUE + 1
        val beta = Int.MAX_VALUE

        for (col in colOrder) {
            val row = drop(grid, rows, cols, col, aiCode)
            val score = minimax(
                grid = grid,
                rows = rows,
                cols = cols,
                colOrder = colOrder,
                depth = difficulty.searchDepth - 1,
                alphaInitial = alpha,
                betaInitial = beta,
                maximizing = false,
                aiCode = aiCode,
                oppCode = oppCode
            )
            undo(grid, cols, row, col)

            if (score > bestScore) {
                bestScore = score
                bestCol = col
            }
            alpha = max(alpha, bestScore)
        }

        return bestCol
    }

    private fun minimax(
        grid: IntArray,
        rows: Int,
        cols: Int,
        colOrder: List<Int>,
        depth: Int,
        alphaInitial: Int,
        betaInitial: Int,
        maximizing: Boolean,
        aiCode: Int,
        oppCode: Int
    ): Int {
        if (hasWin(grid, rows, cols, aiCode)) return WIN_SCORE + depth
        if (hasWin(grid, rows, cols, oppCode)) return -WIN_SCORE - depth

        val openCols = colOrder.filter { grid[it] == 0 }
        if (openCols.isEmpty()) return 0
        if (depth <= 0) return evaluatePosition(grid, rows, cols, aiCode, oppCode)

        var alpha = alphaInitial
        var beta = betaInitial

        return if (maximizing) {
            var value = Int.MIN_VALUE + 1
            for (col in openCols) {
                val row = drop(grid, rows, cols, col, aiCode)
                val childScore = minimax(
                    grid, rows, cols, colOrder, depth - 1, alpha, beta, false, aiCode, oppCode
                )
                undo(grid, cols, row, col)
                value = max(value, childScore)
                alpha = max(alpha, value)
                if (alpha >= beta) break
            }
            value
        } else {
            var value = Int.MAX_VALUE
            for (col in openCols) {
                val row = drop(grid, rows, cols, col, oppCode)
                val childScore = minimax(
                    grid, rows, cols, colOrder, depth - 1, alpha, beta, true, aiCode, oppCode
                )
                undo(grid, cols, row, col)
                value = min(value, childScore)
                beta = min(beta, value)
                if (alpha >= beta) break
            }
            value
        }
    }

    private fun findImmediateWin(
        grid: IntArray,
        rows: Int,
        cols: Int,
        colOrder: List<Int>,
        playerCode: Int
    ): Int? {
        for (col in colOrder) {
            if (grid[col] != 0) continue
            val row = drop(grid, rows, cols, col, playerCode)
            val wins = hasWin(grid, rows, cols, playerCode)
            undo(grid, cols, row, col)
            if (wins) return col
        }
        return null
    }

    private fun drop(grid: IntArray, rows: Int, cols: Int, col: Int, playerCode: Int): Int {
        for (r in rows - 1 downTo 0) {
            val idx = r * cols + col
            if (grid[idx] == 0) {
                grid[idx] = playerCode
                return r
            }
        }
        error("Column $col is full")
    }

    private fun undo(grid: IntArray, cols: Int, row: Int, col: Int) {
        grid[row * cols + col] = 0
    }

    private fun hasWin(grid: IntArray, rows: Int, cols: Int, p: Int): Boolean {
        // Horizontal
        for (r in 0 until rows) {
            val base = r * cols
            for (c in 0..cols - 4) {
                if (grid[base + c] == p &&
                    grid[base + c + 1] == p &&
                    grid[base + c + 2] == p &&
                    grid[base + c + 3] == p
                ) return true
            }
        }
        // Vertical
        for (c in 0 until cols) {
            for (r in 0..rows - 4) {
                if (grid[r * cols + c] == p &&
                    grid[(r + 1) * cols + c] == p &&
                    grid[(r + 2) * cols + c] == p &&
                    grid[(r + 3) * cols + c] == p
                ) return true
            }
        }
        // Diagonal down-right
        for (r in 0..rows - 4) {
            for (c in 0..cols - 4) {
                if (grid[r * cols + c] == p &&
                    grid[(r + 1) * cols + c + 1] == p &&
                    grid[(r + 2) * cols + c + 2] == p &&
                    grid[(r + 3) * cols + c + 3] == p
                ) return true
            }
        }
        // Diagonal up-right
        for (r in 3 until rows) {
            for (c in 0..cols - 4) {
                if (grid[r * cols + c] == p &&
                    grid[(r - 1) * cols + c + 1] == p &&
                    grid[(r - 2) * cols + c + 2] == p &&
                    grid[(r - 3) * cols + c + 3] == p
                ) return true
            }
        }
        return false
    }

    private fun evaluatePosition(
        grid: IntArray,
        rows: Int,
        cols: Int,
        ai: Int,
        opp: Int
    ): Int {
        var score = 0

        // Center column preference
        val centerCol = cols / 2
        for (r in 0 until rows) {
            when (grid[r * cols + centerCol]) {
                ai -> score += 6
                opp -> score -= 6
            }
        }

        // Horizontal windows
        for (r in 0 until rows) {
            val base = r * cols
            for (c in 0..cols - 4) {
                score += scoreWindow(
                    grid[base + c], grid[base + c + 1], grid[base + c + 2], grid[base + c + 3],
                    ai, opp
                )
            }
        }
        // Vertical windows
        for (c in 0 until cols) {
            for (r in 0..rows - 4) {
                score += scoreWindow(
                    grid[r * cols + c],
                    grid[(r + 1) * cols + c],
                    grid[(r + 2) * cols + c],
                    grid[(r + 3) * cols + c],
                    ai, opp
                )
            }
        }
        // Diagonal down-right windows
        for (r in 0..rows - 4) {
            for (c in 0..cols - 4) {
                score += scoreWindow(
                    grid[r * cols + c],
                    grid[(r + 1) * cols + c + 1],
                    grid[(r + 2) * cols + c + 2],
                    grid[(r + 3) * cols + c + 3],
                    ai, opp
                )
            }
        }
        // Diagonal up-right windows
        for (r in 3 until rows) {
            for (c in 0..cols - 4) {
                score += scoreWindow(
                    grid[r * cols + c],
                    grid[(r - 1) * cols + c + 1],
                    grid[(r - 2) * cols + c + 2],
                    grid[(r - 3) * cols + c + 3],
                    ai, opp
                )
            }
        }

        return score
    }

    private fun scoreWindow(a: Int, b: Int, c: Int, d: Int, ai: Int, opp: Int): Int {
        var aiCount = 0
        var oppCount = 0
        if (a == ai) aiCount++ else if (a == opp) oppCount++
        if (b == ai) aiCount++ else if (b == opp) oppCount++
        if (c == ai) aiCount++ else if (c == opp) oppCount++
        if (d == ai) aiCount++ else if (d == opp) oppCount++

        if (aiCount > 0 && oppCount > 0) return 0
        return when {
            aiCount == 3 -> 14
            aiCount == 2 -> 4
            oppCount == 3 -> -16
            oppCount == 2 -> -4
            else -> 0
        }
    }

    private fun centerFirstOrder(cols: Int): List<Int> {
        val center = cols / 2
        return (0 until cols).sortedBy { kotlin.math.abs(it - center) }
    }

    companion object {
        private const val WIN_SCORE = 100_000
    }
}
