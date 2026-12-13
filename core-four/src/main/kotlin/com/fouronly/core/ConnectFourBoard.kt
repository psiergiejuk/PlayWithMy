package com.fouronly.core

data class ConnectFourBoard(
    val rows: Int = DEFAULT_ROWS,
    val cols: Int = DEFAULT_COLS,
    val cells: List<List<Player?>> = List(rows) { List(cols) { null } }
) {
    init {
        require(rows >= 4 && cols >= 4) { "Board must be at least 4x4" }
        require(cells.size == rows && cells.all { it.size == cols }) {
            "Cells must match ${rows}x${cols}"
        }
    }

    fun cellAt(row: Int, col: Int): Player? {
        require(row in 0 until rows && col in 0 until cols) {
            "Position ($row, $col) out of bounds for ${rows}x${cols}"
        }
        return cells[row][col]
    }

    fun canDrop(col: Int): Boolean =
        col in 0 until cols && cells[0][col] == null

    fun landingRow(col: Int): Int? {
        if (col !in 0 until cols) return null
        for (r in rows - 1 downTo 0) {
            if (cells[r][col] == null) return r
        }
        return null
    }

    fun dropDisc(col: Int, player: Player): Pair<ConnectFourBoard, BoardPos>? {
        val targetRow = landingRow(col) ?: return null
        val updatedCells = cells.mapIndexed { r, rowList ->
            if (r == targetRow) {
                rowList.mapIndexed { c, existing -> if (c == col) player else existing }
            } else {
                rowList
            }
        }
        return copy(cells = updatedCells) to BoardPos(targetRow, col)
    }

    fun removeTopDisc(col: Int): ConnectFourBoard {
        if (col !in 0 until cols) return this
        var topRow = -1
        for (r in 0 until rows) {
            if (cells[r][col] != null) {
                topRow = r
                break
            }
        }
        if (topRow == -1) return this
        val updatedCells = cells.mapIndexed { r, rowList ->
            if (r == topRow) {
                rowList.mapIndexed { c, existing -> if (c == col) null else existing }
            } else {
                rowList
            }
        }
        return copy(cells = updatedCells)
    }

    fun availableColumns(): List<Int> =
        (0 until cols).filter { canDrop(it) }

    fun isFull(): Boolean =
        (0 until cols).none { canDrop(it) }

    companion object {
        const val DEFAULT_ROWS = 6
        const val DEFAULT_COLS = 7
    }
}
