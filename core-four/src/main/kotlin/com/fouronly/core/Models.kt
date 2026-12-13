package com.fouronly.core

enum class Player {
    PLAYER_1,
    PLAYER_2;

    fun opponent(): Player = if (this == PLAYER_1) PLAYER_2 else PLAYER_1
}

enum class GameMode {
    VS_AI,
    TWO_PLAYERS
}

enum class AiDifficulty(val searchDepth: Int) {
    EASY(1),
    MEDIUM(2),
    HARD(4),
    EXPERT(6)
}

enum class FirstPlayerPreference {
    PLAYER,
    AI,
    RANDOM
}

enum class Language {
    PL,
    EN
}

enum class AppTheme {
    SYSTEM,
    LIGHT,
    DARK,
    SEPIA,
    AMOLED
}

enum class GameStatus {
    IN_PROGRESS,
    PLAYER_1_WON,
    PLAYER_2_WON,
    DRAW
}

data class BoardPos(val row: Int, val col: Int)

data class MoveRecord(
    val row: Int,
    val col: Int,
    val player: Player
)

data class WinInfo(
    val winner: Player,
    val cells: List<BoardPos>
)

data class GameSettings(
    val language: Language = Language.PL,
    val theme: AppTheme = AppTheme.SYSTEM,
    val firstPlayer: FirstPlayerPreference = FirstPlayerPreference.PLAYER,
    val showTimer: Boolean = true,
    val hapticFeedback: Boolean = true,
    val keepScreenOn: Boolean = false
)

data class GameState(
    val board: ConnectFourBoard,
    val mode: GameMode,
    val aiDifficulty: AiDifficulty = AiDifficulty.MEDIUM,
    val currentPlayer: Player = Player.PLAYER_1,
    val status: GameStatus = GameStatus.IN_PROGRESS,
    val winningCells: List<BoardPos> = emptyList(),
    val moveHistory: List<MoveRecord> = emptyList(),
    val hintColumn: Int? = null,
    val hintsUsed: Int = 0,
    val elapsedSeconds: Long = 0L,
    val isPaused: Boolean = false
) {
    val isGameOver: Boolean
        get() = status != GameStatus.IN_PROGRESS

    val lastMove: MoveRecord?
        get() = moveHistory.lastOrNull()
}
