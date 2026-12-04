# TelemuneSmartAi — project guide

A multilingual **AI voice agent** you talk to from the browser with a call button. The caller speaks, the agent
answers out loud with an emotional voice, and every call gets a summary, stats and an optional recording.
Agents can work **for a person** ("Hello, this is Brown, DJ's assistant. DJ isn't available… I can schedule a meeting
or pass a message on"): they book meetings into the calendar and take messages.
Branding: "TelemuneSmartAi", footer "Powered by Telemune © 2027 · Designed by DJ".

## Two applications (read this first)

Split on 2026-11-19 into two self-contained apps (own settings, run script, logs, README, .gitignore) for two teams:

| App | Folder | Port | What it does |
|---|---|---|---|
| **Backend** | `voice_ai_backend/` | `BACKEND_PORT` (8324), `BACKEND_HOST` (127.0.0.1) | Spring Boot 3.5 (Java 21+, Maven). Every `/api` route, MySQL, OpenAI. Own `application.properties`, `db/`, `data/`, `logs/`, `run.sh`, `README.md`, `Troubleshooting.md` |
| **Web** | `voice_ai_web/` | `web.port` (8323) / `web.https-port` (8443) in its `application.properties` | Node 22+, no dependencies. Serves `voice_ai_web/public/` and forwards `/api/*` to `backend.url` (same origin, so cookies and SSE just work). Own `application.properties` (`config.js`), `certs/`, `logs/`, `run.sh`, `README.md` |

- Root keeps only `runScript.sh` (starts both: backend `run.sh` in the background, then web `run.sh`), `README.md`,
  `CLAUDE.md`, `docs/` (product guide) and `backups/`. Each app's `run.sh` works on its own from its folder.
- Separate servers: web `backend.url` → backend address; backend `BACKEND_HOST=0.0.0.0` + `TRUSTED_PROXIES=<web IP>`
  (X-Forwarded-For trusted only from loopback and those).
- The browser only talks to the web app. Signed-out visits to `/`, `/index.html`, `/admin.html` → `login.html`
  (the frontend asks the backend `/api/me`); `/admin.html` is admins only; `/api/*` returns 401 when signed out.
- The old single Node server (`server.js`, `auth.js`, …) was replaced on 2026-11-18; it is in git history
  (commit `1bc7bec` and earlier).

## Settings: two places only (2026-12-02)

- Each app's **`application.properties`** (gitignored; template `application.properties.example`) and the MySQL **`app_config`** table.
  Environment variables with the same names still win. `.env`, `keys.env` and both `config.json` files are gone.
- **Backend** `voice_ai_backend/application.properties` (Spring Boot reads it from the working dir; the one in `src/main/resources`
  holds only built-in defaults): grouped by `# ===== [Name] =====` headers: Server, Database, OpenAI, Accounts & security, Logging,
  Sign-in & OTP, Speech: AWS, Speech: ElevenLabs, Speech: Cartesia, Email (SMTP), WhatsApp, Calendar, Other (`util/ConfigFile.java`:
  `CATEGORIES`, `update()` edits in place + backup, `secret()` masks). Key names unchanged (OPENAI_API_KEY, MYSQL_*, BACKEND_PORT,
  aws.*, calendar.*, whatsapp.*, …). First start: no application.properties but an old `.env`/`keys.env` → `SmartAiApplication.main`
  → `ConfigFile.migrate` merges them (keys.env wins) and renames them `*.migrated-<time>` (they hold secrets; never read/print them).
  `CALENDAR_TOKEN_KEY` is auto-written into it (`SecretBox`). run.sh copies the example when no settings file exists.
  app_config is seeded from `defaults.json` only (agent.defaultName Riya, defaultVoice cedar, calendar.enabled true, emergency.enabled false).
- **Web** `voice_ai_web/application.properties` (`config.js`; CLI `node config.js get <key>`, `migrate`): `web.port`, `web.base-path`,
  `backend.url`, `web.https`, `web.https-port`, `web.https-cert`, `web.https-key`, `web.log-dir`, `calendar.bridge.enabled/port/google/microsoft`.
  Old `config.json` + `.env` migrated the same way. Env wins: PORT, HTTPS_PORT, BACKEND_URL, BASE_PATH, HTTPS, HTTPS_CERT, HTTPS_KEY,
  LOG_DIR, OAUTH_BRIDGE (`off`), OAUTH_BRIDGE_PORT.

## Deployment under a folder

All page addresses are relative (`fetch("api/…")`, `"login.html"`, `"admin.html"`, `"./"`); server.js redirects are relative; the backend
login/signup `next` is `admin.html` / `./`; the calendar sign-in sends the page folder as `origin` and returns relative to it. So the app runs
at `/` or under e.g. `https://tryai.telemune.com/smart-ai/` with no edits when the proxy strips the folder; if the proxy keeps it, set
`web.base-path=/smart-ai`. Never add an absolute `/api`, `/login.html` or `/admin.html` in the pages (UAT WEB-06 checks this).

## Storage = MySQL

- Everything lives in MySQL, database **`ai-agent`** (connection in `voice_ai_backend/application.properties`: `MYSQL_HOST/PORT/USER/PASSWORD/DATABASE`).
  `voice_ai_backend/db/schema.sql` = all tables (IF NOT EXISTS); `db/seed.sql` = ready-made agent types + templates (INSERT IGNORE, so
  admin edits are kept). Both are copied into the backend jar and run on every backend start (`db/Db.java`), which
  also adds missing columns to old tables (`Db.migrate()`). Connections use UTC: every DATETIME is UTC.
- Tables: `roles` (0 superadmin, 1 admin, 2 user) · `users` · `sessions` · `login_attempts` (every sign-in, drives the lockout) ·
  `app_config` (shared settings, one JSON per section) · `agent_types` + `agent_templates` (personas, greetings, scripts) ·
  `agents` + `emergency_rules` (each agent's own setup) · `playbooks` · `calls` + `call_summaries` · `calendar_events` ·
  `messages` (messages callers left) · `activity_logs` (who did what) · `api_logs` (every API request) ·
  `country_codes` (dialling codes for mobile numbers: iso2, name, dial_code, flag, digits).
- Only call recordings stay on disk: `voice_ai_backend/data/users/<userId>/recordings/<file>` (file name in `calls.recording_file`).
- Backups of the pre-MySQL JSON data: `backups/pre-mysql-2026-11-17/`, `backups/pre-login-2026-11-17/`.

## Accounts & roles

- **SuperAdmin (role 0, 2026-11-20)**: lives in the DB (`users` row with role_id 0; password in `users.password`). Since 2026-12-03 the
  application.properties has no SUPERADMIN_* lines, only a comment saying where it is. To create one on a new install: `SUPERADMIN_USERNAME` + `SUPERADMIN_PASSWORD` for one start →
  `Bootstrap` → `AuthService.ensureSuperAdmin` (creates it, must change password; or promotes an existing username). Steps in
  `voice_ai_backend/README.md` → SuperAdmin. Only it: creates/edits/deletes admins, sets `users.permissions` for admins
  ({admin:[sections], app:{feature:bool}}), and the **🗄 Server** page (`#server` in admin.html/admin.js; tabs ⚙️ Settings / 📜 Live logs /
  🗃 Database; buttons Restart web app / Restart backend): both application.properties by category (secrets masked, backups in each app's
  `config-backups/`), one row per setting with help/default/fitting input (`renderCfgFile`/`cfgInput`; known settings not in the file listed
  as "not in the file"), + app_config forms, a field per key (`renderAppCfgSection`, { } JSON toggle). Help for every setting:
  `voice_ai_backend/src/main/resources/settings-help.json` (`util/SettingsHelp` → server-config `known`, /api/admin/config `help`) and the
  web app's `config.js` KEYS + TYPES (→ web-admin/config `known`). **A new setting needs its entry there** (UAT SUP-08 checks); live logs (backend backend.log/error.log/restart.log, web web.log/error.log/restart.log;
  the viewer's polls aren't logged: `web/QuietFilter`, ApiFilter `quiet`, `?quiet=logs`); database console (`api/SuperController`: one
  statement, reads ≤ 500 rows, DROP/TRUNCATE/ALTER/RENAME/GRANT/REVOKE/user changes and UPDATE/DELETE without WHERE → 409 `needsConfirm`
  until `confirm:true`; `users.password_hash` edited there is hashed). Restart = `./run.sh` detached, output in `logs/restart.log`.
  Activity actions `server.config`, `server.restart`, `db.update/db.insert/db.delete/db.sql`. The SuperAdmin is a `users` row with role_id 0. **Hidden from admins** (2026-11-20): `AuthService.superIds/superNames/visibleTo` filter it out of
  /api/admin/overview, users/:id (404), logs, logins, apiStats, template agent counts, `?as=`, `createdBy` and /api/me; `/api/super/*` → 404 for others; no error message names it. `users.created_by` = who created the account.
  Admins create users only and set users' `permissions.app`, clipped to their own (`setPermissions`). `AuthService.effective(user)`
  → `/api/me` `access`; `ApiFilter.adminSectionAllowed` guards `/api/admin/*` per section; `AuthService.can()` guards agent
  create/delete and WhatsApp. Web: `applyAccess()` → `body.no-<feature>` classes; `isStaff` (role ≤ 1) in server.js.
  `permissions.agentTypes` / `playbookTypes` (lists; absent = all, clipped to the giver's own); a user made by an admin never gets more than that admin, even with no list saved (`AuthService.withCreatorLimits` in `userForToken`, `clipTo` in `listUsers`): `AuthService.filterTypes` on
  /api/agents, /api/templates, /api/playbooks; creating/changing to another type → 403. Activity log: `/api/admin/logs?kind=user|admin|auth&user=`
  (`LogService.listActivity`); the dashboard opens on 👤 User activity. Tutorials: `TOURS` items take `needs` / `needsAny`
  (features) and steps `feature`; `tourAllowed()` hides what an account can't use.

- **Real passwords are kept (owner's decision, 2026-12-03):** `users.password` holds each user's actual password, readable in MySQL
  and the 🗃 Database console; `password_hash` (scrypt) is kept in step. Sign-in checks `password` when set (`AuthService.checkUser`),
  else the hash; every save (sign-up, admin reset, change own password, SuperAdmin/first admin) writes both (`storePassword`). Change a password
  by editing `password` (SQL or console; the hash follows at the next sign-in / on console save). A plain value typed into `password_hash`
  (optionally `plain:<pw>`) also works and is copied into `password`. Accounts made before this get `password` at their next sign-in.
- Several `tsa_session` cookies (an old one for a more specific path, e.g. from an earlier install under /smart-ai) → `ApiFilter.validSession` uses the first valid one (2026-12-04, live sign-in loop).
- `/login.html` → POST `/api/login` → HttpOnly `tsa_session` cookie (`app_config.auth.sessionHours`, or `rememberDays`
  with "Keep me signed in"). The sessions table stores only the SHA-256 of the token.
- **Sign-in code (OTP) + idle sign-out (2026-12-03):** backend application.properties [Sign-in & OTP]: `otp_enabled_wp/_sms/_mail` (1/0/0),
  `test_otp_enabled=1` + `test_otp_pass=123456` (nothing sent; channels not checked), `otp_valid_minutes` 5, `session_timeout_minutes` 5,
  `country_code_default` 91 (`service/SignInService`, `publicSettings()` → `/api/auth-options.signIn` and `/api/config.signIn`). POST `/api/login`
  → `AuthService.checkCredentials` → `{otp, challenge, sentTo}` (no cookie) → POST `/api/login/otp` {challenge, code} → `startSession`; `/api/login/otp/resend`
  (30 s). `login_otps` table (`otp` = the plain 6-digit code, readable on the owner's request; `code_hash` checked; 5 tries; wrong codes go
  into login_attempts → lock; not 6 digits → 422, not a try; `SignInService.sixDigits`, test_otp_pass checked on save). WhatsApp code = `NotifyService.sendOtpWhatsApp` via
  `whatsapp.otp-template` (default the approved ai_message_summary; real send tested 3 Dec); SMS not built. Mobile number: `users.country_code` + `msisdn`
  (digits, no leading 0; `AuthService.phone()` checks country_codes + length), required at sign-up, optional in admin Add/Edit user (`#aCc/#aMobile`,
  `#eCc/#eMobile`). Idle: `sessions.last_seen_at` (touched ≤ every 15 s in `userForToken`), and `public/session.js` (index + admin) signs out after the
  same idle time (warning 30 s before, `window.tsaBusy` = live call, keep-alive `api/me?quiet=logs` each active minute) → `login.html?expired=1`.
  Pages pick `country_code_default` first (`defIso()` in app.js). UAT finishes code steps with `test_otp_pass` (Session `raw` skips it).
- **Self sign-up**: "Create account" tab (now with mobile number) → POST `/api/signup` → role 2 (then the code step when OTP is on), signed in. **New accounts start with no agents**
  (also admin-created users and the first admin): `AgentService.resolve()` returns null, the page shows the empty
  state (`body.no-agents`) and opens `#learn/first-agent`. Shown only while `app_config.auth.allowSignup` is true. 5 sign-ups per IP per hour (counted from activity_logs).
- Roles: **1 = admin** (`/admin.html`: every user, agents, calls, recordings, activity log, sign-ins, app settings,
  agent types & templates) and **2 = user** (own agents and data).
- Default account when `users` is empty: **admin / admin@123** (must change it).
- Passwords: scrypt (N=16384, r=8, p=1, 64 bytes) as `scrypt$salt$hash`, the same format as the old Node code, so old
  passwords still work (BouncyCastle `SCrypt`). 5 wrong passwords per username+IP in 5 min → locked (from `login_attempts`).
  Non-GET requests whose Origin host ≠ Host are rejected.
- Deleting a user is a soft delete (`deleted_at`, username freed as `name~deleted-<id>`). The last active admin can't be
  demoted, disabled or deleted. Admin read-only view of another user's data: any GET `/api/...?as=<userId>`.

## Agents, types & templates

- Each user has many agents. The **agent type** (`agent_types`: personal, **secretary = "Call Assistant (for a person)"**,
  support, telecom, hospital, banking, realestate, sales, appointment, collections, survey, hr, tutor, wellness, other) gives the
  default persona (`role`) and **greeting**; `needs_owner` makes "Works for" required; `default_calendar` turns the
  calendar on for new agents.
- **Templates** (`agent_templates`): persona, greeting, goal, steps, rules, summary focus, per type; one per type can be
  `is_default` (pre-selected). An agent points at one (`agents.template_id`), so admin edits reach every agent using it.
- Per-agent persona fields: `owner_name` (works for), `organization`, `owner_availability` (text the prompt uses) +
  `availability_plan` (JSON from the picker: {days:[1..7] Mon=1, from, to, tz, note}), `meeting_minutes` (calendar
  meeting length; NULL = app default), `greeting` (own first line; empty = the template's, else the type's).
- Text may use `{agent}`, `{owner}`, `{org}`; `[[ … ]]` is dropped when a value inside is empty
  (`TemplateService.render`, mirrored by `renderTpl` in app.js/admin.js for previews).
- Prompt role section (`TemplateService.rolePrompt`): user's own playbook > agent template > type role; then
  "You work for {owner}…", availability, description. The greeting goes into the `[call connected]` instruction.
- The page sends **`X-Agent-Id`** on every `/api/` request; `ApiFilter` resolves it (must belong to the user, else
  their default agent) into `Ctx.agent`. `AppConfigService.forAgent()` layers defaults.json ← app_config ← agent ← env.

## Run

```bash
./runScript.sh                    # both: voice_ai_backend/run.sh (bg) then voice_ai_web/run.sh; opens Chrome
NO_OPEN=1 ./runScript.sh          # same, without opening a browser
cd voice_ai_backend && ./run.sh   # backend only (checks Java 21+, builds when src/pom/db changed); ./run.sh --build
cd voice_ai_web && ./run.sh       # web only (checks Node 22+, makes the HTTPS cert, warns if the backend is down)
```

- URL: http://localhost:8323. Ctrl+C stops both.
- **HTTPS for other computers** (mic needs https off localhost): `voice_ai_web/server.js` also serves https on
  `web.https-port` (8443) when `voice_ai_web/certs/server.crt` + `.key` exist (made by `scripts/make-cert.sh`, run by run.sh; it
  remakes them when the machine's IP changes). http://<IP>:8323 page GETs redirect there; localhost stays http. Over https
  the proxy adds `x-forwarded-proto: https` and marks Set-Cookie `Secure`. `web.https=off` / `web.https-port` in voice_ai_web/application.properties. `certs/` is gitignored.
- **Web logs** (`voice_ai_web/logs/`, written by server.js): `web.log` one line per request (http/https, method, path
  without query, status, ms, IP, `[backend request id]`) and `error.log` (backend unreachable, 5xx, server errors), `restart.log` (restarts from 🗄 Server).
- **Backend logs** (`voice_ai_backend/src/main/resources/logback-spring.xml`, times UTC, in `voice_ai_backend/logs/`): `backend.log`
  (everything: every request `← METHOD path status in N ms`, sign-ins, activity, OpenAI calls with timings/tokens, at
  DEBUG the caller words, replies and every SQL statement via logger `SQL`, hashes masked) and `logs/error.log` (WARN+,
  plus anything the JVM prints itself; `GET /api/me` 401 stays INFO). Line = time · level · [requestId] · [user] · [agentId]. The request id (MDC, set in `ApiFilter`) is also the
  `X-Request-Id` header and `api_logs.request_id` / `activity_logs.request_id`. Levels: `LOG_LEVEL`, `SQL_LOG` in application.properties, or
  live via admin `GET/PUT /api/admin/log-level`. Slow SQL > 500 ms and slow requests > 3 s → WARN. Rotated into
  `logs/archive/`. Troubleshooting guide with all tables and SQL queries: `voice_ai_backend/Troubleshooting.md`. New code: log
  actions at INFO, details at DEBUG, never log secrets or the OpenAI key.
- Build only: `cd voice_ai_backend && mvn -q -DskipTests package` → `voice_ai_backend/target/smartai-backend.jar`
  (run it from `voice_ai_backend/`: it reads `application.properties` and `data/` from the working directory; `APP_HOME`).
- Needs `OPENAI_API_KEY` and `MYSQL_*` in `voice_ai_backend/application.properties` (copy `application.properties.example`). That file is the only place for secrets.
- Best in **Chrome or Edge** (live captions use the Web Speech API). The Claude desktop in-app browser blocks the mic.

## File map

```
runScript.sh           Starts both apps (backend run.sh in the background, then web run.sh).
docs/                  TelemuneSmartAi-Guide.md (+ PDF, images/). Keep it in step when features change.
                       TelemuneSmartAi-Deployment.md: files to copy to a server, every setting to change there, proxy, services, go-live checklist.
                       TelemuneSmartAi-Phase1.md: Phase 1 completion (4 Dec 2026): scope, Phase 2 candidates, process flows, dependencies, UAT, sign-off.
                       TelemuneSmartAi-Calendar-Setup.md, TelemuneSmartAi-UAT.md (+ PDFs). PDF rebuild:
                       node docs/md2html.mjs docs/TelemuneSmartAi-Guide.md /tmp/guide.html, then Chrome headless
                       --print-to-pdf=docs/TelemuneSmartAi-Guide.pdf file:///tmp/guide.html

voice_ai_backend/      ── backend team ──
  run.sh               Java check, build when src/pom/db changed, restart an older copy, start, wait for /api/health.
  application.properties(.example)   ALL server settings + secrets by category (MySQL, port, OpenAI, SuperAdmin, logging,
                       AWS/ElevenLabs/Cartesia, SMTP, WhatsApp, calendar). Gitignored (not the example).  .gitignore
  config-backups/      Copies of application.properties kept by 🗄 Server saves (gitignored).
  README.md            Requirements, config, logs, API.   Troubleshooting.md  logs, tracing, every table, SQL queries.
  db/schema.sql        All tables.     db/seed.sql   Agent types + templates (copied into the jar by pom.xml).
  pom.xml              Spring Boot 3.5.6, Java 21, starter-web + starter-jdbc, mysql-connector-j, bcprov (scrypt).
  src/main/resources/application.properties   Built-in defaults only: ports, datasource (UTC), app.home.
  src/main/resources/defaults.json            Default settings (bottom layer; seeds app_config on first start).   logback-spring.xml  logs.
  src/main/java/com/telemune/smartai/
    SmartAiApplication.java   main (runs ConfigFile.migrate first).   Bootstrap.java   seeds app_config, creates the first admin.
    db/Db.java                schema + migrations + seed on start; query/one/count/exec/tx helpers.
    web/ApiFilter.java        sign-in check, origin check, admin-only, ?as=, X-Agent-Id → Ctx, api_logs, request ids.
    web/QuietFilter.java      logback turbo filter: keeps the live log viewer's polls out of the logs.
    web/Ctx.java · ApiException.java · ErrorAdvice.java (every error is JSON {error}).
    util/J.java               JSON/map helpers (rows are Map<String,Object>).
    util/ConfigFile.java      application.properties: categories, read/sections, update in place (+ backup), migrate .env/keys.env.
    util/SecretBox.java       AES-GCM for calendar secrets (CALENDAR_TOKEN_KEY).
    ai/OpenAiClient.java      HTTPS to OpenAI: chat (streamed + plain), speech, transcriptions, models.
    ai/Prompts.java           voices (10), emotions (20), languages (16), system prompt + tag protocol.
    service/                  AuthService, AgentService, TemplateService, PlaybookService, CallService,
                              CalendarService, MessageService, AppConfigService, LogService.
    api/                      AuthController, AgentController (+ /api/templates), ConfigController (config, settings,
                              models), VoiceController (chat SSE, tts, transcribe, summary), DataController (playbooks,
                              calls, calendar, messages), AdminController, SuperController (/api/super/*), DashboardController,
                              CalendarAccountController.
  data/                Call recordings only. Never wipe it.   logs/  backend.log + error.log.   target/  (all gitignored)

voice_ai_web/          ── frontend team ──
  run.sh               Node check, HTTPS cert, restart an older copy, warn if backend down, open Chrome, node server.js.
  application.properties(.example)  web.port, web.base-path, backend.url, web.https*, web.log-dir, calendar.bridge.* (no secrets).
  config.js            Reads/writes application.properties (categories), migrates config.json/.env; `node config.js get <key>`.
  config-backups/      Copies kept by 🗄 Server saves.   .gitignore
  README.md            Requirements, config, HTTPS + trusting the cert, logs, folder.   package.json (no deps, npm run check)
  server.js            Static files + /api proxy + page guard (relative redirects, web.base-path) + https + logs + calendar bridge +
                       SuperAdmin `web-admin/logs|config|restart` (404 for others).
  scripts/make-cert.sh self-signed HTTPS cert → certs/ (remade when the IP changes; --force).
  public/login.html    Sign in + Create account.
  public/admin.html + admin.js   Pill menu (#overview #users #agents #usage #templates #settings #logins #activity; SuperAdmin #admins #server, `route()`):
                       grouped KPI tiles → `openKpi(key)` per-user table (#kpiDialog), users table + ✏️ `openEdit()`
                       (#editDialog), all-agents table, usage per user, 🧩 types & templates, ⚙️ settings, 🔐 sign-ins, 📜 log.
  public/index.html    Layout + CSS (light/dark tokens): top menu, Call view (call card + summary card,
                       conversation, call summaries), Agent studio view (list + tabbed editor), dialogs.
  public/dashboard.js  📊 Insights page (tiles, charts, agents table, lists) from GET /api/dashboard.
  public/app.js        Menu/tab routing, agent picker + summary, persona/availability/emergency editors, call flow,
                       speech in/out, tag parsing, messages, calendar, playbooks, call summaries.
  public/agent-face.js The cartoon agent on the call card: female or male by voice; states, 20 emotions, lip-sync.
  public/themes.js     Site themes (2026-11-20), in <head> of all three pages: 8 themes (violet = the original, ocean,
                       sunset, emerald, gold, corporate, neon, rose), each light+dark colours, a background `motion` and a card
                       entrance (`--tsa-enter`). Sets <html data-site-theme data-motion>, caches in localStorage `tsa-site-theme`,
                       then applies GET /api/auth-options `theme`. Admin → Settings → 🎨 Theme (`renderThemes`/`saveTheme` in
                       admin.js) saves app_config `branding.theme {name, motion}`. branding primary/secondary/tertiary apply
                       only when theme.name = "custom". motion.js draws the style from data-motion (network, waves, aurora,
                       calm, fireflies, stars, grid, bubbles, off).
  public/motion.css + motion.js   Shared motion theme on all three pages: "Network" canvas background (`.net-bg`,
                       z-index -1, drawn by motion.js, colour --net-dot), glass cards rise in + lift on hover,
                       pill menu bar (.topnav, .tabs), bubbles pop in, typing dots (`showTyping()` in app.js while
                       phase = thinking), title shimmer, rings on `.btn-call`; off with prefers-reduced-motion.
  public/telemune-mark.png / telemune-logo.svg   Logo (CSS mask, theme gradient) / favicon.
  certs/  logs/        (gitignored)
```

## API (all served by voice_ai_backend, reached through voice_ai_web)

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/login`, `/api/logout` | sign in (username, password, remember; with OTP on → {otp, challenge, sentTo}) / out |
| POST | `/api/login/otp`, `/api/login/otp/resend` | {challenge, code} → session cookie / a new code (after 30 s) |
| POST | `/api/signup` | self sign-up {name, username, email?, countryCode, msisdn, password, confirm, remember} |
| GET | `/api/auth-options`, `/api/health` | public: {allowSignup, appName, tagline} / {ok} |
| GET | `/api/dashboard?days&agent&tz` | the user's dashboard: totals, previous period, daily by channel, heat, intents, endings, agents, upcoming, messages, recent |
| GET / POST | `/api/me`, `/api/me/password` | who is signed in / change own password {current, next} |
| GET / POST / PATCH / DELETE | `/api/agents[/:id]` | list {agents, currentId, types (with templates)} / create {name, type, templateId, ownerName, organization, availability, description} / update (same + isDefault) / delete |
| GET | `/api/templates` | active agent types with their active templates |
| GET | `/api/config` | models, voices, languages, emotions, `settings` (`currentAgent` = full agent card) |
| POST | `/api/settings` | auto-save the active agent: agent/models/calendar/emergency/**persona** {templateId, ownerName, organization, availability, greeting} → {settings, agent} |
| POST | `/api/chat` | SSE: `delta` {text}, `usage`, `error`, `done` |
| POST | `/api/tts`, `/api/transcribe`, `/api/summary` | mp3 / {text, provider} / {summary, usage} (tts/transcribe take optional provider, model) |
| GET | `/api/voices?provider&lang` | the TTS provider's voices [{id, label}] (labels end in (male)/(female)) |
| POST | `/api/whatsapp/send` | {to, message}: typed WhatsApp message (sent through the approved `ai_message_summary` template, `whatsapp.text-mode`) → {ok, id} or {ok:false, error} |
| POST | `/api/emergency/alert` | {label, keyword}: alert that WhatsApp/email emergency contact |
| GET | `/api/models` | OpenAI models grouped {chat, stt, tts} (cached 10 min) |
| GET/POST/DELETE | `/api/playbooks[/:id]` | {types, saved} / add / delete (the user's own playbooks) |
| GET/POST/DELETE | `/api/calendar[/:id]`, GET `/api/calendar/calendar.ics`, `/:id.ics` | events (POST only when the calendar is on) |
| POST | `/api/calendar/check` | {when: local time or NOW, minutes} → free, or busy with 3 free options |
| GET / POST / DELETE | `/api/calendar-accounts`, `/oauth/{google\|microsoft}`, `/caldav`; GET `/api/calendar-oauth/{p}/callback` | connect the agent's real calendar |
| GET/POST/PATCH/DELETE | `/api/messages[/:id]` | current agent's messages (`?scope=all`, `?status=new\|done`) / add {callerName, callerNumber, urgency, message} / {status} / delete |
| GET/POST | `/api/calls` (`?channel=`), `/api/calls/stats` (+ `byChannel`), `/api/calls/:id` (GET/DELETE), `/:id/summary`, `/:id/recording` (GET/PUT) | history of every channel |
| GET | `/api/admin/overview`, `/api/admin/logs?page&user`, `/api/admin/logins?page` | admin: totals + users / activity / sign-ins |
| POST/GET/PATCH/DELETE | `/api/admin/users[/:id]` | admin: users (PATCH {name, username, email, role, disabled, password}) |
| GET / PUT | `/api/admin/config[/:section]` | admin: app_config |
| GET / PUT | `/api/admin/log-level` | admin: current log levels / change {logger: com.telemune or SQL, level} until restart |
| GET | `/api/admin/templates` | admin: all types + templates (+ how many agents use each) |
| POST / PUT | `/api/admin/types`, `/api/admin/types/:key` | admin: add / edit a type |
| POST / PUT / DELETE | `/api/admin/templates[/:id]` | admin: add / edit / delete a template |
| GET / PUT | `/api/super/server-config` | SuperAdmin (else 404): backend application.properties by category, secrets masked / {changes, remove} |
| GET | `/api/super/logs?file&from` | SuperAdmin: backend.log, error.log, restart.log from a byte offset |
| POST | `/api/super/restart` | SuperAdmin: `./run.sh` detached (`logs/restart.log`) |
| GET | `/api/super/db/info`, `/db/tables`, `/db/table/{t}?page&size&q&sort&dir` | SuperAdmin: database info, tables, a page of rows |
| PUT / POST / DELETE | `/api/super/db/table/{t}/row` | SuperAdmin: edit / add / delete a row by primary key |
| POST | `/api/super/db/sql` | SuperAdmin: {sql, confirm}, one statement, reads ≤ 500 rows, risky → 409 needsConfirm |
| GET / PUT, POST | `web-admin/logs?file&from`, `web-admin/config`, `web-admin/restart` | SuperAdmin, served by voice_ai_web itself (not the backend): web logs, web application.properties, restart |

## The reply tag protocol (important)

```
<intent:refund for caller tune charge><mood:angry><lang:Hinglish>[apologetic] Oh no, sorry about that. [curious] Which number is it?
<intent:end call><mood:satisfied><lang:English><hangup:yes>[grateful] Glad I could help, bye!
```

- `app.js` `readMeta()` pulls `<intent|mood|lang|hangup|calendar|message:…>` out of the stream; `flushSentence()` reads
  `[emotion]` and sends each sentence to TTS. `stripTags()` removes all tags before display/speech.
- `<calendar:TITLE|YYYY-MM-DDTHH:MM|MINUTES|EMAIL>` (calendar on; EMAIL optional) → POST `/api/calendar` {title, when, durationMin, attendee} → 📅 chip (+ ✉ invitation chip). The agent asks name + topic, day/time, **the length** (default only when the caller has none), checks (`<calendar-check:…>`), tells the exact time, asks the email (reads it back), confirms in one sentence and books only after a clear yes.
- `<message:CALLER NAME|CALLBACK NUMBER|normal or urgent|MESSAGE>` → `saveCallerMessage()` → POST `/api/messages` →
  📨 chip; also stored in the call transcript and `stats.messages`. There is no Messages screen for users (removed on
  request); the admin dashboard still counts new messages, and `/api/messages` still lists them.
- `<hangup:yes>` → finish speaking → `hangupDelayMs` → `endCall("caller said goodbye")`.
- The first turn is a hidden `[call connected]` user message; the prompt tells the agent to say its greeting.
- If you change `Prompts.system()`, keep these tags or update the parser.

## Listening, agent setup card, emergency, call flow

- **Barge-in:** while the agent speaks, `startBargeWatch()` keeps a recorder on the mic and `bargeTick()` watches its
  level against an echo floor; `conversation.bargeInMs` of speech above `max(bargeInLevel, floor×3, vad×2.5)` →
  `bargeIn()`: stop speaking/abort the stream, ✋ chip, keep that recording and switch to normal listening (`vadTick`).
- **Instant greeting:** `prepareGreeting()` (on agent load/save and after each call) fetches POST `/api/greeting`
  (agent → template → type greeting; translated once for non-English, cached) and its TTS audio; `startCall()` →
  `speakGreeting()` plays it at once (falls back to the LLM `[call connected]` turn if not ready in 6 s).
  The backend caches generated speech (LRU, 300 lines), so repeated lines cost nothing.
- **Reply speed:** speech is streamed (`GET /api/tts/stream?text&voice&emotion&lang&agentId`, played by an `<audio>`
  while it downloads; `enqueueSpeech()` creates the element so later sentences load ahead); the first chunk of a reply
  may end at a comma (`firstClause()`); `startEarlyTranscribe()` sends the recording after 0.4 s of silence so the text
  is ready when `responseDelayMs` (1000) ends. Measured: ~3.4 s from end of speech to the agent's voice with gpt-4.1-mini (the
  default since 2026-11-18; ~4.2 s with gpt-5.5, ~6.5 s before these changes).
- **Silence re-ask:** `conversation.silenceRetrySeconds` (8) / `silenceRetries` (2) in app_config (Admin → App settings).
  `vadTick()` → `silencePrompt()` sends a hidden `[no response]` turn; after the re-asks `[no response, end call]` and
  `state.silenceEnding` hangs up after that goodbye even without `<hangup:yes>`. Markers are filtered out of summaries.
- **Talk by** (bottom of the Conversation card in `#talkDock`, `#talkModes`, `state.mode`, `renderTalk()`; the call card is as before): 📞 Web call (default, the live call) ·
  💬 Live chat (`#chatForm` → `startSession("chat")` + `sendUserText`, text only) · 🎤 Voice chat (`#holdBtn` hold-to-record →
  `transcribe()` → `sendUserText`; `voiceMode()` lets `enqueueSpeech/speakNext` speak outside a call; drawViz fakes the
  lip-sync level without the call's analyser) · WhatsApp (`#waSend` → POST `/api/whatsapp/send {to, message}` →
  `NotifyService.sendText` → by default the approved template (gateway `/sendWhatsApp`, `whatsapp.text-template/-header/-params`, values
  recipient = `whatsapp.text-recipient`, message), because WhatsApp drops free text outside the 24-hour window; `whatsapp.text-mode=text` uses `/sendTextWhatsApp {to, message}`; answers {ok, id} / {ok:false, error}). Chat sessions
  greet first (text from /api/greeting; voice chat speaks it) and End & save → `summarizeCall()` (endedBy "live chat" / "voice chat").
  `setTalkMode(m)` ends what's running first (call → `endCall`, chat → `endSession`), then `clearChat()`; Start call switches back
  to Web call. Voice chat: `#vcMute` (`state.vcMuted`: mic tracks off, hold disabled) + red `#voiceEnd`; `summarizeCall()`
  snapshots startedAt/tokens/playbook first because the page may already be on the next channel while it saves.
  Mobile numbers: `country_codes` table (seed.sql, India first; /api/config.countryCodes) → `fillCc()`, `fullNumber()`, `splitNumber()`
  for the WhatsApp send box and the Tools → Call summaries WhatsApp number.
  The old "type a message to test" box is gone (Live chat replaces it).
- **Call card agent** = a cartoon person with a headset (`voice_ai_web/public/agent-face.js`, SVG in `#avatar`), **female**
  (long hair, lashes, blouse) for every voice not labelled male, **male** (short spiky hair, wider jaw, shirt + tie) when the voice's label in
  `Prompts.VOICES` says "(male)" (`characterFor(label)`; no voice list in the web app, so new voices just need the label).
  `drawViz()` calls `AgentFace.setCharacter(<selected voice option text>)`
  (switches at once when the voice changes) and `AgentFace.frame(ts, {phase, emotion, level, muted})` every frame. idle: breathes/blinks/glances ·
  listening: leans in, brows up, sound waves at the ear (eyes down when muted) · thinking: tilt, looks up, thought bubbles ·
  speaking: mouth opens with the analyser level (lip-sync), head bobs. `FACE` maps all 20 agent emotions (smile, brows,
  tilt, one brow up, blush, eye size, mouth width; caller moods via `ALIAS`); glow behind = `--emo` colour × `--level`. **Agent bubbles** show only
  "Name · time · ⏱ reply" (`renderTiming()` writes `.meta`; details in its title); no emotion chips on agent bubbles.
- **Speech providers** (2026-11-19): STT `openai | elevenlabs | aws` (agents.stt_provider + stt_model), TTS
  `openai | aws | elevenlabs | cartesia` (agents.tts_provider + tts_model; voice = the provider's voice id, VARCHAR(64)).
  Backend `ai/SpeechService` (HTTP to each; `providers()` = set-up flag from application.properties, models, supported base languages
  → `/api/config.providers`; `voices(provider, lang)` → GET `/api/voices`), `ai/Aws` (SigV4), `ai/AwsTranscribe`
  (Transcribe streaming over a pre-signed WebSocket, event-stream frames; the browser sends 16 kHz WAV: `toWav16k()`).
  `/api/tts`, `/api/tts/stream` take optional `provider`/`model`; any provider error falls back to OpenAI (header
  `X-Speech-Fallback`, WARN log). `/api/transcribe` takes `provider`; failures fall back to OpenAI. Web: `#sttProv`/`#ttsProv`,
  AWS voice list (`pollyVoices`): for any English language all English Polly voices (own variant first, e.g. Kajal for en-IN, Gregory still listed);
  `IncludeAdditionalLanguageCodes=true` so bilingual voices (Kajal) appear under Hindi. Agents default to English (India) since 2026-11-23 for Indian callers.
  `fillSttModels/fillTtsModels`, `renderLangs()` (LANGS has 39 languages with speaker counts; only those both providers
  support, most spoken first), `renderVoices()`. Only OpenAI voices take emotion instructions.
- **Connected calendar (2026-11-20):** `calendar_accounts` (one per agent; provider google | microsoft | caldav + label yahoo|icloud|other (old rows may say zoho);
  `secret` = AES-GCM via `util/SecretBox`, key `CALENDAR_TOKEN_KEY` in application.properties, auto-written). `service/CalendarSyncService` (OAuth with PKCE,
  token refresh, Google events list (busy) + insert (scope calendar.events only), Graph calendarView/events, CalDAV discovery/REPORT/PUT, `check()` = provider busy + app events +
  availability plan → free or busy + 3 suggestions, `book()` re-checks), `api/CalendarAccountController`. Keys in application.properties
  `calendar.google.*`, `calendar.microsoft.*` (tenant consumers; old names `google.oauth.*`/`outlook.oauth.*` also read), `calendar.oauth.redirect-base`. Agent flow: `<calendar-check:LOCAL|MIN>` (or `NOW` =
  `calendar.immediate-minutes` in the backend application.properties, default 5, all agents; since 2026-12-03, no longer app_config or per agent:
  `agents.calendar_immediate_min` is unused, the calendar pop-up only shows it in `#calNowNote`) → app `checkCalendarSlot` → hidden `[calendar check: FREE|BUSY …]`
  sent after the speech (`sendCalendarNote`, `state.calNote`) → confirm with the caller → `<calendar:…|EMAIL>`; invitation: Google `attendees` + `sendUpdates=all`, Outlook `attendees`, iCloud ATTENDEE (server sends), Yahoo/other/no calendar → app emails an .ics (`NotifyService.sendInvite`); `calendar_events.attendee_email` → POST /api/calendar {when} (201 / 409 + options →
  `[calendar booking failed: …]`). Return address: `calendar.google.redirect-uri` (exact; local = `https://localhost:8080/voiceAi/voiceApi/calendar/oauth2/callback` via the web
  app's sign-in bridge `calendar.bridge.*` (web application.properties) → `/api/calendar-oauth/<p>/callback`; live = the tryai address + a server rule for state
  prefix `tsa-`), `calendar.oauth.return-url` (empty = the page that started it). Setup guide: `docs/TelemuneSmartAi-Calendar-Setup.md`.
- **🧰 Tools tab** = Calendar + Emergency + Playbook + Call summaries (`TOOL_SECTIONS`; old `#agents/calendar|emergency|playbooks`
  links open Tools at that section). Emergency contacts: phone | whatsapp (banner opens wa.me) | email; WhatsApp/email
  contacts also get a server alert once per call (POST `/api/emergency/alert` → `NotifyService.emergency`). Call summaries:
  `agents.notify` JSON {whatsapp:{on,to}, email:{on,to}, sms} (`notifyPayload()`); after POST `/api/calls` the backend sends
  them in the background (`NotifyService.callSummary`: Spring Mail via spring.mail.*, WhatsApp via the Telemune gateway
  `POST /sendWhatsApp {to: digits, template, headerParam, params[], reply}`; ai_message_summary = header "Conversation Summary",
  params [recipient (owner, else agent), brief (summary on one line)]; emergency_alert_new = header "Emergency Alert",
  params [agent, alert (one line: keyword, agent, owner, time, contact)]; whatsapp.* in application.properties). All tested 2026-11-19. Flash SMS is shown but off (later). `/api/config.channels` says what's set up.
- **Speaking speed:** `agents.speech_speed` (0.5–2.0; `agent.speechSpeed` in settings), set with the `#speedRange` bar beside
  ▶ Play `#previewBtn` (`.play-speed`) in Voice & AI; applied as `audio.playbackRate` (pitch kept) to every sentence and the preview.
- **Models are admin-only** (2026-11-20): `.admin-only` (STT/TTS model, LLM) hidden unless `body.is-admin` (role 1).
  `POST /api/settings` from a non-admin drops models.chat/tts/stt and sends `resetModels` → agent chat/tts/stt model + stt_engine
  NULL (app defaults); `/api/tts` ignores a non-admin's `model`; `SpeechService.ttsModelFor/sttModelFor` give the provider's
  default model when the stored one belongs to another provider.
- **AWS/other speech requests:** `SpeechService` uses HTTP/1.1 (Polly refused parallel HTTP/2 streams), at most 4 at once per
  provider (`slots`), one retry on a dropped connection; an agent with no voice of its provider gets `defaultVoice()` (first one).
- **Emergency numbers:** `#emgCc` / `#naEmgCc` (`fillEmgCc`: ☎ Local + `country_codes`), `emgNumberValue()`: phone = "+CC number"
  or a local short number, WhatsApp = "+CC mobile" (`fullNumber`), email = address.
- **Agent setup tabs, 2026-11-20 layout:** Profile: `#pDesc` is "Others", no first-line preview (`#pPreview` only warns when
  Works for is missing). Voice & AI: `.va-grid` cards (STT `#sttProv`, TTS `#ttsProv`, LLM `#llmSel` admin / `#llmDefault` user,
  `.user-only`), `.va-voice` (language, voice, `.play-speed` with ▶ `#previewBtn` on the right). Availability: `#av247`
  (`setAllDay`, plan.allDay, 00:00–23:59), `#avHol` + `#avHolCountry` (plan.holidays {on, country}), `#avOffDate/#avOffAdd/#avOffList`
  (plan.offDates, future only), `planToText()` shared with the wizard (`#na247`, `#naHol`). `agents.owner_availability` is VARCHAR(600).
  Tools: calendar = switch + `#calAppBtn` → `#calDialog` (`agents.calendar_app` google|outlook|yahoo|apple|other, settings
  calendar.app; `calAddLink()` one-click add URLs per event). The pop-up only connects (2026-12-03): step 1 tiles Google · Outlook · Yahoo ·
  iCloud · Other (CalDAV; Zoho etc. go here), step 2 sign-in or app-password steps (`CAL_PROVIDERS[].steps`); no meeting list (the old `loadCalendar`/`calAddLink` list code was removed 2026-12-03; meetings are in 📊 Insights → upcoming and `/api/calendar`). Emergency = `.emg-grid`
  (form left, `renderRules()` → `.emg-card` with ✎ edit / 🗑 on the right). Summaries = `.nf-card` channel cards (`:has(input:checked)` glow).
- **Animated inputs** (motion.css): focus = `box-glow` ring + lift, hover tint, placeholders `ph-breathe`; off with reduced motion.

- Listening: per-utterance MediaRecorder + VAD → `/api/transcribe`; browser recognition only for live captions
  (`showLive()`) / fallback. Caller's live bubble: `liveBubble()` (made when speech starts: 🎙 `.live-mic` ripples scaled
  by `--lv` from `vadTick`, "Listening…"), `setLiveWords()` writes captions word by word, `finalizeBubble()` in
  `commitUtterance()` puts the accurate text in place, `.fix` flashes changed words. No "corrected" chip. (2026-11-23) The early
  transcription (`startEarlyTranscribe`, after 0.4 s of silence) is kept unless ≥150 ms of new speech follows (`spec.after`); an empty early result
  → the full recording is transcribed; a failure → one retry; still nothing → live captions with a "⚠ not double-checked" chip. `/api/transcribe`
  hint adds `VoiceController.vocabulary()` (agent/owner/org names, booking words, spoken emails). Tested: OpenAI + English (India) is the most
  accurate for Indian callers; "Browser captions only" is never corrected. The agent replies after `conversation.responseDelayMs` of silence.
- **🧭 Guides = help center (2026-12-04, owner's choice after trying ⓘ hints instead; that was rolled back):** `#learn` → `showTutorial()`
  renders `HELP` cards (same ids as TOURS; `HELP_ORDER`, `HELP_GROUPS` chips `#helpChips`, search `#helpSearch`, `helpUi`): title + meta +
  3–5 steps (**bold**, *italic*) + 👁 **Show me where** → `showMe(id)`: `show.go()` (goTab/goCall/goDash, closes Guides), waits for the
  target to be visible and to stop moving, outlines it (`.tour-ring.spot-ring`, follows it every frame) with `.spot-tag` (`show.note`),
  gone after 3.5 s or the next pointerdown/key/wheel/touchmove (`clearSpot`). ▶ Step-by-step tour → `startTour(id)` (kept). A new topic
  needs a TOURS entry and a HELP entry. Phones: header/topnav may scroll sideways instead of widening the page (≤700px).
- **Tour card is draggable** (2026-12-04): `tourDraggable(card)` (pointer events, not on buttons, `touch-action: none`), `tourCtx.drag` kept for the whole tour and used by `tourTick` via `placeTourCardAt` (kept on screen); double-click on the `.tc-kicker` line (checked by position) → automatic again.
- **Guided tours** (▶ from a Guides card; `TOURS` array in
  app.js; each step has `target` (selector/array/fn), `title`, `text`, and `done()` (auto-advance when the user did it) or
  Next; also `ready`, `clickIn`, `before` (goTab/goCall), `warn`. Engine: `startTour` → `tourGo` → `tourTick` (200 ms:
  ring `.tour-ring` + card `.tour-card` placement, "Show me again") → `finishTour` (done ids in localStorage
  `tsa-tours-<userId>`, offers the next tour). Users with no agents get `startTour("first-agent")` on load. first-agent has one step per wizard control (profile, Voice & AI: STT, TTS, language, voice, speed, ▶ Play; availability; tools) and ends each wizard page with a step on `#naNext` (`done` = the wizard moved on), because a step with only `done` shows no Next button (2026-12-04). Keep the
  tours in step when element ids or flows change. 13 tours: first-agent, dashboard, call, channels, persona, voice, availability,
  calendar (pick → connect → how it books), emergency, playbook, delivery, summaries, account (+ sign-in code / idle sign-out from
  `state.signIn` = /api/config.signIn). Last checked 2026-12-03: every target selector exists (check: extract the `#id`/`.class`/`for=`
  parts of each target from TOURS and grep index.html + app.js).
- **📊 Insights** (2026-11-20, `#dashboard`, `voice_ai_web/public/dashboard.js`, `#dashView` / `.db-*` CSS in index.html): the
  start page after sign-in (no hash → `startView()`: dashboard if `allowed("dashboard")` and the user has agents, else call).
  One request: GET `/api/dashboard?days=7|30|90&agent=all|<id>&tz=<min>` (`api/DashboardController`): totals + previous
  period, daily per channel (+ seconds, tokens, avg reply), weekday×hour heat (browser time zone), top intents (from
  `calls.stats.intents`), how conversations ended, agents (spark, avg reply, meetings, last), upcoming events, messages,
  recent calls. Charts are plain SVG with hover tooltips; channel colours `--ch-call/-chat/-voice/-wa`. Feature
  `dashboard` in APP_FEATURES (admins can switch it off → `body.no-dashboard`). ✕ on Agent studio / Tutorials returns to
  `backPage()` (the last of dashboard/call). Tour "dashboard".
- Top menu buttons (`.topnav`): **💬 Conversations** (`#call`), **🤖 Agent studio** (`#agents/<tab>`, hash routing,
  `route()` in app.js). Agent studio (`#manageView`) is a pop-up window (`#agentsModal`) over the call page; ✕, Escape or a
  click outside closes it (back to `#call`). Dialogs opened from it (New agent, type change, playbook) sit on top.
- **Agent card on Conversations (2026-11-20):** AI models = `.mtag` STT / TTS / LLM with the provider (admins see the model on
  hover); **Tools** chips in `#sFeats`: 📅 Calendar, 🚨 Emergency, 📘 Playbook (name, or "＋ Add a playbook"), each opening
  Agent studio → Tools at that section (`showTab` scrolls, flashes `tool-focus` and focuses its first control). `#pbPick` stays
  hidden in the DOM for app.js. Empty conversation = `.chat-demo` looping bubbles (`EMPTY_CHAT`), removed by the first message.
- Call page = basic info only: agent picker (`#agentPick`) on the call card, then the summary card (works for,
  organization, availability, language · voice, AI models, playbook picker `#pbPick` + ✕ `#pbClear` (removes it from the agent), feature chips). ✎ Edit agent →
  `#agents/profile`. Keep it simple: anything that edits an agent belongs in Agent studio.
- **New agent wizard** (`#agentDialog`, `openAgentDialog()`): steps `NA_STEPS` = the Agent studio tabs: profile → voice ("Voice & AI";
  ▶ Play `#naListen`: `fetchSpeech(text, emotion, {voice, language})`, works before the agent exists, beside the `#naSpeed` bar) →
  availability → tools (`.na-tools`: calendar on/off, emergency with `#naEmgCc`, playbook `#naPbs` / `na.playbookId` hiding playbooks
  another agent already uses, call summaries `#naNfWa`/`#naNfMail` → copied into `#nfWa…` on create) → review. (2026-12-04) Tools match Agent studio: `#naAddPb` ＋ Add opens the playbook window with `dlg.forWizard` (the new playbook goes to `na.playbookId`, not the open agent); calendar on → `openCalDialog()` right after create (an agent must exist to connect); `#pbDialog`/`#calDialog` z-index 60 sit on top of the wizard; Escape closes only the top dialog. (2026-12-04, later) The wizard's Tools page uses Agent studio's markup (`.tools-panel` + `.tool-sec` `.na-tool-cal/-emg/-pb/-nf`, ids `naCal…`, `naNf…`; CSS rules for `#toolPlaybooks`/`#toolSummaries` also match `.na-tool-pb`/`.na-tool-nf`); `renderNaTools()` = On/Off notes + `#naCalBtn`. Calendar switch → `openNaCalDialog()` (`calWizard` mode of the same pop-up, `calAcc()`/`calHeaders()` = the new agent's account and `X-Agent-Id`): connecting first saves the agent (`naEnsureAgent()`, `na.early`; ✨ Create then PATCHes the profile instead of a 2nd POST; Cancel → DELETE it, cascades its calendar_accounts row). CalDAV: POST /api/calendar-accounts/caldav at once (Yahoo/iCloud need a full email, `CAL_EMAIL`). Google/Outlook: `naCalOauth()` opens a small window synchronously (`tsaCalSignIn`), sets its URL after POST …/oauth/<p>; back on ?cal=… that window posts on BroadcastChannel `tsa-cal` (top of app.js), the New agent window acks (`tsa-cal-ack`) and reloads the account, the window closes (`calHandledElsewhere` stops calendarReturn there). Switch rule: on only with a connected calendar: closing the pop-up without one switches `#naCal` off; in Agent studio `calJustOn` (just switched on, or a failed sign-in return) → closing without a connected account switches `#calToggle` off and saves. The type's default_calendar no longer switches the wizard's calendar on. Emergency: the wizard reuses the Agent studio editor (`#emgAdd`): `openAgentDialog` → `emgUseWizard(true)` moves it into `#naEmgHost` and `emgRules()` = na.rules (no autosave); close / Create → `emgUseWizard(false)` moves it back. Next with emergency on and no saved contact → error. Profile's agent type is a dropdown `#naType`
  (+ `#naTypeDesc`) (`naGo(n)`, `naCheck(step)`, step list `#naSteps` + bar `#naFill`, review `#naReview` with Edit links).
  Create: POST `/api/agents` (profile; `na.created` stops a duplicate on retry) → `switchAgent()` → copy the wizard's
  voice/speed/availability/calendar/emergency into the Agent studio controls → `autoSave()` → `prepareGreeting()`, with the
  progress bar `#naProgress`; then `#call`. Tour "first-agent" walks every step. Keep it in step with the Agent studio tabs.
- Agent studio = agent list (`#agentChips`, ＋ New agent) + the setup card with tabs: Profile (agent type `#pType` →
  approval dialog `#typeDialog` → PATCH `/api/agents/:id {type}`, which resets template, greeting, description,
  playbook, works for, organization, availability, calendar and emergency to defaults in one transaction (keeps name,
  language, voice, models), then the form reloads; template, works for,
  organization, what it's for, greeting + preview) · Voice & AI · Availability (day buttons, from/to, time zone, note) ·
  Tools (calendar switch + events, emergency, playbook, call summaries). No meeting-length picker any more (app default). Hero: name, 💬 Conversations, ☆ Default, 🗑.
- Everything auto-saves (no Save button; `markDirty()` → `autoSave()` → POST `/api/settings`; persona payload carries
  description, availability text + availabilityPlan; calendar carries defaultDurationMin).
- Emergency contacts `{label, type: phone|email, number, keywords[]}` per agent (`emergency_rules.contact_type`);
  browser `detectEmergency()` → banner with tel: or mailto:; the prompt says "call" or "email".
- Call flow: `startCall` → greeting turn → listen → `sendUserText` (SSE) → `speakNext` → `afterAgentTurn` → `endCall`
  → `summarizeCall` → POST `/api/calls` (+ PUT recording).
- **Conversation summary box** (`#convSum`, `setConvSum(icon, text, turns, done, {full, stats, links})`): replaces the old
  intent/mood/lang/avg-reply tiles. `updateInsights()` shows 🎯 the latest intent + turns; `summarizeCall()` puts 📋 `shortSummary()`
  (the "Summary:" line, clamped to 3 lines) there, and More ▾ (`toggleConvSum`) shows the full summary, stats and downloads.
  No summary card is added to `#msgs` any more. Zoom − / 100% / + (`setChatZoom`, 60–160 %, `--chat-zoom` on `.msgs > *`,
  localStorage `tsa-chat-zoom`).
  WhatsApp pane: row 1 `#waCc` + `#waTo`, row 2 `#waText` + `#waSend` (`.wa-line`).
- **Call summaries = every channel** (2026-11-19): `calls.channel` = call | chat | voice | whatsapp (`CallService.CHANNELS`; POST
  `/api/calls` takes `channel`, else derived from endedBy; old rows backfilled in `Db.migrate()`). `/api/whatsapp/send` also stores
  a record (`CallService.saveWhatsApp`: stats {to, status, messageId, error}, endedBy sent/not sent). Web: `#histFilter` chips
  with counts from `stats.byChannel`, `state.histChannel` → `/api/calls?channel=`, `CHANNEL` map gives each row a `.ch-badge`;
  `openCall` shows a WhatsApp record as to/sent instead of call stats.

## Settings reference (MySQL `app_config`; `defaults.json` only seeds it)

Edit in the admin dashboard, SuperAdmin → 🗄 Server, `PUT /api/admin/config/<section>`, or SQL. Per-agent values live in `agents`.
Sections/keys: `branding.*` (appName, tagline, footer, logo, favicon, theme.primary/secondary/tertiary) ·
`agent.defaultName/defaultLanguage/defaultVoice/maxReplyWords/maxAgentsPerUser/defaultPlaybookId` ·
`models.chat/tts/reasoningEffort/maxReplyTokens/maxSummaryTokens` · `speechToText.engine/model/vadThreshold/minSpeechMs/maxUtteranceSeconds` ·
`conversation.responseDelayMs/hangupDelayMs/historyTurnsSentToModel` · `history.pageSize/maxRecordingMB` ·
`calendar.enabled/defaultDurationMin` · `emergency.enabled/rules[]` · `auth.allowSignup/sessionHours/rememberDays`.
Overrides in backend application.properties (or env): `OPENAI_MODEL`, `OPENAI_TTS_MODEL`, `OPENAI_REASONING_EFFORT`, `BACKEND_PORT`, `BACKEND_HOST`. Web: see Settings above.
New tunables: `defaults.json` (+ `publicConfig()` in AppConfigService if the browser needs it) and a help entry in `settings-help.json`.

## Menu names (2026-11-20)

Shown names ≠ hash routes: 📊 Insights = `#dashboard`, 💬 Conversations = `#call`, 🤖 Agent studio = `#agents/<tab>`,
🧭 Guides = `#learn`. Admin menu: 📈 Usage = `#usage`, 🧩 Agent types = `#templates`, 📜 Activity log = `#activity`.

## Conventions & preferences (from the project owner)

- **Git: commit the current state before every change, then commit the change** — everything must be recoverable.
  Never commit any `application.properties` (only the `.example`), `*.migrated-*`, `.env`, `config-backups/`, `voice_ai_backend/data/`, `backups/`, `*/logs/`, `voice_ai_backend/target/`, `voice_ai_web/certs/`.
- Keep the two apps separate: the web app never reads backend files (only `backend.url`), the backend never serves pages.
  A new setting goes in the app that uses it (its `application.properties.example` in the right category, and README),
  or in app_config (`defaults.json`). No other settings files.
- Settings and data go in MySQL. New tables/columns go in `db/schema.sql` (IF NOT EXISTS); for a new column on an
  existing table also add it to `Db.migrate()`. New ready-made types/templates go in `db/seed.sql`.
- Backend = Spring Boot (JdbcTemplate, no JPA); frontend = plain HTML/CSS/JS, no framework, no build step, no npm deps.
- Agent replies must sound **human and short**: 1–2 sentences, one question at a time, no bot phrases, no lists.
- Provider is **OpenAI** (owner's choice). Don't switch unless asked.
- Keep the light/dark theme working: colours are CSS variables (`--c1/--c2/--c3`, `--grad`). Don't hard-code colours.
- Don't delete anything in `voice_ai_backend/data/` while testing — clean up only what your test created.

## Testing tips

- **UAT (2026-11-20, last full run 2026-12-04 (Phase 1): 79 passed, 0 failed, 0 skipped with UAT_SUPER_USER/PASS and --ai):** `node uat/run-uat.mjs` = 79 API acceptance tests (MySQL settings read from
  `voice_ai_backend/application.properties`; SUP-01…06 need `UAT_SUPER_USER/PASS`) with its own tester accounts (`uat.*.<run>`, deleted at the
  end; `--keep`, `--cleanup <run|all>`, `--ai`, `UAT_SUPER_USER/PASS`). Plan, screen checks, manual cases, known issues and
  sign-off: `docs/TelemuneSmartAi-UAT.md` (+ PDF). Reports in `uat/reports/` (gitignored). Add a case there for every new feature.

- Backend: `cd voice_ai_backend && ./run.sh --build` (or `mvn -q -o -DskipTests package`), then restart with `./runScript.sh`.
  Web syntax: `cd voice_ai_web && npm run check`.
- API tests with curl against `http://127.0.0.1:8324` and a cookie jar (sign up a throw-away user and delete it after:
  `DELETE FROM users WHERE id=…` cascades its agents, calls, messages and events; also clear its activity_logs,
  api_logs, login_attempts and `voice_ai_backend/data/users/<id>/`).
- In the in-app browser the mic is blocked. Drive turns with `sendUserText("…")` after seeding `state.history`, or
  stub the mic before Start call:
  ```js
  navigator.mediaDevices.getUserMedia = async () => { const c = new AudioContext(); const d = c.createMediaStreamDestination(); c.createOscillator().connect(d); return d.stream; };
  ```
- Chat/summaries/TTS cost real OpenAI tokens — keep test calls short and delete them afterwards.
