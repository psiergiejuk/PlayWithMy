package com.wordsonly.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GameControllerTest {

    private fun sampleBoard(): WordSearchBoard {
        val rows = listOf(
            "KOTEK",
            "RABCD",
            "ÓSDEF",
            "LATOG",
            "XYZWV"
        ).map { it.toList() }

        val placements = listOf(
            WordPlacement("KOTEK", GridPos(0, 0), Direction.E),
            WordPlacement("LATO", GridPos(3, 0), Direction.E)
        )

        return WordSearchBoard(
            size = 5,
            grid = rows,
            placements = placements,
            difficulty = Difficulty.EASY,
            category = WordCategory.RANDOM,
            language = Language.PL
        )
    }

    @Test
    fun `finding all words completes the game and tracks progress`() {
        val controller = GameController(sampleBoard())
        assertEquals(0, controller.state.foundCount)
        assertEquals(2, controller.state.totalWords)
        assertFalse(controller.state.isCompleted)

        val first = controller.submitSelection(GridPos(0, 0), GridPos(0, 4))
        assertEquals(SelectionOutcome.FOUND, first.outcome)
        assertEquals("KOTEK", first.matchedPlacement?.word)
        assertEquals(1, controller.state.foundCount)
        assertEquals(listOf("LATO"), controller.state.remainingWords)

        // Reverse drag selection also finds the word
        val second = controller.submitSelection(GridPos(3, 3), GridPos(3, 0))
        assertEquals(SelectionOutcome.FOUND, second.outcome)
        assertEquals("LATO", second.matchedPlacement?.word)
        assertTrue(controller.state.isCompleted)
        assertTrue(controller.state.remainingWords.isEmpty())
    }

    @Test
    fun `selecting an already found word returns ALREADY_FOUND without incrementing wrong attempts`() {
        val controller = GameController(sampleBoard())
        controller.submitSelection(GridPos(0, 0), GridPos(0, 4))

        val duplicate = controller.submitSelection(GridPos(0, 0), GridPos(0, 4))
        assertEquals(SelectionOutcome.ALREADY_FOUND, duplicate.outcome)
        assertEquals(0, controller.state.wrongAttempts)
        assertEquals(1, controller.state.foundCount)
    }

    @Test
    fun `selecting non-word or invalid line increments wrongAttempts appropriately`() {
        val controller = GameController(sampleBoard())

        val miss = controller.submitSelection(GridPos(4, 0), GridPos(4, 4))
        assertEquals(SelectionOutcome.NOT_A_WORD, miss.outcome)
        assertEquals(1, controller.state.wrongAttempts)

        val invalid = controller.submitSelection(GridPos(0, 0), GridPos(1, 2))
        assertEquals(SelectionOutcome.INVALID_LINE, invalid.outcome)
        assertEquals(1, controller.state.wrongAttempts)
    }

    @Test
    fun `requestHint sets activeHint, increments hintsUsed and clears when hinted word is found`() {
        val controller = GameController(sampleBoard())
        val hint = controller.requestHint(HintLevel.FIRST_LETTER, targetWord = "KOTEK")

        assertNotNull(hint)
        assertEquals(1, controller.state.hintsUsed)
        assertEquals(hint, controller.state.activeHint)

        controller.submitSelection(GridPos(0, 0), GridPos(0, 4))
        assertNull(controller.state.activeHint)
    }

    @Test
    fun `timer ticks only when game is active and not paused or completed`() {
        val controller = GameController(sampleBoard())
        controller.tickSecond()
        controller.tickSecond()
        assertEquals(2L, controller.state.elapsedSeconds)

        controller.togglePause()
        assertTrue(controller.state.isPaused)
        controller.tickSecond()
        assertEquals(2L, controller.state.elapsedSeconds)

        controller.togglePause()
        controller.submitSelection(GridPos(0, 0), GridPos(0, 4))
        controller.submitSelection(GridPos(3, 0), GridPos(3, 3))
        assertTrue(controller.state.isCompleted)
        controller.tickSecond()
        assertEquals(2L, controller.state.elapsedSeconds)
    }

    @Test
    fun `reset clears progress, timer, hints and wrong attempts`() {
        val controller = GameController(sampleBoard())
        controller.submitSelection(GridPos(0, 0), GridPos(0, 4))
        controller.requestHint()
        controller.tickSecond()

        controller.reset()
        assertEquals(0, controller.state.foundCount)
        assertEquals(0, controller.state.hintsUsed)
        assertEquals(0, controller.state.wrongAttempts)
        assertEquals(0L, controller.state.elapsedSeconds)
        assertNull(controller.state.activeHint)
        assertFalse(controller.state.isPaused)
    }
}
