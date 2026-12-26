package com.playwithmy.app.ui

import com.playwithmy.app.data.HubLanguage
import com.playwithmy.app.data.HubTheme

data class HubStrings(
    val appTitle: String,
    val appSubtitle: String,
    val badgeText: String,
    val chooseGameTitle: String,
    val backToHub: String,
    val sudokuTitle: String,
    val sudokuDesc: String,
    val wordsTitle: String,
    val wordsDesc: String,
    val fourTitle: String,
    val fourDesc: String,
    val checkersTitle: String,
    val checkersDesc: String,
    val chessTitle: String,
    val chessDesc: String,
    val jumpTitle: String,
    val jumpDesc: String,
    val drawTitle: String,
    val drawDesc: String,
    val wowTitle: String,
    val wowDesc: String,
    val tictactoeTitle: String,
    val tictactoeDesc: String,
    val battleshipTitle: String,
    val battleshipDesc: String,
    val onlineCardTitle: String,
    val onlineCardDesc: String,
    val onlineCardCta: String,
    val onlineTitle: String,
    val onlineStageBadge: String,
    val onlineIntro: String,
    val onlineStep1: String,
    val onlineStep2: String,
    val onlineStep3: String,
    val onlineStep4: String,
    val settingsTitle: String,
    val languageLabel: String,
    val themeLabel: String,
    val aboutTitle: String,
    val aboutVersionLabel: String,
    val aboutDesc: String,
    val aboutFooter: String,
    val themeName: (HubTheme) -> String,
    val languageName: (HubLanguage) -> String
)

