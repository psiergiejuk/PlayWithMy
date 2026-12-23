package com.chessonly.app.ui

import com.chessonly.core.AiDifficulty
import com.chessonly.core.AppTheme
import com.chessonly.core.GameMode
import com.chessonly.core.HintReason
import com.chessonly.core.HintSuggestion
import com.chessonly.core.Language
import com.chessonly.core.PieceColor
import com.chessonly.core.PieceType

data class AppStrings(
    val appTitle: String,
    val appSubtitle: String,
    val noAdsBadge: String,
    val continueGame: String,
    val newGame: String,
    val modeLabel: String,
    val sideLabel: String,
    val aiDifficultyLabel: String,
    val stats: String,
    val settings: String,
    val back: String,
    val undo: String,
    val hint: String,
    val hintTitlePrefix: String,
    val restart: String,
    val pause: String,
    val resume: String,
    val cancel: String,
    val gamePausedTitle: String,
    val gamePausedBody: String,
    val yourTurn: String,
    val aiThinking: String,
    val whiteTurn: String,
    val blackTurn: String,
    val checkBanner: String,
    val whiteLabel: String,
    val blackLabel: String,
    val youWonTitle: String,
    val aiWonTitle: String,
    val whiteWonTitle: String,
    val blackWonTitle: String,
    val drawStalemateTitle: String,
    val drawFiftyMoveTitle: String,
    val drawInsufficientTitle: String,
    val drawRepetitionTitle: String,
    val promotionTitle: String,
    val recentMovesLabel: String,
    val rematch: String,
    val backHome: String,
    val timeLabel: String,
    val movesLabel: String,
    val hintsUsedLabel: String,
    val settingsTitle: String,
    val language: String,
    val theme: String,
    val showTimer: String,
    val showCoordinates: String,
    val flipBoardInTwoPlayer: String,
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
    val sideName: (PieceColor) -> String,
    val pieceName: (PieceType) -> String,
    val hintText: (HintSuggestion) -> String,
    val difficultyName: (AiDifficulty) -> String,
    val themeName: (AppTheme) -> String,
    val languageName: (Language) -> String
)

