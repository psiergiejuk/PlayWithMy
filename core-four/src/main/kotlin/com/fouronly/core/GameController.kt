package com.fouronly.core

import kotlin.random.Random

class GameController(
    mode: GameMode,
    aiDifficulty: AiDifficulty = AiDifficulty.MEDIUM,
    startingPlayer: Player = Player.PLAYER_1,
    private val ai: ConnectFourAi = ConnectFourAi(Random.Default)
) {
    var state: GameState = GameState(
        board = ConnectFourBoard(),
        mode = mode,
        aiDifficulty = aiDifficulty,
        currentPlayer = startingPlayer
    )
        private set

    constructor(savedState: GameState, ai: ConnectFourAi = ConnectFourAi(Random.Default)) : this(
        mode = savedState.mode,
        aiDifficulty = savedState.aiDifficulty,
        startingPlayer = savedState.currentPlayer,
        ai = ai
    ) {
        state = savedState
    }

    fun playColumn(col: Int): Boolean {
        if (state.isPaused || state.isGameOver) return false
        val player = state.currentPlayer
        val dropped = state.board.dropDisc(col, player) ?: return false
        val (nextBoard, pos) = dropped
        val winInfo = WinDetector.detectWin(nextBoard)
        val nextStatus = when {
            winInfo != null && winInfo.winner == Player.PLAYER_1 -> GameStatus.PLAYER_1_WON
            winInfo != null && winInfo.winner == Player.PLAYER_2 -> GameStatus.PLAYER_2_WON
            nextBoard.isFull() -> GameStatus.DRAW
            else -> GameStatus.IN_PROGRESS
        }
        val move = MoveRecord(row = pos.row, col = pos.col, player = player)
        state = state.copy(
            board = nextBoard,
            currentPlayer = if (nextStatus == GameStatus.IN_PROGRESS) player.opponent() else player,
            status = nextStatus,
            winningCells = winInfo?.cells.orEmpty(),
            moveHistory = state.moveHistory + move,
            hintColumn = null
        )
        return true
    }

    fun playAiTurn(): MoveRecord? {
        if (state.mode != GameMode.VS_AI || state.isPaused || state.isGameOver) return null
        if (state.currentPlayer != Player.PLAYER_2) return null
        val chosenCol = ai.chooseMove(state.board, Player.PLAYER_2, state.aiDifficulty) ?: return null
        if (!playColumn(chosenCol)) return null
        return state.lastMove
    }

    fun undo(): Boolean {
        if (state.isPaused || state.moveHistory.isEmpty()) return false

        val stepsToUndo = when (state.mode) {
            GameMode.TWO_PLAYERS -> 1
            GameMode.VS_AI -> {
                if (state.moveHistory.last().player == Player.PLAYER_2 && state.moveHistory.size >= 2) {
                    2
                } else {
                    1
                }
            }
        }

        var board = state.board
        val history = state.moveHistory.toMutableList()
        var lastRemovedPlayer = state.currentPlayer
        repeat(stepsToUndo) {
            if (history.isNotEmpty()) {
                val removed = history.removeAt(history.lastIndex)
                board = board.removeTopDisc(removed.col)
                lastRemovedPlayer = removed.player
            }
        }

        state = state.copy(
            board = board,
            currentPlayer = lastRemovedPlayer,
            status = GameStatus.IN_PROGRESS,
            winningCells = emptyList(),
            moveHistory = history,
            hintColumn = null
        )
        return true
    }

    fun requestHint(): Int? {
        if (state.isPaused || state.isGameOver) return null
        val col = HintEngine.suggestColumn(state.board, state.currentPlayer) ?: return null
        state = state.copy(
            hintColumn = col,
            hintsUsed = state.hintsUsed + 1
        )
        return col
    }

    fun togglePause() {
        if (!state.isGameOver) {
            state = state.copy(isPaused = !state.isPaused)
        }
    }

    fun tickSecond() {
        if (!state.isPaused && !state.isGameOver) {
            state = state.copy(elapsedSeconds = state.elapsedSeconds + 1L)
        }
    }

    fun reset(startingPlayer: Player = Player.PLAYER_1) {
        state = GameState(
            board = ConnectFourBoard(),
            mode = state.mode,
            aiDifficulty = state.aiDifficulty,
            currentPlayer = startingPlayer
        )
    }
}
