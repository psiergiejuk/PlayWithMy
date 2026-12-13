package com.sudokuonly.core.engine

import com.sudokuonly.core.model.Cell
import com.sudokuonly.core.model.Difficulty
import com.sudokuonly.core.model.GameSettings
import com.sudokuonly.core.model.GameState
import com.sudokuonly.core.model.GameStatus
import com.sudokuonly.core.model.Hint
import com.sudokuonly.core.model.Position
import com.sudokuonly.core.model.SudokuBoard

class GameController(
    initialBoard: SudokuBoard,
    private val solution: SudokuBoard,
    difficulty: Difficulty,
    private var settings: GameSettings = GameSettings(),
    private val hintEngine: HintEngine = HintEngine(),
    private val validator: SudokuValidator = SudokuValidator(),
    initialMistakes: Int = 0,
    initialHintsUsed: Int = 0,
    initialElapsedSeconds: Long = 0L,
) {
    private val undoStack = ArrayDeque<SudokuBoard>()
    private val redoStack = ArrayDeque<SudokuBoard>()

    private var _state = GameState(
        board = initialBoard,
        solution = solution,
        difficulty = difficulty,
        mistakes = initialMistakes,
        hintsUsed = initialHintsUsed,
        elapsedSeconds = initialElapsedSeconds,
    )

    val state: GameState
        get() = _state

    fun updateSettings(newSettings: GameSettings) {
        settings = newSettings
    }

    fun selectCell(pos: Position?): GameState {
        if (_state.status == GameStatus.WON || _state.status == GameStatus.LOST) return _state
        _state = _state.copy(selectedPosition = pos)
        return _state
    }

    fun toggleNotesMode(): GameState {
        if (_state.status != GameStatus.IN_PROGRESS) return _state
        _state = _state.copy(notesMode = !_state.notesMode)
        return _state
    }

    fun inputNumber(number: Int): GameState {
        require(number in 1..9) { "Number must be in 1..9, got $number" }
        if (_state.status != GameStatus.IN_PROGRESS) return _state

        val pos = _state.selectedPosition ?: return _state
        val currentCell = _state.board[pos]
        if (currentCell.isGiven) return _state

        return if (_state.notesMode) {
            toggleNote(pos, currentCell, number)
        } else {
            placeNumber(pos, currentCell, number)
        }
    }

    private fun toggleNote(pos: Position, currentCell: Cell, number: Int): GameState {
        if (currentCell.isFilled) return _state

        val updatedNotes = if (number in currentCell.notes) {
            currentCell.notes - number
        } else {
            currentCell.notes + number
        }

        pushUndo(_state.board)
        val updatedBoard = _state.board.withCell(pos, currentCell.copy(notes = updatedNotes))
        _state = _state.copy(
            board = updatedBoard,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
        )
        return _state
    }

    private fun placeNumber(pos: Position, currentCell: Cell, number: Int): GameState {
        if (currentCell.value == number) return _state

        pushUndo(_state.board)
        var updatedBoard = _state.board.withCell(
            pos,
            Cell(value = number, isGiven = false, notes = emptySet())
        )

        val isCorrect = solution[pos].value == number
        if (settings.autoRemoveNotes && isCorrect) {
            updatedBoard = removePeerNotes(updatedBoard, pos, number)
        }

        var mistakes = _state.mistakes
        var status = _state.status

        if (!isCorrect) {
            mistakes++
            if (settings.mistakeLimitEnabled && mistakes >= settings.maxMistakes) {
                status = GameStatus.LOST
            }
        } else if (validator.isSolved(updatedBoard)) {
            status = GameStatus.WON
        }

        _state = _state.copy(
            board = updatedBoard,
            mistakes = mistakes,
            status = status,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
        )
        return _state
    }

    fun eraseSelected(): GameState {
        if (_state.status != GameStatus.IN_PROGRESS) return _state
        val pos = _state.selectedPosition ?: return _state
        val cell = _state.board[pos]
        if (cell.isGiven || (cell.isEmpty && cell.notes.isEmpty())) return _state

        pushUndo(_state.board)
        val updatedBoard = _state.board.withCell(pos, Cell())
        _state = _state.copy(
            board = updatedBoard,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
        )
        return _state
    }

    fun undo(): GameState {
        if (_state.status != GameStatus.IN_PROGRESS || undoStack.isEmpty()) return _state
        redoStack.addLast(_state.board)
        val previous = undoStack.removeLast()
        _state = _state.copy(
            board = previous,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
        )
        return _state
    }

    fun redo(): GameState {
        if (_state.status != GameStatus.IN_PROGRESS || redoStack.isEmpty()) return _state
        undoStack.addLast(_state.board)
        val next = redoStack.removeLast()
        _state = _state.copy(
            board = next,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
        )
        return _state
    }

    fun requestHint(): Hint? {
        if (_state.status != GameStatus.IN_PROGRESS) return null
        val hint = hintEngine.getHint(_state.board, solution, _state.selectedPosition) ?: return null
        _state = _state.copy(
            hintsUsed = _state.hintsUsed + 1,
            selectedPosition = hint.position,
        )
        return hint
    }

    fun remainingCounts(): Map<Int, Int> {
        val counts = IntArray(10)
        for (r in 0..8) {
            for (c in 0..8) {
                val value = _state.board[r, c].value
                if (value in 1..9 && value == solution[r, c].value) {
                    counts[value]++
                }
            }
        }
        return (1..9).associateWith { digit -> maxOf(0, 9 - counts[digit]) }
    }

    fun togglePause(): GameState {
        val nextStatus = when (_state.status) {
            GameStatus.IN_PROGRESS -> GameStatus.PAUSED
            GameStatus.PAUSED -> GameStatus.IN_PROGRESS
            GameStatus.WON, GameStatus.LOST -> _state.status
        }
        _state = _state.copy(status = nextStatus)
        return _state
    }

    fun continueWithoutMistakeLimit(): GameState {
        if (_state.status != GameStatus.LOST) return _state
        settings = settings.copy(mistakeLimitEnabled = false)
        _state = _state.copy(status = GameStatus.IN_PROGRESS)
        return _state
    }

    fun tickTimer(): GameState {
        if (_state.status != GameStatus.IN_PROGRESS) return _state
        _state = _state.copy(elapsedSeconds = _state.elapsedSeconds + 1L)
        return _state
    }

    private fun pushUndo(boardSnapshot: SudokuBoard) {
        undoStack.addLast(boardSnapshot)
        redoStack.clear()
    }

    private fun removePeerNotes(board: SudokuBoard, pos: Position, digit: Int): SudokuBoard {
        val startRow = pos.boxRow * 3
        val startCol = pos.boxCol * 3

        val updatedCells = board.cells.mapIndexed { r, row ->
            row.mapIndexed { c, cell ->
                val isPeer = (r == pos.row || c == pos.col || (r in startRow until startRow + 3 && c in startCol until startCol + 3)) &&
                    !(r == pos.row && c == pos.col)
                if (isPeer && digit in cell.notes) {
                    cell.copy(notes = cell.notes - digit)
                } else {
                    cell
                }
            }
        }
        return SudokuBoard(updatedCells)
    }
}