fun stringsFor(language: Language): AppStrings = when (language) {
    Language.PL -> AppStrings(
        appTitle = "ChessOnly",
        appSubtitle = "Szachy 8×8 — roszada, bicie w przelocie, AI i podpowiedzi",
        noAdsBadge = "100% offline • Zero reklam • Telefony, foldy i tablety",
        continueGame = "Kontynuuj grę",
        newGame = "Nowa gra",
        modeLabel = "Tryb gry",
        sideLabel = "Twój kolor",
        aiDifficultyLabel = "Poziom AI",
        stats = "Statystyki",
        settings = "Ustawienia",
        back = "Wstecz",
        undo = "Cofnij",
        hint = "Podpowiedź",
        hintTitlePrefix = "Podpowiedź",
        restart = "Od nowa",
        pause = "Pauza",
        resume = "Wznów",
        cancel = "Anuluj",
        gamePausedTitle = "Gra wstrzymana",
        gamePausedBody = "Szachownica jest ukryta podczas pauzy.",
        yourTurn = "Twoja tura",
        aiThinking = "AI myśli…",
        whiteTurn = "Tura: Białe",
        blackTurn = "Tura: Czarne",
        checkBanner = "Szach!",
        whiteLabel = "Białe",
        blackLabel = "Czarne",
        youWonTitle = "Szach-mat! Wygrałeś!",
        aiWonTitle = "Szach-mat — wygrało AI",
        whiteWonTitle = "Szach-mat! Wygrywają Białe!",
        blackWonTitle = "Szach-mat! Wygrywają Czarne!",
        drawStalemateTitle = "Remis — pat!",
        drawFiftyMoveTitle = "Remis — zasada 50 ruchów",
        drawInsufficientTitle = "Remis — za mało materiału",
        drawRepetitionTitle = "Remis — trzykrotne powtórzenie",
        promotionTitle = "Promocja pionka",
        recentMovesLabel = "Ostatnie ruchy",
        rematch = "Rewanż",
        backHome = "Menu główne",
        timeLabel = "Czas",
        movesLabel = "Półruchy",
        hintsUsedLabel = "Podpowiedzi",
        settingsTitle = "Ustawienia",
        language = "Język interfejsu",
        theme = "Motyw kolorystyczny",
        showTimer = "Pokazuj timer",
        showCoordinates = "Pokazuj współrzędne (a–h, 1–8)",
        flipBoardInTwoPlayer = "Obracaj szachownicę (2 graczy)",
        hapticFeedback = "Wibracje (haptyka)",
        keepScreenOn = "Nie wygaszaj ekranu podczas gry",
        aboutTitle = "O aplikacji",
        aboutVersionLabel = "Wersja",
        aboutDescription = "ChessOnly to pełne szachy 8×8 (roszada, bicie w przelocie, promocja, mat/pat, zasada 50 ruchów, 3-krotne powtórzenie) z silnikiem Negamax + Alpha-Beta + Quiescence i taktycznymi podpowiedziami — 100% offline i bez reklam.",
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
        sideName = {
            when (it) {
                PieceColor.WHITE -> "Białe"
                PieceColor.BLACK -> "Czarne"
            }
        },
        pieceName = {
            when (it) {
                PieceType.PAWN -> "Pionek"
                PieceType.KNIGHT -> "Skoczek"
                PieceType.BISHOP -> "Goniec"
                PieceType.ROOK -> "Wieża"
                PieceType.QUEEN -> "Hetman"
                PieceType.KING -> "Król"
            }
        },
        hintText = { hint ->
            val reasonDesc = when (hint.reason) {
                HintReason.CHECKMATE -> "Mat w 1 ruchu!"
                HintReason.PROMOTION -> "Promocja pionka"
                HintReason.WIN_MATERIAL -> {
                    val cap = hint.capturedType
                    if (cap != null) {
                        val name = when (cap) {
                            PieceType.PAWN -> "pionek"
                            PieceType.KNIGHT -> "skoczek"
                            PieceType.BISHOP -> "goniec"
                            PieceType.ROOK -> "wieża"
                            PieceType.QUEEN -> "hetman"
                            PieceType.KING -> "król"
                        }
                        "Korzystne bicie ($name)"
                    } else {
                        "Zdobycie przewagi materialnej"
                    }
                }
                HintReason.CHECK -> "Daje szacha"
                HintReason.CASTLING -> "Roszada — bezpieczeństwo króla"
                HintReason.DEVELOPMENT -> "Rozwój figury do gry"
                HintReason.POSITIONAL -> "Najlepszy ruch pozycyjny"
            }
            "${hint.san} — $reasonDesc"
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
        appTitle = "ChessOnly",
        appSubtitle = "8×8 Chess — castling, en passant, AI & smart hints",
        noAdsBadge = "100% offline • Zero ads • Phones, foldables & tablets",
        continueGame = "Continue Game",
        newGame = "New Game",
        modeLabel = "Game Mode",
        sideLabel = "Your Side",
        aiDifficultyLabel = "AI Difficulty",
        stats = "Statistics",
        settings = "Settings",
        back = "Back",
        undo = "Undo",
        hint = "Hint",
        hintTitlePrefix = "Hint",
        restart = "Restart",
        pause = "Pause",
        resume = "Resume",
        cancel = "Cancel",
        gamePausedTitle = "Game Paused",
        gamePausedBody = "The chessboard is hidden while paused.",
        yourTurn = "Your turn",
        aiThinking = "AI thinking…",
        whiteTurn = "Turn: White",
        blackTurn = "Turn: Black",
        checkBanner = "Check!",
        whiteLabel = "White",
        blackLabel = "Black",
        youWonTitle = "Checkmate! You won!",
        aiWonTitle = "Checkmate — AI won",
        whiteWonTitle = "Checkmate! White wins!",
        blackWonTitle = "Checkmate! Black wins!",
        drawStalemateTitle = "Draw — stalemate!",
        drawFiftyMoveTitle = "Draw — 50-move rule",
        drawInsufficientTitle = "Draw — insufficient material",
        drawRepetitionTitle = "Draw — threefold repetition",
        promotionTitle = "Promote pawn",
        recentMovesLabel = "Recent moves",
        rematch = "Rematch",
        backHome = "Main Menu",
        timeLabel = "Time",
        movesLabel = "Plies",
        hintsUsedLabel = "Hints",
        settingsTitle = "Settings",
        language = "Interface language",
        theme = "Color theme",
        showTimer = "Show timer",
        showCoordinates = "Show coordinates (a–h, 1–8)",
        flipBoardInTwoPlayer = "Auto-flip board (2 players)",
        hapticFeedback = "Haptic feedback",
        keepScreenOn = "Keep screen on while playing",
        aboutTitle = "About",
        aboutVersionLabel = "Version",
        aboutDescription = "ChessOnly delivers complete 8×8 Chess (castling, en passant, promotion, checkmate, stalemate, 50-move & repetition draws) powered by a Negamax + Alpha-Beta + Quiescence engine with tactical hints — 100% offline, zero ads.",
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
        sideName = {
            when (it) {
                PieceColor.WHITE -> "White"
                PieceColor.BLACK -> "Black"
            }
        },
        pieceName = {
            when (it) {
                PieceType.PAWN -> "Pawn"
                PieceType.KNIGHT -> "Knight"
                PieceType.BISHOP -> "Bishop"
                PieceType.ROOK -> "Rook"
                PieceType.QUEEN -> "Queen"
                PieceType.KING -> "King"
            }
        },
        hintText = { hint ->
            val reasonDesc = when (hint.reason) {
                HintReason.CHECKMATE -> "Checkmate in 1!"
                HintReason.PROMOTION -> "Pawn promotion"
                HintReason.WIN_MATERIAL -> {
                    val cap = hint.capturedType
                    if (cap != null) "Strong capture (${cap.name.lowercase()})" else "Wins material"
                }
                HintReason.CHECK -> "Gives check"
                HintReason.CASTLING -> "Castle for king safety"
                HintReason.DEVELOPMENT -> "Develops a piece"
                HintReason.POSITIONAL -> "Best positional move"
            }
            "${hint.san} — $reasonDesc"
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
