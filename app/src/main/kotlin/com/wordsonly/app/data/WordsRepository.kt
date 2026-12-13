package com.wordsonly.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wordsonly.core.AppTheme
import com.wordsonly.core.Difficulty
import com.wordsonly.core.Direction
import com.wordsonly.core.GameSettings
import com.wordsonly.core.GameState
import com.wordsonly.core.GridPos
import com.wordsonly.core.Language
import com.wordsonly.core.WordCategory
import com.wordsonly.core.WordPlacement
import com.wordsonly.core.WordSearchBoard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.wordsDataStore by preferencesDataStore(name = "wordsonly_prefs")

data class DifficultyStats(
    val gamesStarted: Int = 0,
    val gamesWon: Int = 0,
    val bestTimeSeconds: Long? = null,
    val totalTimeSeconds: Long = 0L,
    val totalWordsFound: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0
) {
    val winRatePercent: Int
        get() = if (gamesStarted == 0) 0 else (gamesWon * 100) / gamesStarted

    val averageTimeSeconds: Long?
        get() = if (gamesWon == 0) null else totalTimeSeconds / gamesWon
}

class WordsRepository(private val context: Context) {

    private object Keys {
        val UI_LANGUAGE = stringPreferencesKey("ui_language")
        val PUZZLE_LANGUAGE = stringPreferencesKey("puzzle_language")
        val THEME = stringPreferencesKey("theme")
        val SHOW_TIMER = booleanPreferencesKey("show_timer")
        val COLORFUL_HIGHLIGHTS = booleanPreferencesKey("colorful_highlights")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SAVED_GAME_JSON = stringPreferencesKey("saved_game_json")

        fun started(d: Difficulty) = intPreferencesKey("stats_${d.name}_started")
        fun won(d: Difficulty) = intPreferencesKey("stats_${d.name}_won")
        fun bestTime(d: Difficulty) = longPreferencesKey("stats_${d.name}_best_time")
        fun totalTime(d: Difficulty) = longPreferencesKey("stats_${d.name}_total_time")
        fun totalWords(d: Difficulty) = intPreferencesKey("stats_${d.name}_total_words")
        fun streak(d: Difficulty) = intPreferencesKey("stats_${d.name}_streak")
        fun bestStreak(d: Difficulty) = intPreferencesKey("stats_${d.name}_best_streak")
    }

