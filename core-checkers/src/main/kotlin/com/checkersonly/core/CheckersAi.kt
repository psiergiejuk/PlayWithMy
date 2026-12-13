package com.checkersonly.core

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class CheckersAi(
    private val random: Random = Random.Default
) {

    fun chooseMove(
        board: CheckersBoard,
        aiPlayer: Player,
        difficulty: AiDifficulty
    ): CheckersMove? {
        val moves = MoveGenerator.generateMoves(board, aiPlayer)
        if (moves.isEmpty()) return null
        if (moves.size == 1) return moves.first()

        if (difficulty == AiDifficulty.EASY) {
            val captures = moves.filter { it.isCapture }
            if (captures.isNotEmpty()) return captures[random.nextInt(captures.size)]
            return moves[random.nextInt(moves.size)]
        }

        // Order captures and multi-jumps first for stronger Alpha-Beta pruning
        val orderedMoves = moves.sortedByDescending { it.captured.size }
        var bestScore = Int.MIN_VALUE
        val bestMoves = mutableListOf<CheckersMove>()
        var alpha = Int.MIN_VALUE + 1
        val beta = Int.MAX_VALUE

        for (move in orderedMoves) {
            val nextBoard = board.applyMove(move)
            val score = minimax(
                board = nextBoard,
                currentPlayer = aiPlayer.opponent(),
                aiPlayer = aiPlayer,
                depth = difficulty.searchDepth - 1,
                alphaInit = alpha,
                betaInit = beta
            )
            if (score > bestScore) {
                bestScore = score
                bestMoves.clear()
                bestMoves += move
            } else if (score == bestScore) {
                bestMoves += move
            }
            alpha = max(alpha, bestScore)
        }

        return bestMoves[random.nextInt(bestMoves.size)]
    }

    private fun minimax(
        board: CheckersBoard,
        currentPlayer: Player,
        aiPlayer: Player,
        depth: Int,
        alphaInit: Int,
        betaInit: Int
    ): Int {
        val moves = MoveGenerator.generateMoves(board, currentPlayer)
        if (moves.isEmpty()) {
            return if (currentPlayer == aiPlayer) -WIN_SCORE - depth else WIN_SCORE + depth
        }
        if (depth <= 0) {
            return evaluate(board, aiPlayer)
        }

        var alpha = alphaInit
        var beta = betaInit
        val maximizing = currentPlayer == aiPlayer
        val ordered = moves.sortedByDescending { it.captured.size }

        return if (maximizing) {
            var value = Int.MIN_VALUE + 1
            for (move in ordered) {
                val child = minimax(
                    board = board.applyMove(move),
                    currentPlayer = currentPlayer.opponent(),
                    aiPlayer = aiPlayer,
                    depth = depth - 1,
                    alphaInit = alpha,
                    betaInit = beta
                )
                value = max(value, child)
                alpha = max(alpha, value)
                if (alpha >= beta) break
            }
            value
        } else {
            var value = Int.MAX_VALUE
            for (move in ordered) {
                val child = minimax(
                    board = board.applyMove(move),
                    currentPlayer = currentPlayer.opponent(),
                    aiPlayer = aiPlayer,
                    depth = depth - 1,
                    alphaInit = alpha,
                    betaInit = beta
                )
                value = min(value, child)
                beta = min(beta, value)
                if (alpha >= beta) break
            }
            value
        }
    }

    private fun evaluate(board: CheckersBoard, aiPlayer: Player): Int {
        var score = 0
        for (r in 0 until CheckersBoard.SIZE) {
            for (c in 0 until CheckersBoard.SIZE) {
                val piece = board.cells[r][c] ?: continue
                val base = if (piece.isKing) KING_VALUE else MAN_VALUE
                val centerBonus = if (r in 2..5 && c in 2..5) 12 else 0
                val advanceBonus = if (!piece.isKing) {
                    if (piece.owner == Player.WHITE) (7 - r) * 5 else r * 5
                } else {
                    0
                }
                val pieceScore = base + centerBonus + advanceBonus
                if (piece.owner == aiPlayer) score += pieceScore else score -= pieceScore
            }
        }
        return score
    }

    companion object {
        private const val MAN_VALUE = 100
        private const val KING_VALUE = 320
        private const val WIN_SCORE = 100_000
    }
}
