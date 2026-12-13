package com.wordsonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WordSearchValidatorTest {

    private fun sampleBoard(): WordSearchBoard {
        // 5x5 grid:
        // K O T E K
        // R A B C D
        // Ó S D E F
        // L A T O G
        // X Y Z W V
        val rows = listOf(
            "KOTEK",
            "RABCD",
            "ÓSDEF",
            "LATOG",
            "XYZWV"
        ).map { it.toList() }

        val placements = listOf(
            WordPlacement("KOTEK", GridPos(0, 0), Direction.E),
            WordPlacement("KRÓL", GridPos(0, 0), Direction.S),
            WordPlacement("LATO", GridPos(3, 0), Direction.E),
            WordPlacement("KAD", GridPos(0, 0), Direction.SE)
        )

        return WordSearchBoard(
            size = 5,
            grid = rows,
            placements = placements,
            difficulty = Difficulty.EASY,
            category = WordCategory.ANIMALS,
            language = Language.PL
        )
    }

    @Test
    fun `computeLine returns horizontal, vertical and diagonal paths`() {
        val horizontal = WordSearchValidator.computeLine(GridPos(0, 0), GridPos(0, 3), 5)
        assertEquals(
            listOf(GridPos(0, 0), GridPos(0, 1), GridPos(0, 2), GridPos(0, 3)),
            horizontal
        )

        val verticalReverse = WordSearchValidator.computeLine(GridPos(3, 1), GridPos(1, 1), 5)
        assertEquals(
            listOf(GridPos(3, 1), GridPos(2, 1), GridPos(1, 1)),
            verticalReverse
        )

        val diagonal = WordSearchValidator.computeLine(GridPos(0, 0), GridPos(2, 2), 5)
        assertEquals(
            listOf(GridPos(0, 0), GridPos(1, 1), GridPos(2, 2)),
            diagonal
        )
    }

    @Test
    fun `computeLine returns null for non-straight lines or out-of-bounds positions`() {
        assertNull(WordSearchValidator.computeLine(GridPos(0, 0), GridPos(1, 2), 5))
        assertNull(WordSearchValidator.computeLine(GridPos(-1, 0), GridPos(0, 0), 5))
        assertNull(WordSearchValidator.computeLine(GridPos(0, 0), GridPos(0, 5), 5))
    }

    @Test
    fun `extractWord reads letters along a path including Polish diacritics`() {
        val board = sampleBoard()
        val path = listOf(GridPos(0, 0), GridPos(1, 0), GridPos(2, 0), GridPos(3, 0))
        assertEquals("KRÓL", WordSearchValidator.extractWord(board, path))
    }

    @Test
    fun `findMatchingPlacement matches both forward and reverse drag selection`() {
        val board = sampleBoard()

        val forward = WordSearchValidator.findMatchingPlacement(board, GridPos(0, 0), GridPos(0, 4))
        assertNotNull(forward)
        assertEquals("KOTEK", forward?.word)

        val reverse = WordSearchValidator.findMatchingPlacement(board, GridPos(3, 3), GridPos(3, 0))
        assertNotNull(reverse)
        assertEquals("LATO", reverse?.word)
    }

    @Test
    fun `findMatchingPlacement returns null for invalid lines or non-target words`() {
        val board = sampleBoard()
        assertNull(WordSearchValidator.findMatchingPlacement(board, GridPos(0, 0), GridPos(2, 1)))
        assertNull(WordSearchValidator.findMatchingPlacement(board, GridPos(4, 0), GridPos(4, 4)))
    }

    @Test
    fun `isBoardValid verifies that all placements match the grid characters`() {
        val validBoard = sampleBoard()
        assertTrue(WordSearchValidator.isBoardValid(validBoard))

        val brokenBoard = validBoard.copy(
            placements = validBoard.placements + WordPlacement("PIES", GridPos(4, 0), Direction.E)
        )
        assertFalse(WordSearchValidator.isBoardValid(brokenBoard))
    }
}
