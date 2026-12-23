package com.chessonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class ChessAiAndHintTest {

    @Test
    fun aiFindsMateInOneOnHardAndExpert() {
        // White queen g6 + king f6 vs Black king h8: Qg7# is the unique mate in 1
        val board = ChessBoard.fromFen("7k/8/5KQ1/8/8/8/8/8 w - - 0 1")
        val ai = ChessAi(Random(1))
        for (diff in listOf(AiDifficulty.MEDIUM, AiDifficulty.HARD, AiDifficulty.EXPERT)) {
            val ranked = ai.rankMoves(board, PieceColor.WHITE, diff)
            assertEquals(1, ranked.count { it.score == ChessAi.MATE_SCORE - 1 })
            val move = ai.chooseMove(board, PieceColor.WHITE, diff)
            assertNotNull(move)
            val after = board.applyMove(move!!)
            assertTrue(MoveGenerator.isInCheck(after, PieceColor.BLACK))
            assertTrue(MoveGenerator.generateLegalMoves(after, PieceColor.BLACK).isEmpty())
        }
    }

    @Test
    fun aiCapturesFreeQueen() {
        // Knight e4 legally captures undefended Black queen on c5; White pawn avoids K+N vs K draw
        val board = ChessBoard.fromFen("4k3/8/8/2q5/4N3/8/7P/4K3 w - - 0 1")
        val ai = ChessAi(Random(42))
        val move = ai.chooseMove(board, PieceColor.WHITE, AiDifficulty.MEDIUM)
        assertNotNull(move)
        assertEquals("c5", move!!.to.algebraic())
    }

    @Test
    fun allDifficultiesReturnLegalMovesFromOpening() {
        val board = ChessBoard.initial()
        val legal = MoveGenerator.generateLegalMoves(board).toSet()
        val ai = ChessAi(Random(7))
        for (diff in AiDifficulty.entries) {
            val move = ai.chooseMove(board, PieceColor.WHITE, diff)
            assertNotNull(move)
            assertTrue(move in legal)
        }
    }

    @Test
    fun hintEngineExplainsCheckmateAndFreeCapture() {
        val mateBoard = ChessBoard.fromFen("7k/8/5KQ1/8/8/8/8/8 w - - 0 1")
        val mateHint = HintEngine.suggestMove(mateBoard, PieceColor.WHITE)
        assertNotNull(mateHint)
        assertEquals(HintReason.CHECKMATE, mateHint!!.reason)
        assertTrue(mateHint.san.endsWith("#"))

        val capBoard = ChessBoard.fromFen("4k3/8/8/2q5/4N3/8/7P/4K3 w - - 0 1")
        val capHint = HintEngine.suggestMove(capBoard, PieceColor.WHITE)
        assertNotNull(capHint)
        assertEquals(HintReason.WIN_MATERIAL, capHint!!.reason)
        assertEquals(PieceType.QUEEN, capHint.capturedType)
    }
}
