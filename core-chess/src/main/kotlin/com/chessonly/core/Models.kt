package com.chessonly.core

enum class PieceColor {
    WHITE,
    BLACK;

    fun opponent(): PieceColor = if (this == WHITE) BLACK else WHITE

    /** Row delta when moving forward (row 0 = rank 8, row 7 = rank 1). */
    val forwardDir: Int
        get() = if (this == WHITE) -1 else 1

    val homeRank: Int
        get() = if (this == WHITE) 7 else 0

    val pawnStartRank: Int
        get() = if (this == WHITE) 6 else 1

    val promotionRank: Int
        get() = if (this == WHITE) 0 else 7
}

enum class PieceType(val materialValue: Int, val fenUpper: Char, val sanLetter: String) {
    PAWN(100, 'P', ""),
    KNIGHT(320, 'N', "N"),
    BISHOP(330, 'B', "B"),
    ROOK(500, 'R', "R"),
    QUEEN(900, 'Q', "Q"),
    KING(20_000, 'K', "K");

    companion object {
        val PROMOTION_CHOICES: List<PieceType> = listOf(QUEEN, ROOK, BISHOP, KNIGHT)
    }
}

data class ChessPiece(
    val color: PieceColor,
    val type: PieceType
) {
    val fenChar: Char
        get() = if (color == PieceColor.WHITE) type.fenUpper else type.fenUpper.lowercaseChar()

    companion object {
        fun fromFenChar(ch: Char): ChessPiece? {
            val color = if (ch.isUpperCase()) PieceColor.WHITE else PieceColor.BLACK
            val type = when (ch.uppercaseChar()) {
                'P' -> PieceType.PAWN
                'N' -> PieceType.KNIGHT
                'B' -> PieceType.BISHOP
                'R' -> PieceType.ROOK
                'Q' -> PieceType.QUEEN
                'K' -> PieceType.KING
                else -> return null
            }
            return ChessPiece(color, type)
        }
    }
}

data class Square(val row: Int, val col: Int) {
    fun isInBounds(): Boolean = row in 0 until ChessBoard.SIZE && col in 0 until ChessBoard.SIZE

    fun isDarkSquare(): Boolean = (row + col) % 2 == 1

    fun algebraic(): String = "${('a' + col)}${8 - row}"

    companion object {
        fun fromAlgebraic(s: String): Square? {
            if (s.length != 2) return null
            val col = s[0] - 'a'
            val row = 8 - (s[1] - '0')
            val sq = Square(row, col)
            return if (sq.isInBounds()) sq else null
        }
    }
}

data class CastlingRights(
    val whiteKingSide: Boolean = true,
    val whiteQueenSide: Boolean = true,
    val blackKingSide: Boolean = true,
    val blackQueenSide: Boolean = true
) {
    fun toFen(): String = buildString {
        if (whiteKingSide) append('K')
        if (whiteQueenSide) append('Q')
        if (blackKingSide) append('k')
        if (blackQueenSide) append('q')
        if (isEmpty()) append('-')
    }

    companion object {
        val NONE = CastlingRights(false, false, false, false)

        fun fromFen(s: String): CastlingRights = CastlingRights(
            whiteKingSide = 'K' in s,
            whiteQueenSide = 'Q' in s,
            blackKingSide = 'k' in s,
            blackQueenSide = 'q' in s
        )
    }
}

data class ChessMove(
    val from: Square,
    val to: Square,
    val promotion: PieceType? = null,
    val isEnPassant: Boolean = false,
    val isCastleKingSide: Boolean = false,
    val isCastleQueenSide: Boolean = false,
    val isCapture: Boolean = false
) {
    val isCastle: Boolean
        get() = isCastleKingSide || isCastleQueenSide

    fun uci(): String = buildString {
        append(from.algebraic())
        append(to.algebraic())
        if (promotion != null) {
            append(promotion.fenUpper.lowercaseChar())
        }
    }
}

enum class GameMode {
    VS_AI,
    TWO_PLAYERS
}

enum class AiDifficulty(val searchDepth: Int) {
    EASY(1),
    MEDIUM(2),
    HARD(3),
    EXPERT(4)
}

enum class GameStatus {
    IN_PROGRESS,
    WHITE_WON,
    BLACK_WON,
    DRAW_STALEMATE,
    DRAW_FIFTY_MOVE,
    DRAW_INSUFFICIENT,
    DRAW_REPETITION;

    val isDraw: Boolean
        get() = this == DRAW_STALEMATE ||
            this == DRAW_FIFTY_MOVE ||
            this == DRAW_INSUFFICIENT ||
            this == DRAW_REPETITION
}

enum class HintReason {
    CHECKMATE,
    WIN_MATERIAL,
    PROMOTION,
    CHECK,
    CASTLING,
    DEVELOPMENT,
    POSITIONAL
}

data class HintSuggestion(
    val move: ChessMove,
    val san: String,
    val reason: HintReason,
    val capturedType: PieceType? = null,
    val scoreCentipawns: Int = 0
)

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
    val keepScreenOn: Boolean = false,
    val showCoordinates: Boolean = true,
    val flipBoardInTwoPlayer: Boolean = false
)

data class HistoryEntry(
    val boardBefore: ChessBoard,
    val move: ChessMove,
    val san: String,
    val capturedPiece: ChessPiece?,
    val positionKeyAfter: String
)

data class GameState(
    val board: ChessBoard,
    val mode: GameMode,
    val aiDifficulty: AiDifficulty = AiDifficulty.MEDIUM,
    val humanColor: PieceColor = PieceColor.WHITE,
    val status: GameStatus = GameStatus.IN_PROGRESS,
    val legalMoves: List<ChessMove> = emptyList(),
    val selectedSquare: Square? = null,
    val pendingPromotion: Pair<Square, Square>? = null,
    val hint: HintSuggestion? = null,
    val hintsUsed: Int = 0,
    val isInCheck: Boolean = false,
    val history: List<HistoryEntry> = emptyList(),
    val elapsedSeconds: Long = 0L,
    val isPaused: Boolean = false
) {
    val currentPlayer: PieceColor
        get() = board.turn

    val isGameOver: Boolean
        get() = status != GameStatus.IN_PROGRESS

    val lastMove: ChessMove?
        get() = history.lastOrNull()?.move

    val movesForSelected: List<ChessMove>
        get() = if (selectedSquare == null) {
            emptyList()
        } else {
            legalMoves.filter { it.from == selectedSquare }
        }

    val capturedByWhite: List<PieceType>
        get() = history
            .mapNotNull { it.capturedPiece }
            .filter { it.color == PieceColor.BLACK }
            .map { it.type }
            .sortedByDescending { it.materialValue }

    val capturedByBlack: List<PieceType>
        get() = history
            .mapNotNull { it.capturedPiece }
            .filter { it.color == PieceColor.WHITE }
            .map { it.type }
            .sortedByDescending { it.materialValue }

    /** Positive means White leads in material (in pawn units, e.g. +3). */
    val materialBalancePawns: Int
        get() {
            var white = 0
            var black = 0
            for (r in 0 until ChessBoard.SIZE) {
                for (c in 0 until ChessBoard.SIZE) {
                    val p = board.cells[r][c] ?: continue
                    if (p.type == PieceType.KING) continue
                    if (p.color == PieceColor.WHITE) white += p.type.materialValue
                    else black += p.type.materialValue
                }
            }
            return (white - black) / 100
        }
}
