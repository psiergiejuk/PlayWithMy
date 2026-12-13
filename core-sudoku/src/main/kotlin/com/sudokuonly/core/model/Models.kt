package com.sudokuonly.core.model

data class Position(val row: Int, val col: Int) {
    init {
        require(row in 0..8) { "Row must be in 0..8, got $row" }
        require(col in 0..8) { "Col must be in 0..8, got $col" }
    }

    val boxRow: Int get() = row / 3
    val boxCol: Int get() = col / 3
    val boxIndex: Int get() = boxRow * 3 + boxCol
}

data class Cell(
    val value: Int = 0,
    val isGiven: Boolean = false,
    val notes: Set<Int> = emptySet(),
) {
    init {
        require(value in 0..9) { "Cell value must be in 0..9, got $value" }
        require(notes.all { it in 1..9 }) { "Notes must contain only digits 1..9, got $notes" }
    }

    val isEmpty: Boolean get() = value == 0
    val isFilled: Boolean get() = value != 0
}

enum class Difficulty(val clueRange: IntRange) {
    EASY(38..42),
    MEDIUM(32..36),
    HARD(27..31),
    EXPERT(22..26),
}

data class SudokuBoard(val cells: List<List<Cell>>) {
    init {
        require(cells.size == 9 && cells.all { it.size == 9 }) {
            "SudokuBoard must be a 9x9 grid"
        }
    }

    operator fun get(row: Int, col: Int): Cell = cells[row][col]
    operator fun get(pos: Position): Cell = cells[pos.row][pos.col]

    fun withCell(pos: Position, cell: Cell): SudokuBoard {
        val updatedRow = cells[pos.row].toMutableList().apply { this[pos.col] = cell }
        val updatedCells = cells.toMutableList().apply { this[pos.row] = updatedRow }
        return SudokuBoard(updatedCells)
    }

    fun filledCount(): Int = cells.sumOf { row -> row.count { it.isFilled } }

    fun toIntGrid(): List<List<Int>> = cells.map { row -> row.map { it.value } }

    fun toCompactString(): String = buildString(81) {
        for (r in 0..8) {
            for (c in 0..8) {
                append(cells[r][c].value)
            }
        }
    }

    companion object {
        fun empty(): SudokuBoard = SudokuBoard(
            List(9) { List(9) { Cell() } }
        )

        fun fromGrid(grid: List<List<Int>>, markNonZeroAsGiven: Boolean = true): SudokuBoard {
            require(grid.size == 9 && grid.all { it.size == 9 }) {
                "Grid must be 9x9"
            }
            return SudokuBoard(
                grid.map { row ->
                    row.map { value ->
                        Cell(value = value, isGiven = markNonZeroAsGiven && value != 0)
                    }
                }
            )
        }

        fun fromString(input: String, markNonZeroAsGiven: Boolean = true): SudokuBoard {
            val cleaned = input.filter { it in '0'..'9' || it == '.' }
            require(cleaned.length == 81) {
                "Sudoku string must contain exactly 81 digits or dots, got ${cleaned.length}"
            }
            val grid = List(9) { r ->
                List(9) { c ->
                    val ch = cleaned[r * 9 + c]
                    if (ch == '.') 0 else ch.digitToInt()
                }
            }
            return fromGrid(grid, markNonZeroAsGiven)
        }
    }
}

enum class HintType {
    FIX_MISTAKE,
    NAKED_SINGLE,
    HIDDEN_SINGLE,
    REVEAL_CELL,
}

data class Hint(
    val position: Position,
    val value: Int,
    val type: HintType,
    val relatedPositions: Set<Position> = emptySet(),
)

enum class AppTheme {
    SYSTEM,
    LIGHT,
    DARK,
    SEPIA,
    AMOLED,
}

enum class AppLanguage {
    PL,
    EN,
}

data class GameSettings(
    val highlightMistakes: Boolean = true,
    val highlightRelatedCells: Boolean = true,
    val highlightSameNumbers: Boolean = true,
    val autoRemoveNotes: Boolean = true,
    val mistakeLimitEnabled: Boolean = true,
    val maxMistakes: Int = 3,
    val showTimer: Boolean = true,
    val hideCompletedNumbers: Boolean = true,
    val hapticFeedback: Boolean = true,
    val theme: AppTheme = AppTheme.SYSTEM,
    val language: AppLanguage = AppLanguage.PL,
)

enum class GameStatus {
    IN_PROGRESS,
    PAUSED,
    WON,
    LOST,
}

data class GameState(
    val board: SudokuBoard,
    val solution: SudokuBoard,
    val difficulty: Difficulty,
    val selectedPosition: Position? = null,
    val notesMode: Boolean = false,
    val mistakes: Int = 0,
    val hintsUsed: Int = 0,
    val elapsedSeconds: Long = 0L,
    val status: GameStatus = GameStatus.IN_PROGRESS,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
)

data class GeneratedPuzzle(
    val puzzle: SudokuBoard,
    val solution: SudokuBoard,
    val difficulty: Difficulty,
)
