package com.checkersonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.system.measureTimeMillis

class CheckersAiTest {

    @Test
    fun `AI selects legal move and prefers winning capture on HARD`() {
        val board = CheckersBoard.fromPieces(
            mapOf(
                Pos(2, 3) to Piece(Player.BLACK, false),
                Pos(3, 4) to Piece(Player.WHITE, false)
            )
        )
        val ai = CheckersAi(Random(42))
        val move = ai.chooseMove(board, Player.BLACK, AiDifficulty.HARD)
        assertNotNull(move)
        assertTrue(move!!.isCapture)
        assertEquals(Pos(4, 5), move.to)
    }

    @Test
    fun `AI returns null when player has no legal moves`() {
        val board = CheckersBoard.fromPieces(
            mapOf(Pos(5, 2) to Piece(Player.WHITE, false))
        )
        val ai = CheckersAi(Random(1))
        assertNull(ai.chooseMove(board, Player.BLACK, AiDifficulty.MEDIUM))
    }

    @Test
    fun `EXPERT AI chooses a move from initial position within reasonable time`() {
        val board = CheckersBoard.initial()
        val ai = CheckersAi(Random(7))
        // Warm up JIT / JaCoCo instrumentation on CI runners
        ai.chooseMove(board, Player.BLACK, AiDifficulty.EASY)
        var move: CheckersMove? = null
        val elapsedMs = measureTimeMillis {
            move = ai.chooseMove(board, Player.BLACK, AiDifficulty.EXPERT)
        }
        assertNotNull(move)
        assertTrue(elapsedMs < 2000, "EXPERT AI took ${elapsedMs}ms, expected < 2000ms")
    }
}
