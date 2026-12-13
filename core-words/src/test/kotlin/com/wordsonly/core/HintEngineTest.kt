package com.wordsonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HintEngineTest {

    private fun sampleBoard(): WordSearchBoard {
        val rows = listOf(
            "KOTEK",
            "RABCD",
            "ÓSDEF",
            "LATOG",
            "XYZWV"
        ).map { it.toList() }

        val placements = listOf(
            WordPlacement("KOTEK", GridPos(0, 0), Direction.E),
            WordPlacement("LATO", GridPos(3, 0), Direction.E)
        )

        return WordSearchBoard(
            size = 5,
            grid = rows,
            placements = placements,
            difficulty = Difficulty.EASY,
            category = WordCategory.RANDOM,
            language = Language.PL
        )
    }

    @Test
    fun `first letter hint reveals only the starting cell of an unfound word`() {
        val board = sampleBoard()
        val hint = HintEngine.nextHint(
            board = board,
            foundWords = setOf("KOTEK"),
            level = HintLevel.FIRST_LETTER
        )

        assertNotNull(hint)
        assertEquals("LATO", hint?.word)
        assertEquals(HintLevel.FIRST_LETTER, hint?.level)
        assertEquals(GridPos(3, 0), hint?.startPos)
        assertNull(hint?.direction)
        assertEquals(listOf(GridPos(3, 0)), hint?.cells)
    }

    @Test
    fun `direction hint reveals start position and direction`() {
        val board = sampleBoard()
        val hint = HintEngine.nextHint(
            board = board,
            foundWords = emptySet(),
            level = HintLevel.FIRST_AND_DIRECTION,
            targetWord = "LATO"
        )

        assertNotNull(hint)
        assertEquals("LATO", hint?.word)
        assertEquals(GridPos(3, 0), hint?.startPos)
        assertEquals(Direction.E, hint?.direction)
    }

    @Test
    fun `reveal word hint returns all cells of the word`() {
        val board = sampleBoard()
        val hint = HintEngine.nextHint(
            board = board,
            foundWords = emptySet(),
            level = HintLevel.REVEAL_WORD,
            targetWord = "KOTEK"
        )

        assertNotNull(hint)
        assertEquals("KOTEK", hint?.word)
        assertEquals(5, hint?.cells?.size)
        assertTrue(hint!!.cells.contains(GridPos(0, 4)))
    }

    @Test
    fun `returns null when all words are already found`() {
        val board = sampleBoard()
        val hint = HintEngine.nextHint(
            board = board,
            foundWords = setOf("KOTEK", "LATO"),
            level = HintLevel.FIRST_LETTER
        )
        assertNull(hint)
    }
}
