package com.chessonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MoveGeneratorTest {

    @Test
    fun initialPositionHasTwentyLegalMoves() {
        val board = ChessBoard.initial()
        val moves = MoveGenerator.generateLegalMoves(board)
        assertEquals(20, moves.size)
        assertFalse(MoveGenerator.isInCheck(board, PieceColor.WHITE))
    }

    @Test
    fun castlingBlockedWhenPassingThroughCheckOrInCheck() {
        val attackedF1 = ChessBoard.fromFen("4k3/8/8/8/8/5r2/8/R3K2R w KQ - 0 1")
        val movesF1 = MoveGenerator.generateLegalMoves(attackedF1)
        assertFalse(movesF1.any { it.isCastleKingSide })
        assertTrue(movesF1.any { it.isCastleQueenSide })

        val inCheck = ChessBoard.fromFen("4k3/8/8/8/8/4r3/8/R3K2R w KQ - 0 1")
        val movesCheck = MoveGenerator.generateLegalMoves(inCheck)
        assertFalse(movesCheck.any { it.isCastle })
    }

    @Test
    fun pinnedEnPassantIsIllegal() {
        // White king a5, Black pawn d5, White pawn e5, Black rook h5 -> EP e5xd6 leaves king attacked on rank 5!
        val board = ChessBoard.fromFen("4k3/8/8/K2pP2r/8/8/8/8 w - d6 0 1")
        val moves = MoveGenerator.generateLegalMoves(board)
        assertFalse(moves.any { it.isEnPassant })
    }

    @Test
    fun promotionGeneratesFourChoicesAndSan() {
        val board = ChessBoard.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val promos = MoveGenerator.generateLegalMoves(board).filter { it.promotion != null }
        assertEquals(4, promos.size)
        val queenPromo = promos.first { it.promotion == PieceType.QUEEN }
        assertEquals("a8=Q+", MoveGenerator.toSan(board, queenPromo, MoveGenerator.generateLegalMoves(board)))
    }

    @Test
    fun detectsFoolsMateAndStalemate() {
        val controller = GameController(GameMode.TWO_PLAYERS)
        assertTrue(controller.onSquareTapped(Square.fromAlgebraic("f2")!!))
        assertTrue(controller.onSquareTapped(Square.fromAlgebraic("f3")!!))
        assertTrue(controller.onSquareTapped(Square.fromAlgebraic("e7")!!))
        assertTrue(controller.onSquareTapped(Square.fromAlgebraic("e5")!!))
        assertTrue(controller.onSquareTapped(Square.fromAlgebraic("g2")!!))
        assertTrue(controller.onSquareTapped(Square.fromAlgebraic("g4")!!))
        assertTrue(controller.onSquareTapped(Square.fromAlgebraic("d8")!!))
        assertTrue(controller.onSquareTapped(Square.fromAlgebraic("h4")!!))
        assertEquals(GameStatus.BLACK_WON, controller.state.status)
        assertEquals("Qh4#", controller.state.history.last().san)

        val stalemateBoard = ChessBoard.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        val stalemateController = GameController(GameMode.TWO_PLAYERS, initialBoard = stalemateBoard)
        assertEquals(GameStatus.DRAW_STALEMATE, stalemateController.state.status)
    }

    @Test
    fun castlingSanUsesOOAndOOO() {
        val board = ChessBoard.fromFen("4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1")
        val legal = MoveGenerator.generateLegalMoves(board)
        val ks = legal.first { it.isCastleKingSide }
        val qs = legal.first { it.isCastleQueenSide }
        assertEquals("O-O", MoveGenerator.toSan(board, ks, legal))
        assertEquals("O-O-O", MoveGenerator.toSan(board, qs, legal))
    }
}
