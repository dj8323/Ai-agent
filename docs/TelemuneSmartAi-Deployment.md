# TelemuneSmartAi: deploying on a server

What to copy to a server, what to change there, and what to check before going live. Last checked: 3 December 2026.

## 1. What runs

| Part | Folder | Runs as | Port | Talks to |
|---|---|---|---|---|
| **Backend** (API) | `voice_ai_backend/` | `java -jar target/smartai-backend.jar` (via `run.sh`) | `BACKEND_PORT` 8324 | MySQL, OpenAI, AWS / ElevenLabs / Cartesia, WhatsApp gateway, SMTP, Google / Microsoft calendars |
| **Web** (pages + `/api` proxy) | `voice_ai_web/` | `node server.js` (via `run.sh`) | `web.port` 8323 (http), `web.https-port` 8443 (https) | the backend only (`backend.url`) |
| **MySQL 8** | – | database `ai-agent` | 3306 | – |

The browser only talks to the web app. The two apps can run on one server (default) or on two servers.
Every table is created or updated by the backend itself on each start (`db/schema.sql`, `db/seed.sql`, `Db.migrate()`):
no SQL has to be run by hand, the MySQL user only needs all rights on its database.

## 2. Requirements on the server

- Java 21+ and Maven 3.9+ (only to build; or build on another machine and copy the jar), Node.js 22+, MySQL 8, `curl`, `openssl`, bash.
- Outgoing HTTPS from the backend to: `api.openai.com`; the WhatsApp gateway (`whatsapp.base-url`); the SMTP server;
  `*.amazonaws.com` (if AWS speech), `api.elevenlabs.io`, `api.cartesia.ai` (if used); `oauth2.googleapis.com`,
  `www.googleapis.com`, `login.microsoftonline.com`, `graph.microsoft.com`, `caldav.icloud.com`, `caldav.calendar.yahoo.com` (if calendars are connected).
- A real HTTPS certificate for the public address (the microphone only works on https or localhost).

## 3. Files to copy

The easy way is the ready package: `SmartAIApps.zip` (made from git, without secrets, data or logs:
`backend/` = `voice_ai_backend`, `frontend/` = `voice_ai_web`, `db/setup-db.sh` creates the database and its user).
Or copy these from git:

| Copy | Why |
|---|---|
| `voice_ai_backend/pom.xml`, `src/`, `db/` | source to build the jar (`db/*.sql` are packed into it) |
| `voice_ai_backend/run.sh` | checks Java, builds when the source changed, starts, waits for `/api/health` |
| `voice_ai_backend/application.properties.example` | template for the server's `application.properties` |
| `voice_ai_backend/README.md`, `Troubleshooting.md` | reference |
| `voice_ai_web/server.js`, `config.js`, `package.json`, `public/` | the web app (no `npm install` needed) |
| `voice_ai_web/run.sh`, `scripts/make-cert.sh`, `application.properties.example` | start script, self-signed cert maker, template |
| `runScript.sh` | optional: starts both on one machine |
| `docs/` | user guide, calendar setup, UAT plan, this file (optional) |
| `uat/run-uat.mjs` | optional: acceptance tests after the install |

