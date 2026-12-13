package com.wordsonly.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign

object WordSearchValidator {

    fun computeLine(start: GridPos, end: GridPos, boardSize: Int): List<GridPos>? {
        if (boardSize <= 0) return null
        if (start.row !in 0 until boardSize || start.col !in 0 until boardSize) return null
        if (end.row !in 0 until boardSize || end.col !in 0 until boardSize) return null

        val dRow = end.row - start.row
        val dCol = end.col - start.col

        val isStraight = dRow == 0 || dCol == 0 || abs(dRow) == abs(dCol)
        if (!isStraight) return null

        val steps = max(abs(dRow), abs(dCol))
        val stepRow = dRow.sign
        val stepCol = dCol.sign

        return List(steps + 1) { index ->
            GridPos(
                row = start.row + stepRow * index,
                col = start.col + stepCol * index
            )
        }
    }

    fun extractWord(board: WordSearchBoard, path: List<GridPos>): String =
        buildString(path.size) {
            for (pos in path) {
                append(board.charAt(pos))
            }
        }

    fun findMatchingPlacement(
        board: WordSearchBoard,
        start: GridPos,
        end: GridPos
    ): WordPlacement? {
        val path = computeLine(start, end, board.size) ?: return null
        val reversedPath = path.asReversed()
        return board.placements.firstOrNull { placement ->
            placement.cells == path || placement.cells == reversedPath
        }
    }

    fun isBoardValid(board: WordSearchBoard): Boolean {
        if (board.placements.isEmpty()) return false
        if (board.words.size != board.words.toSet().size) return false

        for (placement in board.placements) {
            if (placement.word.isEmpty()) return false
            val cells = placement.cells
            if (cells.size != placement.word.length) return false
            for (index in cells.indices) {
                val pos = cells[index]
                if (!board.isInBounds(pos)) return false
                if (board.charAt(pos) != placement.word[index]) return false
            }
        }
        return true
    }
}
