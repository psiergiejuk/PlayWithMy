package com.fouronly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WinDetectorTest {

    @Test
    fun `detects horizontal win and returns winning cells`() {
        var board = ConnectFourBoard()
        for (col in 1..4) {
            board = board.dropDisc(col, Player.PLAYER_1)!!.first
        }

        val win = WinDetector.detectWin(board)
        assertNotNull(win)
        assertEquals(Player.PLAYER_1, win?.winner)
        assertEquals(4, win?.cells?.size)
        assertEquals(
            setOf(BoardPos(5, 1), BoardPos(5, 2), BoardPos(5, 3), BoardPos(5, 4)),
            win?.cells?.toSet()
        )
        assertEquals(GameStatus.PLAYER_1_WON, WinDetector.evaluateStatus(board))
    }

    @Test
    fun `detects vertical win`() {
        var board = ConnectFourBoard()
        repeat(4) {
            board = board.dropDisc(3, Player.PLAYER_2)!!.first
        }

        val win = WinDetector.detectWin(board)
        assertNotNull(win)
        assertEquals(Player.PLAYER_2, win?.winner)
        assertEquals(
            setOf(BoardPos(5, 3), BoardPos(4, 3), BoardPos(3, 3), BoardPos(2, 3)),
            win?.cells?.toSet()
        )
        assertEquals(GameStatus.PLAYER_2_WON, WinDetector.evaluateStatus(board))
    }

    @Test
    fun `detects ascending diagonal win`() {
        // Build diagonal: (5,0), (4,1), (3,2), (2,3) for PLAYER_1
        var board = ConnectFourBoard()
        board = board.dropDisc(0, Player.PLAYER_1)!!.first

        board = board.dropDisc(1, Player.PLAYER_2)!!.first
        board = board.dropDisc(1, Player.PLAYER_1)!!.first

        board = board.dropDisc(2, Player.PLAYER_2)!!.first
        board = board.dropDisc(2, Player.PLAYER_2)!!.first
        board = board.dropDisc(2, Player.PLAYER_1)!!.first

        board = board.dropDisc(3, Player.PLAYER_2)!!.first
        board = board.dropDisc(3, Player.PLAYER_2)!!.first
        board = board.dropDisc(3, Player.PLAYER_2)!!.first
        board = board.dropDisc(3, Player.PLAYER_1)!!.first

        val win = WinDetector.detectWin(board)
        assertNotNull(win)
        assertEquals(Player.PLAYER_1, win?.winner)
        assertTrue(
            win!!.cells.toSet().containsAll(
                listOf(BoardPos(5, 0), BoardPos(4, 1), BoardPos(3, 2), BoardPos(2, 3))
            )
        )
    }

    @Test
    fun `detects descending diagonal win`() {
        // Build diagonal: (2,0), (3,1), (4,2), (5,3) for PLAYER_2
        var board = ConnectFourBoard()
        board = board.dropDisc(0, Player.PLAYER_1)!!.first
        board = board.dropDisc(0, Player.PLAYER_1)!!.first
        board = board.dropDisc(0, Player.PLAYER_1)!!.first
        board = board.dropDisc(0, Player.PLAYER_2)!!.first

        board = board.dropDisc(1, Player.PLAYER_1)!!.first
        board = board.dropDisc(1, Player.PLAYER_1)!!.first
        board = board.dropDisc(1, Player.PLAYER_2)!!.first

        board = board.dropDisc(2, Player.PLAYER_1)!!.first
        board = board.dropDisc(2, Player.PLAYER_2)!!.first

        board = board.dropDisc(3, Player.PLAYER_2)!!.first

        val win = WinDetector.detectWin(board)
        assertNotNull(win)
        assertEquals(Player.PLAYER_2, win?.winner)
        assertTrue(
            win!!.cells.toSet().containsAll(
                listOf(BoardPos(2, 0), BoardPos(3, 1), BoardPos(4, 2), BoardPos(5, 3))
            )
        )
    }

    @Test
    fun `detects draw on full board without any 4-in-a-row`() {
        // Classic draw pattern on 6x7 board (no 4 in a row)
        val pattern = listOf(
            "1212121",
            "1212121",
            "2121212",
            "2121212",
            "1212121",
            "2121212"
        )
        val cells = pattern.map { row ->
            row.map { ch -> if (ch == '1') Player.PLAYER_1 else Player.PLAYER_2 }
        }
        val fullDrawBoard = ConnectFourBoard(rows = 6, cols = 7, cells = cells)

        assertNull(WinDetector.detectWin(fullDrawBoard))
        assertEquals(GameStatus.DRAW, WinDetector.evaluateStatus(fullDrawBoard))
    }
}
