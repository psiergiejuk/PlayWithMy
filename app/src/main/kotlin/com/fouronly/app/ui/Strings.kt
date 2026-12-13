package com.fouronly.app.ui

import com.fouronly.core.AiDifficulty
import com.fouronly.core.AppTheme
import com.fouronly.core.FirstPlayerPreference
import com.fouronly.core.GameMode
import com.fouronly.core.Language

data class AppStrings(
    val appTitle: String,
    val appSubtitle: String,
    val noAdsBadge: String,
    val continueGame: String,
    val newGame: String,
    val modeLabel: String,
    val aiDifficultyLabel: String,
    val stats: String,
    val settings: String,
    val back: String,
    val undo: String,
    val hint: String,
    val restart: String,
    val pause: String,
    val resume: String,
    val gamePausedTitle: String,
    val gamePausedBody: String,
    val yourTurn: String,
    val aiThinking: String,
    val player1Turn: String,
    val player2Turn: String,
    val youWonTitle: String,
    val aiWonTitle: String,
    val player1WonTitle: String,
    val player2WonTitle: String,
    val drawTitle: String,
    val rematch: String,
    val backHome: String,
    val timeLabel: String,
    val movesLabel: String,
    val hintsUsedLabel: String,
    val settingsTitle: String,
    val language: String,
    val theme: String,
    val firstPlayerLabel: String,
    val showTimer: String,
    val hapticFeedback: String,
    val keepScreenOn: String,
    val aboutTitle: String,
    val aboutVersionLabel: String,
    val aboutDescription: String,
    val aboutLicenseLabel: String,
    val aboutAuthorLabel: String,
    val statsTitle: String,
    val gamesPlayed: String,
    val gamesWon: String,
    val gamesLost: String,
    val gamesDrawn: String,
    val winRate: String,
    val currentStreak: String,
    val bestStreak: String,
    val resetStats: String,
    val modeName: (GameMode) -> String,
    val difficultyName: (AiDifficulty) -> String,
    val themeName: (AppTheme) -> String,
    val languageName: (Language) -> String,
    val firstPlayerName: (FirstPlayerPreference) -> String
)

