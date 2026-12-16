package com.checkersonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoreBranchCoverageTest {

    @Test
    fun `game controller covers pause, out of bounds, invalid taps, ai turn guards, undo in 2p and ai, draw, win, reset`() {
        val ctrl = GameController(mode = GameMode.VS_AI, aiDifficulty = AiDifficulty.EASY)

        // Out of bounds & empty square taps
        assertFalse(ctrl.onSquareTapped(Pos(-1, 0)))
        assertFalse(ctrl.onSquareTapped(Pos(0, 8)))
        assertFalse(ctrl.onSquareTapped(Pos(0, 0))) // black piece / not movable by white

        // AI turn when it's WHITE's turn -> null
        assertNull(ctrl.playAiTurn())
        // Undo with empty history -> false
        assertFalse(ctrl.undo())

        // Select a movable white piece, then tap invalid square to clear selection
        val firstMove = ctrl.state.legalMoves.first()
        assertTrue(ctrl.onSquareTapped(firstMove.from))
        assertEquals(firstMove.from, ctrl.state.selectedPos)
        assertFalse(ctrl.onSquareTapped(Pos(0, 0)))
        assertNull(ctrl.state.selectedPos)

        // Pause blocks tap, ai, undo, hint, tick
        ctrl.togglePause()
        assertTrue(ctrl.state.isPaused)
        assertFalse(ctrl.onSquareTapped(firstMove.from))
        assertNull(ctrl.playAiTurn())
        assertFalse(ctrl.undo())
        assertNull(ctrl.requestHint())
        ctrl.tickSecond()
        assertEquals(0L, ctrl.state.elapsedSeconds)
        ctrl.togglePause()

        // Tick & hint when unpaused
        ctrl.tickSecond()
        assertEquals(1L, ctrl.state.elapsedSeconds)
        assertNotNull(ctrl.requestHint())

        // Execute white move, then AI move, then undo (undoes 2 plies in VS_AI)
        assertTrue(ctrl.onSquareTapped(firstMove.from))
        assertTrue(ctrl.onSquareTapped(firstMove.to))
        assertNotNull(ctrl.playAiTurn())
        assertTrue(ctrl.undo())
        assertEquals(Player.WHITE, ctrl.state.currentPlayer)

        // Execute 1 white move and undo when history size == 1 (undoes 1 ply)
        assertTrue(ctrl.onSquareTapped(firstMove.from))
        assertTrue(ctrl.onSquareTapped(firstMove.to))
        assertTrue(ctrl.undo())
        assertEquals(Player.WHITE, ctrl.state.currentPlayer)

        // Reset restores initial board
        ctrl.reset()
        assertEquals(0, ctrl.state.history.size)

        // Saved-state constructor
        val restored = GameController(ctrl.state)
        assertEquals(ctrl.state.board, restored.state.board)

        // TWO_PLAYERS mode: AI turn returns null, undo undoes 1 ply
        val pvp = GameController(mode = GameMode.TWO_PLAYERS)
        assertNull(pvp.playAiTurn())
        val m = pvp.state.legalMoves.first()
        assertTrue(pvp.onSquareTapped(m.from))
        assertTrue(pvp.onSquareTapped(m.to))
        assertEquals(Player.BLACK, pvp.state.currentPlayer)
        assertTrue(pvp.undo())
        assertEquals(Player.WHITE, pvp.state.currentPlayer)
    }

    @Test
    fun `king capture, promotion, win detection and draw limit`() {
        // White king captures last black piece -> WHITE_WON
        val boardWin = CheckersBoard.fromPieces(
            mapOf(
                Pos(4, 3) to Piece(Player.WHITE, isKing = true),
                Pos(3, 4) to Piece(Player.BLACK, isKing = false)
            )
        )
        val winCtrl = GameController(mode = GameMode.TWO_PLAYERS, initialBoard = boardWin, startingPlayer = Player.WHITE)
        val cap = winCtrl.state.legalMoves.first()
        assertTrue(cap.isCapture)
        assertTrue(winCtrl.onSquareTapped(cap.from))
        assertTrue(winCtrl.onSquareTapped(cap.to))
        assertEquals(GameStatus.WHITE_WON, winCtrl.state.status)
        // After game over, togglePause / tickSecond / hint / tap are no-op
        winCtrl.togglePause()
        assertFalse(winCtrl.state.isPaused)
        winCtrl.tickSecond()
        assertNull(winCtrl.requestHint())
        assertFalse(winCtrl.onSquareTapped(Pos(0, 1)))

        // Draw by halfMovesWithoutCapture reaching limit (king-only non-capture move)
        val kingBoard = CheckersBoard.fromPieces(
            mapOf(
                Pos(4, 3) to Piece(Player.WHITE, isKing = true),
                Pos(0, 7) to Piece(Player.BLACK, isKing = true)
            )
        )
        val nearDrawState = GameState(
            board = kingBoard,
            mode = GameMode.TWO_PLAYERS,
            aiDifficulty = AiDifficulty.EASY,
            currentPlayer = Player.WHITE,
            legalMoves = MoveGenerator.generateMoves(kingBoard, Player.WHITE),
            halfMovesWithoutCapture = 39
        )
        val drawCtrl = GameController(nearDrawState)
        val km = drawCtrl.state.legalMoves.first()
        assertTrue(drawCtrl.onSquareTapped(km.from))
        assertTrue(drawCtrl.onSquareTapped(km.to))
        assertEquals(GameStatus.DRAW, drawCtrl.state.status)
    }
}
