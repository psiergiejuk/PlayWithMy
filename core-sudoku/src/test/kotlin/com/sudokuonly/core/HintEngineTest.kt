package com.sudokuonly.core

import com.sudokuonly.core.engine.HintEngine
import com.sudokuonly.core.engine.SudokuValidator
import com.sudokuonly.core.model.Cell
import com.sudokuonly.core.model.HintType
import com.sudokuonly.core.model.Position
import com.sudokuonly.core.model.SudokuBoard
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class HintEngineTest {

    private val validator = SudokuValidator()
    private val hintEngine = HintEngine(validator)

    private val solution = SudokuBoard.fromString(
        "534678912" +
            "672195348" +
            "198342567" +
            "859761423" +
            "426853791" +
            "713924856" +
            "961537284" +
            "287419635" +
            "345286179"
    )

    @Test
    fun `returns null when board is already solved`() {
        assertNull(hintEngine.getHint(solution, solution))
    }

    @Test
    fun `prioritizes FIX_MISTAKE when player entered an incorrect digit`() {
        val wrongPos = Position(0, 2) // solution value is 4
        val boardWithMistake = solution.withCell(wrongPos, Cell(value = 9, isGiven = false))

        val hint = hintEngine.getHint(boardWithMistake, solution)

        assertNotNull(hint)
        assertEquals(HintType.FIX_MISTAKE, hint!!.type)
        assertEquals(wrongPos, hint.position)
        assertEquals(4, hint.value)
    }

    @Test
    fun `finds NAKED_SINGLE when only one candidate is legal for an empty cell`() {
        val missingPos = Position(0, 2) // only 4 can fit
        val board = solution.withCell(missingPos, Cell(value = 0))

        val hint = hintEngine.getHint(board, solution)

        assertNotNull(hint)
        assertEquals(HintType.NAKED_SINGLE, hint!!.type)
        assertEquals(missingPos, hint.position)
        assertEquals(4, hint.value)
    }

    @Test
    fun `finds valid hint matching solution for classic partial board`() {
        val partial = SudokuBoard.fromString(
            "53..7...." +
                "6..195..." +
                ".98....6." +
                "8...6...3" +
                "4..8.3..1" +
                "7...2...6" +
                ".6....28." +
                "...419..5" +
                "....8..79"
        )

        val hint = hintEngine.getHint(partial, solution)

        assertNotNull(hint)
        assertEquals(solution[hint!!.position].value, hint.value)
    }
}
