package com.wordsonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoreBranchCoverageTest {

    @Test
    fun `game controller and validator cover paused, invalid line, not a word, already found, hint clear, completion, reset`() {
        val board = WordSearchGenerator(kotlin.random.Random(123L))
            .generate(Difficulty.EASY, WordCategory.RANDOM, Language.PL)
        val ctrl = GameController(board)

        // Pause blocks selection, hint, tick
        ctrl.togglePause()
        assertEquals(SelectionOutcome.INVALID_LINE, ctrl.submitSelection(GridPos(0, 0), GridPos(0, 1)).outcome)
        assertNull(ctrl.requestHint())
        ctrl.tickSecond()
        assertEquals(0L, ctrl.state.elapsedSeconds)
        ctrl.togglePause()

        // Invalid line (knight's move / out of bounds)
        assertEquals(SelectionOutcome.INVALID_LINE, ctrl.submitSelection(GridPos(0, 0), GridPos(1, 2)).outcome)
        assertEquals(SelectionOutcome.INVALID_LINE, ctrl.submitSelection(GridPos(-1, 0), GridPos(0, 0)).outcome)
        assertEquals(SelectionOutcome.INVALID_LINE, ctrl.submitSelection(GridPos(0, 0), GridPos(99, 0)).outcome)

        // Clear hint when null (no-op) vs when active
        ctrl.clearHint()
        val hint = ctrl.requestHint(HintLevel.FIRST_LETTER)
        assertNotNull(hint)
        ctrl.clearHint()
        assertNull(ctrl.state.activeHint)

        // Request hint for specific targetWord, then find it (clears activeHint)
        val firstPlacement = board.placements.first()
        val targeted = ctrl.requestHint(HintLevel.entries.last(), targetWord = firstPlacement.word)
        assertEquals(firstPlacement.word, targeted?.word)

        val found = ctrl.submitSelection(firstPlacement.start, firstPlacement.end)
        assertEquals(SelectionOutcome.FOUND, found.outcome)
        assertNull(ctrl.state.activeHint)

        // Selecting same word again (in reverse!) returns ALREADY_FOUND
        val dup = ctrl.submitSelection(firstPlacement.end, firstPlacement.start)
        assertEquals(SelectionOutcome.ALREADY_FOUND, dup.outcome)

        // Complete all words
        for (p in board.placements.drop(1)) {
            assertEquals(SelectionOutcome.FOUND, ctrl.submitSelection(p.start, p.end).outcome)
        }
        assertTrue(ctrl.state.isCompleted)
        // After completion: selection, hint, pause, tick are no-op
        assertEquals(SelectionOutcome.INVALID_LINE, ctrl.submitSelection(firstPlacement.start, firstPlacement.end).outcome)
        assertNull(ctrl.requestHint())
        ctrl.togglePause()
        assertFalse(ctrl.state.isPaused)
        ctrl.tickSecond()

        // Saved-state constructor & reset
        val restored = GameController(ctrl.state)
        assertTrue(restored.state.isCompleted)
        ctrl.reset()
        assertFalse(ctrl.state.isCompleted)
        assertEquals(0, ctrl.state.foundWords.size)

        // Cover generateFromWords + WordSearchValidator edge cases
        val gen = WordSearchGenerator(kotlin.random.Random(7L))
        val custom = gen.generateFromWords(listOf("KOT", "PIES", "DOM", " "), Difficulty.EASY, WordCategory.RANDOM, Language.PL)
        assertTrue(WordSearchValidator.isBoardValid(custom))
        // Corrupt a grid cell -> isBoardValid returns false
        val p0 = custom.placements.first().start
        val badGrid = custom.grid.mapIndexed { r, row ->
            row.mapIndexed { c, ch -> if (r == p0.row && c == p0.col) '?' else ch }
        }
        assertFalse(WordSearchValidator.isBoardValid(custom.copy(grid = badGrid)))
        // Diagonal & reverse computeLine
        assertNotNull(WordSearchValidator.computeLine(GridPos(2, 2), GridPos(0, 0), custom.size))
        assertNotNull(WordSearchValidator.computeLine(GridPos(0, 2), GridPos(2, 0), custom.size))
        assertEquals(listOf(GridPos(1, 1)), WordSearchValidator.computeLine(GridPos(1, 1), GridPos(1, 1), custom.size))
    }
}
