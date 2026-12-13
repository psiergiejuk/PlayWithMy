package com.wordsonly.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wordsonly.app.data.DifficultyStats
import com.wordsonly.app.data.WordsRepository
import com.wordsonly.core.Difficulty
import com.wordsonly.core.GameController
import com.wordsonly.core.GameSettings
import com.wordsonly.core.GameState
import com.wordsonly.core.GridPos
import com.wordsonly.core.HintLevel
import com.wordsonly.core.Language
import com.wordsonly.core.SelectionOutcome
import com.wordsonly.core.SelectionResult
import com.wordsonly.core.WordCategory
import com.wordsonly.core.WordSearchGenerator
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

enum class AppScreen {
    HOME,
    GAME,
    SETTINGS,
    STATS
}

class WordsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WordsRepository(application.applicationContext)

    val settings: StateFlow<GameSettings> = repository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GameSettings()
    )

    val stats: StateFlow<Map<Difficulty, DifficultyStats>> = repository.statsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = Difficulty.entries.associateWith { DifficultyStats() }
    )

    val hasSavedGame: StateFlow<Boolean> = repository.hasSavedGameFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false
    )

    private val _screen = MutableStateFlow(AppScreen.HOME)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _previousScreen = MutableStateFlow(AppScreen.HOME)

    private val _gameState = MutableStateFlow<GameState?>(null)
    val gameState: StateFlow<GameState?> = _gameState.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private var controller: GameController? = null
    private var timerJob: Job? = null
    private var victoryRecorded = false

    fun navigateTo(target: AppScreen) {
        if (target != _screen.value) {
            if (_screen.value == AppScreen.GAME) {
                persistCurrentGame()
            }
            _previousScreen.value = _screen.value
            _screen.value = target
            updateTimerState()
        }
    }

    fun navigateBack() {
        when (_screen.value) {
            AppScreen.GAME -> {
                persistCurrentGame()
                _screen.value = AppScreen.HOME
            }
            AppScreen.SETTINGS, AppScreen.STATS -> {
                _screen.value = _previousScreen.value.takeIf { it != _screen.value } ?: AppScreen.HOME
            }
            AppScreen.HOME -> Unit
        }
        updateTimerState()
    }

    fun startNewGame(
        difficulty: Difficulty,
        category: WordCategory,
        language: Language
    ) {
        if (_isGenerating.value) return
        _isGenerating.value = true
        victoryRecorded = false

        viewModelScope.launch {
            val board = withContext(Dispatchers.Default) {
                WordSearchGenerator().generate(
                    difficulty = difficulty,
                    category = category,
                    language = language
                )
            }
            val newController = GameController(board)
            controller = newController
            _gameState.value = newController.state
            _isGenerating.value = false
            _screen.value = AppScreen.GAME
            repository.recordGameStarted(difficulty)
            repository.saveGame(newController.state)
            updateTimerState()
        }
    }

    fun continueSavedGame() {
        viewModelScope.launch {
            val saved = repository.loadSavedGame() ?: return@launch
            val restored = GameController(saved)
            controller = restored
            victoryRecorded = restored.state.isCompleted
            _gameState.value = restored.state
            _screen.value = AppScreen.GAME
            updateTimerState()
        }
    }

    fun submitSelection(start: GridPos, end: GridPos): SelectionResult {
        val currentController = controller ?: return SelectionResult(SelectionOutcome.INVALID_LINE)
        val result = currentController.submitSelection(start, end)
        val updated = currentController.state
        _gameState.value = updated

        if (result.outcome == SelectionOutcome.FOUND) {
            if (updated.isCompleted && !victoryRecorded) {
                victoryRecorded = true
                updateTimerState()
                viewModelScope.launch {
                    repository.recordGameWon(
                        difficulty = updated.board.difficulty,
                        elapsedSeconds = updated.elapsedSeconds,
                        wordsCount = updated.totalWords
                    )
                    repository.clearSavedGame()
                }
            } else {
                persistCurrentGame()
            }
        }
        return result
    }

    fun requestHint() {
        val currentController = controller ?: return
        val currentHint = currentController.state.activeHint
        val (nextLevel, targetWord) = if (currentHint != null && currentHint.word !in currentController.state.foundWords) {
            val escalated = when (currentHint.level) {
                HintLevel.FIRST_LETTER -> HintLevel.FIRST_AND_DIRECTION
                HintLevel.FIRST_AND_DIRECTION -> HintLevel.REVEAL_WORD
                HintLevel.REVEAL_WORD -> HintLevel.REVEAL_WORD
            }
            escalated to currentHint.word
        } else {
            HintLevel.FIRST_LETTER to null
        }

        currentController.requestHint(level = nextLevel, targetWord = targetWord)
        _gameState.value = currentController.state
        persistCurrentGame()
    }

    fun togglePause() {
        val currentController = controller ?: return
        currentController.togglePause()
        _gameState.value = currentController.state
        updateTimerState()
        persistCurrentGame()
    }

    fun restartCurrentBoard() {
        val currentController = controller ?: return
        currentController.reset()
        victoryRecorded = false
        _gameState.value = currentController.state
        updateTimerState()
        persistCurrentGame()
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings) {
        val updated = transform(settings.value)
        viewModelScope.launch {
            repository.updateSettings(updated)
        }
    }

    fun resetStats() {
        viewModelScope.launch {
            repository.resetStats()
        }
    }

    fun onAppBackground() {
        persistCurrentGame()
        timerJob?.cancel()
        timerJob = null
    }

    fun onAppForeground() {
        updateTimerState()
    }

    private fun persistCurrentGame() {
        val state = _gameState.value ?: return
        viewModelScope.launch {
            repository.saveGame(state)
        }
    }

    private fun updateTimerState() {
        timerJob?.cancel()
        val activeState = _gameState.value
        val shouldRun = _screen.value == AppScreen.GAME &&
            activeState != null &&
            !activeState.isPaused &&
            !activeState.isCompleted

        if (shouldRun) {
            timerJob = viewModelScope.launch {
                while (true) {
                    delay(1_000L)
                    val c = controller ?: break
                    if (c.state.isPaused || c.state.isCompleted || _screen.value != AppScreen.GAME) break
                    c.tickSecond()
                    _gameState.value = c.state
                }
            }
        }
    }
}
