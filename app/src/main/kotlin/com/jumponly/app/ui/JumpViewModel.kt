package com.jumponly.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jumponly.app.data.JumpRepository
import com.jumponly.core.GameSettings
import com.jumponly.core.HeroCharacter
import com.jumponly.core.JumpStats
import com.jumponly.core.Levels
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppScreen { HOME, GAME, SETTINGS, STATS }

class JumpViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = JumpRepository(application.applicationContext)

    val settings: StateFlow<GameSettings> = repository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GameSettings()
    )

    val stats: StateFlow<JumpStats> = repository.statsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = JumpStats()
    )

    private val _screen = MutableStateFlow(AppScreen.HOME)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _selectedLevel = MutableStateFlow(1)
    val selectedLevel: StateFlow<Int> = _selectedLevel.asStateFlow()

    private val _sessionToken = MutableStateFlow(0)
    val sessionToken: StateFlow<Int> = _sessionToken.asStateFlow()

    private var lastScreenBeforeSub: AppScreen = AppScreen.HOME

    fun startLevel(levelIndex: Int) {
        _selectedLevel.value = levelIndex.coerceIn(1, Levels.ALL.size)
        _sessionToken.value += 1
        _screen.value = AppScreen.GAME
    }

    fun selectHero(hero: HeroCharacter) {
        updateSettings(settings.value.copy(preferredHero = hero))
    }

    fun navigateTo(target: AppScreen) {
        if (target == AppScreen.SETTINGS || target == AppScreen.STATS) {
            if (_screen.value != AppScreen.SETTINGS && _screen.value != AppScreen.STATS) {
                lastScreenBeforeSub = _screen.value
            }
        }
        _screen.value = target
    }

    fun navigateBack() {
        _screen.value = when (_screen.value) {
            AppScreen.HOME -> AppScreen.HOME
            AppScreen.GAME -> AppScreen.HOME
            AppScreen.SETTINGS, AppScreen.STATS -> lastScreenBeforeSub
        }
    }

    fun updateSettings(next: GameSettings) {
        viewModelScope.launch {
            repository.saveSettings(next)
        }
    }

    fun recordLevelClear(levelIndex: Int, score: Int, coins: Int, timeSec: Int) {
        viewModelScope.launch {
            repository.recordLevelClear(levelIndex, score, coins, timeSec)
        }
    }

    fun resetStats() {
        viewModelScope.launch {
            repository.resetStats()
        }
    }
}