fun stringsFor(language: Language): AppStrings = when (language) {
    Language.PL -> AppStrings(
        appTitle = "FourOnly",
        appSubtitle = "Czwórki (Connect Four) — zero reklam, 100% offline",
        noAdsBadge = "100% offline • Zero reklam",
        continueGame = "Kontynuuj grę",
        newGame = "Nowa gra",
        modeLabel = "Tryb gry",
        aiDifficultyLabel = "Poziom AI",
        stats = "Statystyki",
        settings = "Ustawienia",
        back = "Wstecz",
        undo = "Cofnij",
        hint = "Podpowiedź",
        restart = "Od nowa",
        pause = "Pauza",
        resume = "Wznów",
        gamePausedTitle = "Gra wstrzymana",
        gamePausedBody = "Plansza jest ukryta podczas pauzy.",
        yourTurn = "Twoja tura (Czerwony)",
        aiThinking = "AI myśli… (Żółty)",
        player1Turn = "Tura: Gracz 1 (Czerwony)",
        player2Turn = "Tura: Gracz 2 (Żółty)",
        youWonTitle = "Wygrałeś! Gratulacje!",
        aiWonTitle = "AI wygrało tę partię",
        player1WonTitle = "Wygrywa Gracz 1 (Czerwony)!",
        player2WonTitle = "Wygrywa Gracz 2 (Żółty)!",
        drawTitle = "Remis! Plansza pełna",
        rematch = "Rewanż",
        backHome = "Menu główne",
        timeLabel = "Czas",
        movesLabel = "Ruchy",
        hintsUsedLabel = "Podpowiedzi",
        settingsTitle = "Ustawienia",
        language = "Język interfejsu",
        theme = "Motyw kolorystyczny",
        firstPlayerLabel = "Kto zaczyna (vs AI)",
        showTimer = "Pokazuj timer",
        hapticFeedback = "Wibracje (haptyka)",
        keepScreenOn = "Nie wygaszaj ekranu podczas gry",
        aboutTitle = "O aplikacji",
        aboutVersionLabel = "Wersja",
        aboutDescription = "FourOnly to darmowa aplikacja do gry w Czwórki (Connect Four) — całkowicie bez reklam, bez śledzenia i bez dostępu do internetu. Oferuje 4 poziomy AI (Minimax + Alfa-Beta) oraz tryb 2 graczy na jednym ekranie.",
        aboutLicenseLabel = "Licencja: MIT",
        aboutAuthorLabel = "Autor: Paweł Siergiejuk",
        statsTitle = "Statystyki (vs AI)",
        gamesPlayed = "Rozegrane gry",
        gamesWon = "Wygrane",
        gamesLost = "Przegrane",
        gamesDrawn = "Remisy",
        winRate = "Skuteczność",
        currentStreak = "Obecna seria wygranych",
        bestStreak = "Najlepsza seria wygranych",
        resetStats = "Wyzeruj statystyki",
        modeName = {
            when (it) {
                GameMode.VS_AI -> "Gracz vs AI"
                GameMode.TWO_PLAYERS -> "2 Graczy"
            }
        },
        difficultyName = {
            when (it) {
                AiDifficulty.EASY -> "Łatwy"
                AiDifficulty.MEDIUM -> "Średni"
                AiDifficulty.HARD -> "Trudny"
                AiDifficulty.EXPERT -> "Ekspert"
            }
        },
        themeName = {
            when (it) {
                AppTheme.SYSTEM -> "Systemowy"
                AppTheme.LIGHT -> "Jasny"
                AppTheme.DARK -> "Ciemny"
                AppTheme.SEPIA -> "Sepia"
                AppTheme.AMOLED -> "AMOLED"
            }
        },
        languageName = {
            when (it) {
                Language.PL -> "Polski"
                Language.EN -> "English"
            }
        },
        firstPlayerName = {
            when (it) {
                FirstPlayerPreference.PLAYER -> "Gracz"
                FirstPlayerPreference.AI -> "AI"
                FirstPlayerPreference.RANDOM -> "Losowo"
            }
        }
    )

    Language.EN -> AppStrings(
        appTitle = "FourOnly",
        appSubtitle = "Connect Four — zero ads, 100% offline",
        noAdsBadge = "100% offline • Zero ads",
        continueGame = "Continue Game",
        newGame = "New Game",
        modeLabel = "Game Mode",
        aiDifficultyLabel = "AI Difficulty",
        stats = "Statistics",
        settings = "Settings",
        back = "Back",
        undo = "Undo",
        hint = "Hint",
        restart = "Restart",
        pause = "Pause",
        resume = "Resume",
        gamePausedTitle = "Game Paused",
        gamePausedBody = "The board is hidden while paused.",
        yourTurn = "Your turn (Red)",
        aiThinking = "AI thinking… (Yellow)",
        player1Turn = "Turn: Player 1 (Red)",
        player2Turn = "Turn: Player 2 (Yellow)",
        youWonTitle = "You won! Great job!",
        aiWonTitle = "AI won this round",
        player1WonTitle = "Player 1 (Red) wins!",
        player2WonTitle = "Player 2 (Yellow) wins!",
        drawTitle = "It's a draw!",
        rematch = "Rematch",
        backHome = "Main Menu",
        timeLabel = "Time",
        movesLabel = "Moves",
        hintsUsedLabel = "Hints",
        settingsTitle = "Settings",
        language = "Interface language",
        theme = "Color theme",
        firstPlayerLabel = "Who starts (vs AI)",
        showTimer = "Show timer",
        hapticFeedback = "Haptic feedback",
        keepScreenOn = "Keep screen on while playing",
        aboutTitle = "About",
        aboutVersionLabel = "Version",
        aboutDescription = "FourOnly is a free Connect Four app — completely ad-free, zero tracking, and 100% offline. Features 4 AI levels (Minimax + Alpha-Beta) and local 2-player mode.",
        aboutLicenseLabel = "License: MIT",
        aboutAuthorLabel = "Author: Paweł Siergiejuk",
        statsTitle = "Statistics (vs AI)",
        gamesPlayed = "Games played",
        gamesWon = "Wins",
        gamesLost = "Losses",
        gamesDrawn = "Draws",
        winRate = "Win rate",
        currentStreak = "Current win streak",
        bestStreak = "Best win streak",
        resetStats = "Reset statistics",
        modeName = {
            when (it) {
                GameMode.VS_AI -> "Player vs AI"
                GameMode.TWO_PLAYERS -> "2 Players"
            }
        },
        difficultyName = {
            when (it) {
                AiDifficulty.EASY -> "Easy"
                AiDifficulty.MEDIUM -> "Medium"
                AiDifficulty.HARD -> "Hard"
                AiDifficulty.EXPERT -> "Expert"
            }
        },
        themeName = {
            when (it) {
                AppTheme.SYSTEM -> "System"
                AppTheme.LIGHT -> "Light"
                AppTheme.DARK -> "Dark"
                AppTheme.SEPIA -> "Sepia"
                AppTheme.AMOLED -> "AMOLED"
            }
        },
        languageName = {
            when (it) {
                Language.PL -> "Polski"
                Language.EN -> "English"
            }
        },
        firstPlayerName = {
            when (it) {
                FirstPlayerPreference.PLAYER -> "Player"
                FirstPlayerPreference.AI -> "AI"
                FirstPlayerPreference.RANDOM -> "Random"
            }
        }
    )
}
