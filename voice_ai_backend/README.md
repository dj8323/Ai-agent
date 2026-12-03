# voice_ai_backend — TelemuneSmartAi API

The server side of TelemuneSmartAi: accounts and sign-in, agents, agent types and templates, calls, summaries,
recordings, calendar, caller messages, admin, and every OpenAI call (chat, speech, transcription).
It is a REST + SSE API under `/api`. The web app (`voice_ai_web`) serves the pages and forwards `/api/*` here.

## Requirements

| What | Version | Why |
|---|---|---|
| Java (JDK) | 21 or newer | runs the app (`java -version`) |
| Maven | 3.9+ | builds it (`mvn -v`); dependencies come from `pom.xml` |
| MySQL | 8.x | all data; the database `ai-agent` and its tables are created on first start |
| OpenAI API key | — | chat, text-to-speech, speech-to-text |
| curl, lsof | any | used by `run.sh` (start check, restarting an older copy) |

Libraries (in `pom.xml`, downloaded by Maven): Spring Boot 3.5.6 (`starter-web`, `starter-jdbc`), `mysql-connector-j`,
BouncyCastle `bcprov` (scrypt passwords). No JPA.

## Set up and run

```bash
cp application.properties.example application.properties   # then fill in OPENAI_API_KEY and the MySQL login
./run.sh                  # builds when the code changed, starts on port 8324 (Ctrl+C stops it)
./run.sh --build          # only build target/smartai-backend.jar
```

`run.sh` copies the example itself when no settings file exists.
Check it: `curl http://127.0.0.1:8324/api/health` → `{"ok":true}`.
On every start it creates missing tables (`db/schema.sql`), adds missing columns, adds the ready-made agent types and
templates (`db/seed.sql`, kept if an admin edited them), fills `app_config` from `defaults.json` the first time, and
creates **admin / admin@123** when there are no users (change it at once).

Run it from this folder (or set `APP_HOME`): it reads `application.properties` and `data/` from here.

## Configuration

Settings live in **two places only**: **`application.properties`** in this folder (server settings and secrets; never
commit it; template `application.properties.example`) and the **`app_config`** table in MySQL (app settings).
Environment variables with the same names still override a line in the file.

The file is grouped by category, each starting with a header line `# ===== [Name] =====`: Server, Database, OpenAI,
Accounts & security, Sign-in & OTP, Logging, Speech: AWS, Speech: ElevenLabs, Speech: Cartesia, Email (SMTP), WhatsApp,
Calendar, Other (`util/ConfigFile.java`). New keys added from the app go to the end of their category. Every setting has a description,
input type and default in `src/main/resources/settings-help.json` (also the app_config fields); the SuperAdmin's 🗄 Server page shows
them. **Add a new setting there too.** Settings no code reads were removed on 2026-12-03 (`sms.*`, `whatsapp.connect-template`,
`elevenlabs.voice-id/model`, `cartesia.voice-id/model`).

**Old files:** on the first start, if `application.properties` is missing and an old `.env` and/or `keys.env` is here,
`SmartAiApplication.main` → `ConfigFile.migrate` merges them into it (keys.env wins, as before) and renames them
`.env.migrated-<time>` / `keys.env.migrated-<time>`. Key names did not change. Those files hold secrets: delete them once
the new file works.

