package com.sudokuonly.core.engine

import com.sudokuonly.core.model.Hint
import com.sudokuonly.core.model.HintType
import com.sudokuonly.core.model.Position
import com.sudokuonly.core.model.SudokuBoard

class HintEngine(
    private val validator: SudokuValidator = SudokuValidator(),
) {

    fun getHint(
        board: SudokuBoard,
        solution: SudokuBoard,
        selectedPosition: Position? = null,
    ): Hint? {
        // 1. Prioritize fixing any player mistake on the board
        findMistakeHint(board, solution, selectedPosition)?.let { return it }

        // If board is completely and validly solved, no hint is needed
        if (validator.isSolved(board)) return null

        // 2. Naked Single: empty cell with exactly one legal candidate
        findNakedSingle(board, selectedPosition)?.let { return it }

        // 3. Hidden Single: digit that fits in only one empty cell within a row, column, or 3x3 box
        findHiddenSingle(board)?.let { return it }

        // 4. Fallback: reveal cell from solution (prefer selected empty cell, else fewest-candidate cell)
        return findRevealFallback(board, solution, selectedPosition)
    }

    private fun findMistakeHint(
        board: SudokuBoard,
        solution: SudokuBoard,
        selectedPosition: Position?,
    ): Hint? {
        if (selectedPosition != null) {
            val cell = board[selectedPosition]
            if (cell.isFilled && !cell.isGiven && cell.value != solution[selectedPosition].value) {
                return Hint(
                    position = selectedPosition,
                    value = solution[selectedPosition].value,
                    type = HintType.FIX_MISTAKE,
                )
            }
        }

        for (r in 0..8) {
            for (c in 0..8) {
                val pos = Position(r, c)
                val cell = board[pos]
                if (cell.isFilled && !cell.isGiven && cell.value != solution[pos].value) {
                    return Hint(
                        position = pos,
                        value = solution[pos].value,
                        type = HintType.FIX_MISTAKE,
                    )
                }
            }
        }
        return null
    }

    private fun findNakedSingle(
        board: SudokuBoard,
        selectedPosition: Position?,
    ): Hint? {
        if (selectedPosition != null && board[selectedPosition].isEmpty) {
            val candidates = validator.getCandidates(board, selectedPosition)
            if (candidates.size == 1) {
                return Hint(
                    position = selectedPosition,
                    value = candidates.first(),
                    type = HintType.NAKED_SINGLE,
                    relatedPositions = peerPositions(selectedPosition),
                )
            }
        }

        for (r in 0..8) {
            for (c in 0..8) {
                val pos = Position(r, c)
                if (board[pos].isEmpty) {
                    val candidates = validator.getCandidates(board, pos)
                    if (candidates.size == 1) {
                        return Hint(
                            position = pos,
                            value = candidates.first(),
                            type = HintType.NAKED_SINGLE,
                            relatedPositions = peerPositions(pos),
                        )
                    }
                }
            }
        }
        return null
    }

    private fun findHiddenSingle(board: SudokuBoard): Hint? {
        val candidateCache = Array(9) { r ->
            Array(9) { c ->
                val pos = Position(r, c)
                if (board[pos].isEmpty) validator.getCandidates(board, pos) else emptySet()
            }
        }

        // Build all 27 units: 9 rows, 9 columns, 9 3x3 boxes
        val units = buildList<List<Position>> {
            for (r in 0..8) {
                add(List(9) { c -> Position(r, c) })
            }
            for (c in 0..8) {
                add(List(9) { r -> Position(r, c) })
            }
            for (br in 0..2) {
                for (bc in 0..2) {
                    add(
                        buildList {
                            for (r in br * 3 until br * 3 + 3) {
                                for (c in bc * 3 until bc * 3 + 3) {
                                    add(Position(r, c))
                                }
                            }
                        }
                    )
                }
            }
        }

        for (unit in units) {
            for (digit in 1..9) {
                if (unit.any { board[it].value == digit }) continue
                val matchingCells = unit.filter { digit in candidateCache[it.row][it.col] }
                if (matchingCells.size == 1) {
                    val target = matchingCells.first()
                    return Hint(
                        position = target,
                        value = digit,
                        type = HintType.HIDDEN_SINGLE,
                        relatedPositions = unit.toSet() - target,
                    )
                }
            }
        }
        return null
    }

    private fun findRevealFallback(
        board: SudokuBoard,
        solution: SudokuBoard,
        selectedPosition: Position?,
    ): Hint? {
        if (selectedPosition != null && board[selectedPosition].isEmpty) {
            return Hint(
                position = selectedPosition,
                value = solution[selectedPosition].value,
                type = HintType.REVEAL_CELL,
            )
        }

        var bestPos: Position? = null
        var bestCandidateCount = 10
        for (r in 0..8) {
            for (c in 0..8) {
                val pos = Position(r, c)
                if (board[pos].isEmpty) {
                    val count = validator.getCandidates(board, pos).size
                    if (count < bestCandidateCount) {
                        bestCandidateCount = count
                        bestPos = pos
                    }
                }
            }
        }

        return bestPos?.let { pos ->
            Hint(
                position = pos,
                value = solution[pos].value,
                type = HintType.REVEAL_CELL,
            )
        }
    }

    private fun peerPositions(pos: Position): Set<Position> {
        val peers = mutableSetOf<Position>()
        for (i in 0..8) {
            peers.add(Position(pos.row, i))
            peers.add(Position(i, pos.col))
        }
        val startRow = pos.boxRow * 3
        val startCol = pos.boxCol * 3
        for (r in startRow until startRow + 3) {
            for (c in startCol until startCol + 3) {
                peers.add(Position(r, c))
            }
        }
        peers.remove(pos)
        return peers
    }
}
