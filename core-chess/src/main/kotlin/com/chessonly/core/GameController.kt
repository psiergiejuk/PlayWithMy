package com.chessonly.core

import kotlin.random.Random

class GameController(
    mode: GameMode,
    aiDifficulty: AiDifficulty = AiDifficulty.MEDIUM,
    humanColor: PieceColor = PieceColor.WHITE,
    initialBoard: ChessBoard = ChessBoard.initial(),
    private val ai: ChessAi = ChessAi(Random.Default)
) {
    var state: GameState = createInitialState(initialBoard, mode, aiDifficulty, humanColor)
        private set

    constructor(savedState: GameState, ai: ChessAi = ChessAi(Random.Default)) : this(
        mode = savedState.mode,
        aiDifficulty = savedState.aiDifficulty,
        humanColor = savedState.humanColor,
        initialBoard = savedState.board,
        ai = ai
    ) {
        state = savedState
    }

    fun isAiTurn(): Boolean =
        state.mode == GameMode.VS_AI &&
            !state.isGameOver &&
            state.currentPlayer != state.humanColor

    fun onSquareTapped(square: Square): Boolean {
        if (state.isPaused || state.isGameOver || !square.isInBounds()) return false
        if (state.pendingPromotion != null) return false

        val selected = state.selectedSquare
        if (selected != null) {
            val matching = state.legalMoves.filter { it.from == selected && it.to == square }
            if (matching.isNotEmpty()) {
                if (matching.size > 1 && matching.any { it.promotion != null }) {
                    state = state.copy(pendingPromotion = selected to square)
                    return true
                }
                executeMove(matching.first())
                return true
            }
        }

        val hasLegalFrom = state.legalMoves.any { it.from == square }
        if (hasLegalFrom) {
            state = state.copy(selectedSquare = square)
            return true
        }

        if (state.selectedSquare != null) {
            state = state.copy(selectedSquare = null)
        }
        return false
    }

    fun selectPromotion(pieceType: PieceType): Boolean {
        val pending = state.pendingPromotion ?: return false
        if (state.isPaused || state.isGameOver) return false
        val move = state.legalMoves.firstOrNull {
            it.from == pending.first && it.to == pending.second && it.promotion == pieceType
        } ?: return false
        executeMove(move)
        return true
    }

    fun cancelPromotion() {
        if (state.pendingPromotion != null) {
            state = state.copy(pendingPromotion = null)
        }
    }

    fun applyRemoteMove(from: Square, to: Square, promotion: PieceType? = null): Boolean {
        if (state.isGameOver) return false
        val move = state.legalMoves.firstOrNull {
            it.from == from && it.to == to && it.promotion == promotion
        } ?: return false
        executeMove(move)
        return true
    }

    fun playAiTurn(): ChessMove? {
        if (!isAiTurn() || state.isPaused) return null
        val aiColor = state.humanColor.opponent()
        val chosen = ai.chooseMove(state.board, aiColor, state.aiDifficulty) ?: return null
        executeMove(chosen)
        return chosen
    }

    private fun executeMove(move: ChessMove) {
        val boardBefore = state.board
        val san = MoveGenerator.toSan(boardBefore, move, state.legalMoves)
        val captured = boardBefore.capturedPieceOf(move)
        val nextBoard = boardBefore.applyMove(move)
        val posKeyAfter = nextBoard.positionKey()
        val entry = HistoryEntry(
            boardBefore = boardBefore,
            move = move,
            san = san,
            capturedPiece = captured,
            positionKeyAfter = posKeyAfter
        )
        val nextHistory = state.history + entry
        val nextLegal = MoveGenerator.generateLegalMoves(nextBoard, nextBoard.turn)
        val nextInCheck = MoveGenerator.isInCheck(nextBoard, nextBoard.turn)

        val repetitions = countOccurrences(nextHistory, initialPositionKey(nextHistory, boardBefore), posKeyAfter)
        val nextStatus = when {
            nextLegal.isEmpty() -> {
                if (nextInCheck) {
                    if (boardBefore.turn == PieceColor.WHITE) GameStatus.WHITE_WON else GameStatus.BLACK_WON
                } else {
                    GameStatus.DRAW_STALEMATE
                }
            }
            nextBoard.halfMoveClock >= FIFTY_MOVE_HALF_MOVES -> GameStatus.DRAW_FIFTY_MOVE
            nextBoard.isInsufficientMaterial() -> GameStatus.DRAW_INSUFFICIENT
            repetitions >= 3 -> GameStatus.DRAW_REPETITION
            else -> GameStatus.IN_PROGRESS
        }

        state = state.copy(
            board = nextBoard,
            status = nextStatus,
            legalMoves = if (nextStatus == GameStatus.IN_PROGRESS) nextLegal else emptyList(),
            selectedSquare = null,
            pendingPromotion = null,
            hint = null,
            isInCheck = nextInCheck,
            history = nextHistory
        )
    }

    private fun initialPositionKey(history: List<HistoryEntry>, fallbackBoard: ChessBoard): String =
        history.firstOrNull()?.boardBefore?.positionKey() ?: fallbackBoard.positionKey()

    private fun countOccurrences(history: List<HistoryEntry>, startKey: String, targetKey: String): Int {
        var count = if (startKey == targetKey) 1 else 0
        for (entry in history) {
            if (entry.positionKeyAfter == targetKey) count++
        }
        return count
    }

    fun undo(): Boolean {
        if (state.isPaused || state.history.isEmpty()) return false

        val steps = when (state.mode) {
            GameMode.TWO_PLAYERS -> 1
            GameMode.VS_AI -> {
                if (state.history.last().boardBefore.turn != state.humanColor) {
                    if (state.history.size < 2) return false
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
        val legal = MoveGenerator.generateLegalMoves(target.boardBefore, target.boardBefore.turn)
        val inCheck = MoveGenerator.isInCheck(target.boardBefore, target.boardBefore.turn)

        state = state.copy(
            board = target.boardBefore,
            status = GameStatus.IN_PROGRESS,
            legalMoves = legal,
            selectedSquare = null,
            pendingPromotion = null,
            hint = null,
            isInCheck = inCheck,
            history = mutableHistory
        )
        return true
    }

    fun requestHint(): HintSuggestion? {
        if (state.isPaused || state.isGameOver) return null
        val suggestion = HintEngine.suggestMove(state.board, state.currentPlayer) ?: return null
        state = state.copy(
            hint = suggestion,
            selectedSquare = suggestion.move.from,
            pendingPromotion = null,
            hintsUsed = state.hintsUsed + 1
        )
        return suggestion
    }

    fun dismissHint() {
        if (state.hint != null) {
            state = state.copy(hint = null)
        }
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
            ChessBoard.initial(),
            state.mode,
            state.aiDifficulty,
            state.humanColor
        )
    }

    companion object {
        private const val FIFTY_MOVE_HALF_MOVES = 100

        private fun createInitialState(
            board: ChessBoard,
            mode: GameMode,
            aiDifficulty: AiDifficulty,
            humanColor: PieceColor
        ): GameState {
            val legal = MoveGenerator.generateLegalMoves(board, board.turn)
            val inCheck = MoveGenerator.isInCheck(board, board.turn)
            val status = when {
                legal.isEmpty() -> if (inCheck) {
                    if (board.turn == PieceColor.WHITE) GameStatus.BLACK_WON else GameStatus.WHITE_WON
                } else {
                    GameStatus.DRAW_STALEMATE
                }
                board.halfMoveClock >= FIFTY_MOVE_HALF_MOVES -> GameStatus.DRAW_FIFTY_MOVE
                board.isInsufficientMaterial() -> GameStatus.DRAW_INSUFFICIENT
                else -> GameStatus.IN_PROGRESS
            }
            return GameState(
                board = board,
                mode = mode,
                aiDifficulty = aiDifficulty,
                humanColor = humanColor,
                status = status,
                legalMoves = if (status == GameStatus.IN_PROGRESS) legal else emptyList(),
                isInCheck = inCheck
            )
        }
    }
}
