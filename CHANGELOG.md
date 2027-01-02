# Changelog — PlayWithMy

## v2.0.6 (2027-01-02)
- **Skoczek (Jump Bros) — poziomy 19-1, 19-2, 20-1, 21-2:** skrócono zbyt długie odcinki lawy (8–10 kafelków bez platform) do 4 kafelków, aby dało się je przeskoczyć.
- **Skoczek — płynny obraz gościa w multiplayerze:** zastąpiono wykładnicze wygładzanie buforowaną interpolacją liniową opartą o zegar symulacji hosta (`simClock`), zwiększono precyzję pozycji w snapshotach, dodano interpolację platform i przedmiotów oraz synchronizację `onGround`/`animTime`, eliminując drgania 30 Hz i rozmycie obrazu u gracza dołączającego.

## v2.0.5 (2027-01-02)
- **Poprawka kompilacji:** usunięto nadmiarową klamrę zamykającą `}` w `WebRtcP2pManager.attachGameChannel`, która blokowała budowanie wydania `v2.0.4` (zawiera wszystkie poprawki połączeń P2P z `v2.0.4`).

## v2.0.4 (2027-01-02)
- **Naprawa połączeń P2P między 2 graczami:**
  - Przycisk **Odbierz** nie jest już cicho blokowany przez odświeżanie w tle (`refreshAll`) i pokazuje stan ładowania.
  - Dodano automatyczny fallback WebSocket (nagłówek `Authorization` → `?token=` przy HTTP 403 od reverse proxy) oraz pilnowanie świeżości `/ws/user` przed wysłaniem zaproszenia.
  - Dodano odpytywanie statusu wysłanego zaproszenia (`GET /api/invites/{invite_id}` co 2 s) jako zabezpieczenie, gdyby zdarzenie `invite_accepted` po WebSockecie zostało utracone.
  - Usunięto wyścig zamykanych sesji WebRTC (`sessionCounter`), dodano obsługę kanału już w stanie `OPEN`, domknięcie `gameChannel` przy rozłączaniu oraz czytelny komunikat błędu przy nieudanym zestawieniu P2P.

## v2.0.1 (2026-12-26)
- **Czytelność okna aktualizacji:** `UpdateDialog` korzysta teraz z aktywnego motywu aplikacji (`PlayWithMyTheme`) oraz kolorów `MaterialTheme.colorScheme.onSurfaceVariant` zamiast na sztywno jasnoszarego tekstu, dzięki czemu jest wyraźny również w jasnym i sepiowym motywie.

