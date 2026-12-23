package com.chessonly.core

import kotlin.random.Random

class ChessAi(
    private val random: Random = Random.Default
) {
    data class ScoredMove(
        val move: ChessMove,
        val score: Int
    )

    fun chooseMove(
        board: ChessBoard,
        aiColor: PieceColor,
        difficulty: AiDifficulty
    ): ChessMove? {
        val ranked = rankMoves(board, aiColor, difficulty)
        if (ranked.isEmpty()) return null
        if (ranked.size == 1) return ranked.first().move

        return when (difficulty) {
            AiDifficulty.EASY -> {
                // Mix top moves so beginners have a fair, fun game while still grabbing blunders
                val best = ranked.first().score
                val pool = ranked.take(4).filter { it.score >= best - 140 }.ifEmpty { listOf(ranked.first()) }
                pool[random.nextInt(pool.size)].move
            }
            else -> {
                val best = ranked.first().score
                val ties = ranked.filter { it.score == best }
                ties[random.nextInt(ties.size)].move
            }
        }
    }

    fun rankMoves(
        board: ChessBoard,
        color: PieceColor,
        difficulty: AiDifficulty
    ): List<ScoredMove> {
        val moves = MoveGenerator.generateLegalMoves(board, color)
        if (moves.isEmpty()) return emptyList()
        if (moves.size == 1) return listOf(ScoredMove(moves.first(), 0))

        val effectiveDepth = when {
            difficulty == AiDifficulty.EXPERT && board.totalPieceCount() <= 14 -> 4
            difficulty == AiDifficulty.EXPERT && moves.size <= 24 -> 4
            difficulty == AiDifficulty.EXPERT -> 3
            else -> difficulty.searchDepth
        }
        val useQuiescence = difficulty != AiDifficulty.EASY
        val ordered = orderMoves(board, moves)
        val results = ArrayList<ScoredMove>(ordered.size)

        var bestRootScore = -INF

        for (move in ordered) {
            val next = board.applyMove(move)
            val betaInit = if (difficulty == AiDifficulty.EASY || bestRootScore == -INF) {
                INF
            } else {
                // Keep window strictly wide enough for exact ties, while fail-low moves score <= bestRootScore - 1
                -(bestRootScore - 1)
            }
            val score = -negamax(
                board = next,
                depth = effectiveDepth - 1,
                alphaInit = -INF,
                betaInit = betaInit,
                ply = 1,
                useQuiescence = useQuiescence
            )
            results += ScoredMove(move, score)
            if (difficulty != AiDifficulty.EASY && score > bestRootScore) {
                bestRootScore = score
            }
        }

        // Re-sort strictly by score descending; EASY needs full scoring (window stays [-INF, INF] above)
        return results.sortedByDescending { it.score }
    }

    private fun negamax(
        board: ChessBoard,
        depth: Int,
        alphaInit: Int,
        betaInit: Int,
        ply: Int,
        useQuiescence: Boolean
    ): Int {
        if (board.isInsufficientMaterial() || board.halfMoveClock >= 100) {
            return 0
        }

        val moves = MoveGenerator.generateLegalMoves(board, board.turn)
        if (moves.isEmpty()) {
            return if (MoveGenerator.isInCheck(board, board.turn)) {
                -MATE_SCORE + ply
            } else {
                0 // stalemate
            }
        }

        if (depth <= 0) {
            return if (useQuiescence) {
                quiescence(board, alphaInit, betaInit, Q_DEPTH_LIMIT)
            } else {
                evaluate(board, board.turn)
            }
        }

        var alpha = alphaInit
        val beta = betaInit
        var best = -INF
        val ordered = orderMoves(board, moves)

        for (move in ordered) {
            val score = -negamax(
                board = board.applyMove(move),
                depth = depth - 1,
                alphaInit = -beta,
                betaInit = -alpha,
                ply = ply + 1,
                useQuiescence = useQuiescence
            )
            if (score > best) best = score
            if (score > alpha) alpha = score
            if (alpha >= beta) break
        }
        return best
    }

    private fun quiescence(
        board: ChessBoard,
        alphaInit: Int,
        betaInit: Int,
        qDepth: Int
    ): Int {
        val inCheck = MoveGenerator.isInCheck(board, board.turn)
        var alpha = alphaInit
        val beta = betaInit
        var best = -INF

        if (!inCheck) {
            val standPat = evaluate(board, board.turn)
            // Fail-soft: return standPat itself instead of beta so cutoffs never masquerade as mate scores
            if (standPat >= beta) return standPat
            best = standPat
            if (standPat > alpha) alpha = standPat
        }
        if (qDepth <= 0) {
            return evaluate(board, board.turn)
        }

        val tacticalMoves = if (inCheck) {
            MoveGenerator.generateLegalMoves(board, board.turn)
        } else {
            MoveGenerator.generateLegalTacticalMoves(board, board.turn)
        }
        if (inCheck && tacticalMoves.isEmpty()) {
            return -MATE_SCORE + 50
        }

        val ordered = orderMoves(board, tacticalMoves)
        for (move in ordered) {
            val score = -quiescence(
                board = board.applyMove(move),
                alphaInit = -beta,
                betaInit = -alpha,
                qDepth = qDepth - 1
            )
            if (score >= beta) return score
            if (score > best) best = score
            if (score > alpha) alpha = score
        }
        return best
    }

    private fun orderMoves(board: ChessBoard, moves: List<ChessMove>): List<ChessMove> =
        moves.sortedByDescending { moveScoreHint(board, it) }

    private fun moveScoreHint(board: ChessBoard, move: ChessMove): Int {
        var score = 0
        if (move.isCapture) {
            val victim = board.capturedPieceOf(move)?.type?.materialValue ?: 100
            val attacker = board.pieceAt(move.from)?.type?.materialValue ?: 100
            score += 10_000 + victim * 10 - attacker
        }
        if (move.promotion != null) {
            score += 8_000 + move.promotion.materialValue
        }
        if (move.isCastle) {
            score += 600
        }
        // Gentle central preference for quiet moves
        if (move.to.row in 2..5 && move.to.col in 2..5) {
            score += 20
        }
        return score
    }

    fun evaluate(board: ChessBoard, perspective: PieceColor): Int {
        var whiteScore = 0
        var blackScore = 0
        var nonPawnPieces = 0

        for (r in 0 until ChessBoard.SIZE) {
            for (c in 0 until ChessBoard.SIZE) {
                val p = board.cells[r][c] ?: continue
                if (p.type != PieceType.PAWN && p.type != PieceType.KING) nonPawnPieces++
            }
        }
        val isEndgame = nonPawnPieces <= 6

        for (r in 0 until ChessBoard.SIZE) {
            for (c in 0 until ChessBoard.SIZE) {
                val piece = board.cells[r][c] ?: continue
                // Piece-square tables are indexed from White's viewpoint (row 0 = rank 8)
                val pstRow = if (piece.color == PieceColor.WHITE) r else 7 - r
                val pstIdx = pstRow * 8 + c
                val pst = when (piece.type) {
                    PieceType.PAWN -> PAWN_PST[pstIdx]
                    PieceType.KNIGHT -> KNIGHT_PST[pstIdx]
                    PieceType.BISHOP -> BISHOP_PST[pstIdx]
                    PieceType.ROOK -> ROOK_PST[pstIdx]
                    PieceType.QUEEN -> QUEEN_PST[pstIdx]
                    PieceType.KING -> if (isEndgame) KING_ENDGAME_PST[pstIdx] else KING_MIDGAME_PST[pstIdx]
                }
                val total = piece.type.materialValue + pst
                if (piece.color == PieceColor.WHITE) whiteScore += total else blackScore += total
            }
        }

        val raw = whiteScore - blackScore
        return if (perspective == PieceColor.WHITE) raw else -raw
    }

    companion object {
        const val MATE_SCORE = 100_000
        private const val INF = 1_000_000
        private const val Q_DEPTH_LIMIT = 2

        private val PAWN_PST = intArrayOf(
            0,  0,  0,  0,  0,  0,  0,  0,
            50, 50, 50, 50, 50, 50, 50, 50,
            10, 10, 20, 30, 30, 20, 10, 10,
            5,  5, 10, 27, 27, 10,  5,  5,
            0,  0,  0, 24, 24,  0,  0,  0,
            5, -5,-10,  0,  0,-10, -5,  5,
            5, 10, 10,-20,-20, 10, 10,  5,
            0,  0,  0,  0,  0,  0,  0,  0
        )

        private val KNIGHT_PST = intArrayOf(
            -50,-40,-30,-30,-30,-30,-40,-50,
            -40,-20,  0,  0,  0,  0,-20,-40,
            -30,  0, 10, 15, 15, 10,  0,-30,
            -30,  5, 15, 20, 20, 15,  5,-30,
            -30,  0, 15, 20, 20, 15,  0,-30,
            -30,  5, 10, 15, 15, 10,  5,-30,
            -40,-20,  0,  5,  5,  0,-20,-40,
            -50,-40,-30,-30,-30,-30,-40,-50
        )

        private val BISHOP_PST = intArrayOf(
            -20,-10,-10,-10,-10,-10,-10,-20,
            -10,  0,  0,  0,  0,  0,  0,-10,
            -10,  0,  5, 10, 10,  5,  0,-10,
            -10,  5,  5, 10, 10,  5,  5,-10,
            -10,  0, 10, 10, 10, 10,  0,-10,
            -10, 10, 10, 10, 10, 10, 10,-10,
            -10,  5,  0,  0,  0,  0,  5,-10,
            -20,-10,-10,-10,-10,-10,-10,-20
        )

        private val ROOK_PST = intArrayOf(
            0,  0,  0,  0,  0,  0,  0,  0,
            5, 10, 10, 10, 10, 10, 10,  5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            0,  0,  0,  5,  5,  0,  0,  0
        )

        private val QUEEN_PST = intArrayOf(
            -20,-10,-10, -5, -5,-10,-10,-20,
            -10,  0,  0,  0,  0,  0,  0,-10,
            -10,  0,  5,  5,  5,  5,  0,-10,
            -5,  0,  5,  5,  5,  5,  0, -5,
            0,  0,  5,  5,  5,  5,  0, -5,
            -10,  5,  5,  5,  5,  5,  0,-10,
            -10,  0,  5,  0,  0,  0,  0,-10,
            -20,-10,-10, -5, -5,-10,-10,-20
        )

        private val KING_MIDGAME_PST = intArrayOf(
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -20,-30,-30,-40,-40,-30,-30,-20,
            -10,-20,-20,-20,-20,-20,-20,-10,
            20, 20,  0,  0,  0,  0, 20, 20,
            20, 30, 10,  0,  0, 10, 30, 20
        )

        private val KING_ENDGAME_PST = intArrayOf(
            -50,-40,-30,-20,-20,-30,-40,-50,
            -30,-20,-10,  0,  0,-10,-20,-30,
            -30,-10, 20, 30, 30, 20,-10,-30,
            -30,-10, 30, 40, 40, 30,-10,-30,
            -30,-10, 30, 40, 40, 30,-10,-30,
            -30,-10, 20, 30, 30, 20,-10,-30,
            -30,-30,  0,  0,  0,  0,-30,-30,
            -50,-30,-30,-30,-30,-30,-30,-50
        )
    }
}
