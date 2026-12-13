package com.checkersonly.core

data class CheckersBoard(
    val cells: List<List<Piece?>>
) {
    init {
        require(cells.size == SIZE && cells.all { it.size == SIZE }) {
            "Checkers board must be ${SIZE}x${SIZE}"
        }
    }

    fun pieceAt(pos: Pos): Piece? {
        if (!pos.isInBounds()) return null
        return cells[pos.row][pos.col]
    }

    fun countPieces(owner: Player): Int {
        var count = 0
        for (r in 0 until SIZE) {
            for (c in 0 until SIZE) {
                if (cells[r][c]?.owner == owner) count++
            }
        }
        return count
    }

    fun applyMove(move: CheckersMove): CheckersBoard {
        val moving = pieceAt(move.from)
            ?: throw IllegalArgumentException("No piece at ${move.from}")
        val mutable = Array(SIZE) { r -> Array(SIZE) { c -> cells[r][c] } }
        mutable[move.from.row][move.from.col] = null
        for (cap in move.captured) {
            mutable[cap.row][cap.col] = null
        }
        val promoted = moving.isKing || move.to.row == moving.owner.promotionRow
        mutable[move.to.row][move.to.col] = moving.copy(isKing = promoted)
        return CheckersBoard(mutable.map { it.toList() })
    }

    companion object {
        const val SIZE = 8

        fun initial(): CheckersBoard {
            val grid = List(SIZE) { r ->
                List(SIZE) { c ->
                    if ((r + c) % 2 == 1) {
                        when (r) {
                            in 0..2 -> Piece(Player.BLACK, isKing = false)
                            in 5..7 -> Piece(Player.WHITE, isKing = false)
                            else -> null
                        }
                    } else {
                        null
                    }
                }
            }
            return CheckersBoard(grid)
        }

        fun fromPieces(pieces: Map<Pos, Piece>): CheckersBoard {
            val grid = List(SIZE) { r ->
                List(SIZE) { c -> pieces[Pos(r, c)] }
            }
            return CheckersBoard(grid)
        }
    }
}
