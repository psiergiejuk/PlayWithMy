# Instrukcja wdrożenia `PlayWithMyServer` na `playwithmy.alwaysdata.net`

Poniżej znajduje się kompletna instrukcja krok po kroku do uruchomienia serwera **Python (FastAPI + WebSocket) + MySQL** na Twoim koncie **`playwithmy.alwaysdata.net`**.

---

## Krok 1: Utwórz bazę MySQL w panelu Alwaysdata

1. Zaloguj się do panelu **Alwaysdata** (`https://admin.alwaysdata.com`).
2. W menu po lewej wejdź w **Databases → MySQL**.
3. Zapisz adres hosta (standardowo: `mysql-playwithmy.alwaysdata.net`).
4. Kliknij **Add a database**:
   - Nazwa bazy: np. `playwithmy_db`
   - Użytkownik: np. `playwithmy_user` (z silnym hasłem i pełnymi uprawnieniami do `playwithmy_db`).
5. *(Opcjonalnie)* Tabele (`users`, `friendships`, `invites`) utworzą się **automatycznie przy pierwszym uruchomieniu serwera**, ale jeśli chcesz, możesz też zaimportować [schema.sql](schema.sql) w phpMyAdmin.

---

## Krok 2: Wgraj kod na serwer (przez SSH / Git)

Połącz się po SSH z kontem Alwaysdata:
```bash
ssh playwithmy@ssh-playwithmy.alwaysdata.net
```

Sklonuj repozytorium `PlayWithMy` (albo skopiuj katalog `server/` przez `scp`/`rsync`):
```bash
git clone https://github.com/<TWOJ_LOGIN>/PlayWithMy.git
cd ~/PlayWithMy/server
```

---

## Krok 3: Utwórz środowisko Python i zainstaluj pakiety

Na serwerze Alwaysdata (w katalogu `~/PlayWithMy/server`):
```bash
python3 -m venv .venv
source .venv/bin/activate
pip install --upgrade pip
pip install -r requirements.txt
```

Przetestuj lokalnie na serwerze, czy testy przechodzą:
```bash
PYTHONPATH=. pytest -v tests/test_server.py
```

---

## Krok 4: Skonfiguruj stronę (Site) typu **Python ASGI** w panelu Alwaysdata

1. W panelu Alwaysdata wejdź w **Web → Sites**.
2. Edytuj domyślną stronę `playwithmy.alwaysdata.net` (ikona ołówka):
   - **Type:** `User program` (zalecane dla FastAPI + WebSockets z `uvicorn`)
   - **Command:**
     ```text
     /home/playwithmy/PlayWithMy/server/.venv/bin/uvicorn app.main:app --host $IP --port $PORT --proxy-headers --forwarded-allow-ips="*"
     ```
   - **Working directory:**
     ```text
     /home/playwithmy/PlayWithMy/server
     ```
   - **Environment** (zmienne środowiskowe — po jednej w linii):
     ```env
     DATABASE_URL=mysql+pymysql://playwithmy_user:TWOJE_HASLO_DB@mysql-playwithmy.alwaysdata.net:3306/playwithmy_db?charset=utf8mb4
     ADMIN_USERNAME=admin
     ADMIN_PASSWORD=TWOJE_SILNE_HASLO_ADMINA
     INVITE_TTL_SECONDS=120
     ```
3. W zakładce **SSL** (lub w ustawieniach strony) włącz **Force HTTPS** (certyfikat Let's Encrypt jest w Alwaysdata darmowy).
4. Zapisz (**Submit**) i kliknij **Restart** strony.

---

## Krok 5: Sprawdź działanie serwera i Panelu Admina

1. Otwórz w przeglądarce:
   - `https://playwithmy.alwaysdata.net/health`
   - Powinno zwrócić:
     ```json
     {"status":"ok","service":"PlayWithMyServer"}
     ```
2. Otwórz Panel Admina:
   - `https://playwithmy.alwaysdata.net/admin`
   - Zaloguj się danymi `ADMIN_USERNAME` / `ADMIN_PASSWORD` ze zmiennych środowiskowych.
   - To tutaj będziesz jednym kliknięciem **zatwierdzać członków rodziny** (`Zatwierdź` / `Zablokuj`).

---

## Krok 6 (opcjonalny, do powiadomień push przy wygaszonym ekranie): Firebase Cloud Messaging (FCM)

1. W konsoli Firebase (`https://console.firebase.google.com`) utwórz darmowy projekt (wyłącz Google Analytics!).
2. Dodaj aplikację Android o ID pakietu `com.playwithmy.app` i pobierz `google-services.json` (do włożenia do `app/` w Androidzie w kolejnym kroku).
3. W *Project Settings → Service accounts* wygeneruj klucz JSON i wgraj go na Alwaysdata (np. `/home/playwithmy/secrets/firebase-sa.json`, `chmod 600`).
4. W zmiennych środowiskowych strony na Alwaysdata dopisz:
   ```env
   FCM_SERVICE_ACCOUNT_JSON=/home/playwithmy/secrets/firebase-sa.json
   ```
   i doinstaluj w `.venv`:
   ```bash
   pip install google-auth
   ```
   Po restarcie strony zaproszenia będą budzić telefon babci nawet z wygaszonym ekranem!

---

## Przydatne komendy przy aktualizacjach

```bash
ssh playwithmy@ssh-playwithmy.alwaysdata.net
cd ~/PlayWithMy
git pull
cd server && source .venv/bin/activate && pip install -r requirements.txt
```
Następnie kliknij **Restart** w panelu Alwaysdata (*Web → Sites*).
