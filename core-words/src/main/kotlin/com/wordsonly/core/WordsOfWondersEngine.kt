package com.wordsonly.core

import kotlin.random.Random

data class WowPlacement(
    val word: String,
    val row: Int,
    val col: Int,
    val horizontal: Boolean
) {
    fun cells(): List<Pair<Int, Int>> = List(word.length) { i ->
        if (horizontal) row to (col + i) else (row + i) to col
    }
}

data class WowLevel(
    val language: Language,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val wheelLetters: List<Char>,
    val targetWords: List<String>,
    val placements: List<WowPlacement>,
    val gridRows: Int,
    val gridCols: Int,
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
    val revealedCells: Set<Pair<Int, Int>> = emptySet(),
    val hintsUsed: Int = 0
) {
    val isCompleted: Boolean get() = foundWords.size >= level.targetWords.size
}

class WordsOfWondersGenerator(private val random: Random = Random.Default) {

    fun generate(
        language: Language,
        difficulty: Difficulty = Difficulty.MEDIUM
    ): WowLevel {
        val maxWheelSize = when (difficulty) {
            Difficulty.EASY -> 6
            Difficulty.MEDIUM -> 7
            Difficulty.HARD -> 7
            Difficulty.EXPERT -> 8
        }
        val targetWordCount = when (difficulty) {
            Difficulty.EASY -> 4
            Difficulty.MEDIUM -> 5
            Difficulty.HARD -> 6
            Difficulty.EXPERT -> 7
        }

        val allWords = WordBank.getWords(language, WordCategory.RANDOM)
            .map { it.uppercase() }
            .filter { it.length in 3..maxWheelSize }
            .distinct()

        var bestWheel: List<Char> = emptyList()
        var bestTargets: List<String> = emptyList()
        var bestLayout: Triple<List<WowPlacement>, Int, Int>? = null

        repeat(45) {
            val seedPool = allWords.filter { it.length in 4..minOf(6, maxWheelSize) }.ifEmpty { allWords }
            val seedWord = seedPool.random(random)
            val multiset = charCounts(seedWord).toMutableMap()
            val chosen = mutableListOf(seedWord)

            val candidates = allWords.shuffled(random)
            for (candidate in candidates) {
                if (candidate in chosen) continue
                val needed = unionCounts(multiset, charCounts(candidate))
                if (needed.values.sum() <= maxWheelSize) {
                    multiset.clear()
                    multiset.putAll(needed)
                    chosen.add(candidate)
                    if (chosen.size >= targetWordCount) break
                }
            }

            if (chosen.size > bestTargets.size) {
                val sorted = chosen.sortedByDescending { it.length }
                val layout = buildCrosswordLayout(sorted)
                bestTargets = layout.first.map { it.word }
                bestWheel = expandCounts(multiset).shuffled(random)
                bestLayout = layout
            }
            if (bestTargets.size >= targetWordCount) return@repeat
        }

        val (placements, rows, cols) = bestLayout ?: buildCrosswordLayout(bestTargets)
        val finalWheelCounts = charCounts(bestWheel.joinToString(""))
        val targetSet = bestTargets.toSet()
        val bonusWords = allWords.filter { w ->
            w !in targetSet && canForm(w, finalWheelCounts)
        }.toSet()

        return WowLevel(
            language = language,
            difficulty = difficulty,
            wheelLetters = bestWheel,
            targetWords = bestTargets,
            placements = placements,
            gridRows = rows,
            gridCols = cols,
            bonusDictionary = bonusWords
        )
    }

