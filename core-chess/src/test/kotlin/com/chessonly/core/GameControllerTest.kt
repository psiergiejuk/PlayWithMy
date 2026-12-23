package com.chessonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class GameControllerTest {

    @Test
    fun promotionOpensPickerAndCompletesWithSelectedPiece() {
        val board = ChessBoard.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val controller = GameController(GameMode.TWO_PLAYERS, initialBoard = board)

        assertTrue(controller.onSquareTapped(Square.fromAlgebraic("a7")!!))
        assertTrue(controller.onSquareTapped(Square.fromAlgebraic("a8")!!))
        assertNotNull(controller.state.pendingPromotion)

        assertTrue(controller.selectPromotion(PieceType.ROOK))
        assertNull(controller.state.pendingPromotion)
        assertEquals(
            ChessPiece(PieceColor.WHITE, PieceType.ROOK),
            controller.state.board.pieceAt(Square.fromAlgebraic("a8")!!)
        )
    }

    @Test
    fun undoRevertsTwoPliesAgainstAiAndOnePlyInTwoPlayer() {
        val aiController = GameController(
            mode = GameMode.VS_AI,
            aiDifficulty = AiDifficulty.EASY,
            ai = ChessAi(Random(3))
        )
        assertTrue(aiController.onSquareTapped(Square.fromAlgebraic("e2")!!))
        assertTrue(aiController.onSquareTapped(Square.fromAlgebraic("e4")!!))
        assertNotNull(aiController.playAiTurn())
        assertEquals(2, aiController.state.history.size)

        assertTrue(aiController.undo())
        assertEquals(0, aiController.state.history.size)
        assertEquals(PieceColor.WHITE, aiController.state.currentPlayer)

        val twoP = GameController(GameMode.TWO_PLAYERS)
        assertTrue(twoP.onSquareTapped(Square.fromAlgebraic("d2")!!))
        assertTrue(twoP.onSquareTapped(Square.fromAlgebraic("d4")!!))
        assertEquals(PieceColor.BLACK, twoP.state.currentPlayer)
        assertTrue(twoP.undo())
        assertEquals(PieceColor.WHITE, twoP.state.currentPlayer)
    }

    @Test
    fun humanBlackCannotUndoSingleAiOpeningMove() {
        val ctrl = GameController(
            mode = GameMode.VS_AI,
            aiDifficulty = AiDifficulty.EASY,
            humanColor = PieceColor.BLACK,
            ai = ChessAi(Random(1))
        )
        assertTrue(ctrl.isAiTurn())
        assertNotNull(ctrl.playAiTurn())
        assertEquals(1, ctrl.state.history.size)
        assertFalse(ctrl.undo())
    }

    @Test
    fun hintIncrementsCounterAndHighlightsSquare() {
        val ctrl = GameController(GameMode.VS_AI)
        val hint = ctrl.requestHint()
        assertNotNull(hint)
        assertEquals(1, ctrl.state.hintsUsed)
        assertEquals(hint!!.move.from, ctrl.state.selectedSquare)
        ctrl.dismissHint()
        assertNull(ctrl.state.hint)
    }

    @Test
    fun detectsFiftyMoveAndThreefoldRepetitionDraws() {
        val fifty = ChessBoard.fromFen("4k3/8/8/8/8/8/4R3/4K3 w - - 99 50")
        val c50 = GameController(GameMode.TWO_PLAYERS, initialBoard = fifty)
        assertTrue(c50.onSquareTapped(Square.fromAlgebraic("e2")!!))
        assertTrue(c50.onSquareTapped(Square.fromAlgebraic("e3")!!))
        assertEquals(GameStatus.DRAW_FIFTY_MOVE, c50.state.status)

        val rep = GameController(GameMode.TWO_PLAYERS)
        val seq = listOf(
            "g1" to "f3", "g8" to "f6",
            "f3" to "g1", "f6" to "g8",
            "g1" to "f3", "g8" to "f6",
            "f3" to "g1", "f6" to "g8"
        )
        for ((from, to) in seq) {
            assertTrue(rep.onSquareTapped(Square.fromAlgebraic(from)!!))
            assertTrue(rep.onSquareTapped(Square.fromAlgebraic(to)!!))
        }
        assertEquals(GameStatus.DRAW_REPETITION, rep.state.status)
    }

    @Test
    fun pauseBlocksMovesAndTimerTicks() {
        val ctrl = GameController(GameMode.TWO_PLAYERS)
        ctrl.tickSecond()
        assertEquals(1L, ctrl.state.elapsedSeconds)
        ctrl.togglePause()
        assertTrue(ctrl.state.isPaused)
        ctrl.tickSecond()
        assertEquals(1L, ctrl.state.elapsedSeconds)
        assertFalse(ctrl.onSquareTapped(Square.fromAlgebraic("e2")!!))
    }
}