| Key | Default | Meaning |
|---|---|---|
| `OPENAI_API_KEY` | — | OpenAI key (required) |
| `MYSQL_HOST` / `MYSQL_PORT` / `MYSQL_USER` / `MYSQL_PASSWORD` / `MYSQL_DATABASE` | localhost / 3306 / root / — / ai-agent | MySQL login. Connections use UTC |
| `BACKEND_PORT` | 8324 | API port |
| `BACKEND_HOST` | 127.0.0.1 | Listen address. `127.0.0.1` = only voice_ai_web on this machine; `0.0.0.0` when voice_ai_web runs on another server (then allow only that server in the firewall) |
| `TRUSTED_PROXIES` | — | Addresses of voice_ai_web servers on other machines, comma separated, so the caller's real IP (X-Forwarded-For) is used in logs and the sign-in lockout |
| `SUPERADMIN_USERNAME` / `SUPERADMIN_PASSWORD` | — | Only for one start, to create or promote the SuperAdmin (see below); normally not in the file |
| `CALENDAR_TOKEN_KEY` | made on first start | Encrypts connected calendar tokens; written into this file automatically. Keep it |
| `LOG_LEVEL` / `SQL_LOG` | DEBUG / DEBUG | `INFO` for less detail / no SQL lines |
| `LOG_DIR` | logs | Log folder |
| `OPENAI_MODEL`, `OPENAI_TTS_MODEL`, `OPENAI_REASONING_EFFORT` | — | Override the models set in the admin dashboard |
| `APP_HOME` | `.` | Folder holding `application.properties` and `data/` (environment variable) |
| `aws.*`, `elevenlabs.api-key`, `cartesia.api-key`, `spring.mail.*` + `mail.from`, `whatsapp.*`, `calendar.*` | — | Speech providers, email, WhatsApp gateway, calendar sign-in. An empty key leaves that provider off |
| `calendar.immediate-minutes` | 5 | A "right now" booking starts this many minutes from now (0–240), for every agent |

**`app_config`** (MySQL) holds the app settings: branding, agent defaults, models, speech-to-text, conversation timing,
history, calendar, emergency, auth. It is filled from `src/main/resources/defaults.json` (inside the jar) on the
**first** start only (defaults: agent name Riya, voice cedar, calendar on, emergency off). After that, change it in the
admin dashboard (App settings), SuperAdmin → 🗄 Server, or with `PUT /api/admin/config/<section>`. There is no
`config.json` any more.

## Sign-in code (OTP), idle sign-out, mobile numbers

Category **Sign-in & OTP** in `application.properties` (1 = on, 0 = off; restart the backend after a change):

