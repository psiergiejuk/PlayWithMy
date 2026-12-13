package com.wordsonly.core

enum class Language(val alphabet: String) {
    PL("AĄBCĆDEĘFGHIJKLŁMNŃOÓPRSŚTUWYZŹŻ"),
    EN("ABCDEFGHIJKLMNOPQRSTUVWXYZ")
}

enum class WordCategory {
    ANIMALS,
    FOOD,
    NATURE,
    GEOGRAPHY,
    SCIENCE,
    SPORTS,
    HOME,
    RANDOM
}

enum class Direction(val dRow: Int, val dCol: Int) {
    N(-1, 0),
    NE(-1, 1),
    E(0, 1),
    SE(1, 1),
    S(1, 0),
    SW(1, -1),
    W(0, -1),
    NW(-1, -1)
}

enum class Difficulty(
    val gridSize: Int,
    val wordCount: Int,
    val minWordLength: Int,
    val maxWordLength: Int,
    val allowedDirections: Set<Direction>
) {
    EASY(
        gridSize = 8,
        wordCount = 6,
        minWordLength = 3,
        maxWordLength = 6,
        allowedDirections = setOf(Direction.E, Direction.S)
    ),
    MEDIUM(
        gridSize = 10,
        wordCount = 9,
        minWordLength = 4,
        maxWordLength = 8,
        allowedDirections = setOf(Direction.E, Direction.S, Direction.SE, Direction.NE)
    ),
    HARD(
        gridSize = 12,
        wordCount = 12,
        minWordLength = 4,
        maxWordLength = 10,
        allowedDirections = Direction.entries.toSet()
    ),
    EXPERT(
        gridSize = 14,
        wordCount = 16,
        minWordLength = 5,
        maxWordLength = 12,
        allowedDirections = Direction.entries.toSet()
    )
}

data class GridPos(val row: Int, val col: Int)

data class WordPlacement(
    val word: String,
    val start: GridPos,
    val direction: Direction
) {
    val cells: List<GridPos> by lazy {
        List(word.length) { index ->
            GridPos(
                row = start.row + direction.dRow * index,
                col = start.col + direction.dCol * index
            )
        }
    }

    val end: GridPos
        get() = cells.last()
}

data class WordSearchBoard(
    val size: Int,
    val grid: List<List<Char>>,
    val placements: List<WordPlacement>,
    val difficulty: Difficulty,
    val category: WordCategory,
    val language: Language
) {
    init {
        require(size > 0) { "Board size must be positive" }
        require(grid.size == size && grid.all { it.size == size }) {
            "Grid must be ${size}x${size}"
        }
    }

    val words: List<String>
        get() = placements.map { it.word }

    fun isInBounds(pos: GridPos): Boolean =
        pos.row in 0 until size && pos.col in 0 until size

    fun charAt(pos: GridPos): Char {
        require(isInBounds(pos)) { "Position $pos is out of bounds for board size $size" }
        return grid[pos.row][pos.col]
    }
}

enum class HintLevel {
    FIRST_LETTER,
    FIRST_AND_DIRECTION,
    REVEAL_WORD
}

data class WordHint(
    val word: String,
    val level: HintLevel,
    val startPos: GridPos,
    val direction: Direction? = null,
    val cells: List<GridPos> = listOf(startPos)
)

enum class AppTheme {
    SYSTEM,
    LIGHT,
    DARK,
    SEPIA,
    AMOLED
}

data class GameSettings(
    val uiLanguage: Language = Language.PL,
    val puzzleLanguage: Language = Language.PL,
    val theme: AppTheme = AppTheme.SYSTEM,
    val showTimer: Boolean = true,
    val colorfulHighlights: Boolean = true,
    val hapticFeedback: Boolean = true,
    val keepScreenOn: Boolean = false
)

enum class SelectionOutcome {
    FOUND,
    ALREADY_FOUND,
    NOT_A_WORD,
    INVALID_LINE
}

data class SelectionResult(
    val outcome: SelectionOutcome,
    val matchedPlacement: WordPlacement? = null,
    val path: List<GridPos> = emptyList()
)

data class GameState(
    val board: WordSearchBoard,
    val foundWords: Set<String> = emptySet(),
    val foundPlacements: List<WordPlacement> = emptyList(),
    val activeHint: WordHint? = null,
    val hintsUsed: Int = 0,
    val wrongAttempts: Int = 0,
    val elapsedSeconds: Long = 0L,
    val isPaused: Boolean = false
) {
    val totalWords: Int
        get() = board.placements.size

    val foundCount: Int
        get() = foundWords.size

    val remainingWords: List<String>
        get() = board.words.filterNot { it in foundWords }

    val isCompleted: Boolean
        get() = totalWords > 0 && foundWords.size == totalWords
}
