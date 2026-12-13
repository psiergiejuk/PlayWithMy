package com.fouronly.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fouronly.app.data.AiStats
import com.fouronly.app.data.FourRepository
import com.fouronly.core.AiDifficulty
import com.fouronly.core.FirstPlayerPreference
import com.fouronly.core.GameController
import com.fouronly.core.GameMode
import com.fouronly.core.GameSettings
import com.fouronly.core.GameState
import com.fouronly.core.Player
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
import kotlin.random.Random

enum class AppScreen {
    HOME,
    GAME,
    SETTINGS,
    STATS
}

class FourViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FourRepository(application.applicationContext)

    val settings: StateFlow<GameSettings> = repository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GameSettings()
    )

    val stats: StateFlow<Map<AiDifficulty, AiStats>> = repository.statsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AiDifficulty.entries.associateWith { AiStats() }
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

    private val _isAiThinking = MutableStateFlow(false)
    val isAiThinking: StateFlow<Boolean> = _isAiThinking.asStateFlow()

    private var controller: GameController? = null
    private var timerJob: Job? = null
    private var aiJob: Job? = null
    private var outcomeRecorded = false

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
                aiJob?.cancel()
                _isAiThinking.value = false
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

    fun startNewGame(mode: GameMode, aiDifficulty: AiDifficulty) {
        aiJob?.cancel()
        _isAiThinking.value = false
        outcomeRecorded = false

        val starter = if (mode == GameMode.VS_AI) {
            when (settings.value.firstPlayer) {
                FirstPlayerPreference.PLAYER -> Player.PLAYER_1
                FirstPlayerPreference.AI -> Player.PLAYER_2
                FirstPlayerPreference.RANDOM -> if (Random.nextBoolean()) Player.PLAYER_1 else Player.PLAYER_2
            }
        } else {
            Player.PLAYER_1
        }

        val newController = GameController(
            mode = mode,
            aiDifficulty = aiDifficulty,
            startingPlayer = starter
        )
        controller = newController
        _gameState.value = newController.state
        _screen.value = AppScreen.GAME
        updateTimerState()

        if (mode == GameMode.VS_AI && starter == Player.PLAYER_2) {
            triggerAiTurn()
        }
    }

    fun continueSavedGame() {
        viewModelScope.launch {
            val saved = repository.loadSavedGame() ?: return@launch
            val restored = GameController(saved)
            controller = restored
            outcomeRecorded = restored.state.isGameOver
            _gameState.value = restored.state
            _screen.value = AppScreen.GAME
            updateTimerState()

            if (restored.state.mode == GameMode.VS_AI &&
                !restored.state.isGameOver &&
                restored.state.currentPlayer == Player.PLAYER_2
            ) {
                triggerAiTurn()
            }
        }
    }

    fun onColumnTapped(col: Int): Boolean {
        val current = controller ?: return false
        if (_isAiThinking.value) return false
        if (current.state.mode == GameMode.VS_AI && current.state.currentPlayer == Player.PLAYER_2) {
            return false
        }

        val moved = current.playColumn(col)
        if (!moved) return false

        val updated = current.state
        _gameState.value = updated
        handlePostMove(updated)

        if (updated.mode == GameMode.VS_AI && !updated.isGameOver && updated.currentPlayer == Player.PLAYER_2) {
            triggerAiTurn()
        }
        return true
    }

    private fun triggerAiTurn() {
        val current = controller ?: return
        aiJob?.cancel()
        _isAiThinking.value = true
        aiJob = viewModelScope.launch {
            delay(260L)
            withContext(Dispatchers.Default) {
                current.playAiTurn()
            }
            val updated = current.state
            _gameState.value = updated
            _isAiThinking.value = false
            handlePostMove(updated)
        }
    }

    private fun handlePostMove(state: GameState) {
        if (state.isGameOver) {
            updateTimerState()
            if (!outcomeRecorded) {
                outcomeRecorded = true
                viewModelScope.launch {
                    if (state.mode == GameMode.VS_AI) {
                        repository.recordAiGameOutcome(state.aiDifficulty, state.status)
                    }
                    repository.clearSavedGame()
                }
            }
        } else {
            persistCurrentGame()
        }
    }

    fun undo() {
        val current = controller ?: return
        if (_isAiThinking.value) return
        if (current.undo()) {
            outcomeRecorded = false
            _gameState.value = current.state
            updateTimerState()
            persistCurrentGame()
        }
    }

    fun requestHint() {
        val current = controller ?: return
        if (_isAiThinking.value || current.state.isPaused || current.state.isGameOver) return
        viewModelScope.launch {
            withContext(Dispatchers.Default) {
                current.requestHint()
            }
            _gameState.value = current.state
            persistCurrentGame()
        }
    }

    fun togglePause() {
        val current = controller ?: return
        current.togglePause()
        _gameState.value = current.state
        updateTimerState()
        persistCurrentGame()
    }

    fun restartCurrentGame() {
        val current = controller ?: return
        startNewGame(current.state.mode, current.state.aiDifficulty)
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
        val active = _gameState.value
        val shouldRun = _screen.value == AppScreen.GAME &&
            active != null &&
            !active.isPaused &&
            !active.isGameOver

        if (shouldRun) {
            timerJob = viewModelScope.launch {
                while (true) {
                    delay(1_000L)
                    val c = controller ?: break
                    if (c.state.isPaused || c.state.isGameOver || _screen.value != AppScreen.GAME) break
                    c.tickSecond()
                    _gameState.value = c.state
                }
            }
        }
    }
}
