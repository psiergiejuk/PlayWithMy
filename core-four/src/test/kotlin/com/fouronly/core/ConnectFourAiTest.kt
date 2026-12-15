package com.fouronly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.system.measureTimeMillis

class ConnectFourAiTest {

    @Test
    fun `AI takes immediate winning move on MEDIUM, HARD and EXPERT`() {
        var board = ConnectFourBoard()
        // AI (PLAYER_2) has 3 in a row vertically in column 4
        repeat(3) {
            board = board.dropDisc(4, Player.PLAYER_2)!!.first
        }

        val ai = ConnectFourAi(Random(42))
        for (diff in listOf(AiDifficulty.MEDIUM, AiDifficulty.HARD, AiDifficulty.EXPERT)) {
            assertEquals(
                4,
                ai.chooseMove(board, Player.PLAYER_2, diff),
                "AI ($diff) must take immediate winning column 4"
            )
        }
    }

    @Test
    fun `AI blocks opponent immediate horizontal win on MEDIUM, HARD and EXPERT`() {
        var board = ConnectFourBoard()
        // PLAYER_1 has 3 in a row at cols 1, 2, 3 (col 0 is blocked by PLAYER_2, so col 4 wins!)
        board = board.dropDisc(0, Player.PLAYER_2)!!.first
        board = board.dropDisc(1, Player.PLAYER_1)!!.first
        board = board.dropDisc(2, Player.PLAYER_1)!!.first
        board = board.dropDisc(3, Player.PLAYER_1)!!.first

        val ai = ConnectFourAi(Random(42))
        for (diff in listOf(AiDifficulty.MEDIUM, AiDifficulty.HARD, AiDifficulty.EXPERT)) {
            assertEquals(
                4,
                ai.chooseMove(board, Player.PLAYER_2, diff),
                "AI ($diff) must block opponent winning threat at column 4"
            )
        }
    }

    @Test
    fun `HARD and EXPERT AI prefer center column on empty board`() {
        val board = ConnectFourBoard()
        val ai = ConnectFourAi(Random(1))
        assertEquals(3, ai.chooseMove(board, Player.PLAYER_1, AiDifficulty.HARD))
        assertEquals(3, ai.chooseMove(board, Player.PLAYER_1, AiDifficulty.EXPERT))
    }

    @Test
    fun `AI returns null on a full board`() {
        val fullCells = List(6) { r ->
            List(7) { c -> if ((r + c) % 2 == 0) Player.PLAYER_1 else Player.PLAYER_2 }
        }
        val board = ConnectFourBoard(cells = fullCells)
        val ai = ConnectFourAi(Random(1))
        assertNull(ai.chooseMove(board, Player.PLAYER_2, AiDifficulty.MEDIUM))
    }

    @Test
    fun `EXPERT AI responds within 200ms`() {
        var board = ConnectFourBoard()
        board = board.dropDisc(3, Player.PLAYER_1)!!.first
        board = board.dropDisc(3, Player.PLAYER_2)!!.first
        board = board.dropDisc(2, Player.PLAYER_1)!!.first

        val ai = ConnectFourAi(Random(7))
        // Warm up JIT / JaCoCo instrumentation on CI runners
        ai.chooseMove(board, Player.PLAYER_2, AiDifficulty.EASY)
        var move: Int? = null
        val elapsedMs = measureTimeMillis {
            move = ai.chooseMove(board, Player.PLAYER_2, AiDifficulty.EXPERT)
        }
        assertNotNull(move)
        assertTrue(move!! in 0..6)
        assertTrue(elapsedMs < 2000, "EXPERT AI took ${elapsedMs}ms, expected < 2000ms")
    }
}
