# Plan projektu — PlayWithMy (Android / Kotlin + Jetpack Compose + Python/MySQL)

## 1. Cel projektu

**PlayWithMy** to jedna, spójna, całkowicie darmowa aplikacja rodzinna na Androida (telefony, składane ekrany *foldables* i tablety) — **zero reklam, zero śledzenia**, łącząca **4 klasyczne gry** w jednym miejscu:
1. **Sudoku** (9×9, 4 poziomy trudności, notatki, inteligentne podpowiedzi logiczne)
2. **Wykreślanki słowne / Word Search** (PL z diakrytykami i EN, 7 kategorii, 4 poziomy)
3. **Czwórki / Connect Four** (7×6, 4 poziomy AI Minimax + Alfa-Beta, tryb 2 graczy)
4. **Warcaby / Checkers** (8×8, przymus bicia, wielokrotne skoki, latające damki, 4 poziomy AI, tryb 2 graczy)

Aplikacja działa **w 100% offline bez rejestracji**, a dla chętnych (Etap B) oferuje **rodzinny tryb Online P2P** z opcjonalną kamerką w małym okienku PiP i mikrofonem (rozmowa dzieci z babcią podczas wspólnej gry!).

---

## 2. Architektura wielomodułowa

```text
PlayWithMy/
├── core-sudoku/     # Silnik Sudoku (walidator, solver, generator, podpowiedzi) + JUnit 5
├── core-words/      # Silnik Wykreślanek (bank słów PL/EN, generator, walidator) + JUnit 5
├── core-four/       # Silnik Czwórek (plansza 7x6, AI Minimax + Alfa-Beta) + JUnit 5
├── core-checkers/   # Silnik Warcabów (plansza 8x8, wielokrotne bicia, latające damki, AI) + JUnit 5
└── app/             # Jedna adaptacyjna aplikacja Jetpack Compose + Material 3 (v1.0)
                     # - Ekran Kafelek (PlayWithMy Hub) na telefony, foldy i tablety
                     # - Wszystkie 4 pełne gry offline
                     # - Ekran Online (Wspólny Salon — gotowy pod Etap B)
                     # - Ustawienia, motywy (Jasny/Ciemny/Sepia/AMOLED), PL/EN, O aplikacji
```

---

## 3. Kamienie milowe

### Etap A — Zmergowana aplikacja Android `PlayWithMy v1.0` *(ukończony)*
- [x] Repozytorium Git, `PLAN.md`, `README.md`, `LICENSE` (MIT), `.gitignore`
- [x] Połączenie wszystkich 4 modułów `:core-*` i uruchomienie pełnego zestawu testów jednostkowych JUnit 5
- [x] Ekran Kafelek (`PlayWithMy Hub`) adaptacyjny dla telefonów, foldów i tabletów
- [x] Integracja wszystkich 4 gier w jednej aplikacji (z zachowaniem statystyk, ustawień i auto-zapisu)
- [x] Ekran zapowiedzi / konfiguracji trybu *Graj z rodziną (Online)* + sekcja *O aplikacji* (`v1.0`)
- [x] Budowanie `PlayWithMy-v1.0-debug.apk`

### Etap B — Serwer `PlayWithMyServer` (Python + MySQL na `alwaysdata.com`) + P2P WebRTC
- **Serwer Python (FastAPI + WebSocket + MySQL na `alwaysdata.com`):**
  - opcjonalna rejestracja z poziomu aplikacji (użytkownik podaje nazwę, dostaje unikalne ID, status `PENDING`),
  - **panel Admina (`/admin`)** — zatwierdzanie/odrzucanie nowych użytkowników (brak dostępu dla osób niepowołanych),
  - **lista znajomych/rodziny** — dodawanie wyłącznie po dokładnym ID (**brak wyszukiwarki**),
  - **zaproszenia do sesji ważne 2 minuty** + powiadomienia push (FCM) budzące telefon,
  - **signaling WebRTC** (SDP + ICE) — po zestawieniu połączenia P2P serwer nie przesyła ruchów ani wideo/audio.
- **Wspólny Salon (Lobby na ekranie kafelek):**
  - najpierw łączymy się P2P (opcjonalna kamerka PiP + mikrofon),
  - wspólnie wybieramy grę i tryb: **Gracz vs Gracz (1 vs 1)**, **Wspólnie (Co-op)** (Sudoku, Wykreślanki) lub **Wspólnie vs CPU (Users vs CPU)** (Warcaby, Czwórki),
  - po zakończeniu gry wracamy razem do kafelek bez rozłączania rozmowy.
