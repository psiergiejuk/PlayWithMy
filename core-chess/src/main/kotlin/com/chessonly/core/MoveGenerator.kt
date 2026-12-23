package com.chessonly.core

object MoveGenerator {

    private val KNIGHT_DELTAS = arrayOf(
        -2 to -1, -2 to 1, -1 to -2, -1 to 2,
        1 to -2, 1 to 2, 2 to -1, 2 to 1
    )

    private val BISHOP_DIRS = arrayOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
    private val ROOK_DIRS = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
    private val QUEEN_DIRS = BISHOP_DIRS + ROOK_DIRS

    fun isSquareAttacked(board: ChessBoard, target: Square, byColor: PieceColor): Boolean {
        val cells = board.cells

        // 1. Pawn attacks (look backward from target relative to attacker's forwardDir)
        val attackerPawnRow = target.row - byColor.forwardDir
        if (attackerPawnRow in 0 until ChessBoard.SIZE) {
            for (dc in intArrayOf(-1, 1)) {
                val c = target.col + dc
                if (c in 0 until ChessBoard.SIZE) {
                    val p = cells[attackerPawnRow][c]
                    if (p != null && p.color == byColor && p.type == PieceType.PAWN) return true
                }
            }
        }

        // 2. Knight attacks
        for ((dr, dc) in KNIGHT_DELTAS) {
            val r = target.row + dr
            val c = target.col + dc
            if (r in 0 until ChessBoard.SIZE && c in 0 until ChessBoard.SIZE) {
                val p = cells[r][c]
                if (p != null && p.color == byColor && p.type == PieceType.KNIGHT) return true
            }
        }

        // 3. King attacks
        for (dr in -1..1) {
            for (dc in -1..1) {
                if (dr == 0 && dc == 0) continue
                val r = target.row + dr
                val c = target.col + dc
                if (r in 0 until ChessBoard.SIZE && c in 0 until ChessBoard.SIZE) {
                    val p = cells[r][c]
                    if (p != null && p.color == byColor && p.type == PieceType.KING) return true
                }
            }
        }

        // 4. Diagonal sliders (bishop / queen)
        for ((dr, dc) in BISHOP_DIRS) {
            var r = target.row + dr
            var c = target.col + dc
            while (r in 0 until ChessBoard.SIZE && c in 0 until ChessBoard.SIZE) {
                val p = cells[r][c]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                r += dr
                c += dc
            }
        }

        // 5. Orthogonal sliders (rook / queen)
        for ((dr, dc) in ROOK_DIRS) {
            var r = target.row + dr
            var c = target.col + dc
            while (r in 0 until ChessBoard.SIZE && c in 0 until ChessBoard.SIZE) {
                val p = cells[r][c]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                r += dr
                c += dc
            }
        }

        return false
    }

    fun isInCheck(board: ChessBoard, color: PieceColor): Boolean {
        val kingSq = board.findKing(color) ?: return false
        return isSquareAttacked(board, kingSq, color.opponent())
    }

    fun generateLegalMoves(board: ChessBoard, color: PieceColor = board.turn): List<ChessMove> {
        val pseudo = generatePseudoLegalMoves(board, color, capturesOnly = false)
        val legal = ArrayList<ChessMove>(pseudo.size)
        for (move in pseudo) {
            val next = board.applyMove(move)
            if (!isInCheck(next, color)) {
                legal.add(move)
            }
        }
        return legal
    }

    /** Generates legal captures and promotions (for quiescence search). */
    fun generateLegalTacticalMoves(board: ChessBoard, color: PieceColor = board.turn): List<ChessMove> {
        val pseudo = generatePseudoLegalMoves(board, color, capturesOnly = true)
        val legal = ArrayList<ChessMove>(pseudo.size)
        for (move in pseudo) {
            val next = board.applyMove(move)
            if (!isInCheck(next, color)) {
                legal.add(move)
            }
        }
        return legal
    }

