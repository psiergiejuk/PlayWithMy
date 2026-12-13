package com.checkersonly.app.ui

import com.checkersonly.core.AiDifficulty
import com.checkersonly.core.AppTheme
import com.checkersonly.core.GameMode
import com.checkersonly.core.Language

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
    val whiteTurn: String,
    val blackTurn: String,
    val mandatoryCaptureBanner: String,
    val whitePiecesLabel: String,
    val blackPiecesLabel: String,
    val youWonTitle: String,
    val aiWonTitle: String,
    val whiteWonTitle: String,
    val blackWonTitle: String,
    val drawTitle: String,
    val rematch: String,
    val backHome: String,
    val timeLabel: String,
    val movesLabel: String,
    val hintsUsedLabel: String,
    val settingsTitle: String,
    val language: String,
    val theme: String,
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
    val languageName: (Language) -> String
)

fun stringsFor(language: Language): AppStrings = when (language) {
    Language.PL -> AppStrings(
        appTitle = "CheckersOnly",
        appSubtitle = "Warcaby 8×8 — zero reklam, 100% offline",
        noAdsBadge = "100% offline • Zero reklam • Telefony, foldy i tablety",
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
        yourTurn = "Twoja tura (Białe)",
        aiThinking = "AI myśli… (Czarne)",
        whiteTurn = "Tura: Białe",
        blackTurn = "Tura: Czarne",
        mandatoryCaptureBanner = "Przymus bicia!",
        whitePiecesLabel = "Białe",
        blackPiecesLabel = "Czarne",
        youWonTitle = "Wygrałeś! Gratulacje!",
        aiWonTitle = "AI wygrało tę partię",
        whiteWonTitle = "Wygrywają Białe!",
        blackWonTitle = "Wygrywają Czarne!",
        drawTitle = "Remis!",
        rematch = "Rewanż",
        backHome = "Menu główne",
        timeLabel = "Czas",
        movesLabel = "Ruchy",
        hintsUsedLabel = "Podpowiedzi",
        settingsTitle = "Ustawienia",
        language = "Język interfejsu",
        theme = "Motyw kolorystyczny",
        showTimer = "Pokazuj timer",
        hapticFeedback = "Wibracje (haptyka)",
        keepScreenOn = "Nie wygaszaj ekranu podczas gry",
        aboutTitle = "O aplikacji",
        aboutVersionLabel = "Wersja",
        aboutDescription = "CheckersOnly to darmowe warcaby 8×8 (przymus bicia, wielokrotne skoki, latające damki) — całkowicie bez reklam, bez śledzenia i 100% offline. Dopasowane do telefonów, składanych ekranów (fold) i tabletów.",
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
        }
    )

    Language.EN -> AppStrings(
        appTitle = "CheckersOnly",
        appSubtitle = "8×8 Checkers — zero ads, 100% offline",
        noAdsBadge = "100% offline • Zero ads • Phones, foldables & tablets",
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
        yourTurn = "Your turn (White)",
        aiThinking = "AI thinking… (Black)",
        whiteTurn = "Turn: White",
        blackTurn = "Turn: Black",
        mandatoryCaptureBanner = "Capture required!",
        whitePiecesLabel = "White",
        blackPiecesLabel = "Black",
        youWonTitle = "You won! Great job!",
        aiWonTitle = "AI won this game",
        whiteWonTitle = "White wins!",
        blackWonTitle = "Black wins!",
        drawTitle = "It's a draw!",
        rematch = "Rematch",
        backHome = "Main Menu",
        timeLabel = "Time",
        movesLabel = "Moves",
        hintsUsedLabel = "Hints",
        settingsTitle = "Settings",
        language = "Interface language",
        theme = "Color theme",
        showTimer = "Show timer",
        hapticFeedback = "Haptic feedback",
        keepScreenOn = "Keep screen on while playing",
        aboutTitle = "About",
        aboutVersionLabel = "Version",
        aboutDescription = "CheckersOnly is a free 8×8 Checkers app (mandatory captures, multi-jumps, flying kings) — completely ad-free, zero tracking, and 100% offline. Adaptive UI for phones, foldables, and tablets.",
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
        }
    )
}
