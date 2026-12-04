# voice_ai_web — TelemuneSmartAi web app

The part people see and use: sign-in, the call page with the 🎙 call button, Agent studio (with ⓘ hints on every field), and the admin
dashboard. Plain HTML/CSS/JavaScript, **no framework, no npm dependencies, no build step**.
A small Node server (`server.js`) serves the pages and forwards every `/api/*` request to **voice_ai_backend**, so the
browser sees one address: the sign-in cookie and the live reply stream (SSE) work without CORS.

## Requirements

| What | Version | Why |
|---|---|---|
| Node.js | 22 or newer | runs `server.js` (`node -v`). Nothing to `npm install` |
| openssl | any | makes the HTTPS certificate (`scripts/make-cert.sh`) |
| curl, lsof | any | used by `run.sh` |
| voice_ai_backend | running | every `/api/*` call goes there (`backend.url`) |
| Browser | Chrome or Edge | live captions use the Web Speech API; the mic needs https or localhost |

## Run

```bash
./run.sh                  # starts on http://localhost:8323 and https://<this machine's IP>:8443, opens Chrome
NO_OPEN=1 ./run.sh        # without opening the browser
npm run check             # syntax check of the JavaScript
```

Start voice_ai_backend first. If it isn't reachable, the pages say so until it is.

## Configuration

One file: **`application.properties`** in this folder (no secrets; template `application.properties.example`; logic in
`config.js`). It is made on the first start; an old `config.json` + `.env` is moved into it once and renamed
`*.migrated-<time>`. Grouped by category (`# ===== [Server] =====`, Backend, HTTPS, Logging, Calendar sign-in bridge).
`node config.js get <key>` prints the value in use (run.sh uses it). The SuperAdmin can edit it in Admin → 🗄 Server
(each save keeps a copy in `config-backups/`) and restart the web app from there.

| Key | Default | Env variable (wins) | Meaning |
|---|---|---|---|
| `web.port` | 8323 | `PORT` | http port (use `http://localhost:8323` on this machine) |
| `web.base-path` | — | `BASE_PATH` | Only when the public address has a folder and the proxy does **not** strip it, e.g. `/smart-ai` |
| `backend.url` | `http://127.0.0.1:8324` | `BACKEND_URL` | where voice_ai_backend runs |
| `web.https` | on | `HTTPS` | `off` = http only |
| `web.https-port` | 8443 | `HTTPS_PORT` | https port for other computers |
| `web.https-cert` / `web.https-key` | `certs/server.crt` / `certs/server.key` | `HTTPS_CERT` / `HTTPS_KEY` | certificate files |
| `web.log-dir` | logs | `LOG_DIR` | log folder |
| `calendar.bridge.enabled` / `.port` | true / 8080 | `OAUTH_BRIDGE` / `OAUTH_BRIDGE_PORT` | calendar sign-in bridge (local testing only, see below) |
| `calendar.bridge.google` / `.microsoft` | `/voiceAi/voiceApi/calendar/oauth2/callback` (+ `/outlook`) | — | paths of the registered return addresses on that port |

App settings (branding, models, timings…) are not here: they live in the backend (admin dashboard → App settings).

### Running under a folder

Every address the pages use is relative (`fetch("api/…")`, `login.html`, `admin.html`, `./`), and so are the server's
redirects and the backend's sign-in answer (`next` = `admin.html` or `./`). So the app runs at `/` or under a folder such as
`https://tryai.telemune.com/smart-ai/` with no edits, when the proxy in front strips the folder. If the proxy keeps the
folder, set `web.base-path=/smart-ai`.

## HTTPS (microphone from other computers)