    val settingsFlow: Flow<GameSettings> = context.wordsDataStore.data.map { prefs ->
        GameSettings(
            uiLanguage = prefs[Keys.UI_LANGUAGE]?.let { runCatching { Language.valueOf(it) }.getOrNull() }
                ?: Language.PL,
            puzzleLanguage = prefs[Keys.PUZZLE_LANGUAGE]?.let { runCatching { Language.valueOf(it) }.getOrNull() }
                ?: Language.PL,
            theme = prefs[Keys.THEME]?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() }
                ?: AppTheme.SYSTEM,
            showTimer = prefs[Keys.SHOW_TIMER] ?: true,
            colorfulHighlights = prefs[Keys.COLORFUL_HIGHLIGHTS] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false
        )
    }

    val statsFlow: Flow<Map<Difficulty, DifficultyStats>> = context.wordsDataStore.data.map { prefs ->
        Difficulty.entries.associateWith { d -> readStats(prefs, d) }
    }

    val hasSavedGameFlow: Flow<Boolean> = context.wordsDataStore.data.map { prefs ->
        !prefs[Keys.SAVED_GAME_JSON].isNullOrBlank()
    }

    private fun readStats(prefs: Preferences, d: Difficulty): DifficultyStats {
        val best = prefs[Keys.bestTime(d)]
        return DifficultyStats(
            gamesStarted = prefs[Keys.started(d)] ?: 0,
            gamesWon = prefs[Keys.won(d)] ?: 0,
            bestTimeSeconds = if (best != null && best > 0L) best else null,
            totalTimeSeconds = prefs[Keys.totalTime(d)] ?: 0L,
            totalWordsFound = prefs[Keys.totalWords(d)] ?: 0,
            currentStreak = prefs[Keys.streak(d)] ?: 0,
            bestStreak = prefs[Keys.bestStreak(d)] ?: 0
        )
    }

    suspend fun updateSettings(settings: GameSettings) {
        context.wordsDataStore.edit { prefs ->
            prefs[Keys.UI_LANGUAGE] = settings.uiLanguage.name
            prefs[Keys.PUZZLE_LANGUAGE] = settings.puzzleLanguage.name
            prefs[Keys.THEME] = settings.theme.name
            prefs[Keys.SHOW_TIMER] = settings.showTimer
            prefs[Keys.COLORFUL_HIGHLIGHTS] = settings.colorfulHighlights
            prefs[Keys.HAPTIC_FEEDBACK] = settings.hapticFeedback
            prefs[Keys.KEEP_SCREEN_ON] = settings.keepScreenOn
        }
    }

    suspend fun saveGame(state: GameState) {
        if (state.isCompleted) {
            clearSavedGame()
            return
        }
        val json = serializeGameState(state)
        context.wordsDataStore.edit { prefs ->
            prefs[Keys.SAVED_GAME_JSON] = json
        }
    }

    suspend fun loadSavedGame(): GameState? {
        val raw = context.wordsDataStore.data.first()[Keys.SAVED_GAME_JSON] ?: return null
        if (raw.isBlank()) return null
        return runCatching { deserializeGameState(raw) }.getOrNull()
    }

    suspend fun clearSavedGame() {
        context.wordsDataStore.edit { prefs ->
            prefs.remove(Keys.SAVED_GAME_JSON)
        }
    }

    suspend fun recordGameStarted(difficulty: Difficulty) {
        context.wordsDataStore.edit { prefs ->
            val current = prefs[Keys.started(difficulty)] ?: 0
            prefs[Keys.started(difficulty)] = current + 1
        }
    }

    suspend fun recordGameWon(difficulty: Difficulty, elapsedSeconds: Long, wordsCount: Int) {
        context.wordsDataStore.edit { prefs ->
            val won = (prefs[Keys.won(difficulty)] ?: 0) + 1
            val totalTime = (prefs[Keys.totalTime(difficulty)] ?: 0L) + elapsedSeconds
            val prevBest = prefs[Keys.bestTime(difficulty)]
            val newBest = if (prevBest == null || prevBest <= 0L || elapsedSeconds < prevBest) {
                elapsedSeconds
            } else {
                prevBest
            }
            val totalWords = (prefs[Keys.totalWords(difficulty)] ?: 0) + wordsCount
            val streak = (prefs[Keys.streak(difficulty)] ?: 0) + 1
            val prevBestStreak = prefs[Keys.bestStreak(difficulty)] ?: 0

            prefs[Keys.won(difficulty)] = won
            prefs[Keys.totalTime(difficulty)] = totalTime
            prefs[Keys.bestTime(difficulty)] = newBest
            prefs[Keys.totalWords(difficulty)] = totalWords
            prefs[Keys.streak(difficulty)] = streak
            prefs[Keys.bestStreak(difficulty)] = maxOf(prevBestStreak, streak)
        }
    }

    suspend fun resetStats() {
        context.wordsDataStore.edit { prefs ->
            for (d in Difficulty.entries) {
                prefs.remove(Keys.started(d))
                prefs.remove(Keys.won(d))
                prefs.remove(Keys.bestTime(d))
                prefs.remove(Keys.totalTime(d))
                prefs.remove(Keys.totalWords(d))
                prefs.remove(Keys.streak(d))
                prefs.remove(Keys.bestStreak(d))
            }
        }
    }

    private fun serializeGameState(state: GameState): String {
        val board = state.board
        val root = JSONObject()
        root.put("size", board.size)
        root.put("difficulty", board.difficulty.name)
        root.put("category", board.category.name)
        root.put("language", board.language.name)
        root.put("elapsedSeconds", state.elapsedSeconds)
        root.put("hintsUsed", state.hintsUsed)
        root.put("wrongAttempts", state.wrongAttempts)

        val gridArr = JSONArray()
        for (row in board.grid) {
            gridArr.put(row.joinToString(""))
        }
        root.put("grid", gridArr)

        val placementsArr = JSONArray()
        for (p in board.placements) {
            val obj = JSONObject()
            obj.put("word", p.word)
            obj.put("row", p.start.row)
            obj.put("col", p.start.col)
            obj.put("dir", p.direction.name)
            placementsArr.put(obj)
        }
        root.put("placements", placementsArr)

        val foundArr = JSONArray()
        for (w in state.foundWords) {
            foundArr.put(w)
        }
        root.put("foundWords", foundArr)

        return root.toString()
    }

    private fun deserializeGameState(raw: String): GameState {
        val root = JSONObject(raw)
        val size = root.getInt("size")
        val difficulty = Difficulty.valueOf(root.getString("difficulty"))
        val category = WordCategory.valueOf(root.getString("category"))
        val language = Language.valueOf(root.getString("language"))
        val elapsedSeconds = root.optLong("elapsedSeconds", 0L)
        val hintsUsed = root.optInt("hintsUsed", 0)
        val wrongAttempts = root.optInt("wrongAttempts", 0)

        val gridArr = root.getJSONArray("grid")
        val grid = List(size) { r -> gridArr.getString(r).toList() }

        val placementsArr = root.getJSONArray("placements")
        val placements = List(placementsArr.length()) { i ->
            val obj = placementsArr.getJSONObject(i)
            WordPlacement(
                word = obj.getString("word"),
                start = GridPos(obj.getInt("row"), obj.getInt("col")),
                direction = Direction.valueOf(obj.getString("dir"))
            )
        }

        val foundArr = root.getJSONArray("foundWords")
        val foundWords = buildSet {
            for (i in 0 until foundArr.length()) {
                add(foundArr.getString(i))
            }
        }
        val foundPlacements = placements.filter { it.word in foundWords }

        val board = WordSearchBoard(
            size = size,
            grid = grid,
            placements = placements,
            difficulty = difficulty,
            category = category,
            language = language
        )

        return GameState(
            board = board,
            foundWords = foundWords,
            foundPlacements = foundPlacements,
            activeHint = null,
            hintsUsed = hintsUsed,
            wrongAttempts = wrongAttempts,
            elapsedSeconds = elapsedSeconds,
            isPaused = false
        )
    }
}
