package com.sudokuonly.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sudokuonly.core.model.AppLanguage
import com.sudokuonly.core.model.AppTheme
import com.sudokuonly.core.model.Cell
import com.sudokuonly.core.model.Difficulty
import com.sudokuonly.core.model.GameSettings
import com.sudokuonly.core.model.SudokuBoard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "sudoku_only_prefs")

data class SavedGame(
    val board: SudokuBoard,
    val solution: SudokuBoard,
    val difficulty: Difficulty,
    val mistakes: Int,
    val hintsUsed: Int,
    val elapsedSeconds: Long,
)

data class DifficultyStats(
    val gamesStarted: Int = 0,
    val gamesWon: Int = 0,
    val bestTimeSeconds: Long? = null,
    val totalWinTimeSeconds: Long = 0L,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
) {
    val winRatePercent: Int
        get() = if (gamesStarted == 0) 0 else (gamesWon * 100) / gamesStarted

    val averageTimeSeconds: Long?
        get() = if (gamesWon == 0) null else totalWinTimeSeconds / gamesWon
}

class SudokuRepository(private val context: Context) {

    private object Keys {
        val HIGHLIGHT_MISTAKES = booleanPreferencesKey("highlight_mistakes")
        val HIGHLIGHT_RELATED = booleanPreferencesKey("highlight_related")
        val HIGHLIGHT_SAME = booleanPreferencesKey("highlight_same")
        val AUTO_REMOVE_NOTES = booleanPreferencesKey("auto_remove_notes")
        val MISTAKE_LIMIT = booleanPreferencesKey("mistake_limit")
        val SHOW_TIMER = booleanPreferencesKey("show_timer")
        val HIDE_COMPLETED = booleanPreferencesKey("hide_completed")
        val HAPTIC = booleanPreferencesKey("haptic")
        val THEME = stringPreferencesKey("theme")
        val LANGUAGE = stringPreferencesKey("language")

        val SAVED_VALUES = stringPreferencesKey("saved_values")
        val SAVED_GIVENS = stringPreferencesKey("saved_givens")
        val SAVED_NOTES = stringPreferencesKey("saved_notes")
        val SAVED_SOLUTION = stringPreferencesKey("saved_solution")
        val SAVED_DIFFICULTY = stringPreferencesKey("saved_difficulty")
        val SAVED_MISTAKES = intPreferencesKey("saved_mistakes")
        val SAVED_HINTS = intPreferencesKey("saved_hints")
        val SAVED_ELAPSED = longPreferencesKey("saved_elapsed")

        fun statsStarted(d: Difficulty) = intPreferencesKey("stats_${d.name}_started")
        fun statsWon(d: Difficulty) = intPreferencesKey("stats_${d.name}_won")
        fun statsBestTime(d: Difficulty) = longPreferencesKey("stats_${d.name}_best_time")
        fun statsTotalTime(d: Difficulty) = longPreferencesKey("stats_${d.name}_total_time")
        fun statsCurrentStreak(d: Difficulty) = intPreferencesKey("stats_${d.name}_cur_streak")
        fun statsBestStreak(d: Difficulty) = intPreferencesKey("stats_${d.name}_best_streak")
    }

