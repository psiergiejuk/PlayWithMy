package com.wordsonly.app.ui

import com.wordsonly.core.AppTheme
import com.wordsonly.core.Difficulty
import com.wordsonly.core.Direction
import com.wordsonly.core.HintLevel
import com.wordsonly.core.Language
import com.wordsonly.core.WordCategory
import com.wordsonly.core.WordHint

data class AppStrings(
    val appTitle: String,
    val appSubtitle: String,
    val continueGame: String,
    val newGame: String,
    val difficultyLabel: String,
    val categoryLabel: String,
    val puzzleLanguageLabel: String,
    val stats: String,
    val settings: String,
    val back: String,
    val hint: String,
    val pause: String,
    val resume: String,
    val restart: String,
    val gamePausedTitle: String,
    val gamePausedBody: String,
    val victoryTitle: String,
    val victoryBody: String,
    val playAgain: String,
    val backHome: String,
    val timeLabel: String,
    val hintsUsedLabel: String,
    val wordsFoundLabel: String,
    val settingsTitle: String,
    val uiLanguage: String,
    val puzzleLanguage: String,
    val theme: String,
    val showTimer: String,
    val colorfulHighlights: String,
    val hapticFeedback: String,
    val keepScreenOn: String,
    val statsTitle: String,
    val gamesStarted: String,
    val gamesWon: String,
    val winRate: String,
    val bestTime: String,
    val avgTime: String,
    val totalWordsFound: String,
    val currentStreak: String,
    val bestStreak: String,
    val resetStats: String,
    val noAdsBadge: String,
    val aboutTitle: String,
    val aboutVersionLabel: String,
    val aboutDescription: String,
    val aboutLicenseLabel: String,
    val aboutAuthorLabel: String,
    val difficultyName: (Difficulty) -> String,
    val difficultyMeta: (Difficulty) -> String,
    val categoryName: (WordCategory) -> String,
    val themeName: (AppTheme) -> String,
    val languageName: (Language) -> String,
    val hintMessage: (WordHint) -> String
)

private fun directionArrow(direction: Direction): String = when (direction) {
    Direction.N -> "↑"
    Direction.NE -> "↗"
    Direction.E -> "→"
    Direction.SE -> "↘"
    Direction.S -> "↓"
    Direction.SW -> "↙"
    Direction.W -> "←"
    Direction.NW -> "↖"
}