## v2.0.0 (2026-12-20)
- **Aktualizacje prosto z GitHuba:** przy uruchomieniu aplikacja sprawdza najnowsze wydanie (`/releases/latest`), a jeśli jest nowsze — pokazuje okno z numerem wersji i opisem zmian. Przycisk **Pobierz i zainstaluj** ściąga APK i uruchamia systemowy instalator (ten sam klucz podpisu, więc aktualizacja wchodzi „na wierzch", bez utraty danych). Sprawdzanie nie częściej niż raz na 6 h; przy braku zgody na „instalowanie nieznanych aplikacji" aplikacja prowadzi użytkownika do właściwego ustawienia.
- **Sterowanie do wyboru w Jump Bros:** w Ustawieniach można przełączyć **wirtualny drążek** (jak w PUBG) na **4 stałe przyciski ◀ ▶ ▲ ▼** (▲ = skok, ▼ = zeskok z platformy / wejście w rurę). Wybór obowiązuje też w co-opie online i jest zapamiętywany.
- **Jump Bros — świat pod spodem:** rury prowadzą do osobnej planszy podziemi (skarbiec z ekstra monetami), z rurą powrotną na powierzchnię i „złą" rurą, która cofa do wejścia. Bez podpowiedzi — którą rurę wybrać, odkrywasz sam.
- **Jump Bros — płynny co-op online:** gracz 2 dostawał stan 15 razy na sekundę i skakał między klatkami. Teraz snapshoty lecą ~40 Hz osobnym, niezawodnym kanałem (`maxRetransmits = 0`, bez blokowania kolejki przez czat), a gość **interpoluje** ruch do 60 fps. Drążek ma histerezę, wejście wysyłane jest tylko przy realnej zmianie, a cząstki i napisy animują się też u drugiego gracza.
- **Poprawka kompilacji:** brakujący `import androidx.compose.runtime.mutableIntStateOf` w `OnlineGameHost.kt`.

## v1.7 (2026-12-16)
- **Wbudowany panel kamery i mikrofonu P2P:** zastąpiono pływającą nakładkę PiP zadokowanym panelem (`DockedCallContainer` + `DockedCallPanel`) — w pionie jako kompaktowy górny pasek, a w poziomie jako panel boczny po prawej stronie. Panel nie zasłania już przycisków w aplikacji do rysowania ani w pozostałych grach.
- **Rysowanie — wypełnienie przestrzeni (wiaderko / flood-fill):** dodano narzędzie `Wypełnienie` (scanline flood-fill z tolerancją antyaliasingu i rasteryzacją w tle), w pełni zintegrowane z Cofnij/Ponów, wieloma stronami, eksportem PNG/PDF oraz synchronizacją P2P.
- **Statki — automatyczne przełączanie plansz według tury:** w widoku pionowym plansza automatycznie przełącza się na **Radar wroga** podczas Twojej tury i na **Twoją flotę** podczas tury przeciwnika (z płynną animacją i podświetleniem aktywnej planszy).

## v1.6.1 (2026-12-16)
- **Hotfix startu wersji Release:** wyłączono agresywną minifikację R8 (`isMinifyEnabled = false`), która w `v1.6` usuwała konstruktory `ViewModel`/`WorkManager`/`DataStore` wywoływane przez refleksję i powodowała natychmiastowe zamknięcie aplikacji przy uruchomieniu. Zachowano ten sam stały podpis kluczem `release` (aktualizacja nadpisuje `v1.6` bez utraty danych).

## v1.6 (2026-12-16)
- **Stały podpis Release APK na GitHub Actions:** każde wydanie z GitHub Releases jest teraz podpisywane tym samym stałym kluczem (`release`), dzięki czemu przyszłe aktualizacje instalują się płynnie bez odinstalowywania aplikacji i bez utraty danych/czatów/profilu.
- **Mniejszy rozmiar APK (`assembleRelease` + R8):** dodane reguły ProGuard/R8 dla WebRTC i OkHttp — lżejszy i szybszy pakiet instalacyjny.
- **Odporność ścieżek krytycznych P2P, sieci i sesji:**
  - Automatyczny heartbeat (`ping` co 25 s) + auto-reconnect `/ws/user` z backoffem + natychmiastowy reconnect przy powrocie internetu (`ConnectivityManager.NetworkCallback`).
  - Timeouty łączenia P2P (25 s dla gry, 20 s dla czatu), obsługa `DataChannel.CLOSED` oraz natychmiastowe powiadomienie `bye` przy rozłączeniu.
  - Pełna obsługa `HTTP 401` (usunięte/nieważne konto — wylogowanie i wyczyszczenie tokenu) oraz `HTTP 403` (zablokowane konto / usunięty znajomy — zatrzymanie pętli w tle), automatyczne wygaszanie zaproszeń co 1 s, blokada podwójnego klikania zaproszeń, limit 25 MB dla załączników czatu oraz współdzielony singleton `LocalOnlineDb.getInstance()`.
- **Serwer i panel administratora:**
  - Możliwość usuwania kont w `/admin` (`POST /admin/users/{id}/delete`) z potwierdzeniem, natychmiastowym rozłączeniem WebSocketów i wyczyszczeniem powiązanych rekordów (znajomi, zaproszenia, flagi czatu).
  - Natychmiastowe rozłączanie WebSocketów przy blokowaniu konta oraz naprawa wyścigu w `leave_signal_room` (stare gniazdo nie wyrzuca nowszego połączenia tego samego użytkownika).
- **Testy regresji i pokrycie ścieżek:** nowe zestawy [RegressionTests.kt](app/src/test/kotlin/com/playwithmy/app/RegressionTests.kt), [OnlineEdgeCasesTest.kt](app/src/test/kotlin/com/playwithmy/app/online/OnlineEdgeCasesTest.kt), [OnlineMockServerBranchTest.kt](app/src/test/kotlin/com/playwithmy/app/online/OnlineMockServerBranchTest.kt), [GameReposAndViewModelsBranchTest.kt](app/src/test/kotlin/com/playwithmy/app/GameReposAndViewModelsBranchTest.kt), [AdditionalScreensUiTest.kt](app/src/test/kotlin/com/playwithmy/app/ui/AdditionalScreensUiTest.kt) oraz testy serwera (**172 testy Androida + 18 testów serwera = 190 testów**, pokrycie gałęzi: serwer **85.3%**, moduły `core-*` **86.4%**).

## v1.5 (2026-12-16)
- **Nowa gra — Kółko i Krzyżyk (Tic-Tac-Toe):** tryb z komputerem (4 poziomy AI, na Ekspercie niepokonany Minimax alpha-beta), 2 graczy lokalnie, licznik wyników, podświetlenie linii wygrywającej, Cofnij oraz tryb **Online P2P** (`1 vs 1` i `Razem vs CPU`).
- **Nowa gra — Statki (Battleship):** plansza 10×10 z klasyczną polską flotą bez stykania się statków, losowanie i ręczne rozstawianie, automatyczne oznaczanie wody wokół zatopionego statku, dodatkowy strzał po trafieniu, 4 poziomy AI (do mapy prawdopodobieństwa na Ekspercie) oraz tryb **Online P2P `1 vs 1`**.
- **Niezawodność P2P i cyklu życia:**
  - Czaty P2P: kasowanie flagi `PendingChatFlag` dopiero po `chat_sync_done` całej paczki + automatyczne dosyłanie własnych `PENDING` przy odświeżaniu lobby.
  - Gry Online: zastąpienie `collectLatest` przez `collect` w Czwórkach/Warcabach, większy bufor `p2pMessages` (128), aktywne żądanie `*_seed_req` w Wykreślankach/Sudoku/Słowach ze Słów (eliminacja rozjazdu plansz) oraz potwierdzanie `bs_ready` w Statkach.
  - Rozmowy wideo/audio P2P: bezpieczne zatrzymywanie/wznawianie kamery w `ON_STOP`/`ON_START` (ochrona przed czarnym ekranem po minimalizacji lub połączeniu telefonicznym) oraz tryb głośnomówiący `MODE_IN_COMMUNICATION`.
  - Dodany `WowViewModel` (wszystkie 8 gier zachowuje stan przy obrotach i zmianach konfiguracji).
- **Testy:** rozszerzony pakiet do **145 testów Androida** (jednostkowe + UI Compose na Robolectric dla Kółka i Krzyżyka, Statków, Rysowania i Hubu, z izolacją `forkEvery = 1`) + 11 testów serwera (`pytest`).

## v1.4 (2026-12-15)
- **Rysowanie — Zoom In / Zoom Out i nawigacja:** pigułka powiększenia (`-` / `100%` / `+` do `500%`, kliknięcie procentu resetuje) oraz szczypanie i przesuwanie dwoma palcami z precyzyjnym przeliczaniem współrzędnych dla pisaka, linii, węzłów i tekstu.
- **Rysowanie — narzędzie Tekst:** wpisywanie tekstu (w tym wieloliniowego) w dowolnym miejscu na tablicy w wybranym kolorze i rozmiarze; pełne wsparcie dla Cofnij/Ponów, wielu stron, P2P oraz eksportu PNG i PDF.
- **Kompaktowy pasek ikon z podpowiedziami (tooltip):** ikony narzędzi, opcji zoomu i górnego paska wyświetlają nazwę po dłuższym przytrzymaniu (`TooltipBox`).

## v1.3.1 (2026-12-15)
- **CI/CD GitHub Actions:** automatyczne testy Androida (128 testów w tym Robolectric + Compose UI), testy serwera (`pytest`), stabilizacja testów czasowych AI na CI, mirror Maven Central (Google) eliminujący błędy HTTP 429 oraz automatyczne publikowanie GitHub Releases z changelogiem i plikiem APK przy tagach `v*`.

## v1.3 (2026-12-15)
- **Rysowanie — linie proste i edytor wektorowy:** narzędzie linii prostych z punktu do punktu, ograniczenie kąta (`Dowolny`, `90°`, `45°`, `30°`), podgląd kąta na żywo oraz magnetyczne przyciąganie do punktów początkowych i końcowych istniejących linii (`Do punktów`) z widocznymi węzłami.
- **Rysowanie — wielostronicowość i eksport:** obsługa wielu stron (`Nowa strona`, przełącznik `< 1 / N >`, synchronizacja stron P2P), czyszczenie bieżącej strony oraz eksport do **PNG** (bieżąca strona) i wektorowego **PDF** (wszystkie strony) z zapisem i udostępnianiem.
- **Dostarczanie wiadomości P2P w tle:** automatyczne przejęcie wysyłki oczekujących wiadomości (`PENDING`) przez `OnlineSyncForegroundService` po zamknięciu aplikacji (nadal 100% P2P bez treści na serwerze) oraz automatyczne wyłączenie usługi po dostarczeniu.
- **Poprawki stabilności i UX:** blokada wygaszacza ekranu przez `FLAG_KEEP_SCREEN_ON` w całej aplikacji, naprawiona dwukierunkowa widoczność zaznaczeń partnera w Sudoku, Wykreślankach i Words of Wonders, zachowanie rysunku i stanu gier przy obrocie ekranu oraz bezpieczne marginesy (`WindowInsets.safeDrawing`) dla wszystkich rotacji.

## v1.2 (2026-12-14)
- **Nowa gra — Rysowanie (Tablica):** pisak, zakreślacz, gumka, 8 kolorów, suwak grubości, siatka, cofnij/ponów/wyczyść; działa offline oraz wspólnie na żywo po P2P.
- **Nowa gra — Słowa ze Słów (Words of Wonders):** koło liter wykorzystujące słowniki PL i EN z `WordBank`, podpowiedzi, tasowanie, słowa bonusowe oraz tryb wspólny P2P (Co-op).
- **Czat P2P w stylu WhatsApp + awatary + statystyki gier:** bezpośrednie przesyłanie wiadomości, zdjęć, wideo i plików przez WebRTC DataChannel (serwer trzyma tylko flagi i awatary), lokalna baza SQLite z historią czatów i bilansem gier per znajomy.
- **Hybrydowy serwis w tle i powiadomienia systemowe:** powiadomienia o zaproszeniach do gry i wiadomościach P2P z przekierowaniem wprost do gry/czatu; domyślny `WorkManager` (co 15 min) + opcjonalny tryb aktywny w tle (co 1 min).
- **Poprawki UX i P2P:** naprawione zamarzanie wideo PiP po włączeniu kamery przez drugą osobę, adaptacyjny tryb szeroki (Fold/tablet) w Czwórkach i Wykreślankach, kafelki 2×2 we wspólnym salonie P2P oraz podgląd na żywo zaznaczeń partnera w Sudoku i Wykreślankach.
- **Testy i pokrycie:** rozszerzone testy serwera (`pytest`: 11/11, 89,8% pokrycia), nowe testy jednostkowe Androida (Robolectric + MockWebServer) i raportowanie JaCoCo.

## v1.1 (2026-12-13)
- **Tryb rodzinny Online (P2P):** opcjonalna rejestracja z zatwierdzaniem kont przez Admina (`/admin`), dodawanie znajomych wyłącznie po dokładnym 6-znakowym ID (bez wyszukiwarki) oraz zaproszenia do gry ważne 2 minuty.
- **Rozmowa wideo i audio P2P (WebRTC):** małe, przesuwalne okienko PiP z kamerką i mikrofonem bezpośrednio między urządzeniami (bez przesyłania wideo/audio przez serwer).
- **Wspólny Salon (Lobby):** wspólny wybór gry i trybu po połączeniu — **1 vs 1** (Czwórki, Warcaby), **Wspólnie vs CPU** (Czwórki, Warcaby) oraz **Co-op** (wspólna plansza w Sudoku i Wykreślankach).
- **Serwer `PlayWithMyServer`:** backend Python (FastAPI + MySQL + WebSockets) wdrożony na `playwithmy.alwaysdata.net` wraz ze skryptem `deploy.sh` i testami `pytest`.

## v1.0 (2026-12-13)
- **4 gry w jednej aplikacji bez reklam i 100% offline:** Sudoku (9×9), Wykreślanki słowne (PL/EN), Czwórki (AI Minimax + 2 graczy) oraz Warcaby (8×8, wielokrotne bicia, latające damki, AI + 2 graczy).
- **Adaptacyjny interfejs:** wsparcie dla telefonów, składanych ekranów (foldables) i tabletów (układ dwupanelowy na szerokich ekranach).
- **Personalizacja i zapis:** 5 motywów (Systemowy, Jasny, Ciemny, Sepia, AMOLED), języki PL/EN, auto-zapis gier, statystyki oraz sekcja *O aplikacji*.
