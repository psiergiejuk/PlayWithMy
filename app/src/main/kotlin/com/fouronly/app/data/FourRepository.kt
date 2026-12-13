package com.fouronly.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fouronly.core.AiDifficulty
import com.fouronly.core.AppTheme
import com.fouronly.core.ConnectFourBoard
import com.fouronly.core.FirstPlayerPreference
import com.fouronly.core.GameMode
import com.fouronly.core.GameSettings
import com.fouronly.core.GameState
import com.fouronly.core.GameStatus
import com.fouronly.core.Language
import com.fouronly.core.MoveRecord
import com.fouronly.core.Player
import com.fouronly.core.WinDetector
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.fourDataStore by preferencesDataStore(name = "fouronly_prefs")

data class AiStats(
    val played: Int = 0,
    val won: Int = 0,
    val lost: Int = 0,
    val drawn: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0
) {
    val winRatePercent: Int
        get() = if (played == 0) 0 else (won * 100) / played
}

class FourRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
        val FIRST_PLAYER = stringPreferencesKey("first_player")
        val SHOW_TIMER = booleanPreferencesKey("show_timer")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SAVED_GAME_JSON = stringPreferencesKey("saved_game_json")

        fun played(d: AiDifficulty) = intPreferencesKey("stats_${d.name}_played")
        fun won(d: AiDifficulty) = intPreferencesKey("stats_${d.name}_won")
        fun lost(d: AiDifficulty) = intPreferencesKey("stats_${d.name}_lost")
        fun drawn(d: AiDifficulty) = intPreferencesKey("stats_${d.name}_drawn")
        fun streak(d: AiDifficulty) = intPreferencesKey("stats_${d.name}_streak")
        fun bestStreak(d: AiDifficulty) = intPreferencesKey("stats_${d.name}_best_streak")
    }

    val settingsFlow: Flow<GameSettings> = context.fourDataStore.data.map { prefs ->
        GameSettings(
            language = prefs[Keys.LANGUAGE]?.let { runCatching { Language.valueOf(it) }.getOrNull() }
                ?: Language.PL,
            theme = prefs[Keys.THEME]?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() }
                ?: AppTheme.SYSTEM,
            firstPlayer = prefs[Keys.FIRST_PLAYER]?.let {
                runCatching { FirstPlayerPreference.valueOf(it) }.getOrNull()
            } ?: FirstPlayerPreference.PLAYER,
            showTimer = prefs[Keys.SHOW_TIMER] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false
        )
    }

    val statsFlow: Flow<Map<AiDifficulty, AiStats>> = context.fourDataStore.data.map { prefs ->
        AiDifficulty.entries.associateWith { d -> readStats(prefs, d) }
    }

    val hasSavedGameFlow: Flow<Boolean> = context.fourDataStore.data.map { prefs ->
        !prefs[Keys.SAVED_GAME_JSON].isNullOrBlank()
    }

    private fun readStats(prefs: Preferences, d: AiDifficulty): AiStats = AiStats(
        played = prefs[Keys.played(d)] ?: 0,
        won = prefs[Keys.won(d)] ?: 0,
        lost = prefs[Keys.lost(d)] ?: 0,
        drawn = prefs[Keys.drawn(d)] ?: 0,
        currentStreak = prefs[Keys.streak(d)] ?: 0,
        bestStreak = prefs[Keys.bestStreak(d)] ?: 0
    )

    suspend fun updateSettings(settings: GameSettings) {
        context.fourDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = settings.language.name
            prefs[Keys.THEME] = settings.theme.name
            prefs[Keys.FIRST_PLAYER] = settings.firstPlayer.name
            prefs[Keys.SHOW_TIMER] = settings.showTimer
            prefs[Keys.HAPTIC_FEEDBACK] = settings.hapticFeedback
            prefs[Keys.KEEP_SCREEN_ON] = settings.keepScreenOn
        }
    }

    suspend fun saveGame(state: GameState) {
        if (state.isGameOver || state.moveHistory.isEmpty()) {
            clearSavedGame()
            return
        }
        val json = serializeState(state)
        context.fourDataStore.edit { prefs ->
            prefs[Keys.SAVED_GAME_JSON] = json
        }
    }

    suspend fun loadSavedGame(): GameState? {
        val raw = context.fourDataStore.data.first()[Keys.SAVED_GAME_JSON] ?: return null
        if (raw.isBlank()) return null
        return runCatching { deserializeState(raw) }.getOrNull()
    }

    suspend fun clearSavedGame() {
        context.fourDataStore.edit { prefs ->
            prefs.remove(Keys.SAVED_GAME_JSON)
        }
    }

    suspend fun recordAiGameOutcome(difficulty: AiDifficulty, status: GameStatus) {
        context.fourDataStore.edit { prefs ->
            val played = (prefs[Keys.played(difficulty)] ?: 0) + 1
            var won = prefs[Keys.won(difficulty)] ?: 0
            var lost = prefs[Keys.lost(difficulty)] ?: 0
            var drawn = prefs[Keys.drawn(difficulty)] ?: 0
            var streak = prefs[Keys.streak(difficulty)] ?: 0
            var bestStreak = prefs[Keys.bestStreak(difficulty)] ?: 0

            when (status) {
                GameStatus.PLAYER_1_WON -> {
                    won++
                    streak++
                    bestStreak = maxOf(bestStreak, streak)
                }
                GameStatus.PLAYER_2_WON -> {
                    lost++
                    streak = 0
                }
                GameStatus.DRAW -> {
                    drawn++
                    streak = 0
                }
                GameStatus.IN_PROGRESS -> return@edit
            }

            prefs[Keys.played(difficulty)] = played
            prefs[Keys.won(difficulty)] = won
            prefs[Keys.lost(difficulty)] = lost
            prefs[Keys.drawn(difficulty)] = drawn
            prefs[Keys.streak(difficulty)] = streak
            prefs[Keys.bestStreak(difficulty)] = bestStreak
        }
    }

    suspend fun resetStats() {
        context.fourDataStore.edit { prefs ->
            for (d in AiDifficulty.entries) {
                prefs.remove(Keys.played(d))
                prefs.remove(Keys.won(d))
                prefs.remove(Keys.lost(d))
                prefs.remove(Keys.drawn(d))
                prefs.remove(Keys.streak(d))
                prefs.remove(Keys.bestStreak(d))
            }
        }
    }

    private fun serializeState(state: GameState): String {
        val root = JSONObject()
        root.put("mode", state.mode.name)
        root.put("aiDifficulty", state.aiDifficulty.name)
        root.put("currentPlayer", state.currentPlayer.name)
        root.put("elapsedSeconds", state.elapsedSeconds)
        root.put("hintsUsed", state.hintsUsed)

        val movesArr = JSONArray()
        for (m in state.moveHistory) {
            val obj = JSONObject()
            obj.put("row", m.row)
            obj.put("col", m.col)
            obj.put("player", m.player.name)
            movesArr.put(obj)
        }
        root.put("moves", movesArr)
        return root.toString()
    }

    private fun deserializeState(raw: String): GameState {
        val root = JSONObject(raw)
        val mode = GameMode.valueOf(root.getString("mode"))
        val aiDifficulty = AiDifficulty.valueOf(root.getString("aiDifficulty"))
        val currentPlayer = Player.valueOf(root.getString("currentPlayer"))
        val elapsedSeconds = root.optLong("elapsedSeconds", 0L)
        val hintsUsed = root.optInt("hintsUsed", 0)

        val movesArr = root.getJSONArray("moves")
        var board = ConnectFourBoard()
        val history = mutableListOf<MoveRecord>()
        for (i in 0 until movesArr.length()) {
            val obj = movesArr.getJSONObject(i)
            val col = obj.getInt("col")
            val player = Player.valueOf(obj.getString("player"))
            val dropped = board.dropDisc(col, player) ?: continue
            board = dropped.first
            history += MoveRecord(row = dropped.second.row, col = dropped.second.col, player = player)
        }

        val winInfo = WinDetector.detectWin(board)
        val status = WinDetector.evaluateStatus(board)

        return GameState(
            board = board,
            mode = mode,
            aiDifficulty = aiDifficulty,
            currentPlayer = currentPlayer,
            status = status,
            winningCells = winInfo?.cells.orEmpty(),
            moveHistory = history,
            hintColumn = null,
            hintsUsed = hintsUsed,
            elapsedSeconds = elapsedSeconds,
            isPaused = false
        )
    }
}
