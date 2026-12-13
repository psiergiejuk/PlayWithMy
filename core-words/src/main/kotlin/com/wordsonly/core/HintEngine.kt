package com.wordsonly.core

object HintEngine {

    fun nextHint(
        board: WordSearchBoard,
        foundWords: Set<String>,
        level: HintLevel = HintLevel.FIRST_LETTER,
        targetWord: String? = null
    ): WordHint? {
        val unfound = board.placements.filter { it.word !in foundWords }
        if (unfound.isEmpty()) return null

        val placement = if (targetWord != null) {
            unfound.firstOrNull { it.word == targetWord } ?: return null
        } else {
            unfound.first()
        }

        return when (level) {
            HintLevel.FIRST_LETTER -> WordHint(
                word = placement.word,
                level = level,
                startPos = placement.start,
                direction = null,
                cells = listOf(placement.start)
            )
            HintLevel.FIRST_AND_DIRECTION -> WordHint(
                word = placement.word,
                level = level,
                startPos = placement.start,
                direction = placement.direction,
                cells = listOf(placement.start)
            )
            HintLevel.REVEAL_WORD -> WordHint(
                word = placement.word,
                level = level,
                startPos = placement.start,
                direction = placement.direction,
                cells = placement.cells
            )
        }
    }
}
