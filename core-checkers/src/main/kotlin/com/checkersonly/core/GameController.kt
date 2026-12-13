package com.checkersonly.core

import kotlin.random.Random

class GameController(
    mode: GameMode,
    aiDifficulty: AiDifficulty = AiDifficulty.MEDIUM,
    initialBoard: CheckersBoard = CheckersBoard.initial(),
    startingPlayer: Player = Player.WHITE,
    private val ai: CheckersAi = CheckersAi(Random.Default)
) {
    var state: GameState = createInitialState(initialBoard, mode, aiDifficulty, startingPlayer)
        private set

    constructor(savedState: GameState, ai: CheckersAi = CheckersAi(Random.Default)) : this(
        mode = savedState.mode,
        aiDifficulty = savedState.aiDifficulty,
        initialBoard = savedState.board,
        startingPlayer = savedState.currentPlayer,
        ai = ai
    ) {
        state = savedState
    }

    fun onSquareTapped(pos: Pos): Boolean {
        if (state.isPaused || state.isGameOver || !pos.isInBounds()) return false

        // If a piece is already selected, try to execute a legal move to `pos`
        val selected = state.selectedPos
        if (selected != null) {
            val matchingMove = state.legalMoves.firstOrNull { it.from == selected && it.to == pos }
            if (matchingMove != null) {
                executeMove(matchingMove)
                return true
            }
        }

        // Otherwise select this square if it has a piece of currentPlayer with at least one legal move
        val hasLegalFromPos = state.legalMoves.any { it.from == pos }
        if (hasLegalFromPos) {
            state = state.copy(selectedPos = pos)
            return true
        }

        // Tapping elsewhere clears selection
        if (state.selectedPos != null) {
            state = state.copy(selectedPos = null)
        }
        return false
    }

    fun playAiTurn(): CheckersMove? {
        if (state.mode != GameMode.VS_AI || state.isPaused || state.isGameOver) return null
        if (state.currentPlayer != Player.BLACK) return null

        val chosen = ai.chooseMove(state.board, Player.BLACK, state.aiDifficulty) ?: return null
        executeMove(chosen)
        return chosen
    }

    private fun executeMove(move: CheckersMove) {
        val entry = HistoryEntry(
            boardBefore = state.board,
            playerBefore = state.currentPlayer,
            halfMovesWithoutCaptureBefore = state.halfMovesWithoutCapture,
            move = move
        )
        val nextBoard = state.board.applyMove(move)
        val nextPlayer = state.currentPlayer.opponent()
        val nextLegalMoves = MoveGenerator.generateMoves(nextBoard, nextPlayer)
        val movingPiece = state.board.pieceAt(move.from)
        val nextHalfMoves = if (move.isCapture || movingPiece?.isKing == false) {
            0
        } else {
            state.halfMovesWithoutCapture + 1
        }

        val nextStatus = when {
            nextBoard.countPieces(nextPlayer) == 0 || nextLegalMoves.isEmpty() -> {
                if (state.currentPlayer == Player.WHITE) GameStatus.WHITE_WON else GameStatus.BLACK_WON
            }
            nextHalfMoves >= DRAW_HALF_MOVE_LIMIT -> GameStatus.DRAW
            else -> GameStatus.IN_PROGRESS
        }

        state = state.copy(
            board = nextBoard,
            currentPlayer = if (nextStatus == GameStatus.IN_PROGRESS) nextPlayer else state.currentPlayer,
            status = nextStatus,
            legalMoves = if (nextStatus == GameStatus.IN_PROGRESS) nextLegalMoves else emptyList(),
            selectedPos = null,
            hintMove = null,
            halfMovesWithoutCapture = nextHalfMoves,
            history = state.history + entry
        )
    }

    fun undo(): Boolean {
        if (state.isPaused || state.history.isEmpty()) return false

        val steps = when (state.mode) {
            GameMode.TWO_PLAYERS -> 1
            GameMode.VS_AI -> {
                if (state.history.last().playerBefore == Player.BLACK && state.history.size >= 2) {
                    2
                } else {
                    1
                }
            }
        }

        val mutableHistory = state.history.toMutableList()
        var restored: HistoryEntry? = null
        repeat(steps) {
            if (mutableHistory.isNotEmpty()) {
                restored = mutableHistory.removeAt(mutableHistory.lastIndex)
            }
        }
        val target = restored ?: return false
        val legal = MoveGenerator.generateMoves(target.boardBefore, target.playerBefore)

        state = state.copy(
            board = target.boardBefore,
            currentPlayer = target.playerBefore,
            status = GameStatus.IN_PROGRESS,
            legalMoves = legal,
            selectedPos = null,
            hintMove = null,
            halfMovesWithoutCapture = target.halfMovesWithoutCaptureBefore,
            history = mutableHistory
        )
        return true
    }

    fun requestHint(): CheckersMove? {
        if (state.isPaused || state.isGameOver) return null
        val move = HintEngine.suggestMove(state.board, state.currentPlayer) ?: return null
        state = state.copy(
            hintMove = move,
            selectedPos = move.from,
            hintsUsed = state.hintsUsed + 1
        )
        return move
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

    fun reset() {
        state = createInitialState(
            CheckersBoard.initial(),
            state.mode,
            state.aiDifficulty,
            Player.WHITE
        )
    }

    companion object {
        private const val DRAW_HALF_MOVE_LIMIT = 40

        private fun createInitialState(
            board: CheckersBoard,
            mode: GameMode,
            aiDifficulty: AiDifficulty,
            startingPlayer: Player
        ): GameState {
            val moves = MoveGenerator.generateMoves(board, startingPlayer)
            val status = if (moves.isEmpty()) {
                if (startingPlayer == Player.WHITE) GameStatus.BLACK_WON else GameStatus.WHITE_WON
            } else {
                GameStatus.IN_PROGRESS
            }
            return GameState(
                board = board,
                mode = mode,
                aiDifficulty = aiDifficulty,
                currentPlayer = startingPlayer,
                status = status,
                legalMoves = moves
            )
        }
    }
}
