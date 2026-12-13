package com.fouronly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class GameControllerTest {

    @Test
    fun `two player mode alternates turns and detects winner`() {
        val controller = GameController(mode = GameMode.TWO_PLAYERS)
        assertEquals(Player.PLAYER_1, controller.state.currentPlayer)

        assertTrue(controller.playColumn(0)) // P1
        assertEquals(Player.PLAYER_2, controller.state.currentPlayer)
        assertTrue(controller.playColumn(6)) // P2

        assertTrue(controller.playColumn(0)) // P1
        assertTrue(controller.playColumn(6)) // P2

        assertTrue(controller.playColumn(0)) // P1
        assertTrue(controller.playColumn(6)) // P2

        assertTrue(controller.playColumn(0)) // P1 wins!
        assertEquals(GameStatus.PLAYER_1_WON, controller.state.status)
        assertTrue(controller.state.isGameOver)
        assertEquals(4, controller.state.winningCells.size)

        // Further moves are rejected after game over
        assertFalse(controller.playColumn(3))
    }

    @Test
    fun `VS_AI mode lets AI respond and undo reverts full round`() {
        val controller = GameController(
            mode = GameMode.VS_AI,
            aiDifficulty = AiDifficulty.MEDIUM,
            ai = ConnectFourAi(Random(123))
        )

        assertTrue(controller.playColumn(3))
        assertEquals(Player.PLAYER_2, controller.state.currentPlayer)

        val aiMove = controller.playAiTurn()
        assertNotNull(aiMove)
        assertEquals(Player.PLAYER_2, aiMove?.player)
        assertEquals(Player.PLAYER_1, controller.state.currentPlayer)
        assertEquals(2, controller.state.moveHistory.size)

        // Undo in VS_AI reverts both AI move and player's move
        assertTrue(controller.undo())
        assertTrue(controller.state.moveHistory.isEmpty())
        assertEquals(Player.PLAYER_1, controller.state.currentPlayer)
    }

    @Test
    fun `requestHint increments hintsUsed and clears after next move`() {
        val controller = GameController(mode = GameMode.TWO_PLAYERS)
        val hintCol = controller.requestHint()
        assertNotNull(hintCol)
        assertEquals(hintCol, controller.state.hintColumn)
        assertEquals(1, controller.state.hintsUsed)

        controller.playColumn(hintCol!!)
        assertNull(controller.state.hintColumn)
    }

    @Test
    fun `timer ticks only when active and not paused or game over`() {
        val controller = GameController(mode = GameMode.TWO_PLAYERS)
        controller.tickSecond()
        controller.tickSecond()
        assertEquals(2L, controller.state.elapsedSeconds)

        controller.togglePause()
        assertTrue(controller.state.isPaused)
        controller.tickSecond()
        assertEquals(2L, controller.state.elapsedSeconds)

        controller.togglePause()
        controller.reset()
        assertEquals(0L, controller.state.elapsedSeconds)
        assertEquals(0, controller.state.moveHistory.size)
        assertFalse(controller.state.isPaused)
    }
}
