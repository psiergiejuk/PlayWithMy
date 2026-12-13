package com.checkersonly.core

enum class Player {
    WHITE,
    BLACK;

    fun opponent(): Player = if (this == WHITE) BLACK else WHITE

    /** Forward row delta for regular (non-king) pieces. */
    val forwardDir: Int
        get() = if (this == WHITE) -1 else 1

    /** Row index where a regular piece promotes to a king. */
    val promotionRow: Int
        get() = if (this == WHITE) 0 else CheckersBoard.SIZE - 1
}

data class Piece(
    val owner: Player,
    val isKing: Boolean = false
)

data class Pos(val row: Int, val col: Int) {
    fun isInBounds(): Boolean = row in 0 until CheckersBoard.SIZE && col in 0 until CheckersBoard.SIZE
    fun isDarkSquare(): Boolean = (row + col) % 2 == 1
}

data class CheckersMove(
    val path: List<Pos>,
    val captured: List<Pos> = emptyList()
) {
    init {
        require(path.size >= 2) { "Move path must have at least start and end positions" }
    }

    val from: Pos get() = path.first()
    val to: Pos get() = path.last()
    val isCapture: Boolean get() = captured.isNotEmpty()
}

enum class GameMode {
    VS_AI,
    TWO_PLAYERS
}

enum class AiDifficulty(val searchDepth: Int) {
    EASY(1),
    MEDIUM(2),
    HARD(4),
    EXPERT(5)
}

enum class GameStatus {
    IN_PROGRESS,
    WHITE_WON,
    BLACK_WON,
    DRAW
}

enum class Language {
    PL,
    EN
}

enum class AppTheme {
    SYSTEM,
    LIGHT,
    DARK,
    SEPIA,
    AMOLED
}

data class GameSettings(
    val language: Language = Language.PL,
    val theme: AppTheme = AppTheme.SYSTEM,
    val showTimer: Boolean = true,
    val hapticFeedback: Boolean = true,
    val keepScreenOn: Boolean = false
)

data class HistoryEntry(
    val boardBefore: CheckersBoard,
    val playerBefore: Player,
    val halfMovesWithoutCaptureBefore: Int,
    val move: CheckersMove
)

data class GameState(
    val board: CheckersBoard,
    val mode: GameMode,
    val aiDifficulty: AiDifficulty = AiDifficulty.MEDIUM,
    val currentPlayer: Player = Player.WHITE,
    val status: GameStatus = GameStatus.IN_PROGRESS,
    val legalMoves: List<CheckersMove> = emptyList(),
    val selectedPos: Pos? = null,
    val hintMove: CheckersMove? = null,
    val hintsUsed: Int = 0,
    val halfMovesWithoutCapture: Int = 0,
    val history: List<HistoryEntry> = emptyList(),
    val elapsedSeconds: Long = 0L,
    val isPaused: Boolean = false
) {
    val isGameOver: Boolean
        get() = status != GameStatus.IN_PROGRESS

    val hasMandatoryCapture: Boolean
        get() = legalMoves.any { it.isCapture }

    val movesForSelected: List<CheckersMove>
        get() = if (selectedPos == null) emptyList() else legalMoves.filter { it.from == selectedPos }

    val whitePiecesCount: Int
        get() = board.countPieces(Player.WHITE)

    val blackPiecesCount: Int
        get() = board.countPieces(Player.BLACK)

    val lastMove: CheckersMove?
        get() = history.lastOrNull()?.move
}
