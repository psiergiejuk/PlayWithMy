package com.fouronly.core

import kotlin.random.Random

object HintEngine {
    private val helperAi = ConnectFourAi(Random(0))

    fun suggestColumn(
        board: ConnectFourBoard,
        currentPlayer: Player
    ): Int? {
        if (WinDetector.evaluateStatus(board) != GameStatus.IN_PROGRESS) return null
        return helperAi.chooseMove(board, currentPlayer, AiDifficulty.HARD)
    }
}
