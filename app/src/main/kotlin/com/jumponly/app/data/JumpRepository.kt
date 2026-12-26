package com.jumponly.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jumponly.core.AppTheme
import com.jumponly.core.ControlScheme
import com.jumponly.core.GameSettings
import com.jumponly.core.HeroCharacter
import com.jumponly.core.JumpStats
import com.jumponly.core.Language
import com.jumponly.core.Levels
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jumpDataStore by preferencesDataStore(name = "jumponly_prefs")

class JumpRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val PREFERRED_HERO = stringPreferencesKey("preferred_hero")
        val CONTROLS = stringPreferencesKey("controls_scheme")
        val LEVELS_CLEARED = intPreferencesKey("levels_cleared")
        val UNLOCKED_LEVEL = intPreferencesKey("unlocked_level")
        val HIGH_SCORE = intPreferencesKey("high_score")
        val TOTAL_COINS = intPreferencesKey("total_coins")
        val BEST_TIMES = stringPreferencesKey("best_times")
    }

    val settingsFlow: Flow<GameSettings> = context.jumpDataStore.data.map { prefs ->
        GameSettings(
            language = prefs[Keys.LANGUAGE]?.let { runCatching { Language.valueOf(it) }.getOrNull() }
                ?: Language.PL,
            theme = prefs[Keys.THEME]?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() }
                ?: AppTheme.SYSTEM,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            preferredHero = prefs[Keys.PREFERRED_HERO]?.let { runCatching { HeroCharacter.valueOf(it) }.getOrNull() }
                ?: HeroCharacter.MILO,
            controls = prefs[Keys.CONTROLS]?.let { runCatching { ControlScheme.valueOf(it) }.getOrNull() }
                ?: ControlScheme.STICK
        )
    }

    val statsFlow: Flow<JumpStats> = context.jumpDataStore.data.map { prefs ->
        JumpStats(
            levelsCleared = prefs[Keys.LEVELS_CLEARED] ?: 0,
            unlockedLevel = (prefs[Keys.UNLOCKED_LEVEL] ?: 1).coerceIn(1, Levels.ALL.size),
            highScore = prefs[Keys.HIGH_SCORE] ?: 0,
            totalCoins = prefs[Keys.TOTAL_COINS] ?: 0,
            bestTimesSec = decodeBestTimes(prefs[Keys.BEST_TIMES].orEmpty())
        )
    }

    suspend fun saveSettings(settings: GameSettings) {
        context.jumpDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = settings.language.name
            prefs[Keys.THEME] = settings.theme.name
            prefs[Keys.SOUND_ENABLED] = settings.soundEnabled
            prefs[Keys.PREFERRED_HERO] = settings.preferredHero.name
            prefs[Keys.CONTROLS] = settings.controls.name
        }
    }

    suspend fun recordLevelClear(levelIndex: Int, score: Int, coinsEarned: Int, timeSec: Int) {
        context.jumpDataStore.edit { prefs ->
            val currentCleared = prefs[Keys.LEVELS_CLEARED] ?: 0
            val currentUnlocked = prefs[Keys.UNLOCKED_LEVEL] ?: 1
            val currentHigh = prefs[Keys.HIGH_SCORE] ?: 0
            val currentCoins = prefs[Keys.TOTAL_COINS] ?: 0
            val bestTimes = decodeBestTimes(prefs[Keys.BEST_TIMES].orEmpty()).toMutableMap()

            prefs[Keys.LEVELS_CLEARED] = currentCleared + 1
            prefs[Keys.UNLOCKED_LEVEL] = maxOf(currentUnlocked, (levelIndex + 1).coerceAtMost(Levels.ALL.size))
            if (score > currentHigh) prefs[Keys.HIGH_SCORE] = score
            prefs[Keys.TOTAL_COINS] = currentCoins + coinsEarned.coerceAtLeast(0)

            val prevBest = bestTimes[levelIndex]
            if (prevBest == null || timeSec < prevBest) {
                bestTimes[levelIndex] = timeSec.coerceAtLeast(1)
            }
            prefs[Keys.BEST_TIMES] = encodeBestTimes(bestTimes)
        }
    }

    suspend fun resetStats() {
        context.jumpDataStore.edit { prefs ->
            prefs[Keys.LEVELS_CLEARED] = 0
            prefs[Keys.UNLOCKED_LEVEL] = 1
            prefs[Keys.HIGH_SCORE] = 0
            prefs[Keys.TOTAL_COINS] = 0
            prefs.remove(Keys.BEST_TIMES)
        }
    }

    private fun encodeBestTimes(map: Map<Int, Int>): String =
        map.entries.sortedBy { it.key }.joinToString(";") { "${it.key}:${it.value}" }

    private fun decodeBestTimes(raw: String): Map<Int, Int> {
        if (raw.isBlank()) return emptyMap()
        val result = mutableMapOf<Int, Int>()
        raw.split(';').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val lvl = parts[0].toIntOrNull()
                val sec = parts[1].toIntOrNull()
                if (lvl != null && sec != null && sec > 0) result[lvl] = sec
            }
        }
        return result
    }
}
