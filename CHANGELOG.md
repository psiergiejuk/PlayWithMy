# Changelog — PlayWithMy

## v1.1 (2026-12-13)
- **Tryb rodzinny Online (P2P):** opcjonalna rejestracja z zatwierdzaniem kont przez Admina (`/admin`), dodawanie znajomych wyłącznie po dokładnym 6-znakowym ID (bez wyszukiwarki) oraz zaproszenia do gry ważne 2 minuty.
- **Rozmowa wideo i audio P2P (WebRTC):** małe, przesuwalne okienko PiP z kamerką i mikrofonem bezpośrednio między urządzeniami (bez przesyłania wideo/audio przez serwer).
- **Wspólny Salon (Lobby):** wspólny wybór gry i trybu po połączeniu — **1 vs 1** (Czwórki, Warcaby), **Wspólnie vs CPU** (Czwórki, Warcaby) oraz **Co-op** (wspólna plansza w Sudoku i Wykreślankach).
- **Serwer `PlayWithMyServer`:** backend Python (FastAPI + MySQL + WebSockets) wdrożony na `playwithmy.alwaysdata.net` wraz ze skryptem `deploy.sh` i testami `pytest`.

## v1.0 (2026-12-13)
- **4 gry w jednej aplikacji bez reklam i 100% offline:** Sudoku (9×9), Wykreślanki słowne (PL/EN), Czwórki (AI Minimax + 2 graczy) oraz Warcaby (8×8, wielokrotne bicia, latające damki, AI + 2 graczy).
- **Adaptacyjny interfejs:** wsparcie dla telefonów, składanych ekranów (foldables) i tabletów (układ dwupanelowy na szerokich ekranach).
- **Personalizacja i zapis:** 5 motywów (Systemowy, Jasny, Ciemny, Sepia, AMOLED), języki PL/EN, auto-zapis gier, statystyki oraz sekcja *O aplikacji*.
