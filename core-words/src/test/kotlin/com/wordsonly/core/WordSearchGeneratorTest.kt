package com.wordsonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.system.measureTimeMillis

class WordSearchGeneratorTest {

    @Test
    fun `generated board matches difficulty dimensions, word count and allowed directions`() {
        for (difficulty in Difficulty.entries) {
            val generator = WordSearchGenerator(Random(42))
            val board = generator.generate(
                difficulty = difficulty,
                category = WordCategory.ANIMALS,
                language = Language.PL
            )

            assertEquals(difficulty.gridSize, board.size)
            assertEquals(difficulty.wordCount, board.placements.size)
            assertTrue(
                WordSearchValidator.isBoardValid(board),
                "Generated board for $difficulty must be valid"
            )
            assertTrue(
                board.placements.all { it.direction in difficulty.allowedDirections },
                "All placements for $difficulty must use allowed directions"
            )
            assertEquals(
                board.words.size,
                board.words.toSet().size,
                "Generated board must not contain duplicate words"
            )
        }
    }

    @Test
    fun `filler letters belong exclusively to the selected language alphabet`() {
        for (language in Language.entries) {
            val allowed = language.alphabet.toSet()
            val board = WordSearchGenerator(Random(123)).generate(
                difficulty = Difficulty.MEDIUM,
                category = WordCategory.NATURE,
                language = language
            )

            for (row in board.grid) {
                for (ch in row) {
                    assertTrue(
                        ch in allowed,
                        "Character '$ch' is not in $language alphabet"
                    )
                }
            }
        }
    }

    @Test
    fun `same seed produces identical boards deterministically`() {
        val board1 = WordSearchGenerator(Random(2026)).generate(
            difficulty = Difficulty.HARD,
            category = WordCategory.SCIENCE,
            language = Language.EN
        )
        val board2 = WordSearchGenerator(Random(2026)).generate(
            difficulty = Difficulty.HARD,
            category = WordCategory.SCIENCE,
            language = Language.EN
        )

        assertEquals(board1, board2)
    }

    @Test
    fun `generateFromWords places all provided custom words validly`() {
        val customWords = listOf("KOT", "PIES", "WILK", "LIS", "SOWA", "ŻABA")
        val board = WordSearchGenerator(Random(7)).generateFromWords(
            words = customWords,
            difficulty = Difficulty.EASY,
            category = WordCategory.ANIMALS,
            language = Language.PL
        )

        assertTrue(WordSearchValidator.isBoardValid(board))
        assertEquals(customWords.toSet(), board.words.toSet())
    }

    @Test
    fun `expert board generation completes well under 200ms`() {
        val generator = WordSearchGenerator(Random(99))
        val elapsedMs = measureTimeMillis {
            val board = generator.generate(
                difficulty = Difficulty.EXPERT,
                category = WordCategory.RANDOM,
                language = Language.PL
            )
            assertTrue(WordSearchValidator.isBoardValid(board))
        }
        assertTrue(
            elapsedMs < 200,
            "Expected EXPERT board generation < 200 ms, took ${elapsedMs} ms"
        )
    }
}
