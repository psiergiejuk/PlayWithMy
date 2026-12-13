package com.wordsonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WordBankTest {

    @Test
    fun `every themed category has enough unique words in both Polish and English`() {
        for (language in Language.entries) {
            val allowedChars = language.alphabet.toSet()
            for (category in WordBank.themedCategories()) {
                val words = WordBank.getWords(language, category)
                assertTrue(
                    words.size >= 24,
                    "Expected at least 24 words for $language/$category, got ${words.size}"
                )
                assertEquals(
                    words.size,
                    words.toSet().size,
                    "Duplicate words found in $language/$category"
                )
                for (word in words) {
                    assertTrue(
                        word == word.uppercase(),
                        "Word '$word' in $language/$category must be uppercase"
                    )
                    assertTrue(
                        word.length in 3..12,
                        "Word '$word' in $language/$category has invalid length ${word.length}"
                    )
                    assertTrue(
                        word.all { it in allowedChars },
                        "Word '$word' in $language/$category contains invalid characters"
                    )
                }
            }
        }
    }

    @Test
    fun `random category aggregates words from all themed categories without duplicates`() {
        for (language in Language.entries) {
            val randomWords = WordBank.getWords(language, WordCategory.RANDOM)
            val combinedThemed = WordBank.themedCategories()
                .flatMap { WordBank.getWords(language, it) }
                .toSet()

            assertEquals(combinedThemed.size, randomWords.size)
            assertEquals(combinedThemed, randomWords.toSet())
        }
    }

    @Test
    fun `Polish word bank includes genuine Polish words with diacritics`() {
        val polishWords = WordBank.getWords(Language.PL, WordCategory.RANDOM)
        val polishDiacritics = "ĄĆĘŁŃÓŚŹŻ".toSet()
        assertTrue(
            polishWords.any { word -> word.any { it in polishDiacritics } },
            "Polish word bank should include words with Polish diacritic letters"
        )
    }

    @Test
    fun `every difficulty has enough candidate words in every category and language`() {
        for (language in Language.entries) {
            for (category in WordCategory.entries) {
                val words = WordBank.getWords(language, category)
                for (difficulty in Difficulty.entries) {
                    val eligible = words.filter {
                        it.length in difficulty.minWordLength..difficulty.maxWordLength
                    }
                    assertTrue(
                        eligible.size >= difficulty.wordCount,
                        "Not enough words for $language/$category/$difficulty: " +
                            "needed ${difficulty.wordCount}, got ${eligible.size}"
                    )
                }
            }
        }
    }
}
