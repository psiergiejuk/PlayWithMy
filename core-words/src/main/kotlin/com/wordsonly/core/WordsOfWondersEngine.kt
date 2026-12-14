package com.wordsonly.core

import kotlin.random.Random

data class WowLevel(
    val language: Language,
    val wheelLetters: List<Char>,
    val targetWords: List<String>,
    val bonusDictionary: Set<String>
)

enum class WowSubmitOutcome {
    FOUND,
    ALREADY_FOUND,
    BONUS_FOUND,
    INVALID
}

data class WowState(
    val level: WowLevel,
    val wheelOrder: List<Char> = level.wheelLetters,
    val foundWords: Set<String> = emptySet(),
    val bonusWords: Set<String> = emptySet(),
    val revealedCells: Map<String, Set<Int>> = emptyMap(), // word -> set of revealed char indices
    val hintsUsed: Int = 0
) {
    val isCompleted: Boolean get() = foundWords.size >= level.targetWords.size
}

class WordsOfWondersGenerator(private val random: Random = Random.Default) {

    fun generate(language: Language, maxWheelSize: Int = 7, targetWordCount: Int = 5): WowLevel {
        val allWords = WordBank.getWords(language, WordCategory.RANDOM)
            .map { it.uppercase() }
            .filter { it.length in 3..maxWheelSize }
            .distinct()

        var bestWheel: List<Char> = emptyList()
        var bestTargets: List<String> = emptyList()

        // Try multiple random seeds from WordBank to pick a rich set of target words sharing <= maxWheelSize letters
        repeat(40) {
            val seedWord = allWords.filter { it.length in 4..6 }.random(random)
            val multiset = charCounts(seedWord).toMutableMap()
            val chosen = mutableListOf(seedWord)

            val candidates = allWords.shuffled(random)
            for (candidate in candidates) {
                if (candidate in chosen) continue
                val needed = unionCounts(multiset, charCounts(candidate))
                val totalLetters = needed.values.sum()
                if (totalLetters <= maxWheelSize) {
                    multiset.clear()
                    multiset.putAll(needed)
                    chosen.add(candidate)
                    if (chosen.size >= targetWordCount) break
                }
            }

            if (chosen.size > bestTargets.size) {
                bestTargets = chosen.sortedWith(compareBy<String> { it.length }.thenBy { it })
                bestWheel = expandCounts(multiset).shuffled(random)
            }
            if (bestTargets.size >= targetWordCount) return@repeat
        }

        val finalWheelCounts = charCounts(bestWheel.joinToString(""))
        val targetSet = bestTargets.toSet()
        val bonusWords = allWords.filter { w ->
            w !in targetSet && canForm(w, finalWheelCounts)
        }.toSet()

        return WowLevel(
            language = language,
            wheelLetters = bestWheel,
            targetWords = bestTargets,
            bonusDictionary = bonusWords
        )
    }

    companion object {
        fun charCounts(word: String): Map<Char, Int> {
            val map = mutableMapOf<Char, Int>()
            for (ch in word) {
                map[ch] = (map[ch] ?: 0) + 1
            }
            return map
        }

        fun unionCounts(a: Map<Char, Int>, b: Map<Char, Int>): Map<Char, Int> {
            val out = a.toMutableMap()
            for ((ch, cnt) in b) {
                out[ch] = maxOf(out[ch] ?: 0, cnt)
            }
            return out
        }

        fun expandCounts(counts: Map<Char, Int>): List<Char> {
            val list = mutableListOf<Char>()
            for ((ch, cnt) in counts) {
                repeat(cnt) { list.add(ch) }
            }
            return list
        }

        fun canForm(word: String, available: Map<Char, Int>): Boolean {
            val need = charCounts(word)
            return need.all { (ch, cnt) -> (available[ch] ?: 0) >= cnt }
        }
    }
}

class WordsOfWondersController(
    level: WowLevel,
    private val random: Random = Random.Default
) {
    var state: WowState = WowState(level = level)
        private set

    fun submitWord(rawWord: String): WowSubmitOutcome {
        val word = rawWord.trim().uppercase()
        if (word.length < 3) return WowSubmitOutcome.INVALID

        if (word in state.level.targetWords) {
            if (word in state.foundWords) return WowSubmitOutcome.ALREADY_FOUND
            state = state.copy(foundWords = state.foundWords + word)
            return WowSubmitOutcome.FOUND
        }

        if (word in state.level.bonusDictionary) {
            if (word in state.bonusWords) return WowSubmitOutcome.ALREADY_FOUND
            state = state.copy(bonusWords = state.bonusWords + word)
            return WowSubmitOutcome.BONUS_FOUND
        }

        return WowSubmitOutcome.INVALID
    }

    fun shuffleWheel() {
        val shuffled = state.wheelOrder.shuffled(random)
        state = state.copy(wheelOrder = shuffled)
    }

    fun revealHint(): Pair<String, Int>? {
        val remaining = state.level.targetWords.filterNot { it in state.foundWords }
        if (remaining.isEmpty()) return null

        for (word in remaining) {
            val already = state.revealedCells[word].orEmpty()
            val hiddenIndices = word.indices.filterNot { it in already }
            if (hiddenIndices.isNotEmpty()) {
                val revealIdx = hiddenIndices.first()
                val updatedSet = already + revealIdx
                val updatedMap = state.revealedCells + (word to updatedSet)
                val autoFound = if (updatedSet.size >= word.length) {
                    state.foundWords + word
                } else {
                    state.foundWords
                }
                state = state.copy(
                    revealedCells = updatedMap,
                    foundWords = autoFound,
                    hintsUsed = state.hintsUsed + 1
                )
                return word to revealIdx
            }
        }
        return null
    }
}
