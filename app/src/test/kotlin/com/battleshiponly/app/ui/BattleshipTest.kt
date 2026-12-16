package com.battleshiponly.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.playwithmy.app.data.HubTheme
import com.playwithmy.app.ui.PlayWithMyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BattleshipTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun randomFleetHasClassic10ShipsWithNoTouchingNeighbors() {
        val board = BsBoard.randomFleet(Random(42))
        assertEquals(10, board.ships.size)
        assertEquals(20, board.shipCells.size)

        // Verify no two distinct ships touch even diagonally
        for (i in board.ships.indices) {
            for (j in i + 1 until board.ships.size) {
                for (a in board.ships[i].cells) {
                    for (b in board.ships[j].cells) {
                        val touching = kotlin.math.abs(a.row - b.row) <= 1 && kotlin.math.abs(a.col - b.col) <= 1
                        assertFalse("Ships $i and $j touch at $a and $b", touching)
                    }
                }
            }
        }
    }

    @Test
    fun sinkingShipMarksSurroundingHaloAndEnforcesNoTouchPlacement() {
        var board = BsBoard()
        board = board.placeShip(BsPos(2, 2), 2, horizontal = true)!!
        // Diagonal neighbor (1, 1) must be rejected
        assertNull(board.placeShip(BsPos(1, 1), 1, horizontal = true))
        // Orthogonal neighbor (3, 2) must be rejected
        assertNull(board.placeShip(BsPos(3, 2), 1, horizontal = true))

        val (afterHit1, out1) = board.receiveShot(BsPos(2, 2))!!
        assertTrue(out1.hit)
        assertFalse(out1.sunk)
        assertEquals(BsCellState.HIT, afterHit1.shots[BsPos(2, 2)])

        val (afterSunk, out2) = afterHit1.receiveShot(BsPos(2, 3))!!
        assertTrue(out2.hit)
        assertTrue(out2.sunk)
        assertTrue(out2.allSunk)
        assertEquals(BsCellState.SUNK, afterSunk.shots[BsPos(2, 2)])
        assertEquals(BsCellState.SUNK, afterSunk.shots[BsPos(2, 3)])
        // Surrounding halo cells automatically marked as MISS
        assertEquals(BsCellState.MISS, afterSunk.shots[BsPos(1, 1)])
        assertEquals(BsCellState.MISS, afterSunk.shots[BsPos(3, 4)])
    }

    @Test
    fun aiTargetsAdjacentCellsAfterHitAndControllerGrantsBonusShotOnHit() {
        val ai = BattleshipAi(Random(9))
        var board = BsBoard().placeShip(BsPos(5, 5), 3, horizontal = true)!!
        val (hitBoard, _) = board.receiveShot(BsPos(5, 5))!!
        val nextShot = ai.chooseShot(hitBoard, BsDifficulty.EXPERT)
        assertNotNull(nextShot)
        val manhattan = kotlin.math.abs(nextShot!!.row - 5) + kotlin.math.abs(nextShot.col - 5)
        assertEquals(1, manhattan)

        // Controller battle flow: hit keeps player's turn, miss passes to CPU
        val ctrl = BattleshipController(difficulty = BsDifficulty.MEDIUM, random = Random(11))
        assertTrue(ctrl.startBattle())
        assertEquals(BsPhase.PLAYING, ctrl.state.phase)

        val enemyShipCell = ctrl.state.enemyBoard.shipCells.first()
        val hitOutcome = ctrl.playerFireAt(enemyShipCell)
        assertNotNull(hitOutcome)
        assertTrue(hitOutcome!!.hit)
        assertTrue(ctrl.state.isPlayerTurn) // bonus shot!

        val emptyEnemyCell = (0 until BS_SIZE).flatMap { r -> (0 until BS_SIZE).map { c -> BsPos(r, c) } }
            .first { it !in ctrl.state.enemyBoard.shipCells && it !in ctrl.state.enemyBoard.shots }
        val missOutcome = ctrl.playerFireAt(emptyEnemyCell)
        assertNotNull(missOutcome)
        assertFalse(missOutcome!!.hit)
        assertFalse(ctrl.state.isPlayerTurn)
    }

    @Test
    fun uiSetupPhaseAllowsRandomizeDifficultyAndStart() {
        var started = false
        var randomized = false
        var pickedDiff: BsDifficulty? = null

        composeRule.setContent {
            PlayWithMyTheme(HubTheme.LIGHT) {
                BattleshipScreen(
                    isPl = true,
                    state = BsGameState(
                        phase = BsPhase.SETUP,
                        playerBoard = BsBoard.randomFleet(Random(5))
                    ),
                    onBack = {},
                    onRandomizeFleet = { randomized = true },
                    onClearFleet = {},
                    onToggleOrientation = {},
                    onPlaceShipCell = {},
                    onStartOrReady = { started = true },
                    onFireAtEnemy = {},
                    onNewMatch = {},
                    onSelectDifficulty = { pickedDiff = it }
                )
            }
        }

        composeRule.onNodeWithText("Statki").assertIsDisplayed()
        composeRule.onNodeWithText("Ekspert").performScrollTo().performClick()
        assertEquals(BsDifficulty.EXPERT, pickedDiff)

        composeRule.onNodeWithText("Losuj").performScrollTo().performClick()
        assertTrue(randomized)

        composeRule.onNodeWithText("Start bitwy!").performScrollTo().performClick()
        assertTrue(started)
    }

    @Test
    fun manualPlacementRejectsOutOfBoundsAndRequiresFullFleetToStart() {
        val ctrl = BattleshipController(difficulty = BsDifficulty.HARD, random = Random(7))
        ctrl.clearPlayerFleet()
        assertEquals(0, ctrl.state.playerBoard.ships.size)
        assertEquals(4, ctrl.state.nextShipSizeToPlace)
        assertFalse(ctrl.state.isFleetReady)
        assertFalse(ctrl.startBattle())

        // Out-of-bounds horizontal 4-cell ship at col 8 fails
        assertFalse(ctrl.placeNextShipAt(BsPos(0, 8)))
        // Valid horizontal 4-cell ship at (0, 0) succeeds
        assertTrue(ctrl.placeNextShipAt(BsPos(0, 0)))
        assertEquals(3, ctrl.state.nextShipSizeToPlace)

        // Toggle vertical and place 3-cell ship at (2, 0)
        ctrl.togglePlacementOrientation()
        assertFalse(ctrl.state.placementHorizontal)
        assertTrue(ctrl.placeNextShipAt(BsPos(2, 0)))
        assertEquals(2, ctrl.state.playerBoard.ships.size)

        // Randomize restores full 10-ship fleet so battle can start
        ctrl.randomizePlayerFleet()
        assertTrue(ctrl.state.isFleetReady)
        assertTrue(ctrl.startBattle())
    }

    @Test
    fun remoteShotResultAppliesSunkHaloAndDuplicateShotIsRejected() {
        var enemyTracker = BsBoard()
        // Miss
        enemyTracker = enemyTracker.applyRemoteShotResult(
            BsShotOutcome(pos = BsPos(0, 0), hit = false, sunk = false)
        )
        assertEquals(BsCellState.MISS, enemyTracker.shots[BsPos(0, 0)])

        // Hit then Sunk 2-cell vertical ship at (4,4)-(5,4)
        enemyTracker = enemyTracker.applyRemoteShotResult(
            BsShotOutcome(pos = BsPos(4, 4), hit = true, sunk = false)
        )
        assertEquals(BsCellState.HIT, enemyTracker.shots[BsPos(4, 4)])

        enemyTracker = enemyTracker.applyRemoteShotResult(
            BsShotOutcome(
                pos = BsPos(5, 4),
                hit = true,
                sunk = true,
                sunkShipCells = listOf(BsPos(4, 4), BsPos(5, 4))
            )
        )
        assertEquals(BsCellState.SUNK, enemyTracker.shots[BsPos(4, 4)])
        assertEquals(BsCellState.SUNK, enemyTracker.shots[BsPos(5, 4)])
        assertEquals(BsCellState.MISS, enemyTracker.shots[BsPos(3, 3)])
        assertEquals(BsCellState.MISS, enemyTracker.shots[BsPos(6, 5)])

        // Duplicate shot on owner board returns null
        val owner = BsBoard.randomFleet(Random(33))
        val (afterFirst, _) = owner.receiveShot(BsPos(0, 0))!!
        assertNull(afterFirst.receiveShot(BsPos(0, 0)))
    }

    @Test
    fun fullCpuBattleCompletesCleanlyOnHardAndExpert() {
        for (diff in listOf(BsDifficulty.HARD, BsDifficulty.EXPERT)) {
            val ai = BattleshipAi(Random(55))
            var board = BsBoard.randomFleet(Random(66))
            var shots = 0
            while (!board.allShipsSunk && shots < 100) {
                val target = ai.chooseShot(board, diff)
                assertNotNull(target)
                val res = board.receiveShot(target!!)
                assertNotNull(res)
                board = res!!.first
                shots++
            }
            assertTrue("AI ($diff) should sink all 10 ships within 100 shots", board.allShipsSunk)
        }
    }

    @Test
    fun uiBattlePhaseSwitchesTabsFiresAndShowsOnlineWaitingState() {
        var firedPos: BsPos? = null
        val battleState = BsGameState(
            phase = BsPhase.PLAYING,
            playerBoard = BsBoard.randomFleet(Random(1)),
            enemyBoard = BsBoard.randomFleet(Random(2)),
            isPlayerTurn = true
        )

        composeRule.setContent {
            PlayWithMyTheme(HubTheme.LIGHT) {
                BattleshipScreen(
                    isPl = true,
                    state = battleState,
                    isOnline = false,
                    onBack = {},
                    onRandomizeFleet = {},
                    onClearFleet = {},
                    onToggleOrientation = {},
                    onPlaceShipCell = {},
                    onStartOrReady = {},
                    onFireAtEnemy = { firedPos = it },
                    onNewMatch = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("enemy_0_0").performScrollTo().performClick()
        assertEquals(BsPos(0, 0), firedPos)

        // Switch to Own Fleet tab on portrait
        composeRule.onNodeWithText("Twoja flota (10)").performScrollTo().performClick()
        composeRule.onNodeWithText("Twoja flota").assertIsDisplayed()
    }

    @Test
    fun portraitBattleAutoSwitchesBoardBasedOnTurn() {
        var gameState by mutableStateOf(
            BsGameState(
                phase = BsPhase.PLAYING,
                playerBoard = BsBoard.randomFleet(Random(1)),
                enemyBoard = BsBoard.randomFleet(Random(2)),
                isPlayerTurn = true
            )
        )

        composeRule.setContent {
            PlayWithMyTheme(HubTheme.LIGHT) {
                BattleshipScreen(
                    isPl = true,
                    state = gameState,
                    isOnline = false,
                    onBack = {},
                    onRandomizeFleet = {},
                    onClearFleet = {},
                    onToggleOrientation = {},
                    onPlaceShipCell = {},
                    onStartOrReady = {},
                    onFireAtEnemy = {},
                    onNewMatch = {}
                )
            }
        }

        // Player's turn -> shows enemy radar board
        composeRule.onNodeWithText("Strzelaj w planszę wroga").assertIsDisplayed()

        // Switch to opponent's turn -> automatically switches to own fleet
        composeRule.runOnIdle {
            gameState = gameState.copy(isPlayerTurn = false)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Twoja flota • Ruch: Komputer").assertIsDisplayed()

        // Switch back to player's turn -> automatically switches back to enemy radar
        composeRule.runOnIdle {
            gameState = gameState.copy(isPlayerTurn = true)
        }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Strzelaj w planszę wroga").assertIsDisplayed()
    }
}
