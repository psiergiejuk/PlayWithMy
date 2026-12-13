package com.checkersonly.core

object MoveGenerator {

    private val ALL_DIAGONALS = listOf(
        -1 to -1,
        -1 to 1,
        1 to -1,
        1 to 1
    )

    fun generateMoves(board: CheckersBoard, player: Player): List<CheckersMove> {
        val captures = mutableListOf<CheckersMove>()
        val quietMoves = mutableListOf<CheckersMove>()

        for (r in 0 until CheckersBoard.SIZE) {
            for (c in 0 until CheckersBoard.SIZE) {
                val pos = Pos(r, c)
                val piece = board.pieceAt(pos) ?: continue
                if (piece.owner != player) continue

                val pieceCaptures = if (piece.isKing) {
                    findKingCaptures(board, pos, player, listOf(pos), emptyList())
                } else {
                    findManCaptures(board, pos, player, listOf(pos), emptyList())
                }
                captures += pieceCaptures

                if (captures.isEmpty()) {
                    if (piece.isKing) {
                        findKingQuietMoves(board, pos, quietMoves)
                    } else {
                        findManQuietMoves(board, pos, player, quietMoves)
                    }
                }
            }
        }

        return if (captures.isNotEmpty()) captures else quietMoves
    }

    private fun findManQuietMoves(
        board: CheckersBoard,
        from: Pos,
        player: Player,
        out: MutableList<CheckersMove>
    ) {
        val nr = from.row + player.forwardDir
        for (dc in listOf(-1, 1)) {
            val dest = Pos(nr, from.col + dc)
            if (dest.isInBounds() && board.pieceAt(dest) == null) {
                out += CheckersMove(path = listOf(from, dest))
            }
        }
    }

    private fun findKingQuietMoves(
        board: CheckersBoard,
        from: Pos,
        out: MutableList<CheckersMove>
    ) {
        for ((dr, dc) in ALL_DIAGONALS) {
            var r = from.row + dr
            var c = from.col + dc
            while (r in 0 until CheckersBoard.SIZE && c in 0 until CheckersBoard.SIZE) {
                val dest = Pos(r, c)
                if (board.pieceAt(dest) != null) break
                out += CheckersMove(path = listOf(from, dest))
                r += dr
                c += dc
            }
        }
    }

    private fun findManCaptures(
        board: CheckersBoard,
        current: Pos,
        player: Player,
        pathSoFar: List<Pos>,
        capturedSoFar: List<Pos>
    ): List<CheckersMove> {
        val results = mutableListOf<CheckersMove>()
        val origin = pathSoFar.first()

        for ((dr, dc) in ALL_DIAGONALS) {
            val mid = Pos(current.row + dr, current.col + dc)
            val land = Pos(current.row + 2 * dr, current.col + 2 * dc)
            if (!land.isInBounds()) continue

            val midPiece = board.pieceAt(mid)
            if (midPiece == null || midPiece.owner == player || mid in capturedSoFar) continue

            val landOccupied = board.pieceAt(land) != null && land != origin
            if (landOccupied) continue

            val nextPath = pathSoFar + land
            val nextCaptured = capturedSoFar + mid
            val continuations = findManCaptures(board, land, player, nextPath, nextCaptured)
            if (continuations.isEmpty()) {
                results += CheckersMove(path = nextPath, captured = nextCaptured)
            } else {
                results += continuations
            }
        }

        return results
    }

    private fun findKingCaptures(
        board: CheckersBoard,
        current: Pos,
        player: Player,
        pathSoFar: List<Pos>,
        capturedSoFar: List<Pos>
    ): List<CheckersMove> {
        val results = mutableListOf<CheckersMove>()
        val origin = pathSoFar.first()

        for ((dr, dc) in ALL_DIAGONALS) {
            var r = current.row + dr
            var c = current.col + dc
            var enemyPos: Pos? = null

            while (r in 0 until CheckersBoard.SIZE && c in 0 until CheckersBoard.SIZE) {
                val p = Pos(r, c)
                val occupant = if (p == origin) null else board.pieceAt(p)
                if (occupant == null) {
                    if (enemyPos != null) {
                        val nextPath = pathSoFar + p
                        val nextCaptured = capturedSoFar + enemyPos
                        val continuations = findKingCaptures(board, p, player, nextPath, nextCaptured)
                        if (continuations.isEmpty()) {
                            results += CheckersMove(path = nextPath, captured = nextCaptured)
                        } else {
                            results += continuations
                        }
                    }
                } else {
                    if (enemyPos != null || occupant.owner == player || p in capturedSoFar) {
                        break
                    }
                    enemyPos = p
                }
                r += dr
                c += dc
            }
        }

        return results
    }
}
