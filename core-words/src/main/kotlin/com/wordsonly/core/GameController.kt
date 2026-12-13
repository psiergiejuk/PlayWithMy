package com.wordsonly.core

class GameController(
    private val initialBoard: WordSearchBoard
) {
    var state: GameState = GameState(board = initialBoard)
        private set

    constructor(savedState: GameState) : this(savedState.board) {
        state = savedState
    }

    fun submitSelection(start: GridPos, end: GridPos): SelectionResult {
        if (state.isPaused || state.isCompleted) {
            return SelectionResult(SelectionOutcome.INVALID_LINE)
        }

        val path = WordSearchValidator.computeLine(start, end, state.board.size)
            ?: return SelectionResult(SelectionOutcome.INVALID_LINE)

        val placement = WordSearchValidator.findMatchingPlacement(state.board, start, end)
        if (placement == null) {
            state = state.copy(wrongAttempts = state.wrongAttempts + 1)
            return SelectionResult(SelectionOutcome.NOT_A_WORD, path = path)
        }

        if (placement.word in state.foundWords) {
            return SelectionResult(
                outcome = SelectionOutcome.ALREADY_FOUND,
                matchedPlacement = placement,
                path = path
            )
        }

        val updatedHint = if (state.activeHint?.word == placement.word) null else state.activeHint
        state = state.copy(
            foundWords = state.foundWords + placement.word,
            foundPlacements = state.foundPlacements + placement,
            activeHint = updatedHint
        )

        return SelectionResult(
            outcome = SelectionOutcome.FOUND,
            matchedPlacement = placement,
            path = path
        )
    }

    fun requestHint(
        level: HintLevel = HintLevel.FIRST_LETTER,
        targetWord: String? = null
    ): WordHint? {
        if (state.isPaused || state.isCompleted) return null

        val hint = HintEngine.nextHint(
            board = state.board,
            foundWords = state.foundWords,
            level = level,
            targetWord = targetWord
        ) ?: return null

        state = state.copy(
            activeHint = hint,
            hintsUsed = state.hintsUsed + 1
        )
        return hint
    }

    fun clearHint() {
        if (state.activeHint != null) {
            state = state.copy(activeHint = null)
        }
    }

    fun togglePause() {
        if (!state.isCompleted) {
            state = state.copy(isPaused = !state.isPaused)
        }
    }

    fun tickSecond() {
        if (!state.isPaused && !state.isCompleted) {
            state = state.copy(elapsedSeconds = state.elapsedSeconds + 1L)
        }
    }

    fun reset() {
        state = GameState(board = initialBoard)
    }
}
