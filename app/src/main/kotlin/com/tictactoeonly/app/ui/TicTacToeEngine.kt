package com.tictactoeonly.app.ui

import androidx.lifecycle.ViewModel
import kotlin.random.Random

enum class TttMark { X, O }

enum class TttMode { VS_AI, TWO_PLAYERS }

enum class TttDifficulty { EASY, MEDIUM, HARD, EXPERT }

enum class TttStatus { IN_PROGRESS, X_WON, O_WON, DRAW }

data class TttState(
    val cells: List<TttMark?> = List(9) { null },
    val currentTurn: TttMark = TttMark.X,
    val status: TttStatus = TttStatus.IN_PROGRESS,
    val winningLine: List<Int> = emptyList(),
    val moveHistory: List<Int> = emptyList(),
    val mode: TttMode = TttMode.VS_AI,
    val difficulty: TttDifficulty = TttDifficulty.MEDIUM,
    val xWins: Int = 0,
    val oWins: Int = 0,
    val draws: Int = 0
) {
    val isGameOver: Boolean get() = status != TttStatus.IN_PROGRESS
    val canUndo: Boolean get() = moveHistory.isNotEmpty()
}

object TicTacToeRules {
    val WIN_LINES = listOf(
        listOf(0, 1, 2),
        listOf(3, 4, 5),
        listOf(6, 7, 8),
        listOf(0, 3, 6),
        listOf(1, 4, 7),
        listOf(2, 5, 8),
        listOf(0, 4, 8),
        listOf(2, 4, 6)
    )

    fun evaluate(cells: List<TttMark?>): Pair<TttStatus, List<Int>> {
        for (line in WIN_LINES) {
            val a = cells[line[0]]
            if (a != null && a == cells[line[1]] && a == cells[line[2]]) {
                val status = if (a == TttMark.X) TttStatus.X_WON else TttStatus.O_WON
                return status to line
            }
        }
        if (cells.all { it != null }) {
            return TttStatus.DRAW to emptyList()
        }
        return TttStatus.IN_PROGRESS to emptyList()
    }
}

class TicTacToeAi(private val random: Random = Random.Default) {

    fun chooseMove(
        cells: List<TttMark?>,
        aiMark: TttMark,
        difficulty: TttDifficulty
    ): Int? {
        val empty = cells.indices.filter { cells[it] == null }
        if (empty.isEmpty()) return null
        val humanMark = if (aiMark == TttMark.X) TttMark.O else TttMark.X

        return when (difficulty) {
            TttDifficulty.EASY -> {
                // Mostly random, occasionally takes an immediate win
                if (random.nextFloat() < 0.25f) {
                    findImmediateWinningMove(cells, aiMark) ?: empty.random(random)
                } else {
                    empty.random(random)
                }
            }
            TttDifficulty.MEDIUM -> {
                findImmediateWinningMove(cells, aiMark)
                    ?: (if (random.nextFloat() < 0.75f) findImmediateWinningMove(cells, humanMark) else null)
                    ?: empty.random(random)
            }
            TttDifficulty.HARD -> {
                findImmediateWinningMove(cells, aiMark)
                    ?: findImmediateWinningMove(cells, humanMark)
                    ?: run {
                        if (random.nextFloat() < 0.7f) {
                            chooseMinimaxMove(cells, aiMark)
                        } else {
                            val preferred = listOf(4, 0, 2, 6, 8).filter { cells[it] == null }
                            if (preferred.isNotEmpty()) preferred.random(random) else empty.random(random)
                        }
                    }
            }
            TttDifficulty.EXPERT -> chooseMinimaxMove(cells, aiMark)
        }
    }

    private fun findImmediateWinningMove(cells: List<TttMark?>, mark: TttMark): Int? {
        val mutable = cells.toMutableList()
        for (i in mutable.indices) {
            if (mutable[i] != null) continue
            mutable[i] = mark
            val (status, _) = TicTacToeRules.evaluate(mutable)
            mutable[i] = null
            if ((mark == TttMark.X && status == TttStatus.X_WON) ||
                (mark == TttMark.O && status == TttStatus.O_WON)
            ) {
                return i
            }
        }
        return null
    }

    private fun chooseMinimaxMove(cells: List<TttMark?>, aiMark: TttMark): Int {
        val board = cells.toMutableList()
        var bestScore = Int.MIN_VALUE
        val bestMoves = mutableListOf<Int>()

        for (i in board.indices) {
            if (board[i] != null) continue
            board[i] = aiMark
            val score = minimax(
                board = board,
                depth = 1,
                isMaximizing = false,
                aiMark = aiMark,
                alphaInit = Int.MIN_VALUE,
                betaInit = Int.MAX_VALUE
            )
            board[i] = null
            if (score > bestScore) {
                bestScore = score
                bestMoves.clear()
                bestMoves.add(i)
            } else if (score == bestScore) {
                bestMoves.add(i)
            }
        }
        return bestMoves.random(random)
    }