| Key | Default | What it does |
|---|---|---|
| `otp_enabled_wp` | 1 | Code by WhatsApp to the account's mobile number (`users.country_code` + `users.msisdn`), through `whatsapp.otp-template` (default the approved `ai_message_summary`; `whatsapp.otp-header/-params/-text`) |
| `otp_enabled_sms` | 0 | Code by SMS: not built yet (needs the SMS gateway's format); turning it on alone makes sign-in fail with a clear message |
| `otp_enabled_mail` | 0 | Code by email to `users.email` (needs Email (SMTP)) |
| `test_otp_enabled` / `test_otp_pass` | 1 / 123456 | Test mode: nothing is sent, the code is `test_otp_pass`; the channels are not checked. **Set 0 on a live server.** |
| `otp_valid_minutes` | 5 | How long a code works |
| `session_timeout_minutes` | 5 | Signed out after this many minutes without a request (0 = never); the pages (`session.js`) sign out after the same idle time |
| `country_code_default` | 91 | The country code picked first in every country list |

Flow: POST `/api/login` {username, password} → with OTP on `{otp: true, challenge, sentTo[]}` and no cookie → POST `/api/login/otp`
{challenge, code} → session cookie. POST `/api/login/otp/resend` {challenge} (after 30 s). Sign-up (POST `/api/signup`, now with
`countryCode` + `msisdn`, required) answers the same way. Codes are always 6 digits (numbers only; anything else → 422, not counted as a try; `test_otp_pass` must be 6 digits too). They live in
`login_otps`: `otp` = the code itself, readable for support (`SELECT u.username, o.otp, o.sent_to, o.expires_at FROM login_otps o JOIN users u ON u.id = o.user_id;`),
`code_hash` = what sign-in checks; 5 tries; the row goes when the code is used, after 5 wrong tries or when a new code is sent. Wrong codes count toward the
5-failures sign-in lock. If no channel could send (e.g. no mobile number on the account) sign-in answers 503 with the reason.
`sessions.last_seen_at` is updated on requests (at most every 15 s). Code: `service/SignInService`, `NotifyService.sendOtpWhatsApp/sendOtpEmail`.

## SuperAdmin (role 0)

Roles: **0 SuperAdmin** · 1 admin · 2 user. The SuperAdmin is created on the server only, never from the browser:

1. In `voice_ai_backend/application.properties` (category Accounts & security) add two lines (any username; the password needs at least 6 characters):
   ```
   SUPERADMIN_USERNAME=superadmin
   SUPERADMIN_PASSWORD=<a temporary password>
   ```
   If that username already exists (for example `admin`), it is **promoted** to SuperAdmin and its password stays the same.
2. Restart the backend (`./run.sh`, or `./runScript.sh` from the project folder). `logs/backend.log` says
   `SuperAdmin: created SuperAdmin superadmin` (or `promoted …`).
3. Sign in at `/login.html` with that username and password. You're asked to set your own password; do it.
4. **Delete both `SUPERADMIN_*` lines from `application.properties`** again: the SuperAdmin now lives in the database (`users`, role_id = 0;
   password in `users.password`, changed in 🗃 Database or with `UPDATE users SET password = '…' WHERE role_id = 0`). The file keeps only a
   comment saying so, with the two lines commented out for the next time.

Alternative with SQL (an existing account): `UPDATE users SET role_id = 0, permissions = NULL WHERE username = 'admin';`
The SuperAdmin is an ordinary row in `users` with `role_id = 0`.

**Real passwords in the database (owner's decision, 2026-12-03):** `users.password` holds each user's actual password, and
`password_hash` its scrypt hash, kept in step. To see a password, read `password`; to change it, edit `password` with SQL or the
🗃 Database console (the console updates the hash at once; after a SQL edit the hash follows at the next sign-in). A plain password typed into
`password_hash` (optionally `plain:<password>`) also works. Accounts created before this change get `password` at their next sign-in.
Anyone with database access (or a copy of it: backups, dumps) can read every password, so protect the database and its backups.

What only the SuperAdmin can do (admin dashboard → **🛡 Admins** and **🗄 Server**, plus **🔄 Restart backend** in the header and in the
main page's user menu):

- create admins, edit or delete them, and choose per admin the **dashboard sections** they can open and the **app features** they
  (and, at most, their users) get;
- see every admin with the users they created (`users.created_by`);
- **🗄 Server** page, tabs **⚙️ Settings**, **📜 Live logs**, **🗃 Database**, with buttons **🔄 Restart web app** and **🔄 Restart backend**:
  - ⚙️ Settings: both `application.properties` files (backend and web app) by category. Secrets are never sent to the browser:
    they show as •••• and change only when a new value is typed. Each save keeps the old file in `config-backups/` (gitignored).
    Every `app_config` section as JSON (applies at once). File changes need a restart.
  - 📜 Live logs: backend `backend.log`, `error.log`, `restart.log` and web app `web.log`, `error.log`, `restart.log`, followed live
    (filter, WARN/ERROR only, pause). The viewer's own polls are not logged (`web/QuietFilter`, `?quiet=logs`).
  - 🗃 Database: tables, browse / search / sort / edit / add / delete rows (by primary key), and one SQL statement at a time
    (reads show up to 500 rows). DROP, TRUNCATE, ALTER, RENAME, GRANT, REVOKE, MySQL user changes and UPDATE/DELETE without WHERE
    answer 409 `needsConfirm` until sent again with `confirm: true`. `users.password_hash` typed there is hashed.
- restart the backend: `POST /api/super/restart` starts `./run.sh` in the background, which stops this copy and starts a new one
  (output in `logs/restart.log`). The web app keeps running. The web app restarts the same way (`POST web-admin/restart`).
- Activity log entries: `server.config`, `server.restart`, `db.update`, `db.insert`, `db.delete`, `db.sql` (values and quoted text
  are not logged).

Admins create users (not admins) and choose which app features each user sees, never more than they have themselves. Enforced on
the server: dashboard sections (`ApiFilter`), creating/deleting agents, WhatsApp sending; the rest is hidden in the page.

## Logs

| File | Contents |
|---|---|
| `logs/backend.log` | Everything: every request (`← METHOD path status in N ms`), sign-ins, user actions, OpenAI calls with timings and tokens; at DEBUG also the caller's words, the agent's replies and every SQL statement |
| `logs/error.log` | Warnings and errors only, plus anything the JVM prints itself. Look here first |

Each line: `time(UTC) level [request id] [user] [agent id] class - message`. The request id is also the
`X-Request-Id` response header and is stored in `api_logs` / `activity_logs`, so one id finds a request everywhere.
Files rotate daily into `logs/archive/`. Full guide with all tables and ready SQL queries: **[Troubleshooting.md](Troubleshooting.md)**.

## Data

- MySQL database `ai-agent`: 16 tables (users, sessions, agents, templates, calls, messages, logs…), see Troubleshooting.md.
- Call recordings only on disk: `data/users/<userId>/recordings/<file>`. Back this folder up; never wipe it.

## API

`GET /api/dashboard?days=7|30|90&agent=all|<id>&tz=<minutes east of UTC>` = the user's 📊 Dashboard in one request (DashboardController).

The SuperAdmin is hidden from admins (lists, totals, created by, activity, sign-ins, API stats, template counts; by id → 404 "User not found", `/api/super/*` → 404). SuperAdmin only (404 for everyone else):

| Method | Path | Purpose |
|---|---|---|
| GET / PUT | `/api/super/server-config` | `application.properties` by category, secrets masked / {changes:{KEY: value}, remove:[KEY]} (backup in `config-backups/`) |
| GET | `/api/super/logs?file&from` | `backend.log`, `error.log` or `restart.log` from a byte offset (live viewer) |
| POST | `/api/super/restart` | run `./run.sh` detached (`logs/restart.log`) |
| GET | `/api/super/db/info`, `/api/super/db/tables` | database info / tables |
| GET | `/api/super/db/table/{t}?page&size&q&sort&dir` | a page of rows |
| PUT / POST / DELETE | `/api/super/db/table/{t}/row` | edit / add / delete a row (by primary key) |
| POST | `/api/super/db/sql` | {sql, confirm}: one statement; reads ≤ 500 rows; risky ones → 409 `needsConfirm` until `confirm: true` |

The web app has its own SuperAdmin routes (not here): `GET web-admin/logs`, `GET/PUT web-admin/config`, `POST web-admin/restart`.

All routes are under `/api`, JSON in and out (errors are `{"error": "…"}`). Signed-in requests carry the HttpOnly cookie
`tsa_session`; non-GET requests whose `Origin` host differs from `Host` are refused. The web app sends `X-Agent-Id`
(the agent in use) on every request.

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/login`, `/api/logout` | sign in {username, password, remember} / out |
| POST | `/api/signup` | self sign-up {name, username, email?, password, confirm, remember} |
| GET | `/api/auth-options`, `/api/health` | public: {allowSignup, appName, tagline} / {ok} |
| GET / POST | `/api/me`, `/api/me/password` | who is signed in / change own password {current, next} |
| GET / POST / PATCH / DELETE | `/api/agents[/:id]` | list / create / update / delete agents |
| GET | `/api/templates` | active agent types with their templates |
| GET | `/api/config` | models, voices, languages, emotions, settings of the current agent |
| POST | `/api/settings` | auto-save the current agent |
| POST | `/api/greeting` | the agent's first line (+ cached speech) |
| POST | `/api/chat` | SSE stream: `delta` {text}, `usage`, `error`, `done` |
| POST / GET | `/api/tts`, `/api/tts/stream` | speech (mp3) / streamed speech |
| POST | `/api/transcribe`, `/api/summary` | speech-to-text {text, provider} (optional provider) / call summary {summary, usage} |
| GET | `/api/voices?provider&lang` | voices of a TTS provider: openai, aws (Polly), elevenlabs, cartesia |
| POST | `/api/whatsapp/send` | {to, message}: send a typed WhatsApp message through the approved summary template (`whatsapp.text-*` in application.properties; `whatsapp.text-mode=text` = free text via `/sendTextWhatsApp`, delivered only within 24 hours of the person's last message); also saved in `calls` with channel `whatsapp` |
| POST | `/api/emergency/alert` | {label, keyword}: WhatsApp / email alert to that emergency contact |
| GET | `/api/models` | OpenAI models {chat, stt, tts} (only admins pick models; `POST /api/settings` ignores them for users) |
| GET/POST/DELETE | `/api/playbooks[/:id]` | the user's own playbooks |
| GET/POST/DELETE | `/api/calendar[/:id]`, `/api/calendar/calendar.ics` | meetings the agent booked |
| GET/POST/PATCH/DELETE | `/api/messages[/:id]` | messages callers left |
| GET/POST/DELETE, PUT | `/api/calls[/:id]`, `/api/calls/stats`, `/:id/summary`, `/:id/recording` | call history and recordings (`?channel=call\|chat\|voice\|whatsapp`; stats has `byChannel`) |
| GET | `/api/admin/overview`, `/api/admin/logs`, `/api/admin/logins` | admin: totals, activity, sign-ins |
| POST/GET/PATCH/DELETE | `/api/admin/users[/:id]` | admin: users |
| GET / PUT | `/api/admin/config[/:section]`, `/api/admin/log-level` | admin: app settings, live log level |
| GET, POST/PUT/DELETE | `/api/admin/templates`, `/api/admin/types[/:key]`, `/api/admin/templates[/:id]` | admin: agent types and templates |

## Speech providers and messages

| | Providers | Code |
|---|---|---|
| Speech-to-text | OpenAI, ElevenLabs Scribe, Amazon Transcribe (streaming WebSocket, 16 kHz PCM) | `ai/SpeechService`, `ai/AwsTranscribe`, `ai/Aws` (SigV4, no SDK) |
| Text-to-speech | OpenAI, Amazon Polly (neural), ElevenLabs, Cartesia Sonic | `ai/SpeechService` |
| Call summaries | Email (Spring Mail), WhatsApp (Telemune gateway); Flash SMS later | `service/NotifyService` |
| Emergency alerts | WhatsApp, email (phone contacts are only shown to the caller) | `service/NotifyService` |

Each agent picks its providers (agents.tts_provider / stt_provider). A provider without keys is shown as "not set up";
if a provider fails during a call, speech and transcription fall back to OpenAI so the call keeps going (WARN in the log).
Messages are sent in the background after the call is saved. WhatsApp uses the Telemune gateway:
`POST /sendWhatsApp {"to": "91…", "template": "ai_message_summary", "headerParam": "Conversation Summary", "params": [name, summary], "reply": "Thanks"}`
(tested 2026-11-19; emergency alerts use the same call with `emergency_alert_new`, header "Emergency Alert", params [agent, alert]). The header and the values each template takes are settings in `application.properties` (`whatsapp.summary-header`,
`whatsapp.summary-params`, `whatsapp.emergency-*`). The summary goes as one line of up to ~700 characters.

## Voices

The voice list is `Prompts.VOICES` (id → label). End each label with `(male)` or `(female)`: the web app reads it to show
a male or female cartoon agent on the call page (anything not marked male gets the female one). Adding or removing a
voice needs no change in voice_ai_web.

## Folder

```
run.sh                 build + start            application.properties.example   settings template (copy to application.properties)
pom.xml                Maven build (Java 21, Spring Boot 3.5.6)
db/schema.sql          all tables (IF NOT EXISTS)   db/seed.sql   ready-made agent types + templates
src/main/resources/    application.properties (built-in defaults only), defaults.json (seeds app_config), logback-spring.xml
src/main/java/com/telemune/smartai/
  Bootstrap.java · SmartAiApplication.java
  db/Db.java           schema + migrations + seed on start; SQL helpers (every statement logged)
  web/                 ApiFilter (sign-in, origin check, request ids, api_logs), QuietFilter, Ctx, ApiException, ErrorAdvice
  util/                ConfigFile (application.properties: categories, edit in place, migrate), SecretBox, J
  ai/                  OpenAiClient (chat, speech, transcription), Prompts (system prompt + reply tags)
  service/             Auth, Agent, Template, Playbook, Call, Calendar, Message, AppConfig, Log
  api/                 Auth, Agent, Config, Voice, Data, Admin, Super controllers
Troubleshooting.md     logs, tracing a request, every table, ready SQL queries
data/  logs/  target/  config-backups/  application.properties  (not in git)
```

## Connected calendars

Agents can check free time in, and book into, Google Calendar, Outlook / Microsoft 365 (OAuth; keys `calendar.google.*` and
`calendar.microsoft.*` in application.properties) and CalDAV calendars (Yahoo, iCloud, Zoho, other; app password entered by each user).
Tokens and passwords are encrypted with `CALENDAR_TOKEN_KEY` (application.properties, created on first start). Console steps, security notes and
troubleshooting: [../docs/TelemuneSmartAi-Calendar-Setup.md](../docs/TelemuneSmartAi-Calendar-Setup.md).
