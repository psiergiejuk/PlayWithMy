package com.chessonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ChessBoardTest {

    @Test
    fun initialPositionRoundTripsFen() {
        val board = ChessBoard.initial()
        assertEquals(ChessBoard.INITIAL_FEN, board.toFen())
        assertEquals(32, board.totalPieceCount())
        assertEquals(Square(7, 4), board.findKing(PieceColor.WHITE))
        assertEquals(Square(0, 4), board.findKing(PieceColor.BLACK))
        assertFalse(board.isInsufficientMaterial())
    }

    @Test
    fun squareAlgebraicConversionWorks() {
        assertEquals("e4", Square(4, 4).algebraic())
        assertEquals(Square(4, 4), Square.fromAlgebraic("e4"))
        assertEquals("a1", Square(7, 0).algebraic())
        assertEquals("h8", Square(0, 7).algebraic())
        assertNull(Square.fromAlgebraic("i9"))
        assertNull(Square.fromAlgebraic("e"))
    }

    @Test
    fun castlingRightsRevokedOnRookCaptureOrKingMove() {
        val board = ChessBoard.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val kingMove = ChessMove(Square(7, 4), Square(7, 3))
        val afterKing = board.applyMove(kingMove)
        assertFalse(afterKing.castling.whiteKingSide)
        assertFalse(afterKing.castling.whiteQueenSide)
        assertTrue(afterKing.castling.blackKingSide)
        assertTrue(afterKing.castling.blackQueenSide)

        val captureRook = ChessMove(Square(7, 7), Square(0, 7), isCapture = true)
        val afterRookCap = board.applyMove(captureRook)
        assertFalse(afterRookCap.castling.whiteKingSide)
        assertFalse(afterRookCap.castling.blackKingSide)
        assertTrue(afterRookCap.castling.whiteQueenSide)
        assertTrue(afterRookCap.castling.blackQueenSide)
    }

    @Test
    fun enPassantRemovesCapturedPawnAndSetsTarget() {
        val start = ChessBoard.fromFen("4k3/3p4/8/4P3/8/8/8/4K3 b - - 0 1")
        val doublePush = ChessMove(Square(1, 3), Square(3, 3))
        val afterPush = start.applyMove(doublePush)
        assertEquals(Square(2, 3), afterPush.enPassantTarget)

        val ep = MoveGenerator.generateLegalMoves(afterPush).firstOrNull { it.isEnPassant }
        assertNotNull(ep)
        val afterEp = afterPush.applyMove(ep!!)
        assertNull(afterEp.pieceAt(Square(3, 3)))
        assertEquals(ChessPiece(PieceColor.WHITE, PieceType.PAWN), afterEp.pieceAt(Square(2, 3)))
    }

    @Test
    fun detectsInsufficientMaterialEndgames() {
        assertTrue(ChessBoard.fromFen("4k3/8/8/8/8/8/8/4K3 w - - 0 1").isInsufficientMaterial())
        assertTrue(ChessBoard.fromFen("4k3/8/8/8/8/8/5B2/4K3 w - - 0 1").isInsufficientMaterial())
        assertTrue(ChessBoard.fromFen("4k3/8/8/8/8/8/5N2/4K3 w - - 0 1").isInsufficientMaterial())
        assertTrue(ChessBoard.fromFen("4k2b/8/8/8/8/8/5B2/4K3 w - - 0 1").isInsufficientMaterial())
        assertFalse(ChessBoard.fromFen("4k2b/8/8/8/8/8/4B3/4K3 w - - 0 1").isInsufficientMaterial())
        assertFalse(ChessBoard.fromFen("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1").isInsufficientMaterial())
    }
}
