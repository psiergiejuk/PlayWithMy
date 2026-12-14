package com.wordsonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class WordsOfWondersTest {

    @Test
    fun `generates valid Polish and English levels from WordBank`() {
        for (lang in listOf(Language.PL, Language.EN)) {
            val level = WordsOfWondersGenerator(Random(42L)).generate(lang)
            assertTrue(level.wheelLetters.size in 4..7, "Wheel size ${level.wheelLetters.size} out of bounds")
            assertTrue(level.targetWords.size >= 3, "Expected at least 3 target words for $lang")

            val counts = WordsOfWondersGenerator.charCounts(level.wheelLetters.joinToString(""))
            for (word in level.targetWords) {
                assertTrue(
                    WordsOfWondersGenerator.canForm(word, counts),
                    "Target word $word cannot be formed from ${level.wheelLetters}"
                )
            }
        }
    }

    @Test
    fun `generation is deterministic for same seed`() {
        val l1 = WordsOfWondersGenerator(Random(12345L)).generate(Language.PL)
        val l2 = WordsOfWondersGenerator(Random(12345L)).generate(Language.PL)
        assertEquals(l1, l2)
    }

    @Test
    fun `controller handles found, duplicate, invalid, hints and completion`() {
        val level = WordsOfWondersGenerator(Random(7L)).generate(Language.PL)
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
    }
}
