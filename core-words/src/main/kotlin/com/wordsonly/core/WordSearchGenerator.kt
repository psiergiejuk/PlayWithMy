package com.wordsonly.core

import kotlin.random.Random

class WordSearchGenerator(
    private val random: Random = Random.Default
) {

    fun generate(
        difficulty: Difficulty,
        category: WordCategory = WordCategory.RANDOM,
        language: Language = Language.PL
    ): WordSearchBoard {
        val candidates = WordBank.getWords(language, category)
            .filter { it.length in difficulty.minWordLength..difficulty.maxWordLength && it.length <= difficulty.gridSize }

        require(candidates.size >= difficulty.wordCount) {
            "Not enough candidate words for $language/$category/$difficulty: " +
                "needed ${difficulty.wordCount}, available ${candidates.size}"
        }

        repeat(MAX_GENERATION_ATTEMPTS) {
            val selected = candidates.shuffled(random).take(difficulty.wordCount)
            val board = tryPlaceAllWords(
                words = selected,
                difficulty = difficulty,
                category = category,
                language = language
            )
            if (board != null) return board
        }

        throw IllegalStateException(
            "Failed to generate board for $difficulty/$category/$language after $MAX_GENERATION_ATTEMPTS attempts"
        )
    }

    fun generateFromWords(
        words: List<String>,
        difficulty: Difficulty,
        category: WordCategory = WordCategory.RANDOM,
        language: Language = Language.PL
    ): WordSearchBoard {
        val normalized = words.map { it.trim().uppercase() }.filter { it.isNotEmpty() }.distinct()
        require(normalized.isNotEmpty()) { "Word list must not be empty" }
        require(normalized.all { it.length <= difficulty.gridSize }) {
            "All words must fit within grid size ${difficulty.gridSize}"
        }

        repeat(MAX_GENERATION_ATTEMPTS) {
            val board = tryPlaceAllWords(
                words = normalized,
                difficulty = difficulty,
                category = category,
                language = language
            )
            if (board != null) return board
        }

        throw IllegalStateException(
            "Failed to place custom words on ${difficulty.gridSize}x${difficulty.gridSize} board"
        )
    }

    private fun tryPlaceAllWords(
        words: List<String>,
        difficulty: Difficulty,
        category: WordCategory,
        language: Language
    ): WordSearchBoard? {
        val size = difficulty.gridSize
        val grid = Array(size) { CharArray(size) { EMPTY_CELL } }
        val placements = mutableListOf<WordPlacement>()
        val directions = difficulty.allowedDirections.toList()

        // Longest words first improves packing success rate dramatically
        val orderedWords = words.sortedByDescending { it.length }

        for (word in orderedWords) {
            val chosen = findBestPlacement(grid, size, word, directions) ?: return null
            val cells = chosen.cells
            for (i in cells.indices) {
                val pos = cells[i]
                grid[pos.row][pos.col] = word[i]
            }
            placements += chosen
        }

        val alphabet = language.alphabet
        val finalGrid = List(size) { r ->
            List(size) { c ->
                val ch = grid[r][c]
                if (ch == EMPTY_CELL) alphabet[random.nextInt(alphabet.length)] else ch
            }
        }

        return WordSearchBoard(
            size = size,
            grid = finalGrid,
            placements = placements.sortedBy { it.word },
            difficulty = difficulty,
            category = category,
            language = language
        )
    }

    private fun findBestPlacement(
        grid: Array<CharArray>,
        size: Int,
        word: String,
        directions: List<Direction>
    ): WordPlacement? {
        val len = word.length
        var bestScore = Int.MIN_VALUE
        val bestCandidates = mutableListOf<WordPlacement>()

        val shuffledDirs = directions.shuffled(random)
        for (dir in shuffledDirs) {
            val minRow = if (dir.dRow < 0) len - 1 else 0
            val maxRow = if (dir.dRow > 0) size - len else size - 1
            val minCol = if (dir.dCol < 0) len - 1 else 0
            val maxCol = if (dir.dCol > 0) size - len else size - 1

            for (row in minRow..maxRow) {
                for (col in minCol..maxCol) {
                    var overlaps = 0
                    var valid = true
                    var r = row
                    var c = col

                    for (i in 0 until len) {
                        val existing = grid[r][c]
                        if (existing != EMPTY_CELL) {
                            if (existing != word[i]) {
                                valid = false
                                break
                            }
                            overlaps++
                        }
                        r += dir.dRow
                        c += dir.dCol
                    }

                    // Avoid placing a word completely inside already-occupied letters
                    if (!valid || overlaps == len) continue

                    // Prefer crossing existing words on shared letters, with jitter for variety
                    val score = overlaps * 10 + random.nextInt(8)
                    val placement = WordPlacement(word, GridPos(row, col), dir)
                    if (score > bestScore) {
                        bestScore = score
                        bestCandidates.clear()
                        bestCandidates += placement
                    } else if (score == bestScore) {
                        bestCandidates += placement
                    }
                }
            }
        }

        return if (bestCandidates.isEmpty()) null else bestCandidates[random.nextInt(bestCandidates.size)]
    }

    companion object {
        private const val EMPTY_CELL = '\u0000'
        private const val MAX_GENERATION_ATTEMPTS = 40
    }
}
