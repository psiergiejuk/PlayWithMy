package com.playwithmy.app

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.battleshiponly.app.ui.BattleshipAi
import com.battleshiponly.app.ui.BattleshipController
import com.battleshiponly.app.ui.BattleshipViewModel
import com.battleshiponly.app.ui.BsBoard
import com.battleshiponly.app.ui.BsDifficulty
import com.battleshiponly.app.ui.BsPos
import com.checkersonly.app.data.CheckersRepository
import com.checkersonly.app.ui.CheckersViewModel
import com.drawonly.app.ui.DrawPoint
import com.drawonly.app.ui.DrawStroke
import com.drawonly.app.ui.DrawTool
import com.drawonly.app.ui.DrawingBoardController
import com.drawonly.app.ui.DrawingViewModel
import com.drawonly.app.ui.LineAngleSnap
import com.fouronly.app.data.FourRepository
import com.fouronly.app.ui.FourViewModel
import com.sudokuonly.app.data.SavedGame
import com.sudokuonly.app.data.SudokuRepository
import com.sudokuonly.app.viewmodel.SudokuViewModel
import com.sudokuonly.app.viewmodel.formatDuration
import com.tictactoeonly.app.ui.TicTacToeAi
import com.tictactoeonly.app.ui.TicTacToeController
import com.tictactoeonly.app.ui.TicTacToeViewModel
import com.tictactoeonly.app.ui.TttDifficulty
import com.tictactoeonly.app.ui.TttMark
import com.tictactoeonly.app.ui.TttMode
import com.wordsonly.app.data.WordsRepository
import com.wordsonly.app.ui.WordsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class GameReposAndViewModelsBranchTest {

    private suspend fun drain(times: Int = 20) {
        repeat(times) {
            shadowOf(Looper.getMainLooper()).idle()
            delay(15L)
        }
    }

    @Test
    fun sudokuRepositoryAndViewModelCoverAllMajorBranches() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = SudokuRepository(app)

        val settings = com.sudokuonly.core.model.GameSettings(
            mistakeLimitEnabled = false,
            highlightSameNumbers = false,
            autoRemoveNotes = false
        )
        repo.saveSettings(settings)
        assertEquals(false, repo.settingsFlow.first().mistakeLimitEnabled)

        repo.recordGameStarted(com.sudokuonly.core.model.Difficulty.EASY)
        repo.recordGameWon(com.sudokuonly.core.model.Difficulty.EASY, 120L)
        repo.recordGameWon(com.sudokuonly.core.model.Difficulty.EASY, 90L)
        repo.recordGameWon(com.sudokuonly.core.model.Difficulty.EASY, 200L)
        repo.recordGameLost(com.sudokuonly.core.model.Difficulty.EASY)
        assertEquals(3, repo.statsFlow.first()[com.sudokuonly.core.model.Difficulty.EASY]?.gamesWon)
        repo.resetStats()
        assertEquals(0, repo.statsFlow.first()[com.sudokuonly.core.model.Difficulty.EASY]?.gamesWon)

        val gen = com.sudokuonly.core.engine.SudokuGenerator().generate(com.sudokuonly.core.model.Difficulty.EASY, kotlin.random.Random(1L))
        val saved = SavedGame(
            board = gen.puzzle,
            solution = gen.solution,
            difficulty = com.sudokuonly.core.model.Difficulty.EASY,
            mistakes = 1,
            hintsUsed = 2,
            elapsedSeconds = 55L
        )
        repo.saveActiveGame(saved)
        assertNotNull(repo.savedGameFlow.first())
        repo.clearActiveGame()
        assertNull(repo.savedGameFlow.first())

        assertEquals("01:05", formatDuration(65L))
        assertEquals("61:01", formatDuration(3661L))

        val vm = SudokuViewModel(app)
        vm.startNewGame(com.sudokuonly.core.model.Difficulty.EASY)
        drain(25)
        assertNotNull(vm.gameState.value)

        vm.selectCell(com.sudokuonly.core.model.Position(0, 0))
        vm.toggleNotesMode()
        vm.inputNumber(5)
        vm.toggleNotesMode()
        vm.inputNumber(5)
        vm.eraseSelected()
        vm.undo()
        vm.redo()
        vm.requestHint()
        vm.applyActiveHint()
        vm.dismissHint()
        vm.togglePause()
        vm.togglePause()
        vm.continueWithoutMistakeLimit()
        vm.updateSettings { it.copy(highlightSameNumbers = !it.highlightSameNumbers) }
        vm.onAppBackgrounded()
        vm.navigateTo(com.sudokuonly.app.viewmodel.Screen.SETTINGS)
        vm.navigateBack()
        vm.navigateTo(com.sudokuonly.app.viewmodel.Screen.STATS)
        vm.navigateBack()
        vm.resetStats()
        vm.continueSavedGame()
        drain(15)
    }

    @Test
    fun wordsRepositoryAndViewModelCoverAllMajorBranches() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = WordsRepository(app)

        repo.updateSettings(com.wordsonly.core.GameSettings())
        repo.recordGameStarted(com.wordsonly.core.Difficulty.EASY)
        repo.recordGameWon(com.wordsonly.core.Difficulty.EASY, 80L, 6)
        repo.recordGameWon(com.wordsonly.core.Difficulty.EASY, 50L, 6)
        repo.recordGameWon(com.wordsonly.core.Difficulty.EASY, 95L, 6)
        assertEquals(3, repo.statsFlow.first()[com.wordsonly.core.Difficulty.EASY]?.gamesWon)
        repo.resetStats()

        val board = com.wordsonly.core.WordSearchGenerator(kotlin.random.Random(3L))
            .generate(com.wordsonly.core.Difficulty.EASY, com.wordsonly.core.WordCategory.RANDOM, com.wordsonly.core.Language.PL)
        val state = com.wordsonly.core.GameState(board = board)
        repo.saveGame(state)
        assertNotNull(repo.loadSavedGame())
        repo.clearSavedGame()
        assertNull(repo.loadSavedGame())

        val vm = WordsViewModel(app)
        vm.startNewGame(com.wordsonly.core.Difficulty.EASY, com.wordsonly.core.WordCategory.RANDOM, com.wordsonly.core.Language.PL)
        drain(20)
        val activeBoard = vm.gameState.value?.board
        assertNotNull(activeBoard)
        val first = activeBoard!!.placements.first()
        vm.requestHint()
        vm.submitSelection(first.start, first.end)
        vm.submitSelection(first.start, first.end)
        vm.togglePause()
        vm.togglePause()
        vm.restartCurrentBoard()
        vm.updateSettings { it }
        vm.onAppBackground()
        vm.onAppForeground()
        vm.navigateTo(com.wordsonly.app.ui.AppScreen.SETTINGS)
        vm.navigateBack()
        vm.navigateTo(com.wordsonly.app.ui.AppScreen.STATS)
        vm.navigateBack()
        vm.resetStats()
        vm.continueSavedGame()
        drain(15)
    }

    @Test
    fun fourRepositoryAndViewModelCoverAllMajorBranches() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = FourRepository(app)

        repo.updateSettings(com.fouronly.core.GameSettings())
        repo.recordAiGameOutcome(com.fouronly.core.AiDifficulty.EASY, com.fouronly.core.GameStatus.PLAYER_1_WON)
        repo.recordAiGameOutcome(com.fouronly.core.AiDifficulty.EASY, com.fouronly.core.GameStatus.PLAYER_2_WON)
        repo.recordAiGameOutcome(com.fouronly.core.AiDifficulty.EASY, com.fouronly.core.GameStatus.DRAW)
        assertEquals(3, repo.statsFlow.first()[com.fouronly.core.AiDifficulty.EASY]?.played)
        repo.resetStats()

        val ctrl = com.fouronly.core.GameController(com.fouronly.core.GameMode.TWO_PLAYERS)
        ctrl.playColumn(3)
        repo.saveGame(ctrl.state)
        assertNotNull(repo.loadSavedGame())
        repo.clearSavedGame()
        assertNull(repo.loadSavedGame())

        val vm = FourViewModel(app)
        vm.startNewGame(com.fouronly.core.GameMode.TWO_PLAYERS, com.fouronly.core.AiDifficulty.EASY)
        drain(15)
        assertTrue(vm.onColumnTapped(3))
        vm.requestHint()
        vm.undo()
        vm.togglePause()
        vm.togglePause()
        vm.restartCurrentGame()
        vm.updateSettings { it }
        vm.onAppBackground()
        vm.onAppForeground()
        vm.navigateTo(com.fouronly.app.ui.AppScreen.SETTINGS)
        vm.navigateBack()
        vm.navigateTo(com.fouronly.app.ui.AppScreen.STATS)
        vm.navigateBack()
        vm.resetStats()

        vm.startNewGame(com.fouronly.core.GameMode.VS_AI, com.fouronly.core.AiDifficulty.EASY)
        drain(10)
        assertTrue(vm.onColumnTapped(3))
        drain(30)
        vm.continueSavedGame()
        drain(10)
    }

    @Test
    fun checkersRepositoryAndViewModelCoverAllMajorBranches() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = CheckersRepository(app)

        repo.updateSettings(com.checkersonly.core.GameSettings())
        repo.recordAiGameOutcome(com.checkersonly.core.AiDifficulty.EASY, com.checkersonly.core.GameStatus.WHITE_WON)
        repo.recordAiGameOutcome(com.checkersonly.core.AiDifficulty.EASY, com.checkersonly.core.GameStatus.BLACK_WON)
        repo.recordAiGameOutcome(com.checkersonly.core.AiDifficulty.EASY, com.checkersonly.core.GameStatus.DRAW)
        assertEquals(3, repo.statsFlow.first()[com.checkersonly.core.AiDifficulty.EASY]?.played)
        repo.resetStats()

        val ctrl = com.checkersonly.core.GameController(com.checkersonly.core.GameMode.TWO_PLAYERS)
        val firstMove = ctrl.state.legalMoves.first()
        ctrl.onSquareTapped(firstMove.from)
        ctrl.onSquareTapped(firstMove.to)
        repo.saveGame(ctrl.state)
        assertNotNull(repo.loadSavedGame())
        repo.clearSavedGame()
        assertNull(repo.loadSavedGame())

        val vm = CheckersViewModel(app)
        vm.startNewGame(com.checkersonly.core.GameMode.TWO_PLAYERS, com.checkersonly.core.AiDifficulty.EASY)
        drain(15)
        val m = vm.gameState.value!!.legalMoves.first()
        assertTrue(vm.onSquareTapped(m.from))
        assertTrue(vm.onSquareTapped(m.to))
        vm.requestHint()
        vm.undo()
        vm.togglePause()
        vm.togglePause()
        vm.restartCurrentGame()
        vm.updateSettings { it }
        vm.onAppBackground()
        vm.onAppForeground()
        vm.navigateTo(com.checkersonly.app.ui.AppScreen.SETTINGS)
        vm.navigateBack()
        vm.navigateTo(com.checkersonly.app.ui.AppScreen.STATS)
        vm.navigateBack()
        vm.resetStats()

        vm.startNewGame(com.checkersonly.core.GameMode.VS_AI, com.checkersonly.core.AiDifficulty.EASY)
        drain(10)
        val m2 = vm.gameState.value!!.legalMoves.first()
        assertTrue(vm.onSquareTapped(m2.from))
        assertTrue(vm.onSquareTapped(m2.to))
        drain(30)
        vm.continueSavedGame()
        drain(10)
    }

    @Test
    fun tttBattleshipAndDrawingControllerCoverExtraBranches() {
        // TicTacToe: all AI difficulties + ViewModel + draw + undo
        val tttAi = TicTacToeAi(kotlin.random.Random(1L))
        val sampleCells = List<TttMark?>(9) { if (it == 0) TttMark.X else null }
        for (diff in TttDifficulty.entries) {
            assertNotNull(tttAi.chooseMove(sampleCells, TttMark.O, diff))
        }
        val tttVm = TicTacToeViewModel()
        assertNotNull(tttVm.controller)
        val tttCtrl = TicTacToeController(mode = TttMode.TWO_PLAYERS)
        listOf(0, 1, 2, 4, 3, 5, 7, 6, 8).forEach { assertTrue(tttCtrl.playCell(it)) }
        assertTrue(tttCtrl.state.isGameOver)
        assertFalse(tttCtrl.playCell(0))
        assertTrue(tttCtrl.undo())
        tttCtrl.newRound()

        // Battleship: all AI difficulties + ViewModel + duplicate shot
        val bsAi = BattleshipAi(kotlin.random.Random(2L))
        val board = BsBoard.randomFleet()
        for (diff in BsDifficulty.entries) {
            assertNotNull(bsAi.chooseShot(board, diff))
        }
        val bsVm = BattleshipViewModel()
        assertNotNull(bsVm.controller)
        val shot1 = board.receiveShot(BsPos(0, 0))
        assertNotNull(shot1)
        assertNull(shot1!!.first.receiveShot(BsPos(0, 0)))

        // DrawingViewModel + DrawingBoardController branches
        val dVm = DrawingViewModel()
        val dc = dVm.controller
        val stroke = DrawStroke(
            id = "d1",
            tool = DrawTool.LINE,
            colorArgb = 0xFF000000,
            widthRatio = 0.01f,
            points = listOf(DrawPoint(0.2f, 0.2f), DrawPoint(0.5f, 0.3f))
        )
        dc.addStroke(stroke)
        dc.addNewPage()
        assertEquals(2, dc.pageCount)
        dc.goToPage(0)
        dc.undo()
        dc.redo()
        dc.clear()
        assertEquals(4, LineAngleSnap.entries.size)
    }
}
