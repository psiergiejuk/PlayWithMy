package com.checkersonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CheckersBoardTest {

    @Test
    fun `initial board has 12 white pieces at bottom and 12 black pieces at top on dark squares`() {
        val board = CheckersBoard.initial()
        assertEquals(12, board.countPieces(Player.WHITE))
        assertEquals(12, board.countPieces(Player.BLACK))

        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val piece = board.pieceAt(Pos(r, c))
                if ((r + c) % 2 == 0) {
                    assertNull(piece, "Light square ($r,$c) must be empty")
                } else {
                    when (r) {
                        in 0..2 -> assertEquals(Piece(Player.BLACK, false), piece)
                        in 3..4 -> assertNull(piece)
                        in 5..7 -> assertEquals(Piece(Player.WHITE, false), piece)
                    }
                }
            }
        }
    }

    @Test
    fun `applying a simple move moves piece and promotes at last row`() {
        val board = CheckersBoard.fromPieces(
            mapOf(Pos(1, 2) to Piece(Player.WHITE, false))
        )
        val move = CheckersMove(listOf(Pos(1, 2), Pos(0, 3)))
        val next = board.applyMove(move)

        assertNull(next.pieceAt(Pos(1, 2)))
        val promoted = next.pieceAt(Pos(0, 3))
        assertEquals(Player.WHITE, promoted?.owner)
        assertTrue(promoted!!.isKing)
    }

    @Test
    fun `applying a capture removes captured opponent pieces`() {
        val board = CheckersBoard.fromPieces(
            mapOf(
                Pos(5, 2) to Piece(Player.WHITE, false),
                Pos(4, 3) to Piece(Player.BLACK, false)
            )
        )
        val move = CheckersMove(
            path = listOf(Pos(5, 2), Pos(3, 4)),
            captured = listOf(Pos(4, 3))
        )
        val next = board.applyMove(move)

        assertNull(next.pieceAt(Pos(5, 2)))
        assertNull(next.pieceAt(Pos(4, 3)))
        assertEquals(Piece(Player.WHITE, false), next.pieceAt(Pos(3, 4)))
        assertFalse(next.pieceAt(Pos(3, 4))!!.isKing)
    }
}
