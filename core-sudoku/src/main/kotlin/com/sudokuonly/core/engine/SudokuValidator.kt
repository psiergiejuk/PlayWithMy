package com.sudokuonly.core.engine

import com.sudokuonly.core.model.Position
import com.sudokuonly.core.model.SudokuBoard

class SudokuValidator {

    fun findConflicts(board: SudokuBoard): Set<Position> {
        val conflicts = mutableSetOf<Position>()

        // Check rows
        for (r in 0..8) {
            val seen = mutableMapOf<Int, MutableList<Position>>()
            for (c in 0..8) {
                val value = board[r, c].value
                if (value != 0) {
                    seen.getOrPut(value) { mutableListOf() }.add(Position(r, c))
                }
            }
            seen.values.filter { it.size > 1 }.forEach { conflicts.addAll(it) }
        }

        // Check columns
        for (c in 0..8) {
            val seen = mutableMapOf<Int, MutableList<Position>>()
            for (r in 0..8) {
                val value = board[r, c].value
                if (value != 0) {
                    seen.getOrPut(value) { mutableListOf() }.add(Position(r, c))
                }
            }
            seen.values.filter { it.size > 1 }.forEach { conflicts.addAll(it) }
        }

        // Check 3x3 boxes
        for (boxRow in 0..2) {
            for (boxCol in 0..2) {
                val seen = mutableMapOf<Int, MutableList<Position>>()
                val startRow = boxRow * 3
                val startCol = boxCol * 3
                for (r in startRow until startRow + 3) {
                    for (c in startCol until startCol + 3) {
                        val value = board[r, c].value
                        if (value != 0) {
                            seen.getOrPut(value) { mutableListOf() }.add(Position(r, c))
                        }
                    }
                }
                seen.values.filter { it.size > 1 }.forEach { conflicts.addAll(it) }
            }
        }

        return conflicts
    }

    fun isValidPlacement(board: SudokuBoard, pos: Position, value: Int): Boolean {
        if (value !in 1..9) return false

        // Row and column check
        for (i in 0..8) {
            if (i != pos.col && board[pos.row, i].value == value) return false
            if (i != pos.row && board[i, pos.col].value == value) return false
        }

        // 3x3 box check
        val startRow = pos.boxRow * 3
        val startCol = pos.boxCol * 3
        for (r in startRow until startRow + 3) {
            for (c in startCol until startCol + 3) {
                if ((r != pos.row || c != pos.col) && board[r, c].value == value) {
                    return false
                }
            }
        }

        return true
    }

    fun isBoardValid(board: SudokuBoard): Boolean = findConflicts(board).isEmpty()

    fun isSolved(board: SudokuBoard): Boolean = board.filledCount() == 81 && isBoardValid(board)

    fun getCandidates(board: SudokuBoard, pos: Position): Set<Int> {
        if (board[pos].isFilled) return emptySet()

        var usedMask = 0
        for (i in 0..8) {
            val rowVal = board[pos.row, i].value
            if (rowVal != 0) usedMask = usedMask or (1 shl rowVal)
            val colVal = board[i, pos.col].value
            if (colVal != 0) usedMask = usedMask or (1 shl colVal)
        }

        val startRow = pos.boxRow * 3
        val startCol = pos.boxCol * 3
        for (r in startRow until startRow + 3) {
            for (c in startCol until startCol + 3) {
                val boxVal = board[r, c].value
                if (boxVal != 0) usedMask = usedMask or (1 shl boxVal)
            }
        }

        val result = mutableSetOf<Int>()
        for (d in 1..9) {
            if ((usedMask and (1 shl d)) == 0) {
                result.add(d)
            }
        }
        return result
    }
}