    private fun generatePseudoLegalMoves(
        board: ChessBoard,
        color: PieceColor,
        capturesOnly: Boolean
    ): List<ChessMove> {
        val moves = ArrayList<ChessMove>(36)
        val cells = board.cells

        for (r in 0 until ChessBoard.SIZE) {
            for (c in 0 until ChessBoard.SIZE) {
                val piece = cells[r][c] ?: continue
                if (piece.color != color) continue
                val from = Square(r, c)
                when (piece.type) {
                    PieceType.PAWN -> addPawnMoves(board, from, color, capturesOnly, moves)
                    PieceType.KNIGHT -> addJumpMoves(board, from, color, KNIGHT_DELTAS, capturesOnly, moves)
                    PieceType.BISHOP -> addSliderMoves(board, from, color, BISHOP_DIRS, capturesOnly, moves)
                    PieceType.ROOK -> addSliderMoves(board, from, color, ROOK_DIRS, capturesOnly, moves)
                    PieceType.QUEEN -> addSliderMoves(board, from, color, QUEEN_DIRS, capturesOnly, moves)
                    PieceType.KING -> addKingMoves(board, from, color, capturesOnly, moves)
                }
            }
        }
        return moves
    }

    private fun addPawnMoves(
        board: ChessBoard,
        from: Square,
        color: PieceColor,
        capturesOnly: Boolean,
        out: MutableList<ChessMove>
    ) {
        val dir = color.forwardDir
        val oneRow = from.row + dir
        if (oneRow !in 0 until ChessBoard.SIZE) return

        // Captures & en passant
        for (dc in intArrayOf(-1, 1)) {
            val tc = from.col + dc
            if (tc !in 0 until ChessBoard.SIZE) continue
            val to = Square(oneRow, tc)
            val targetPiece = board.cells[oneRow][tc]
            if (targetPiece != null && targetPiece.color != color) {
                if (oneRow == color.promotionRank) {
                    for (promo in PieceType.PROMOTION_CHOICES) {
                        out += ChessMove(from, to, promotion = promo, isCapture = true)
                    }
                } else {
                    out += ChessMove(from, to, isCapture = true)
                }
            } else if (board.enPassantTarget == to) {
                // Only valid if enemy pawn is actually beside us
                val epPawn = board.cells[from.row][tc]
                if (epPawn != null && epPawn.color != color && epPawn.type == PieceType.PAWN) {
                    out += ChessMove(from, to, isEnPassant = true, isCapture = true)
                }
            }
        }

        // Single step forward (also allow promotions in capturesOnly for quiescence)
        if (board.cells[oneRow][from.col] == null) {
            val to = Square(oneRow, from.col)
            if (oneRow == color.promotionRank) {
                for (promo in PieceType.PROMOTION_CHOICES) {
                    out += ChessMove(from, to, promotion = promo, isCapture = false)
                }
            } else if (!capturesOnly) {
                out += ChessMove(from, to)
                val twoRow = from.row + dir * 2
                if (from.row == color.pawnStartRank && board.cells[twoRow][from.col] == null) {
                    out += ChessMove(from, Square(twoRow, from.col))
                }
            }
        }
    }

    private fun addJumpMoves(
        board: ChessBoard,
        from: Square,
        color: PieceColor,
        deltas: Array<Pair<Int, Int>>,
        capturesOnly: Boolean,
        out: MutableList<ChessMove>
    ) {
        val cells = board.cells
        for ((dr, dc) in deltas) {
            val r = from.row + dr
            val c = from.col + dc
            if (r !in 0 until ChessBoard.SIZE || c !in 0 until ChessBoard.SIZE) continue
            val target = cells[r][c]
            if (target == null) {
                if (!capturesOnly) out += ChessMove(from, Square(r, c))
            } else if (target.color != color) {
                out += ChessMove(from, Square(r, c), isCapture = true)
            }
        }
    }

    private fun addSliderMoves(
        board: ChessBoard,
        from: Square,
        color: PieceColor,
        dirs: Array<Pair<Int, Int>>,
        capturesOnly: Boolean,
        out: MutableList<ChessMove>
    ) {
        val cells = board.cells
        for ((dr, dc) in dirs) {
            var r = from.row + dr
            var c = from.col + dc
            while (r in 0 until ChessBoard.SIZE && c in 0 until ChessBoard.SIZE) {
                val target = cells[r][c]
                if (target == null) {
                    if (!capturesOnly) out += ChessMove(from, Square(r, c))
                } else {
                    if (target.color != color) {
                        out += ChessMove(from, Square(r, c), isCapture = true)
                    }
                    break
                }
                r += dr
                c += dc
            }
        }
    }