fun hubStringsFor(language: HubLanguage): HubStrings = when (language) {
    HubLanguage.PL -> HubStrings(
        appTitle = "PlayWithMy",
        appSubtitle = "10 rodzinnych gier i tablica w jednej aplikacji — zero reklam, 100% offline",
        badgeText = "Zero reklam • Telefony, foldy i tablety",
        chooseGameTitle = "Wybierz grę",
        backToHub = "Wszystkie gry",
        sudokuTitle = "Sudoku",
        sudokuDesc = "9×9 • 4 poziomy • notatki i logiczne podpowiedzi",
        wordsTitle = "Wykreślanki",
        wordsDesc = "PL i EN • 7 kategorii • dynamiczne plansze",
        fourTitle = "Czwórki",
        fourDesc = "7×6 • 4 poziomy AI • tryb 2 graczy",
        checkersTitle = "Warcaby",
        checkersDesc = "8×8 • wielokrotne bicia • latające damki • AI i 2 graczy",
        chessTitle = "Szachy",
        chessDesc = "8×8 • 4 poziomy CPU • taktyczne podpowiedzi • 2 graczy i Online P2P",
        jumpTitle = "Skoczki",
        jumpDesc = "16 poziomów • platformówka Milo i Lumi • solo i Co-op Online",
        drawTitle = "Rysowanie",
        drawDesc = "Wspólna tablica • kolory, gumka, siatka • tłumacz na żywo",
        wowTitle = "Słowa ze Słów",
        wowDesc = "PL i EN • łącz litery na kole • odkrywaj ukryte hasła",
        tictactoeTitle = "Kółko i Krzyżyk",
        tictactoeDesc = "3×3 • 4 poziomy AI (Minimax) • 2 graczy i Online P2P",
        battleshipTitle = "Statki",
        battleshipDesc = "10×10 • klasyczna flota • 4 poziomy AI i Online P2P 1 vs 1",
        onlineCardTitle = "Graj z rodziną (Online P2P)",
        onlineCardDesc = "Wspólny salon z kamerką i mikrofonem P2P — bez kont dla graczy offline, zatwierdzanie przez admina.",
        onlineCardCta = "Otwórz salon",
        onlineTitle = "Wspólny Salon (Online P2P)",
        onlineStageBadge = "Etap B — serwer Python + MySQL (alwaysdata.com)",
        onlineIntro = "Tryb online jest w 100% opcjonalny. Po podpięciu serwera na alwaysdata.com pozwoli dzieciom i rodzinie łączyć się w 1 kliknięciu:",
        onlineStep1 = "1. Opcjonalna rejestracja (nazwa + unikalne ID) i zatwierdzenie przez Admina.",
        onlineStep2 = "2. Dodawanie znajomych wyłącznie po dokładnym ID (brak wyszukiwarki).",
        onlineStep3 = "3. Wysłanie zaproszenia (ważnego 2 min) z powiadomieniem push.",
        onlineStep4 = "4. Rozmowa P2P (mała kamerka PiP + mikrofon) na ekranie kafelek i wspólny wybór gry (1 vs 1, Co-op lub Wspólnie vs CPU).",
        settingsTitle = "Ustawienia PlayWithMy",
        languageLabel = "Język interfejsu",
        themeLabel = "Motyw kolorystyczny",
        aboutTitle = "O aplikacji",
        aboutVersionLabel = "Wersja",
        aboutDesc = "PlayWithMy łączy Sudoku, Wykreślanki, Czwórki, Warcaby, Szachy, Skoczki (Co-op), Kółko i Krzyżyk, Statki, Słowa ze Słów i tablicę do rysowania w jednej darmowej aplikacji bez reklam i bez śledzenia. Dostosowana do telefonów, składanych ekranów (fold) i tabletów.",
        aboutFooter = "Licencja: MIT  •  Autor: Paweł Siergiejuk",
        themeName = {
            when (it) {
                HubTheme.SYSTEM -> "Systemowy"
                HubTheme.LIGHT -> "Jasny"
                HubTheme.DARK -> "Ciemny"
                HubTheme.SEPIA -> "Sepia"
                HubTheme.AMOLED -> "AMOLED"
            }
        },
        languageName = {
            when (it) {
                HubLanguage.PL -> "Polski"
                HubLanguage.EN -> "English"
            }
        }
    )

    HubLanguage.EN -> HubStrings(
        appTitle = "PlayWithMy",
        appSubtitle = "10 family games & whiteboard in one app — zero ads, 100% offline",
        badgeText = "Zero ads • Phones, foldables & tablets",
        chooseGameTitle = "Choose a game",
        backToHub = "All games",
        sudokuTitle = "Sudoku",
        sudokuDesc = "9×9 • 4 levels • notes & smart logical hints",
        wordsTitle = "Word Search",
        wordsDesc = "PL & EN • 7 categories • dynamic grids",
        fourTitle = "Connect Four",
        fourDesc = "7×6 • 4 AI levels • local 2-player mode",
        checkersTitle = "Checkers",
        checkersDesc = "8×8 • multi-jumps • flying kings • AI & 2 players",
        chessTitle = "Chess",
        chessDesc = "8×8 • 4 CPU levels • tactical hints • 2 players & Online P2P",
        jumpTitle = "Jump Bros",
        jumpDesc = "16 stages • Milo & Lumi platformer • solo & Online Co-op",
        drawTitle = "Drawing",
        drawDesc = "Shared whiteboard • colors, eraser, grid • draw & explain live",
        wowTitle = "Words of Wonders",
        wowDesc = "PL & EN • swipe letters on the wheel • discover hidden words",
        tictactoeTitle = "Tic-Tac-Toe",
        tictactoeDesc = "3×3 • 4 AI levels (Minimax) • 2 players & Online P2P",
        battleshipTitle = "Battleship",
        battleshipDesc = "10×10 • classic fleet • 4 AI levels & Online P2P 1 vs 1",
        onlineCardTitle = "Play with Family (Online P2P)",
        onlineCardDesc = "Shared lobby with P2P video & mic — optional registration with admin approval.",
        onlineCardCta = "Open lobby",
        onlineTitle = "Family Lobby (Online P2P)",
        onlineStageBadge = "Stage B — Python + MySQL server (alwaysdata.com)",
        onlineIntro = "Online mode is 100% optional. Once connected to your alwaysdata.com server, family members can connect in one tap:",
        onlineStep1 = "1. Optional registration (display name + unique ID) approved by Admin.",
        onlineStep2 = "2. Add family/friends strictly by exact ID (no public search).",
        onlineStep3 = "3. Send a 2-minute game invite with push notification.",
        onlineStep4 = "4. Start P2P video/audio (small PiP window) right on the game tiles and pick any game (1 vs 1, Co-op, or Users vs CPU).",
        settingsTitle = "PlayWithMy Settings",
        languageLabel = "Interface language",
        themeLabel = "Color theme",
        aboutTitle = "About",
        aboutVersionLabel = "Version",
        aboutDesc = "PlayWithMy brings Sudoku, Word Search, Connect Four, Checkers, Chess, Jump Bros (Co-op), Tic-Tac-Toe, Battleship, Words of Wonders, and a shared whiteboard into one free, ad-free, zero-tracking app. Adaptive layout for phones, foldables, and tablets.",
        aboutFooter = "License: MIT  •  Author: Paweł Siergiejuk",
        themeName = {
            when (it) {
                HubTheme.SYSTEM -> "System"
                HubTheme.LIGHT -> "Light"
                HubTheme.DARK -> "Dark"
                HubTheme.SEPIA -> "Sepia"
                HubTheme.AMOLED -> "AMOLED"
            }
        },
        languageName = {
            when (it) {
                HubLanguage.PL -> "Polski"
                HubLanguage.EN -> "English"
            }
        }
    )
}