Browsers allow the microphone only on `https://` or on `localhost`. `run.sh` makes a self-signed certificate once
(`certs/server.crt` + `.key`, covering localhost, this computer's name and its IP addresses; remade when the IP changes)
and serves the same app on `https://<IP>:8443`. `http://<IP>:8323` is redirected there; localhost stays on http.
Over https the sign-in cookie is marked `Secure`.

First visit from another computer: "Your connection is not private" → **Advanced → Proceed**. To remove the warning,
copy `certs/server.crt` to that computer and trust it:

| Computer | How |
|---|---|
| Windows | Double-click → Install Certificate → Local Machine → **Trusted Root Certification Authorities** → restart the browser |
| Mac | Double-click (Keychain Access, System) → open it → Trust → **Always Trust** |
| Android | Settings → Security → Encryption & credentials → Install a certificate → CA certificate |
| iPhone / iPad | Install the profile, then Settings → General → About → Certificate Trust Settings → on |

`./scripts/make-cert.sh --force` makes a new certificate. For production with a domain name, put a trusted certificate in
front instead (Caddy or nginx with Let's Encrypt, proxying to port 8323), or point `web.https-cert` / `web.https-key` at it.

## Logs

| File | Contents |
|---|---|
| `logs/web.log` | One line per request: http/https, method, path, status, time, caller IP and the backend's request id `[…]` |
| `logs/error.log` | Problems only: backend unreachable, 5xx answers, server errors |
| `logs/restart.log` | Output of restarts started from SuperAdmin → 🗄 Server |

The request id in `[…]` is the same id as in `voice_ai_backend/logs/backend.log`, so you can follow one click from the
browser to the database. Query strings are not logged (they can contain spoken text). The SuperAdmin's live log viewer
polls (`web-admin/logs`, `api/super/logs`) are not logged.

## How it talks to the backend

- Every `/api/*` request is streamed to `backend.url` with `X-Forwarded-For` (caller IP) and `X-Forwarded-Proto`.
- Page guard: signed-out visits to `/`, `/index.html`, `/admin.html` → `login.html` (relative; asks the backend `/api/me`);
  `/admin.html` is admins only.
- SuperAdmin only (role 0; 404 for everyone else): `GET web-admin/logs?file&from` (`web.log`, `error.log`, `restart.log`),
  `GET/PUT web-admin/config` (this app's `application.properties` by category), `POST web-admin/restart` (runs `./run.sh`
  detached, output in `logs/restart.log`).
- The pages send `X-Agent-Id` (the agent in use) on every `/api/` request.
- The API itself is documented in `voice_ai_backend/README.md`.
- When the backend runs on another server: set `backend.url` here, `BACKEND_HOST=0.0.0.0` and `TRUSTED_PROXIES=<this
  server's IP>` in the backend's `application.properties`.

## Folder

```
run.sh              start                 application.properties(.example)   settings (one file, by category)
config.js           reads/writes application.properties, migrates old files; CLI: node config.js get <key>
server.js           static pages + /api proxy + page guard + https + logs + web-admin/* (SuperAdmin)
package.json        name, Node 22+, scripts (no dependencies)
scripts/make-cert.sh   self-signed HTTPS certificate → certs/
public/
  login.html        sign in + create account
  index.html        call page + My agents + dialogs (layout + CSS, light/dark theme tokens)
  hints.js          ⓘ hints: one line of help beside each field (hover, focus or tap); the texts are in its HINTS list
  app.js            routing, agent setup, call flow, speech in/out, live caller bubble
  (Voice & AI: speech provider pickers, models and voices per provider, 39 languages ranked by speakers;
   🧰 Tools: calendar, emergency contacts (phone/WhatsApp/email), playbook, call-summary delivery)
  agent-face.js     the cartoon agent on the call card (woman for female voices, man for male voices): talks with the voice, listens, thinks, 20 emotions
  admin.html, admin.js   admin dashboard (SuperAdmin: 🛡 Admins, 🗄 Server = settings, live logs, database)
  motion.css, motion.js  shared motion theme (network background, glass cards, pill menu, chat animations)
  telemune-mark.png, telemune-logo.svg   logo / favicon
certs/  logs/  config-backups/  application.properties  (not in git)
```

## Themes

`public/themes.js` (loaded in the `<head>` of every page) holds the 8 site themes and applies the one the admin picked
(`GET /api/auth-options` → `theme {name, motion}`, saved in Admin → Settings → 🎨 Theme as `branding.theme`). `public/motion.js`
draws the theme's moving background and `public/motion.css` the way cards come in. To add a theme, add an entry to `THEMES` in themes.js.

## Calendar sign-in bridge

`calendar.bridge.enabled=true` (with `calendar.bridge.port`, 8080, and the paths `calendar.bridge.google` /
`calendar.bridge.microsoft`) starts a small listener on `https://localhost:<port>` that sends Google/Microsoft sign-ins
arriving at another app's registered localhost address on to `/api/calendar-oauth/<provider>/callback`.
Local testing only; set `calendar.bridge.enabled=false` (or `OAUTH_BRIDGE=off`) on a live server or when the port is busy.
Details: `../docs/TelemuneSmartAi-Calendar-Setup.md`.
