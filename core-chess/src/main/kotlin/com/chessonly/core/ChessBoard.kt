package com.chessonly.core

class ChessBoard(
    val cells: List<List<ChessPiece?>>,
    val turn: PieceColor = PieceColor.WHITE,
    val castling: CastlingRights = CastlingRights(),
    val enPassantTarget: Square? = null,
    val halfMoveClock: Int = 0,
    val fullMoveNumber: Int = 1
) {
    init {
        require(cells.size == SIZE && cells.all { it.size == SIZE }) {
            "Chess board must be ${SIZE}x${SIZE}"
        }
    }

    fun pieceAt(square: Square): ChessPiece? =
        if (square.isInBounds()) cells[square.row][square.col] else null

    fun pieceAt(row: Int, col: Int): ChessPiece? =
        if (row in 0 until SIZE && col in 0 until SIZE) cells[row][col] else null

    fun findKing(color: PieceColor): Square? {
        for (r in 0 until SIZE) {
            for (c in 0 until SIZE) {
                val p = cells[r][c]
                if (p != null && p.color == color && p.type == PieceType.KING) {
                    return Square(r, c)
                }
            }
        }
        return null
    }

    fun totalPieceCount(): Int {
        var count = 0
        for (r in 0 until SIZE) {
            for (c in 0 until SIZE) {
                if (cells[r][c] != null) count++
            }
        }
        return count
    }

    fun capturedPieceOf(move: ChessMove): ChessPiece? = when {
        move.isEnPassant -> pieceAt(move.from.row, move.to.col)
        else -> pieceAt(move.to)
    }

    fun applyMove(move: ChessMove): ChessBoard {
        val moving = pieceAt(move.from) ?: return this
        val next = cells.map { it.toMutableList() }
        val captured = capturedPieceOf(move)

        next[move.from.row][move.from.col] = null
        if (move.isEnPassant) {
            next[move.from.row][move.to.col] = null
        }

        val placedPiece = if (move.promotion != null) {
            ChessPiece(moving.color, move.promotion)
        } else {
            moving
        }
        next[move.to.row][move.to.col] = placedPiece

        if (move.isCastleKingSide) {
            val rank = move.from.row
            val rook = next[rank][7]
            next[rank][7] = null
            next[rank][5] = rook
        } else if (move.isCastleQueenSide) {
            val rank = move.from.row
            val rook = next[rank][0]
            next[rank][0] = null
            next[rank][3] = rook
        }

        var wK = castling.whiteKingSide
        var wQ = castling.whiteQueenSide
        var bK = castling.blackKingSide
        var bQ = castling.blackQueenSide

        // Moving king clears both castling sides for that color
        if (moving.type == PieceType.KING) {
            if (moving.color == PieceColor.WHITE) {
                wK = false
                wQ = false
            } else {
                bK = false
                bQ = false
            }
        }
        // Moving or capturing a rook on its home corner clears that corner's right
        if (move.from == WHITE_A_ROOK || move.to == WHITE_A_ROOK) wQ = false
        if (move.from == WHITE_H_ROOK || move.to == WHITE_H_ROOK) wK = false
        if (move.from == BLACK_A_ROOK || move.to == BLACK_A_ROOK) bQ = false
        if (move.from == BLACK_H_ROOK || move.to == BLACK_H_ROOK) bK = false

        val nextEnPassant = if (
            moving.type == PieceType.PAWN &&
            kotlin.math.abs(move.to.row - move.from.row) == 2
        ) {
            Square((move.from.row + move.to.row) / 2, move.from.col)
        } else {
            null
        }

        val nextHalfMove = if (moving.type == PieceType.PAWN || captured != null) {
            0
        } else {
            halfMoveClock + 1
        }
        val nextFullMove = if (turn == PieceColor.BLACK) fullMoveNumber + 1 else fullMoveNumber

        return ChessBoard(
            cells = next,
            turn = turn.opponent(),
            castling = CastlingRights(wK, wQ, bK, bQ),
            enPassantTarget = nextEnPassant,
            halfMoveClock = nextHalfMove,
            fullMoveNumber = nextFullMove
        )
    }

    fun isInsufficientMaterial(): Boolean {
        val whiteMinors = mutableListOf<Pair<PieceType, Boolean>>()
        val blackMinors = mutableListOf<Pair<PieceType, Boolean>>()

        for (r in 0 until SIZE) {
            for (c in 0 until SIZE) {
                val p = cells[r][c] ?: continue
                when (p.type) {
                    PieceType.KING -> Unit
                    PieceType.PAWN, PieceType.ROOK, PieceType.QUEEN -> return false
                    PieceType.KNIGHT, PieceType.BISHOP -> {
                        val isDark = (r + c) % 2 == 1
                        if (p.color == PieceColor.WHITE) whiteMinors += p.type to isDark
                        else blackMinors += p.type to isDark
                    }
                }
            }
        }

        val totalMinors = whiteMinors.size + blackMinors.size
        if (totalMinors <= 1) return true // K vs K, K+B vs K, K+N vs K
        if (whiteMinors.size == 1 && blackMinors.size == 1) {
            val w = whiteMinors.first()
            val b = blackMinors.first()
            // K+B vs K+B on same-colored squares cannot force mate
            if (w.first == PieceType.BISHOP && b.first == PieceType.BISHOP && w.second == b.second) {
                return true
            }
        }
        return false
    }

    /** Board placement + turn + castling + EP target (used for threefold repetition). */
    fun positionKey(): String = buildString {
        append(placementFen())
        append(' ')
        append(if (turn == PieceColor.WHITE) 'w' else 'b')
        append(' ')
        append(castling.toFen())
        append(' ')
        append(enPassantTarget?.algebraic() ?: "-")
    }

    private fun placementFen(): String = buildString {
        for (r in 0 until SIZE) {
            var empty = 0
            for (c in 0 until SIZE) {
                val p = cells[r][c]
                if (p == null) {
                    empty++
                } else {
                    if (empty > 0) {
                        append(empty)
                        empty = 0
                    }
                    append(p.fenChar)
                }
            }
            if (empty > 0) append(empty)
            if (r < SIZE - 1) append('/')
        }
    }

    fun toFen(): String = "${positionKey()} $halfMoveClock $fullMoveNumber"

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ChessBoard) return false
        return cells == other.cells &&
            turn == other.turn &&
            castling == other.castling &&
            enPassantTarget == other.enPassantTarget &&
            halfMoveClock == other.halfMoveClock &&
            fullMoveNumber == other.fullMoveNumber
    }

    override fun hashCode(): Int {
        var result = cells.hashCode()
        result = 31 * result + turn.hashCode()
        result = 31 * result + castling.hashCode()
        result = 31 * result + (enPassantTarget?.hashCode() ?: 0)
        result = 31 * result + halfMoveClock
        result = 31 * result + fullMoveNumber
        return result
    }

    companion object {
        const val SIZE = 8
        const val INITIAL_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        private val WHITE_A_ROOK = Square(7, 0)
        private val WHITE_H_ROOK = Square(7, 7)
        private val BLACK_A_ROOK = Square(0, 0)
        private val BLACK_H_ROOK = Square(0, 7)

        fun initial(): ChessBoard = fromFen(INITIAL_FEN)

        fun empty(turn: PieceColor = PieceColor.WHITE): ChessBoard = ChessBoard(
            cells = List(SIZE) { List(SIZE) { null } },
            turn = turn,
            castling = CastlingRights.NONE
        )

        fun fromFen(fen: String): ChessBoard {
            val parts = fen.trim().split(Regex("\\s+"))
            require(parts.size >= 4) { "Invalid FEN string: $fen" }

            val rows = parts[0].split('/')
            require(rows.size == SIZE) { "FEN must have $SIZE ranks: $fen" }

            val cells = rows.map { rowStr ->
                val row = mutableListOf<ChessPiece?>()
                for (ch in rowStr) {
                    if (ch in '1'..'8') {
                        repeat(ch - '0') { row.add(null) }
                    } else {
                        val piece = ChessPiece.fromFenChar(ch)
                            ?: throw IllegalArgumentException("Invalid FEN piece char '$ch' in $fen")
                        row.add(piece)
                    }
                }
                require(row.size == SIZE) { "FEN rank '$rowStr' does not have $SIZE squares" }
                row.toList()
            }

            val turn = when (parts[1]) {
                "w" -> PieceColor.WHITE
                "b" -> PieceColor.BLACK
                else -> throw IllegalArgumentException("Invalid FEN active color: ${parts[1]}")
            }
            val castling = CastlingRights.fromFen(parts[2])
            val ep = if (parts[3] == "-") null else Square.fromAlgebraic(parts[3])
            val halfMove = parts.getOrNull(4)?.toIntOrNull() ?: 0
            val fullMove = parts.getOrNull(5)?.toIntOrNull() ?: 1

            return ChessBoard(
                cells = cells,
                turn = turn,
                castling = castling,
                enPassantTarget = ep,
                halfMoveClock = halfMove,
                fullMoveNumber = fullMove
            )
        }
    }
}
