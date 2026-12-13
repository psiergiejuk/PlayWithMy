package com.checkersonly.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.checkersonly.core.AiDifficulty
import com.checkersonly.core.AppTheme
import com.checkersonly.core.CheckersBoard
import com.checkersonly.core.GameMode
import com.checkersonly.core.GameSettings
import com.checkersonly.core.GameState
import com.checkersonly.core.GameStatus
import com.checkersonly.core.Language
import com.checkersonly.core.MoveGenerator
import com.checkersonly.core.Piece
import com.checkersonly.core.Player
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.checkersDataStore by preferencesDataStore(name = "checkersonly_prefs")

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

class CheckersRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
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

    val settingsFlow: Flow<GameSettings> = context.checkersDataStore.data.map { prefs ->
        GameSettings(
            language = prefs[Keys.LANGUAGE]?.let { runCatching { Language.valueOf(it) }.getOrNull() }
                ?: Language.PL,
            theme = prefs[Keys.THEME]?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() }
                ?: AppTheme.SYSTEM,
            showTimer = prefs[Keys.SHOW_TIMER] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false
        )
    }

    val statsFlow: Flow<Map<AiDifficulty, AiStats>> = context.checkersDataStore.data.map { prefs ->
        AiDifficulty.entries.associateWith { d -> readStats(prefs, d) }
    }

    val hasSavedGameFlow: Flow<Boolean> = context.checkersDataStore.data.map { prefs ->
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
        context.checkersDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = settings.language.name
            prefs[Keys.THEME] = settings.theme.name
            prefs[Keys.SHOW_TIMER] = settings.showTimer
            prefs[Keys.HAPTIC_FEEDBACK] = settings.hapticFeedback
            prefs[Keys.KEEP_SCREEN_ON] = settings.keepScreenOn
        }
    }

    suspend fun saveGame(state: GameState) {
        if (state.isGameOver || state.history.isEmpty()) {
            clearSavedGame()
            return
        }
        val json = serializeState(state)
        context.checkersDataStore.edit { prefs ->
            prefs[Keys.SAVED_GAME_JSON] = json
        }
    }

    suspend fun loadSavedGame(): GameState? {
        val raw = context.checkersDataStore.data.first()[Keys.SAVED_GAME_JSON] ?: return null
        if (raw.isBlank()) return null
        return runCatching { deserializeState(raw) }.getOrNull()
    }

    suspend fun clearSavedGame() {
        context.checkersDataStore.edit { prefs ->
            prefs.remove(Keys.SAVED_GAME_JSON)
        }
    }

    suspend fun recordAiGameOutcome(difficulty: AiDifficulty, status: GameStatus) {
        context.checkersDataStore.edit { prefs ->
            val played = (prefs[Keys.played(difficulty)] ?: 0) + 1
            var won = prefs[Keys.won(difficulty)] ?: 0
            var lost = prefs[Keys.lost(difficulty)] ?: 0
            var drawn = prefs[Keys.drawn(difficulty)] ?: 0
            var streak = prefs[Keys.streak(difficulty)] ?: 0
            var bestStreak = prefs[Keys.bestStreak(difficulty)] ?: 0

            when (status) {
                GameStatus.WHITE_WON -> {
                    won++
                    streak++
                    bestStreak = maxOf(bestStreak, streak)
                }
                GameStatus.BLACK_WON -> {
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
        context.checkersDataStore.edit { prefs ->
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
        root.put("halfMoves", state.halfMovesWithoutCapture)

        val rowsArr = JSONArray()
        for (r in 0 until CheckersBoard.SIZE) {
            val rowStr = buildString(CheckersBoard.SIZE) {
                for (c in 0 until CheckersBoard.SIZE) {
                    val p = state.board.cells[r][c]
                    append(
                        when {
                            p == null -> '.'
                            p.owner == Player.WHITE && !p.isKing -> 'w'
                            p.owner == Player.WHITE && p.isKing -> 'W'
                            p.owner == Player.BLACK && !p.isKing -> 'b'
                            else -> 'B'
                        }
                    )
                }
            }
            rowsArr.put(rowStr)
        }
        root.put("board", rowsArr)
        return root.toString()
    }

    private fun deserializeState(raw: String): GameState {
        val root = JSONObject(raw)
        val mode = GameMode.valueOf(root.getString("mode"))
        val aiDifficulty = AiDifficulty.valueOf(root.getString("aiDifficulty"))
        val currentPlayer = Player.valueOf(root.getString("currentPlayer"))
        val elapsedSeconds = root.optLong("elapsedSeconds", 0L)
        val hintsUsed = root.optInt("hintsUsed", 0)
        val halfMoves = root.optInt("halfMoves", 0)

        val rowsArr = root.getJSONArray("board")
        val cells = List(CheckersBoard.SIZE) { r ->
            val rowStr = rowsArr.getString(r)
            List(CheckersBoard.SIZE) { c ->
                when (rowStr[c]) {
                    'w' -> Piece(Player.WHITE, isKing = false)
                    'W' -> Piece(Player.WHITE, isKing = true)
                    'b' -> Piece(Player.BLACK, isKing = false)
                    'B' -> Piece(Player.BLACK, isKing = true)
                    else -> null
                }
            }
        }
        val board = CheckersBoard(cells)
        val legal = MoveGenerator.generateMoves(board, currentPlayer)

        return GameState(
            board = board,
            mode = mode,
            aiDifficulty = aiDifficulty,
            currentPlayer = currentPlayer,
            status = if (legal.isEmpty()) {
                if (currentPlayer == Player.WHITE) GameStatus.BLACK_WON else GameStatus.WHITE_WON
            } else {
                GameStatus.IN_PROGRESS
            },
            legalMoves = legal,
            halfMovesWithoutCapture = halfMoves,
            hintsUsed = hintsUsed,
            elapsedSeconds = elapsedSeconds,
            isPaused = false
        )
    }
}
