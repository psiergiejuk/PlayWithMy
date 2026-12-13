package com.checkersonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MoveGeneratorTest {

    @Test
    fun `initial board gives white 7 forward diagonal moves and no captures`() {
        val board = CheckersBoard.initial()
        val moves = MoveGenerator.generateMoves(board, Player.WHITE)
        assertEquals(7, moves.size)
        assertTrue(moves.none { it.isCapture })
    }

    @Test
    fun `mandatory capture filters out all non-capture moves`() {
        val board = CheckersBoard.fromPieces(
            mapOf(
                Pos(5, 2) to Piece(Player.WHITE, false),
                Pos(5, 6) to Piece(Player.WHITE, false),
                Pos(4, 3) to Piece(Player.BLACK, false)
            )
        )
        val moves = MoveGenerator.generateMoves(board, Player.WHITE)
        assertEquals(1, moves.size)
        assertTrue(moves.first().isCapture)
        assertEquals(Pos(5, 2), moves.first().from)
        assertEquals(Pos(3, 4), moves.first().to)
        assertEquals(listOf(Pos(4, 3)), moves.first().captured)
    }

    @Test
    fun `regular piece can capture backwards and chain multi-jumps`() {
        // White at (3,4) jumps backwards over Black at (4,3) to (5,2), then jumps over Black at (6,1) to (7,0)
        val board = CheckersBoard.fromPieces(
            mapOf(
                Pos(3, 4) to Piece(Player.WHITE, false),
                Pos(4, 3) to Piece(Player.BLACK, false),
                Pos(6, 1) to Piece(Player.BLACK, false)
            )
        )
        val moves = MoveGenerator.generateMoves(board, Player.WHITE)
        assertEquals(1, moves.size)
        val jump = moves.first()
        assertEquals(listOf(Pos(3, 4), Pos(5, 2), Pos(7, 0)), jump.path)
        assertEquals(setOf(Pos(4, 3), Pos(6, 1)), jump.captured.toSet())
    }

    @Test
    fun `flying king slides along full diagonal and captures from distance`() {
        val board = CheckersBoard.fromPieces(
            mapOf(
                Pos(7, 0) to Piece(Player.WHITE, isKing = true),
                Pos(4, 3) to Piece(Player.BLACK, isKing = false)
            )
        )
        val moves = MoveGenerator.generateMoves(board, Player.WHITE)
        assertTrue(moves.all { it.isCapture })
        // King at (7,0) captures (4,3) and can land on (3,4), (2,5), (1,6), (0,7)
        val destinations = moves.map { it.to }.toSet()
        assertEquals(setOf(Pos(3, 4), Pos(2, 5), Pos(1, 6), Pos(0, 7)), destinations)
    }
}