**Never copy** from a development machine: any `application.properties` (holds that machine's secrets), `*.migrated-*`,
`config-backups/`, `logs/`, `voice_ai_web/certs/`, `voice_ai_backend/target/` (build it there), `backups/`, `uat/reports/`.
`voice_ai_backend/data/` (call recordings) only when you are moving an existing installation, together with its database.

## 4. What to change on the server

### 4.1 `voice_ai_backend/application.properties` (copy the `.example`, then fill in)

| Category | Setting | Set it to |
|---|---|---|
| Server | `BACKEND_HOST` | `127.0.0.1` when the web app is on the same server; `0.0.0.0` when it is on another one |
| Server | `TRUSTED_PROXIES` | the web server's IP when the apps are on two servers (else empty) |
| Server | `BACKEND_PORT` | 8324 unless taken (then also change `backend.url` in the web app) |
| Database | `MYSQL_HOST`, `MYSQL_PORT`, `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_DATABASE` | the server's MySQL (user from `setup-db.sh`, not root) |
| OpenAI | `OPENAI_API_KEY` | the live key. `OPENAI_MODEL` etc. stay empty (models are set in Admin → Settings) |
| Accounts & security | `SUPERADMIN_USERNAME` / `SUPERADMIN_PASSWORD` | only for the first start of a new install (uncomment, start, sign in, change the password, comment them out again) |
| Accounts & security | `CALENDAR_TOKEN_KEY` | leave empty on a new install (made on first start). **When moving a database, copy the old value**, or connected calendars stop working |
| Sign-in & OTP | `test_otp_enabled` | **`0` on a live server** (1 = everybody can sign in with `test_otp_pass`) |
| Sign-in & OTP | `otp_enabled_wp` / `otp_enabled_mail` / `otp_enabled_sms` | channels for the sign-in code (WhatsApp needs a mobile number on every account, email needs [Email (SMTP)]; SMS is not built) |
| Sign-in & OTP | `otp_valid_minutes`, `session_timeout_minutes`, `country_code_default` | 5, 5, 91 by default |
| Logging | `LOG_LEVEL`, `SQL_LOG` | `INFO` on a live server (DEBUG writes the callers' words and every SQL statement) |
| Speech | `aws.access-key`, `aws.secret-key`, `aws.region`, `elevenlabs.api-key`, `cartesia.api-key` | only for the providers you use; empty = that provider is not offered |
| Email (SMTP) | `spring.mail.host/port/username/password`, `mail.from` | the company mailbox (Gmail: an app password) |
| WhatsApp | `whatsapp.enabled`, `whatsapp.base-url`, `whatsapp.emergency-base-url`, templates | the live gateway; templates must be approved on that WhatsApp number |
| Calendar | `calendar.google.client-id/-secret`, `calendar.microsoft.client-id/-secret/tenant` | the live OAuth apps |
| Calendar | `calendar.oauth.redirect-base` **or** `calendar.google.redirect-uri` / `calendar.microsoft.redirect-uri` | the public address, e.g. `https://tryai.telemune.com/smart-ai`, registered in Google / Microsoft (see the calendar setup guide) |
| Calendar | `calendar.immediate-minutes` | minutes ahead for "right now" meetings (5) |

Environment variables with the same names win over the file (useful for secrets in a service manager).

### 4.2 `voice_ai_web/application.properties` (made from the `.example` on the first start)

| Setting | Set it to |
|---|---|
| `web.port` | 8323 (the port the reverse proxy forwards to) |
| `web.base-path` | empty when the proxy strips the folder (`/smart-ai/` → `/`); `/smart-ai` when it keeps it |
| `backend.url` | `http://127.0.0.1:8324`, or `http://<backend IP>:8324` on two servers |
| `web.https` | `off` behind a reverse proxy that does https; `on` + `web.https-cert` / `web.https-key` = your real certificate when the app itself serves https |
| `calendar.bridge.enabled` | **`false`** on a server (the bridge is only for local testing) |
| `web.log-dir` | `logs` or e.g. `/var/log/smartai-web` |

### 4.3 Reverse proxy (nginx example, folder `/smart-ai/`)

```nginx
location /smart-ai/ {
  proxy_pass http://127.0.0.1:8323/;          # trailing slash = folder stripped (web.base-path empty)
  proxy_http_version 1.1;
  proxy_set_header Host $host;
  proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
  proxy_set_header X-Forwarded-Proto https;
  proxy_buffering off;                         # /api/chat streams the reply (server-sent events)
  proxy_read_timeout 300s;
  client_max_body_size 110m;                   # call recordings (history.maxRecordingMB = 100)
}
```

Calendar sign-in shared with the old voiceAi project: add the routing rule for states starting with `tsa-`
(`docs/TelemuneSmartAi-Calendar-Setup.md`).

### 4.4 In the app after the first start (stored in MySQL `app_config`)

- Sign in (new install: **admin / admin@123**, change it at once), then Admin → ⚙️ Settings: branding (app name, tagline, footer,
  theme), `auth.allowSignup` (self sign-up on/off), `auth.sessionHours` / `rememberDays`, default models, agent defaults.
- Give the admin and SuperAdmin accounts a mobile number (needed for WhatsApp sign-in codes).
- SuperAdmin → 🗄 Server shows and edits both `application.properties` files and restarts the apps.

## 5. Start, keep running, update

```bash
cd voice_ai_backend && ./run.sh --build     # first time: builds target/smartai-backend.jar, starts, waits for /api/health
cd voice_ai_web && NO_OPEN=1 ./run.sh        # serves the pages
```

Both scripts stay in the foreground. On a server run them as services, for example systemd:

```ini
# /etc/systemd/system/smartai-backend.service   (smartai-web.service: same with voice_ai_web and Environment=NO_OPEN=1)
[Service]
WorkingDirectory=/opt/smartai/voice_ai_backend
ExecStart=/opt/smartai/voice_ai_backend/run.sh
Restart=always
User=smartai
[Install]
WantedBy=multi-user.target
```

**Updating:** back up the database (`mysqldump ai-agent`) and `voice_ai_backend/data/`, replace the code files from section 3
(keep both `application.properties`, `data/`, `logs/`, `certs/`), then restart: the backend rebuilds because the source changed and
updates the tables itself. Compare the new `application.properties.example` files with yours for new settings
(SuperAdmin → 🗄 Server lists known settings that are "not in the file").

## 6. Go-live checklist

- [ ] Then `test_otp_enabled=0`, and a real code arrives by WhatsApp / email
- [ ] `LOG_LEVEL=INFO`, `SQL_LOG=INFO`
- [ ] Default `admin / admin@123` changed; SuperAdmin lines commented out again
- [ ] `calendar.bridge.enabled=false`; Google / Microsoft return addresses registered for the live address
- [ ] `https://<live address>/` opens the sign-in page, `…/api/health` answers `{"ok":true}` through the proxy
- [ ] A web call works in Chrome (microphone allowed), the summary is saved
- [ ] Before switching test codes off: `UAT_BACKEND=http://127.0.0.1:8324 UAT_WEB=http://127.0.0.1:8323 node uat/run-uat.mjs` on the server: all pass
      (it creates and deletes its own test accounts; with real codes on, its sign-ins need `UAT_OTP`)
- [ ] Backups of MySQL and `voice_ai_backend/data/` scheduled
