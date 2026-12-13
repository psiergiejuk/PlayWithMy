package com.fouronly.core

object WinDetector {

    private val DIRECTIONS = listOf(
        0 to 1,   // Horizontal
        1 to 0,   // Vertical
        1 to 1,   // Descending diagonal (\)
        -1 to 1   // Ascending diagonal (/)
    )

    fun detectWin(board: ConnectFourBoard): WinInfo? {
        for (r in 0 until board.rows) {
            for (c in 0 until board.cols) {
                val player = board.cellAt(r, c) ?: continue
                for ((dr, dc) in DIRECTIONS) {
                    val line = mutableListOf(BoardPos(r, c))
                    var nr = r + dr
                    var nc = c + dc
                    while (nr in 0 until board.rows && nc in 0 until board.cols && board.cellAt(nr, nc) == player) {
                        line += BoardPos(nr, nc)
                        nr += dr
                        nc += dc
                    }
                    if (line.size >= 4) {
                        return WinInfo(winner = player, cells = line)
                    }
                }
            }
        }
        return null
    }

    fun evaluateStatus(board: ConnectFourBoard): GameStatus {
        val win = detectWin(board)
        if (win != null) {
            return when (win.winner) {
                Player.PLAYER_1 -> GameStatus.PLAYER_1_WON
                Player.PLAYER_2 -> GameStatus.PLAYER_2_WON
            }
        }
        return if (board.isFull()) GameStatus.DRAW else GameStatus.IN_PROGRESS
    }
}