    val settingsFlow: Flow<GameSettings> = context.dataStore.data.map { prefs ->
        GameSettings(
            highlightMistakes = prefs[Keys.HIGHLIGHT_MISTAKES] ?: true,
            highlightRelatedCells = prefs[Keys.HIGHLIGHT_RELATED] ?: true,
            highlightSameNumbers = prefs[Keys.HIGHLIGHT_SAME] ?: true,
            autoRemoveNotes = prefs[Keys.AUTO_REMOVE_NOTES] ?: true,
            mistakeLimitEnabled = prefs[Keys.MISTAKE_LIMIT] ?: true,
            maxMistakes = 3,
            showTimer = prefs[Keys.SHOW_TIMER] ?: true,
            hideCompletedNumbers = prefs[Keys.HIDE_COMPLETED] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC] ?: true,
            theme = prefs[Keys.THEME]?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() }
                ?: AppTheme.SYSTEM,
            language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.PL,
        )
    }

    val savedGameFlow: Flow<SavedGame?> = context.dataStore.data.map { prefs ->
        val values = prefs[Keys.SAVED_VALUES] ?: return@map null
        val givens = prefs[Keys.SAVED_GIVENS] ?: return@map null
        val solutionStr = prefs[Keys.SAVED_SOLUTION] ?: return@map null
        val diffName = prefs[Keys.SAVED_DIFFICULTY] ?: return@map null
        if (values.length != 81 || givens.length != 81 || solutionStr.length != 81) return@map null

        val notesParts = (prefs[Keys.SAVED_NOTES] ?: "").split(";")
        val difficulty = runCatching { Difficulty.valueOf(diffName) }.getOrNull() ?: return@map null

        val cells = List(9) { r ->
            List(9) { c ->
                val idx = r * 9 + c
                val value = values[idx].digitToInt()
                val isGiven = givens[idx] == '1'
                val noteStr = notesParts.getOrNull(idx).orEmpty()
                val notes = noteStr.mapNotNull { ch -> ch.digitToIntOrNull()?.takeIf { it in 1..9 } }.toSet()
                Cell(value = value, isGiven = isGiven, notes = notes)
            }
        }

        SavedGame(
            board = SudokuBoard(cells),
            solution = SudokuBoard.fromString(solutionStr),
            difficulty = difficulty,
            mistakes = prefs[Keys.SAVED_MISTAKES] ?: 0,
            hintsUsed = prefs[Keys.SAVED_HINTS] ?: 0,
            elapsedSeconds = prefs[Keys.SAVED_ELAPSED] ?: 0L,
        )
    }

    val statsFlow: Flow<Map<Difficulty, DifficultyStats>> = context.dataStore.data.map { prefs ->
        Difficulty.entries.associateWith { d ->
            val bestTime = prefs[Keys.statsBestTime(d)]?.takeIf { it >= 0L }
            DifficultyStats(
                gamesStarted = prefs[Keys.statsStarted(d)] ?: 0,
                gamesWon = prefs[Keys.statsWon(d)] ?: 0,
                bestTimeSeconds = bestTime,
                totalWinTimeSeconds = prefs[Keys.statsTotalTime(d)] ?: 0L,
                currentStreak = prefs[Keys.statsCurrentStreak(d)] ?: 0,
                bestStreak = prefs[Keys.statsBestStreak(d)] ?: 0,
            )
        }
    }

    suspend fun saveSettings(settings: GameSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HIGHLIGHT_MISTAKES] = settings.highlightMistakes
            prefs[Keys.HIGHLIGHT_RELATED] = settings.highlightRelatedCells
            prefs[Keys.HIGHLIGHT_SAME] = settings.highlightSameNumbers
            prefs[Keys.AUTO_REMOVE_NOTES] = settings.autoRemoveNotes
            prefs[Keys.MISTAKE_LIMIT] = settings.mistakeLimitEnabled
            prefs[Keys.SHOW_TIMER] = settings.showTimer
            prefs[Keys.HIDE_COMPLETED] = settings.hideCompletedNumbers
            prefs[Keys.HAPTIC] = settings.hapticFeedback
            prefs[Keys.THEME] = settings.theme.name
            prefs[Keys.LANGUAGE] = settings.language.name
        }
    }

    suspend fun saveActiveGame(game: SavedGame) {
        val values = game.board.toCompactString()
        val givens = buildString(81) {
            for (r in 0..8) {
                for (c in 0..8) {
                    append(if (game.board[r, c].isGiven) '1' else '0')
                }
            }
        }
        val notes = buildString {
            for (r in 0..8) {
                for (c in 0..8) {
                    if (r > 0 || c > 0) append(';')
                    game.board[r, c].notes.sorted().forEach { append(it) }
                }
            }
        }

        context.dataStore.edit { prefs ->
            prefs[Keys.SAVED_VALUES] = values
            prefs[Keys.SAVED_GIVENS] = givens
            prefs[Keys.SAVED_NOTES] = notes
            prefs[Keys.SAVED_SOLUTION] = game.solution.toCompactString()
            prefs[Keys.SAVED_DIFFICULTY] = game.difficulty.name
            prefs[Keys.SAVED_MISTAKES] = game.mistakes
            prefs[Keys.SAVED_HINTS] = game.hintsUsed
            prefs[Keys.SAVED_ELAPSED] = game.elapsedSeconds
        }
    }

    suspend fun clearActiveGame() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.SAVED_VALUES)
            prefs.remove(Keys.SAVED_GIVENS)
            prefs.remove(Keys.SAVED_NOTES)
            prefs.remove(Keys.SAVED_SOLUTION)
            prefs.remove(Keys.SAVED_DIFFICULTY)
            prefs.remove(Keys.SAVED_MISTAKES)
            prefs.remove(Keys.SAVED_HINTS)
            prefs.remove(Keys.SAVED_ELAPSED)
        }
    }

    suspend fun recordGameStarted(difficulty: Difficulty) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.statsStarted(difficulty)] ?: 0
            prefs[Keys.statsStarted(difficulty)] = current + 1
        }
    }

    suspend fun recordGameWon(difficulty: Difficulty, elapsedSeconds: Long) {
        context.dataStore.edit { prefs ->
            val won = (prefs[Keys.statsWon(difficulty)] ?: 0) + 1
            val totalTime = (prefs[Keys.statsTotalTime(difficulty)] ?: 0L) + elapsedSeconds
            val prevBest = prefs[Keys.statsBestTime(difficulty)]
            val newBest = if (prevBest == null || prevBest < 0L || elapsedSeconds < prevBest) {
                elapsedSeconds
            } else {
                prevBest
            }
            val newStreak = (prefs[Keys.statsCurrentStreak(difficulty)] ?: 0) + 1
            val prevBestStreak = prefs[Keys.statsBestStreak(difficulty)] ?: 0

            prefs[Keys.statsWon(difficulty)] = won
            prefs[Keys.statsTotalTime(difficulty)] = totalTime
            prefs[Keys.statsBestTime(difficulty)] = newBest
            prefs[Keys.statsCurrentStreak(difficulty)] = newStreak
            prefs[Keys.statsBestStreak(difficulty)] = maxOf(prevBestStreak, newStreak)
        }
    }

    suspend fun recordGameLost(difficulty: Difficulty) {
        context.dataStore.edit { prefs ->
            prefs[Keys.statsCurrentStreak(difficulty)] = 0
        }
    }

    suspend fun resetStats() {
        context.dataStore.edit { prefs ->
            Difficulty.entries.forEach { d ->
                prefs.remove(Keys.statsStarted(d))
                prefs.remove(Keys.statsWon(d))
                prefs.remove(Keys.statsBestTime(d))
                prefs.remove(Keys.statsTotalTime(d))
                prefs.remove(Keys.statsCurrentStreak(d))
                prefs.remove(Keys.statsBestStreak(d))
            }
        }
    }
}
