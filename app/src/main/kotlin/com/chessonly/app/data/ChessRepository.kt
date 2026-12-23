package com.chessonly.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.chessonly.core.AiDifficulty
import com.chessonly.core.AppTheme
import com.chessonly.core.ChessBoard
import com.chessonly.core.GameMode
import com.chessonly.core.GameSettings
import com.chessonly.core.GameState
import com.chessonly.core.GameStatus
import com.chessonly.core.Language
import com.chessonly.core.MoveGenerator
import com.chessonly.core.PieceColor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.chessDataStore by preferencesDataStore(name = "chessonly_prefs")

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

class ChessRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
        val SHOW_TIMER = booleanPreferencesKey("show_timer")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SHOW_COORDINATES = booleanPreferencesKey("show_coordinates")
        val FLIP_IN_TWO_PLAYER = booleanPreferencesKey("flip_in_two_player")
        val SAVED_GAME_JSON = stringPreferencesKey("saved_game_json")

        fun played(d: AiDifficulty) = intPreferencesKey("stats_${d.name}_played")
        fun won(d: AiDifficulty) = intPreferencesKey("stats_${d.name}_won")
        fun lost(d: AiDifficulty) = intPreferencesKey("stats_${d.name}_lost")
        fun drawn(d: AiDifficulty) = intPreferencesKey("stats_${d.name}_drawn")
        fun streak(d: AiDifficulty) = intPreferencesKey("stats_${d.name}_streak")
        fun bestStreak(d: AiDifficulty) = intPreferencesKey("stats_${d.name}_best_streak")
    }

    val settingsFlow: Flow<GameSettings> = context.chessDataStore.data.map { prefs ->
        GameSettings(
            language = prefs[Keys.LANGUAGE]?.let { runCatching { Language.valueOf(it) }.getOrNull() }
                ?: Language.PL,
            theme = prefs[Keys.THEME]?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() }
                ?: AppTheme.SYSTEM,
            showTimer = prefs[Keys.SHOW_TIMER] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
            showCoordinates = prefs[Keys.SHOW_COORDINATES] ?: true,
            flipBoardInTwoPlayer = prefs[Keys.FLIP_IN_TWO_PLAYER] ?: false
        )
    }

    val statsFlow: Flow<Map<AiDifficulty, AiStats>> = context.chessDataStore.data.map { prefs ->
        AiDifficulty.entries.associateWith { d -> readStats(prefs, d) }
    }

    val hasSavedGameFlow: Flow<Boolean> = context.chessDataStore.data.map { prefs ->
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
        context.chessDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = settings.language.name
            prefs[Keys.THEME] = settings.theme.name
            prefs[Keys.SHOW_TIMER] = settings.showTimer
            prefs[Keys.HAPTIC_FEEDBACK] = settings.hapticFeedback
            prefs[Keys.KEEP_SCREEN_ON] = settings.keepScreenOn
            prefs[Keys.SHOW_COORDINATES] = settings.showCoordinates
            prefs[Keys.FLIP_IN_TWO_PLAYER] = settings.flipBoardInTwoPlayer
        }
    }

    suspend fun saveGame(state: GameState) {
        if (state.isGameOver || (state.history.isEmpty() && state.board.toFen() == ChessBoard.INITIAL_FEN)) {
            clearSavedGame()
            return
        }
        val json = serializeState(state)
        context.chessDataStore.edit { prefs ->
            prefs[Keys.SAVED_GAME_JSON] = json
        }
    }

    suspend fun loadSavedGame(): GameState? {
        val raw = context.chessDataStore.data.first()[Keys.SAVED_GAME_JSON] ?: return null
        if (raw.isBlank()) return null
        return runCatching { deserializeState(raw) }.getOrNull()
    }

    suspend fun clearSavedGame() {
        context.chessDataStore.edit { prefs ->
            prefs.remove(Keys.SAVED_GAME_JSON)
        }
    }

    suspend fun recordAiGameOutcome(
        difficulty: AiDifficulty,
        humanColor: PieceColor,
        status: GameStatus
    ) {
        context.chessDataStore.edit { prefs ->
            val played = (prefs[Keys.played(difficulty)] ?: 0) + 1
            var won = prefs[Keys.won(difficulty)] ?: 0
            var lost = prefs[Keys.lost(difficulty)] ?: 0
            var drawn = prefs[Keys.drawn(difficulty)] ?: 0
            var streak = prefs[Keys.streak(difficulty)] ?: 0
            var bestStreak = prefs[Keys.bestStreak(difficulty)] ?: 0

            val humanWon = (status == GameStatus.WHITE_WON && humanColor == PieceColor.WHITE) ||
                (status == GameStatus.BLACK_WON && humanColor == PieceColor.BLACK)

            when {
                humanWon -> {
                    won++
                    streak++
                    bestStreak = maxOf(bestStreak, streak)
                }
                status.isDraw -> {
                    drawn++
                    streak = 0
                }
                status == GameStatus.IN_PROGRESS -> return@edit
                else -> {
                    lost++
                    streak = 0
                }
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
        context.chessDataStore.edit { prefs ->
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
        root.put("humanColor", state.humanColor.name)
        root.put("elapsedSeconds", state.elapsedSeconds)
        root.put("hintsUsed", state.hintsUsed)
        root.put("fen", state.board.toFen())
        return root.toString()
    }

    private fun deserializeState(raw: String): GameState {
        val root = JSONObject(raw)
        val mode = GameMode.valueOf(root.getString("mode"))
        val aiDifficulty = AiDifficulty.valueOf(root.getString("aiDifficulty"))
        val humanColor = root.optString("humanColor", PieceColor.WHITE.name)
            .let { runCatching { PieceColor.valueOf(it) }.getOrNull() ?: PieceColor.WHITE }
        val elapsedSeconds = root.optLong("elapsedSeconds", 0L)
        val hintsUsed = root.optInt("hintsUsed", 0)
        val board = ChessBoard.fromFen(root.getString("fen"))
        val legal = MoveGenerator.generateLegalMoves(board, board.turn)
        val inCheck = MoveGenerator.isInCheck(board, board.turn)

        val status = when {
            legal.isEmpty() -> if (inCheck) {
                if (board.turn == PieceColor.WHITE) GameStatus.BLACK_WON else GameStatus.WHITE_WON
            } else {
                GameStatus.DRAW_STALEMATE
            }
            board.halfMoveClock >= 100 -> GameStatus.DRAW_FIFTY_MOVE
            board.isInsufficientMaterial() -> GameStatus.DRAW_INSUFFICIENT
            else -> GameStatus.IN_PROGRESS
        }

        return GameState(
            board = board,
            mode = mode,
            aiDifficulty = aiDifficulty,
            humanColor = humanColor,
            status = status,
            legalMoves = if (status == GameStatus.IN_PROGRESS) legal else emptyList(),
            isInCheck = inCheck,
            hintsUsed = hintsUsed,
            elapsedSeconds = elapsedSeconds,
            isPaused = false
        )
    }
}
