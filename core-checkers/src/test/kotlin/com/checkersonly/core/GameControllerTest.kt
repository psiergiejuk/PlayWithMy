package com.checkersonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class GameControllerTest {

    @Test
    fun `selecting piece and tapping destination executes move and switches turn`() {
        val controller = GameController(mode = GameMode.TWO_PLAYERS)
        assertEquals(Player.WHITE, controller.state.currentPlayer)

        val firstMove = controller.state.legalMoves.first()
        assertTrue(controller.onSquareTapped(firstMove.from))
        assertEquals(firstMove.from, controller.state.selectedPos)

        assertTrue(controller.onSquareTapped(firstMove.to))
        assertNull(controller.state.selectedPos)
        assertEquals(Player.BLACK, controller.state.currentPlayer)
        assertEquals(1, controller.state.history.size)
    }

    @Test
    fun `VS_AI lets AI respond and undo reverts full round`() {
        val controller = GameController(
            mode = GameMode.VS_AI,
            aiDifficulty = AiDifficulty.MEDIUM,
            ai = CheckersAi(Random(123))
        )
        val firstMove = controller.state.legalMoves.first()
        controller.onSquareTapped(firstMove.from)
        controller.onSquareTapped(firstMove.to)
        assertEquals(Player.BLACK, controller.state.currentPlayer)

        val aiMove = controller.playAiTurn()
        assertNotNull(aiMove)
        assertEquals(Player.WHITE, controller.state.currentPlayer)
        assertEquals(2, controller.state.history.size)

        assertTrue(controller.undo())
        assertEquals(0, controller.state.history.size)
        assertEquals(Player.WHITE, controller.state.currentPlayer)
    }

    @Test
    fun `capturing last opponent piece ends the game with winner`() {
        val customBoard = CheckersBoard.fromPieces(
            mapOf(
                Pos(5, 2) to Piece(Player.WHITE, false),
                Pos(4, 3) to Piece(Player.BLACK, false)
            )
        )
        val controller = GameController(
            mode = GameMode.TWO_PLAYERS,
            initialBoard = customBoard
        )
        assertTrue(controller.state.hasMandatoryCapture)
        controller.onSquareTapped(Pos(5, 2))
        controller.onSquareTapped(Pos(3, 4))

        assertEquals(GameStatus.WHITE_WON, controller.state.status)
        assertTrue(controller.state.isGameOver)
    }

    @Test
    fun `requestHint highlights best move and clears after moving`() {
        val controller = GameController(mode = GameMode.TWO_PLAYERS)
        val hint = controller.requestHint()
        assertNotNull(hint)
        assertEquals(1, controller.state.hintsUsed)
        assertEquals(hint, controller.state.hintMove)

        controller.onSquareTapped(hint!!.from)
        controller.onSquareTapped(hint.to)
        assertNull(controller.state.hintMove)
        assertFalse(controller.state.isPaused)
    }
}
