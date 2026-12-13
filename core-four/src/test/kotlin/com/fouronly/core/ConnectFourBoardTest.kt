package com.fouronly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ConnectFourBoardTest {

    @Test
    fun `empty board has all 7 columns available and is not full`() {
        val board = ConnectFourBoard()
        assertEquals(6, board.rows)
        assertEquals(7, board.cols)
        assertEquals((0..6).toList(), board.availableColumns())
        assertFalse(board.isFull())
        assertTrue(board.canDrop(3))
        assertEquals(5, board.landingRow(3))
    }

    @Test
    fun `discs fall to lowest available row and stack upward`() {
        var board = ConnectFourBoard()
        val first = board.dropDisc(3, Player.PLAYER_1)
        assertNotNull(first)
        assertEquals(BoardPos(5, 3), first!!.second)
        board = first.first

        val second = board.dropDisc(3, Player.PLAYER_2)
        assertNotNull(second)
        assertEquals(BoardPos(4, 3), second!!.second)
        board = second.first

        assertEquals(Player.PLAYER_1, board.cellAt(5, 3))
        assertEquals(Player.PLAYER_2, board.cellAt(4, 3))
        assertEquals(3, board.landingRow(3))
    }

    @Test
    fun `dropping into full or out-of-bounds column returns null`() {
        var board = ConnectFourBoard()
        repeat(6) { idx ->
            val player = if (idx % 2 == 0) Player.PLAYER_1 else Player.PLAYER_2
            board = board.dropDisc(0, player)!!.first
        }

        assertFalse(board.canDrop(0))
        assertNull(board.landingRow(0))
        assertNull(board.dropDisc(0, Player.PLAYER_1))
        assertNull(board.dropDisc(-1, Player.PLAYER_1))
        assertNull(board.dropDisc(7, Player.PLAYER_1))
        assertFalse(0 in board.availableColumns())
    }

    @Test
    fun `removeTopDisc restores previous board state`() {
        val empty = ConnectFourBoard()
        val afterDrop = empty.dropDisc(2, Player.PLAYER_1)!!.first
        val afterRemove = afterDrop.removeTopDisc(2)
        assertEquals(empty, afterRemove)
    }

    @Test
    fun `isFull returns true when every cell is occupied`() {
        var board = ConnectFourBoard()
        for (col in 0 until board.cols) {
            repeat(board.rows) { row ->
                val player = if ((row + col) % 2 == 0) Player.PLAYER_1 else Player.PLAYER_2
                board = board.dropDisc(col, player)!!.first
            }
        }
        assertTrue(board.isFull())
        assertTrue(board.availableColumns().isEmpty())
    }
}
