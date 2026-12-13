package com.fouronly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class HintEngineTest {

    @Test
    fun `suggests immediate winning column for current player`() {
        var board = ConnectFourBoard()
        repeat(3) {
            board = board.dropDisc(2, Player.PLAYER_1)!!.first
        }

        assertEquals(2, HintEngine.suggestColumn(board, Player.PLAYER_1))
    }

    @Test
    fun `suggests blocking column when opponent threatens immediate win`() {
        var board = ConnectFourBoard()
        repeat(3) {
            board = board.dropDisc(5, Player.PLAYER_2)!!.first
        }

        assertEquals(5, HintEngine.suggestColumn(board, Player.PLAYER_1))
    }

    @Test
    fun `returns null when board is full`() {
        val fullCells = List(6) { r ->
            List(7) { c -> if ((r + c) % 2 == 0) Player.PLAYER_1 else Player.PLAYER_2 }
        }
        val board = ConnectFourBoard(cells = fullCells)
        assertNull(HintEngine.suggestColumn(board, Player.PLAYER_1))
    }
}
