package com.checkersonly.core

import kotlin.random.Random

object HintEngine {
    private val helperAi = CheckersAi(Random(0))

    fun suggestMove(board: CheckersBoard, currentPlayer: Player): CheckersMove? =
        helperAi.chooseMove(board, currentPlayer, AiDifficulty.HARD)
}
