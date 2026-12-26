# PlayWithMy

**4 klasyczne gry w jednej aplikacji na Androida** (Kotlin + Jetpack Compose) — **zero reklam, zero śledzenia, 100% offline** (z planowanym rodzinnym trybem Online P2P z kamerką i mikrofonem).

> *4 classic games in one Android app (Kotlin + Jetpack Compose) — **zero ads, zero tracking, 100% offline**, with adaptive UI for phones, foldables, and tablets.*

---

## Gry w pakiecie

- **Sudoku** — 9×9, 4 poziomy trudności, notatki ołówkowe, logiczne podpowiedzi (*Naked/Hidden Single*), auto-zapis i statystyki.
- **Wykreślanki słowne (Word Search)** — dynamiczny generator plansz 8×8–14×14, 7 kategorii tematycznych, słowniki **PL** (z polskimi znakami `ĄĆĘŁŃÓŚŹŻ`) i **EN**.
- **Czwórki (Connect Four)** — animowana plansza 7×6, 4 poziomy AI (Minimax + Alfa-Beta) oraz tryb 2 graczy na jednym ekranie.
- **Warcaby (Checkers)** — plansza 8×8, przymus bicia, wielokrotne skoki, latające damki, 4 poziomy AI, tryb 2 graczy i układ dwupanelowy na foldach/tabletach.
- **Szachy (Chess)** — pełne zasady 8×8 (roszada, bicie w przelocie, promocja, mat/pat, zasada 50 ruchów, 3-krotne powtórzenie), 4 poziomy CPU (Negamax + Alpha-Beta + Quiescence), gra Białymi lub Czarnymi, taktyczne podpowiedzi ze strzałką i wyjaśnieniem, tryb 2 graczy oraz Online P2P.
- **Skoczki (Jump Bros)** — autorska retro platformówka 2D (Milo i Lumi): 16 poziomów w 5 światach (w tym 3 walki z bossami: Smokogrot, Lodowy Tytan i Cesarz Cienia na mostach z toporem), bloki `?`, monety, grzybek/kula ognia/gwiazdka/1UP, trampoliny, ruchome platformy, 6 typów przeciwników, bańka ratunkowa w Co-op Online P2P i efekty chiptune offline.

---

## Wymagania i budowanie

- **JDK 21** (lub JDK 17+)
- **Android SDK 34** (`ANDROID_HOME`)
- **Gradle Wrapper** (`./gradlew`)

### Uruchomienie wszystkich testów jednostkowych (wszystkie 6 silników)
```bash
./gradlew :core-sudoku:test :core-words:test :core-four:test :core-checkers:test :core-chess:test :core-jump:test
```

### Budowanie APK
```bash
./gradlew :app:assembleDebug
```

Plik APK: `app/build/outputs/apk/debug/PlayWithMy-v1.0-debug.apk`.

---

## Licencja

Projekt udostępniany na licencji [MIT](LICENSE).