    private fun addKingMoves(
        board: ChessBoard,
        from: Square,
        color: PieceColor,
        capturesOnly: Boolean,
        out: MutableList<ChessMove>
    ) {
        val cells = board.cells
        for (dr in -1..1) {
            for (dc in -1..1) {
                if (dr == 0 && dc == 0) continue
                val r = from.row + dr
                val c = from.col + dc
                if (r !in 0 until ChessBoard.SIZE || c !in 0 until ChessBoard.SIZE) continue
                val target = cells[r][c]
                if (target == null) {
                    if (!capturesOnly) out += ChessMove(from, Square(r, c))
                } else if (target.color != color) {
                    out += ChessMove(from, Square(r, c), isCapture = true)
                }
            }
        }

        if (capturesOnly) return
        val rank = color.homeRank
        if (from.row != rank || from.col != 4) return
        val enemy = color.opponent()
        if (isSquareAttacked(board, from, enemy)) return

        val canKingSide = if (color == PieceColor.WHITE) board.castling.whiteKingSide else board.castling.blackKingSide
        if (canKingSide) {
            val rook = cells[rank][7]
            if (rook != null && rook.color == color && rook.type == PieceType.ROOK &&
                cells[rank][5] == null && cells[rank][6] == null &&
                !isSquareAttacked(board, Square(rank, 5), enemy) &&
                !isSquareAttacked(board, Square(rank, 6), enemy)
            ) {
                out += ChessMove(from, Square(rank, 6), isCastleKingSide = true)
            }
        }

        val canQueenSide = if (color == PieceColor.WHITE) board.castling.whiteQueenSide else board.castling.blackQueenSide
        if (canQueenSide) {
            val rook = cells[rank][0]
            if (rook != null && rook.color == color && rook.type == PieceType.ROOK &&
                cells[rank][1] == null && cells[rank][2] == null && cells[rank][3] == null &&
                !isSquareAttacked(board, Square(rank, 3), enemy) &&
                !isSquareAttacked(board, Square(rank, 2), enemy)
            ) {
                out += ChessMove(from, Square(rank, 2), isCastleQueenSide = true)
            }
        }
    }

    /** Standard Algebraic Notation (e.g. e4, Nf3, Qxd5, O-O, e8=Q#, Nbd2). */
    fun toSan(board: ChessBoard, move: ChessMove, legalMoves: List<ChessMove>): String {
        val moving = board.pieceAt(move.from) ?: return move.uci()
        val base = when {
            move.isCastleKingSide -> "O-O"
            move.isCastleQueenSide -> "O-O-O"
            moving.type == PieceType.PAWN -> buildString {
                if (move.isCapture) {
                    append('a' + move.from.col)
                    append('x')
                }
                append(move.to.algebraic())
                if (move.promotion != null) {
                    append('=')
                    append(move.promotion.fenUpper)
                }
            }
            else -> buildString {
                append(moving.type.sanLetter)
                val others = legalMoves.filter {
                    it.to == move.to &&
                        it.from != move.from &&
                        board.pieceAt(it.from)?.type == moving.type
                }
                if (others.isNotEmpty()) {
                    val sameFile = others.any { it.from.col == move.from.col }
                    val sameRank = others.any { it.from.row == move.from.row }
                    if (!sameFile) {
                        append('a' + move.from.col)
                    } else if (!sameRank) {
                        append(8 - move.from.row)
                    } else {
                        append(move.from.algebraic())
                    }
                }
                if (move.isCapture) append('x')
                append(move.to.algebraic())
            }
        }

        val after = board.applyMove(move)
        val inCheck = isInCheck(after, after.turn)
        val suffix = if (inCheck) {
            if (generateLegalMoves(after, after.turn).isEmpty()) "#" else "+"
        } else {
            ""
        }
        return base + suffix
    }
}