fun stringsFor(language: Language): AppStrings = when (language) {
    Language.PL -> AppStrings(
        appTitle = "WordsOnly",
        appSubtitle = "Wykreślanki słowne — zero reklam, 100% offline",
        continueGame = "Kontynuuj grę",
        newGame = "Nowa gra",
        difficultyLabel = "Poziom trudności",
        categoryLabel = "Kategoria",
        puzzleLanguageLabel = "Język słówek",
        stats = "Statystyki",
        settings = "Ustawienia",
        back = "Wstecz",
        hint = "Podpowiedź",
        pause = "Pauza",
        resume = "Wznów",
        restart = "Od nowa",
        gamePausedTitle = "Gra wstrzymana",
        gamePausedBody = "Plansza jest ukryta podczas pauzy.",
        victoryTitle = "Brawo! Plansza ukończona!",
        victoryBody = "Wszystkie słowa zostały odnalezione.",
        playAgain = "Kolejna plansza",
        backHome = "Menu główne",
        timeLabel = "Czas",
        hintsUsedLabel = "Podpowiedzi",
        wordsFoundLabel = "Słowa",
        settingsTitle = "Ustawienia",
        uiLanguage = "Język interfejsu",
        puzzleLanguage = "Domyślny język słówek",
        theme = "Motyw kolorystyczny",
        showTimer = "Pokazuj timer",
        colorfulHighlights = "Kolorowe zakreślenia słów",
        hapticFeedback = "Wibracje (haptyka)",
        keepScreenOn = "Nie wygaszaj ekranu podczas gry",
        statsTitle = "Statystyki",
        gamesStarted = "Rozpoczęte gry",
        gamesWon = "Ukończone gry",
        winRate = "Skuteczność",
        bestTime = "Najlepszy czas",
        avgTime = "Średni czas",
        totalWordsFound = "Znalezione słowa",
        currentStreak = "Obecna seria",
        bestStreak = "Najlepsza seria",
        resetStats = "Wyzeruj statystyki",
        noAdsBadge = "100% offline • Zero reklam",
        aboutTitle = "O aplikacji",
        aboutVersionLabel = "Wersja",
        aboutDescription = "WordsOnly to darmowa aplikacja z wykreślankami słownymi — całkowicie bez reklam, bez śledzenia i bez dostępu do internetu. Plansze są generowane dynamicznie w locie w języku polskim i angielskim.",
        aboutLicenseLabel = "Licencja: MIT",
        aboutAuthorLabel = "Autor: Paweł Siergiejuk",
        difficultyName = {
            when (it) {
                Difficulty.EASY -> "Łatwy"
                Difficulty.MEDIUM -> "Średni"
                Difficulty.HARD -> "Trudny"
                Difficulty.EXPERT -> "Ekspert"
            }
        },
        difficultyMeta = { "${it.gridSize}×${it.gridSize} • ${it.wordCount} słów" },
        categoryName = {
            when (it) {
                WordCategory.RANDOM -> "Losowe (Miks)"
                WordCategory.ANIMALS -> "Zwierzęta"
                WordCategory.FOOD -> "Jedzenie"
                WordCategory.NATURE -> "Przyroda"
                WordCategory.GEOGRAPHY -> "Geografia"
                WordCategory.SCIENCE -> "Nauka i technika"
                WordCategory.SPORTS -> "Sport"
                WordCategory.HOME -> "Dom"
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
        hintMessage = { hint ->
            when (hint.level) {
                HintLevel.FIRST_LETTER ->
                    "Pierwsza litera słowa „${hint.word}” została podświetlona."
                HintLevel.FIRST_AND_DIRECTION ->
                    "Słowo „${hint.word}” idzie w kierunku ${hint.direction?.let(::directionArrow) ?: ""}."
                HintLevel.REVEAL_WORD ->
                    "Odsłonięto całe słowo „${hint.word}”."
            }
        }
    )

    Language.EN -> AppStrings(
        appTitle = "WordsOnly",
        appSubtitle = "Word Search puzzles — zero ads, 100% offline",
        continueGame = "Continue Game",
        newGame = "New Game",
        difficultyLabel = "Difficulty",
        categoryLabel = "Category",
        puzzleLanguageLabel = "Puzzle Language",
        stats = "Statistics",
        settings = "Settings",
        back = "Back",
        hint = "Hint",
        pause = "Pause",
        resume = "Resume",
        restart = "Restart",
        gamePausedTitle = "Game Paused",
        gamePausedBody = "The board is hidden while paused.",
        victoryTitle = "Well done! Puzzle complete!",
        victoryBody = "You found all hidden words.",
        playAgain = "Next Puzzle",
        backHome = "Main Menu",
        timeLabel = "Time",
        hintsUsedLabel = "Hints",
        wordsFoundLabel = "Words",
        settingsTitle = "Settings",
        uiLanguage = "Interface language",
        puzzleLanguage = "Default puzzle language",
        theme = "Color theme",
        showTimer = "Show timer",
        colorfulHighlights = "Colorful word highlights",
        hapticFeedback = "Haptic feedback",
        keepScreenOn = "Keep screen on while playing",
        statsTitle = "Statistics",
        gamesStarted = "Games started",
        gamesWon = "Games won",
        winRate = "Win rate",
        bestTime = "Best time",
        avgTime = "Average time",
        totalWordsFound = "Words found",
        currentStreak = "Current streak",
        bestStreak = "Best streak",
        resetStats = "Reset statistics",
        noAdsBadge = "100% offline • Zero ads",
        aboutTitle = "About",
        aboutVersionLabel = "Version",
        aboutDescription = "WordsOnly is a free word search puzzle app — completely ad-free, zero tracking, and 100% offline. Puzzles are generated dynamically on the fly in Polish and English.",
        aboutLicenseLabel = "License: MIT",
        aboutAuthorLabel = "Author: Paweł Siergiejuk",
        difficultyName = {
            when (it) {
                Difficulty.EASY -> "Easy"
                Difficulty.MEDIUM -> "Medium"
                Difficulty.HARD -> "Hard"
                Difficulty.EXPERT -> "Expert"
            }
        },
        difficultyMeta = { "${it.gridSize}×${it.gridSize} • ${it.wordCount} words" },
        categoryName = {
            when (it) {
                WordCategory.RANDOM -> "Random Mix"
                WordCategory.ANIMALS -> "Animals"
                WordCategory.FOOD -> "Food"
                WordCategory.NATURE -> "Nature"
                WordCategory.GEOGRAPHY -> "Geography"
                WordCategory.SCIENCE -> "Science & Tech"
                WordCategory.SPORTS -> "Sports"
                WordCategory.HOME -> "Home"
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
        hintMessage = { hint ->
            when (hint.level) {
                HintLevel.FIRST_LETTER ->
                    "First letter of \"${hint.word}\" is highlighted."
                HintLevel.FIRST_AND_DIRECTION ->
                    "\"${hint.word}\" runs in direction ${hint.direction?.let(::directionArrow) ?: ""}."
                HintLevel.REVEAL_WORD ->
                    "Full path of \"${hint.word}\" is revealed."
            }
        }
    )
}