    private fun minimax(
        board: MutableList<TttMark?>,
        depth: Int,
        isMaximizing: Boolean,
        aiMark: TttMark,
        alphaInit: Int,
        betaInit: Int
    ): Int {
        val (status, _) = TicTacToeRules.evaluate(board)
        val humanMark = if (aiMark == TttMark.X) TttMark.O else TttMark.X
        when (status) {
            TttStatus.X_WON -> return if (aiMark == TttMark.X) 10 - depth else depth - 10
            TttStatus.O_WON -> return if (aiMark == TttMark.O) 10 - depth else depth - 10
            TttStatus.DRAW -> return 0
            TttStatus.IN_PROGRESS -> Unit
        }

        var alpha = alphaInit
        var beta = betaInit

        if (isMaximizing) {
            var best = Int.MIN_VALUE
            for (i in board.indices) {
                if (board[i] != null) continue
                board[i] = aiMark
                val score = minimax(board, depth + 1, false, aiMark, alpha, beta)
                board[i] = null
                if (score > best) best = score
                if (best > alpha) alpha = best
                if (beta <= alpha) break
            }
            return best
        } else {
            var best = Int.MAX_VALUE
            for (i in board.indices) {
                if (board[i] != null) continue
                board[i] = humanMark
                val score = minimax(board, depth + 1, true, aiMark, alpha, beta)
                board[i] = null
                if (score < best) best = score
                if (best < beta) beta = best
                if (beta <= alpha) break
            }
            return best
        }
    }
}

class TicTacToeController(
    mode: TttMode = TttMode.VS_AI,
    difficulty: TttDifficulty = TttDifficulty.MEDIUM,
    private val ai: TicTacToeAi = TicTacToeAi()
) {
    var state: TttState = TttState(mode = mode, difficulty = difficulty)
        private set

    fun playCell(index: Int): Boolean {
        if (index !in 0..8) return false
        if (state.isGameOver || state.cells[index] != null) return false

        val nextCells = state.cells.toMutableList()
        nextCells[index] = state.currentTurn
        val (status, winLine) = TicTacToeRules.evaluate(nextCells)
        val nextTurn = if (state.currentTurn == TttMark.X) TttMark.O else TttMark.X

        state = state.copy(
            cells = nextCells,
            currentTurn = if (status == TttStatus.IN_PROGRESS) nextTurn else state.currentTurn,
            status = status,
            winningLine = winLine,
            moveHistory = state.moveHistory + index,
            xWins = state.xWins + if (status == TttStatus.X_WON) 1 else 0,
            oWins = state.oWins + if (status == TttStatus.O_WON) 1 else 0,
            draws = state.draws + if (status == TttStatus.DRAW) 1 else 0
        )
        return true
    }

    fun playAiTurn(): Int? {
        if (state.isGameOver) return null
        val move = ai.chooseMove(state.cells, state.currentTurn, state.difficulty) ?: return null
        return if (playCell(move)) move else null
    }

    fun undo(): Boolean {
        if (state.moveHistory.isEmpty()) return false
        // In VS_AI mode, undo both AI reply and player's move when possible so it's player's turn again
        val stepsToUndo = if (state.mode == TttMode.VS_AI &&
            state.moveHistory.size >= 2 &&
            state.currentTurn == TttMark.X &&
            !state.isGameOver
        ) {
            2
        } else {
            1
        }
        val remaining = state.moveHistory.dropLast(stepsToUndo)
        val rebuilt = MutableList<TttMark?>(9) { null }
        var turn = TttMark.X
        for (idx in remaining) {
            rebuilt[idx] = turn
            turn = if (turn == TttMark.X) TttMark.O else TttMark.X
        }
        state = state.copy(
            cells = rebuilt,
            currentTurn = turn,
            status = TttStatus.IN_PROGRESS,
            winningLine = emptyList(),
            moveHistory = remaining
        )
        return true
    }

    fun newRound() {
        state = state.copy(
            cells = List(9) { null },
            currentTurn = TttMark.X,
            status = TttStatus.IN_PROGRESS,
            winningLine = emptyList(),
            moveHistory = emptyList()
        )
    }

    fun setMode(mode: TttMode) {
        if (state.mode == mode) return
        state = TttState(
            mode = mode,
            difficulty = state.difficulty
        )
    }

    fun setDifficulty(difficulty: TttDifficulty) {
        if (state.difficulty == difficulty) return
        state = state.copy(
            difficulty = difficulty,
            cells = List(9) { null },
            currentTurn = TttMark.X,
            status = TttStatus.IN_PROGRESS,
            winningLine = emptyList(),
            moveHistory = emptyList()
        )
    }
}

class TicTacToeViewModel : ViewModel() {
    val controller = TicTacToeController()
}
