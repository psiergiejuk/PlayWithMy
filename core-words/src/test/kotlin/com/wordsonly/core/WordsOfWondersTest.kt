package com.wordsonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class WordsOfWondersTest {

    @Test
    fun `generates valid Polish and English crossword levels across difficulties`() {
        for (lang in listOf(Language.PL, Language.EN)) {
            for (diff in Difficulty.entries) {
                val level = WordsOfWondersGenerator(Random(42L)).generate(lang, diff)
                assertTrue(level.wheelLetters.size in 4..8, "Wheel size ${level.wheelLetters.size} out of bounds")
                assertTrue(level.targetWords.size >= 3, "Expected at least 3 target words for $lang/$diff")
                assertEquals(level.targetWords.size, level.placements.size)
                assertTrue(level.gridRows >= 1 && level.gridCols >= 1)

                // Verify all intersecting placements agree on the exact same character
                val charGrid = mutableMapOf<Pair<Int, Int>, Char>()
                for (p in level.placements) {
                    p.cells().forEachIndexed { idx, cell ->
                        assertTrue(cell.first in 0 until level.gridRows)
                        assertTrue(cell.second in 0 until level.gridCols)
                        val existing = charGrid[cell]
                        if (existing != null) {
                            assertEquals(existing, p.word[idx], "Crossword intersection mismatch at $cell")
                        } else {
                            charGrid[cell] = p.word[idx]
                        }
                    }
                }

                val counts = WordsOfWondersGenerator.charCounts(level.wheelLetters.joinToString(""))
                for (word in level.targetWords) {
                    assertTrue(
                        WordsOfWondersGenerator.canForm(word, counts),
                        "Target word $word cannot be formed from ${level.wheelLetters}"
                    )
                }
            }
        }
    }

    @Test
    fun `generation is deterministic for same seed`() {
        val l1 = WordsOfWondersGenerator(Random(12345L)).generate(Language.PL, Difficulty.MEDIUM)
        val l2 = WordsOfWondersGenerator(Random(12345L)).generate(Language.PL, Difficulty.MEDIUM)
        assertEquals(l1, l2)
    }

    @Test
    fun `controller handles found, duplicate, invalid, hints and completion`() {
        val level = WordsOfWondersGenerator(Random(7L)).generate(Language.PL, Difficulty.EASY)
        val ctrl = WordsOfWondersController(level, Random(7L))

        assertEquals(WowSubmitOutcome.INVALID, ctrl.submitWord("XY"))
        assertEquals(WowSubmitOutcome.INVALID, ctrl.submitWord("ZZZZZ"))

        val firstTarget = level.targetWords.first()
        assertEquals(WowSubmitOutcome.FOUND, ctrl.submitWord(firstTarget))
        assertEquals(WowSubmitOutcome.ALREADY_FOUND, ctrl.submitWord(firstTarget))
        assertFalse(ctrl.state.isCompleted)

        val hint = ctrl.revealHint()
        assertNotNull(hint)
        assertEquals(1, ctrl.state.hintsUsed)

        for (w in level.targetWords) {
            ctrl.submitWord(w)
        }
        assertTrue(ctrl.state.isCompleted)
        assertEquals(null, ctrl.revealHint())
    }

    @Test
    fun `shuffle preserves wheel letters and hints can auto-complete a word`() {
        val level = WowLevel(
            language = Language.PL,
            difficulty = Difficulty.EASY,
            wheelLetters = listOf('K', 'O', 'T', 'S'),
            targetWords = listOf("KOT"),
            placements = listOf(WowPlacement("KOT", 0, 0, horizontal = true)),
            gridRows = 1,
            gridCols = 3,
            bonusDictionary = setOf("KOS")
        )
        val ctrl = WordsOfWondersController(level, Random(99L))
        ctrl.shuffleWheel()
        assertEquals(level.wheelLetters.sorted(), ctrl.state.wheelOrder.sorted())

        // Bonus word accepted once, then ALREADY_FOUND
        assertEquals(WowSubmitOutcome.BONUS_FOUND, ctrl.submitWord("KOS"))
        assertEquals(WowSubmitOutcome.ALREADY_FOUND, ctrl.submitWord("KOS"))
        assertFalse(ctrl.state.isCompleted)

        // Revealing all 3 cells of KOT via hints auto-completes the word
        assertEquals(0 to 0, ctrl.revealHint())
        assertEquals(0 to 1, ctrl.revealHint())
        assertFalse(ctrl.state.isCompleted)
        assertEquals(0 to 2, ctrl.revealHint())
        assertTrue(ctrl.state.isCompleted)
        assertEquals(3, ctrl.state.hintsUsed)
    }
}
