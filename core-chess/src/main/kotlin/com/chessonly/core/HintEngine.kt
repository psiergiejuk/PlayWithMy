package com.chessonly.core

import kotlin.random.Random

object HintEngine {
    private val helperAi = ChessAi(Random(0))

    fun suggestMove(board: ChessBoard, currentPlayer: PieceColor = board.turn): HintSuggestion? {
        val legal = MoveGenerator.generateLegalMoves(board, currentPlayer)
        if (legal.isEmpty()) return null

        val ranked = helperAi.rankMoves(board, currentPlayer, AiDifficulty.HARD)
        val best = ranked.firstOrNull() ?: return null
        val move = best.move
        val san = MoveGenerator.toSan(board, move, legal)
        val capturedType = board.capturedPieceOf(move)?.type
        val after = board.applyMove(move)
        val givesCheck = MoveGenerator.isInCheck(after, after.turn)
        val givesMate = givesCheck && MoveGenerator.generateLegalMoves(after, after.turn).isEmpty()
        val moving = board.pieceAt(move.from)

        val reason = when {
            givesMate -> HintReason.CHECKMATE
            move.promotion != null -> HintReason.PROMOTION
            capturedType != null && (best.score >= 0 || capturedType.materialValue >= (moving?.type?.materialValue ?: 0)) ->
                HintReason.WIN_MATERIAL
            givesCheck -> HintReason.CHECK
            move.isCastle -> HintReason.CASTLING
            moving != null &&
                (moving.type == PieceType.KNIGHT || moving.type == PieceType.BISHOP) &&
                move.from.row == currentPlayer.homeRank -> HintReason.DEVELOPMENT
            else -> HintReason.POSITIONAL
        }

        return HintSuggestion(
            move = move,
            san = san,
            reason = reason,
            capturedType = capturedType,
            scoreCentipawns = best.score
        )
    }
}
