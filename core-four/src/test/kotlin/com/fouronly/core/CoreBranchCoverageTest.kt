package com.fouronly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoreBranchCoverageTest {

    @Test
    fun `game controller covers pause, full column, undo in 2p and ai, hint, draw, player2 win, reset, savedState`() {
        val ctrl = GameController(mode = GameMode.VS_AI, aiDifficulty = AiDifficulty.EASY)

        // Empty undo, wrong turn AI
        assertFalse(ctrl.undo())
        assertNull(ctrl.playAiTurn())

        // Pause guards
        ctrl.togglePause()
        assertFalse(ctrl.playColumn(3))
        assertNull(ctrl.playAiTurn())
        assertFalse(ctrl.undo())
        assertNull(ctrl.requestHint())
        ctrl.tickSecond()
        assertEquals(0L, ctrl.state.elapsedSeconds)
        ctrl.togglePause()

        // Normal move + AI move + 2-ply undo
        ctrl.tickSecond()
        assertEquals(1L, ctrl.state.elapsedSeconds)
        assertNotNull(ctrl.requestHint())
        assertTrue(ctrl.playColumn(3))
        assertNotNull(ctrl.playAiTurn())
        assertTrue(ctrl.undo())
        assertEquals(Player.PLAYER_1, ctrl.state.currentPlayer)

        // 1-ply undo in VS_AI when only P1 moved
        assertTrue(ctrl.playColumn(3))
        assertTrue(ctrl.undo())
        assertEquals(0, ctrl.state.moveHistory.size)

        // Saved-state constructor & reset
        val restored = GameController(ctrl.state)
        assertEquals(ctrl.state.board, restored.state.board)
        ctrl.reset(Player.PLAYER_2)
        assertEquals(Player.PLAYER_2, ctrl.state.currentPlayer)

        // Full column returns false
        val pvp = GameController(mode = GameMode.TWO_PLAYERS)
        assertNull(pvp.playAiTurn())
        repeat(6) { assertTrue(pvp.playColumn(0)) }
        assertFalse(pvp.playColumn(0)) // column 0 is full
        assertFalse(pvp.playColumn(-1))
        assertFalse(pvp.playColumn(7))

        // Player 2 wins
        val p2Win = GameController(mode = GameMode.TWO_PLAYERS)
        // P1: 0, P2: 1, P1: 0, P2: 1, P1: 0, P2: 1, P1: 6, P2: 1 -> P2 wins vertically in col 1
        listOf(0, 1, 0, 1, 0, 1, 6, 1).forEach { assertTrue(p2Win.playColumn(it)) }
        assertEquals(GameStatus.PLAYER_2_WON, p2Win.state.status)
        p2Win.togglePause()
        assertFalse(p2Win.state.isPaused)
        p2Win.tickSecond()
        assertNull(p2Win.requestHint())
        assertFalse(p2Win.playColumn(2))

        // Undo in TWO_PLAYERS undoes 1 ply
        assertTrue(p2Win.undo())
        assertEquals(GameStatus.IN_PROGRESS, p2Win.state.status)
    }

    @Test
    fun `board edge cases and draw detection`() {
        // Fill a 6x7 board with a known draw pattern (no 4-in-a-row)
        val pattern = arrayOf(
            intArrayOf(1, 2, 1, 2, 1, 2, 1),
            intArrayOf(1, 2, 1, 2, 1, 2, 1),
            intArrayOf(2, 1, 2, 1, 2, 1, 2),
            intArrayOf(2, 1, 2, 1, 2, 1, 2),
            intArrayOf(1, 2, 1, 2, 1, 2, 1),
            intArrayOf(1, 2, 1, 2, 1, 2, 1)
        )
        var board = ConnectFourBoard()
        // Drop from bottom row (5) up to row (0), leaving last cell (0,6) for controller
        for (r in 5 downTo 0) {
            for (c in 0..6) {
                if (r == 0 && c == 6) continue
                val p = if (pattern[r][c] == 1) Player.PLAYER_1 else Player.PLAYER_2
                board = board.dropDisc(c, p)!!.first
            }
        }
        val ctrl = GameController(
            GameState(
                board = board,
                mode = GameMode.TWO_PLAYERS,
                aiDifficulty = AiDifficulty.EASY,
                currentPlayer = Player.PLAYER_1
            )
        )
        assertTrue(ctrl.playColumn(6))
        assertEquals(GameStatus.DRAW, ctrl.state.status)
    }
}
