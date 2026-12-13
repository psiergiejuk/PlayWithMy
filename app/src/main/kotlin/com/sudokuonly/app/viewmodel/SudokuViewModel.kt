package com.sudokuonly.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sudokuonly.app.data.DifficultyStats
import com.sudokuonly.app.data.SavedGame
import com.sudokuonly.app.data.SudokuRepository
import com.sudokuonly.core.engine.GameController
import com.sudokuonly.core.engine.SudokuGenerator
import com.sudokuonly.core.model.Difficulty
import com.sudokuonly.core.model.GameSettings
import com.sudokuonly.core.model.GameState
import com.sudokuonly.core.model.GameStatus
import com.sudokuonly.core.model.Hint
import com.sudokuonly.core.model.Position
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen {
    HOME,
    GAME,
    SETTINGS,
    STATS,
}

class SudokuViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SudokuRepository(application.applicationContext)
    private val generator = SudokuGenerator()

    val settings: StateFlow<GameSettings> = repository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = GameSettings(),
    )

    val savedGame: StateFlow<SavedGame?> = repository.savedGameFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = null,
    )

    val stats: StateFlow<Map<Difficulty, DifficultyStats>> = repository.statsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyMap(),
    )

    private val _currentScreen = MutableStateFlow(Screen.HOME)
    val currentScreen: StateFlow<Screen> = _currentScreen.asStateFlow()

    private var previousScreen: Screen = Screen.HOME

    private val _gameState = MutableStateFlow<GameState?>(null)
    val gameState: StateFlow<GameState?> = _gameState.asStateFlow()

    private val _remainingCounts = MutableStateFlow<Map<Int, Int>>((1..9).associateWith { 9 })
    val remainingCounts: StateFlow<Map<Int, Int>> = _remainingCounts.asStateFlow()

    private val _activeHint = MutableStateFlow<Hint?>(null)
    val activeHint: StateFlow<Hint?> = _activeHint.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private var controller: GameController? = null
    private var timerJob: Job? = null
    private var outcomeRecorded = false

    init {
        viewModelScope.launch {
            settings.collect { newSettings ->
                controller?.updateSettings(newSettings)
            }
        }
    }

    fun navigateTo(screen: Screen) {
        if (screen == Screen.SETTINGS || screen == Screen.STATS) {
            previousScreen = _currentScreen.value
        }
        if (_currentScreen.value == Screen.GAME && screen != Screen.GAME) {
            persistCurrentGame()
        }
        _currentScreen.value = screen
    }

    fun navigateBack() {
        when (_currentScreen.value) {
            Screen.SETTINGS, Screen.STATS -> _currentScreen.value = previousScreen
            Screen.GAME -> {
                persistCurrentGame()
                _currentScreen.value = Screen.HOME
            }
            Screen.HOME -> Unit
        }
    }

    fun startNewGame(difficulty: Difficulty) {
        if (_isGenerating.value) return
        _isGenerating.value = true
        _activeHint.value = null
        outcomeRecorded = false

        viewModelScope.launch {
            val generated = withContext(Dispatchers.Default) {
                generator.generate(difficulty)
            }
            val newController = GameController(
                initialBoard = generated.puzzle,
                solution = generated.solution,
                difficulty = difficulty,
                settings = settings.value,
            )
            controller = newController
            syncFromController()
            _isGenerating.value = false
            _currentScreen.value = Screen.GAME
            repository.recordGameStarted(difficulty)
            persistCurrentGame()
            startTimer()
        }
    }

    fun continueSavedGame() {
        val saved = savedGame.value ?: return
        _activeHint.value = null
        outcomeRecorded = false
        controller = GameController(
            initialBoard = saved.board,
            solution = saved.solution,
            difficulty = saved.difficulty,
            settings = settings.value,
            initialMistakes = saved.mistakes,
            initialHintsUsed = saved.hintsUsed,
            initialElapsedSeconds = saved.elapsedSeconds,
        )
        syncFromController()
        _currentScreen.value = Screen.GAME
        startTimer()
    }

    fun selectCell(pos: Position) {
        controller?.selectCell(pos)
        syncFromController()
    }

    fun toggleNotesMode() {
        controller?.toggleNotesMode()
        syncFromController()
    }

    fun inputNumber(number: Int) {
        val ctrl = controller ?: return
        _activeHint.value = null
        val updated = ctrl.inputNumber(number)
        syncFromController()
        handleStatusTransition(updated)
    }

    fun eraseSelected() {
        _activeHint.value = null
        controller?.eraseSelected()
        syncFromController()
        persistCurrentGame()
    }

    fun undo() {
        _activeHint.value = null
        controller?.undo()
        syncFromController()
        persistCurrentGame()
    }

    fun redo() {
        _activeHint.value = null
        controller?.redo()
        syncFromController()
        persistCurrentGame()
    }

    fun requestHint() {
        val ctrl = controller ?: return
        val hint = ctrl.requestHint()
        _activeHint.value = hint
        syncFromController()
        persistCurrentGame()
    }

    fun applyActiveHint() {
        val ctrl = controller ?: return
        val hint = _activeHint.value ?: return
        if (ctrl.state.notesMode) {
            ctrl.toggleNotesMode()
        }
        ctrl.selectCell(hint.position)
        val updated = ctrl.inputNumber(hint.value)
        _activeHint.value = null
        syncFromController()
        handleStatusTransition(updated)
    }

    fun dismissHint() {
        _activeHint.value = null
    }

    fun togglePause() {
        controller?.togglePause()
        syncFromController()
        persistCurrentGame()
    }

    fun continueWithoutMistakeLimit() {
        controller?.continueWithoutMistakeLimit()
        syncFromController()
        persistCurrentGame()
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings) {
        val updated = transform(settings.value)
        viewModelScope.launch {
            repository.saveSettings(updated)
        }
    }

    fun resetStats() {
        viewModelScope.launch {
            repository.resetStats()
        }
    }

    fun onAppBackgrounded() {
        persistCurrentGame()
    }

    private fun handleStatusTransition(state: GameState) {
        when (state.status) {
            GameStatus.WON -> {
                if (!outcomeRecorded) {
                    outcomeRecorded = true
                    viewModelScope.launch {
                        repository.recordGameWon(state.difficulty, state.elapsedSeconds)
                        repository.clearActiveGame()
                    }
                }
            }
            GameStatus.LOST -> {
                if (!outcomeRecorded) {
                    outcomeRecorded = true
                    viewModelScope.launch {
                        repository.recordGameLost(state.difficulty)
                    }
                }
                persistCurrentGame()
            }
            else -> persistCurrentGame()
        }
    }

    private fun syncFromController() {
        val ctrl = controller ?: return
        _gameState.value = ctrl.state
        _remainingCounts.value = ctrl.remainingCounts()
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val ctrl = controller ?: continue
                if (_currentScreen.value == Screen.GAME && ctrl.state.status == GameStatus.IN_PROGRESS) {
                    ctrl.tickTimer()
                    _gameState.value = ctrl.state
                }
            }
        }
    }

    private fun persistCurrentGame() {
        val state = controller?.state ?: return
        if (state.status == GameStatus.WON) return
        viewModelScope.launch {
            repository.saveActiveGame(
                SavedGame(
                    board = state.board,
                    solution = state.solution,
                    difficulty = state.difficulty,
                    mistakes = state.mistakes,
                    hintsUsed = state.hintsUsed,
                    elapsedSeconds = state.elapsedSeconds,
                )
            )
        }
    }
}

fun formatDuration(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "%02d:%02d".format(mins, secs)
}