    private fun buildCrosswordLayout(words: List<String>): Triple<List<WowPlacement>, Int, Int> {
        if (words.isEmpty()) return Triple(emptyList(), 1, 1)

        val grid = mutableMapOf<Pair<Int, Int>, Char>()
        val placements = mutableListOf<WowPlacement>()

        // Place longest word horizontally at (0, 0)
        val first = words.first()
        placements.add(WowPlacement(first, 0, 0, horizontal = true))
        first.forEachIndexed { idx, ch -> grid[0 to idx] = ch }

        val unplaced = mutableListOf<String>()

        for (word in words.drop(1)) {
            val placed = tryPlaceIntersecting(word, grid, placements)
            if (!placed) {
                unplaced.add(word)
            }
        }

        // Any word that couldn't intersect cleanly is placed in a clean horizontal row below with 1-row gap
        if (unplaced.isNotEmpty()) {
            var nextRow = (grid.keys.maxOfOrNull { it.first } ?: 0) + 2
            val minCol = grid.keys.minOfOrNull { it.second } ?: 0
            for (word in unplaced) {
                placements.add(WowPlacement(word, nextRow, minCol, horizontal = true))
                word.forEachIndexed { idx, ch -> grid[nextRow to (minCol + idx)] = ch }
                nextRow += 2
            }
        }

        // Normalize coordinates so minRow = 0, minCol = 0
        val minR = grid.keys.minOf { it.first }
        val maxR = grid.keys.maxOf { it.first }
        val minC = grid.keys.minOf { it.second }
        val maxC = grid.keys.maxOf { it.second }

        val normalized = placements.map { p ->
            p.copy(row = p.row - minR, col = p.col - minC)
        }
        return Triple(normalized, maxR - minR + 1, maxC - minC + 1)
    }

    private fun tryPlaceIntersecting(
        word: String,
        grid: MutableMap<Pair<Int, Int>, Char>,
        placements: MutableList<WowPlacement>
    ): Boolean {
        for (existing in placements) {
            val newHoriz = !existing.horizontal
            for (ei in existing.word.indices) {
                val existingChar = existing.word[ei]
                val er = if (existing.horizontal) existing.row else existing.row + ei
                val ec = if (existing.horizontal) existing.col + ei else existing.col

                for (wi in word.indices) {
                    if (word[wi] != existingChar) continue
                    val startR = if (newHoriz) er else er - wi
                    val startC = if (newHoriz) ec - wi else ec

                    if (canPlaceAt(word, startR, startC, newHoriz, grid)) {
                        placements.add(WowPlacement(word, startR, startC, newHoriz))
                        word.forEachIndexed { idx, ch ->
                            val r = if (newHoriz) startR else startR + idx
                            val c = if (newHoriz) startC + idx else startC
                            grid[r to c] = ch
                        }
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun canPlaceAt(
        word: String,
        startR: Int,
        startC: Int,
        horizontal: Boolean,
        grid: Map<Pair<Int, Int>, Char>
    ): Boolean {
        // Cell directly before start and after end must be empty
        val before = if (horizontal) startR to (startC - 1) else (startR - 1) to startC
        val after = if (horizontal) startR to (startC + word.length) else (startR + word.length) to startC
        if (before in grid || after in grid) return false

        for (i in word.indices) {
            val r = if (horizontal) startR else startR + i
            val c = if (horizontal) startC + i else startC
            val existing = grid[r to c]
            if (existing != null) {
                if (existing != word[i]) return false
            } else {
                // Non-intersecting cells must not touch parallel adjacent letters
                val side1 = if (horizontal) (r - 1) to c else r to (c - 1)
                val side2 = if (horizontal) (r + 1) to c else r to (c + 1)
                if (side1 in grid || side2 in grid) return false
            }
        }
        return true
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
            val placement = state.level.placements.firstOrNull { it.word == word }
            val addedCells = placement?.cells()?.toSet().orEmpty()
            state = state.copy(
                foundWords = state.foundWords + word,
                revealedCells = state.revealedCells + addedCells
            )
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

    fun revealHint(): Pair<Int, Int>? {
        val remaining = state.level.placements.filterNot { it.word in state.foundWords }
        if (remaining.isEmpty()) return null

        for (placement in remaining) {
            val hidden = placement.cells().filterNot { it in state.revealedCells }
            if (hidden.isNotEmpty()) {
                val cellToReveal = hidden.first()
                val nextRevealed = state.revealedCells + cellToReveal
                val nextFound = state.foundWords + state.level.placements
                    .filter { p -> p.cells().all { it in nextRevealed } }
                    .map { it.word }
                state = state.copy(
                    revealedCells = nextRevealed,
                    foundWords = nextFound,
                    hintsUsed = state.hintsUsed + 1
                )
                return cellToReveal
            }
        }
        return null
    }
}
