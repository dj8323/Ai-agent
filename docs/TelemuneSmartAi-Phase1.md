# TelemuneSmartAi — Phase 1 completion

**Version:** Phase 1 · **Date:** 4 December 2026 · **Owner:** DJ · **Code:** `main` on github.com/dj8323/Ai-agent
**Live:** https://tryai.telemune.com/smart-ai/ · **Status:** complete, UAT passed (79 of 79 automated cases)

This document closes Phase 1: what it covers, how the main processes work, what the system depends on, how it was tested
and what is left for Phase 2. Details are in the companion documents listed in section 10.

---

## 1. Summary

TelemuneSmartAi is a multilingual AI voice agent that people talk to in the browser. The caller speaks, the agent answers out
loud with a natural, emotional voice, and every conversation is saved with an AI summary, statistics and an optional recording.
Agents can work **for a person**: they answer for them, check their availability, book meetings into their real calendar
(Google, Outlook, Yahoo, iCloud or any CalDAV calendar), take messages and point callers to emergency help.

| Item | Phase 1 result |
|---|---|
| Applications | 2: **backend** (Spring Boot 3.5, Java 21, MySQL 8) and **web app** (Node, plain HTML/CSS/JS, no build) |
| Users | 3 roles: SuperAdmin, Admin, User; self sign-up with mobile number; 6-digit sign-in code (WhatsApp / email) |
| Agents | Many per user; 15 ready-made agent types with templates; guided New agent window |
| Channels | 📞 Web call · 💬 Live chat · 🎤 Voice chat · WhatsApp |
| Speech | Speech-to-text: OpenAI, ElevenLabs, AWS · Text-to-speech: OpenAI, AWS Polly, ElevenLabs, Cartesia |
| AI | OpenAI (chat, summaries, speech); default model gpt-4.1-mini, ~3.4 s from end of speech to the agent's voice |
| Data | 19 MySQL tables, created and updated by the backend itself; recordings on disk |
| Testing | 79 automated acceptance tests: **79 passed, 0 failed, 0 skipped** (4 Dec 2026); screen checks on desktop and phone |
| Documentation | User & technical guide, UAT plan, deployment guide, calendar setup guide, this document (all with PDFs) |

---

## 2. What Phase 1 covers

### 2.1 Accounts, sign-in and security
- **Sign in** with username and password, then a **6-digit code** sent by WhatsApp (and/or email); 5 wrong codes end the code,
  a new code after 30 s. **Test mode** (`test_otp_enabled=1`): nothing is sent, the code is `test_otp_pass` (123456).
- **Self sign-up** ("Create account") with name, username, optional email, **country code + mobile number** (country list from the
  database, India first), password; can be switched off by the admin.
- **Idle sign-out** after `session_timeout_minutes` (5) without activity, with a 30-second warning; a live call counts as activity.
- **Roles:** SuperAdmin (manages admins and the server), Admin (users, agents, settings), User (own agents and data).
  Admins can limit what each user sees (features, agent types, playbook types); a user never gets more than the admin who made them.
- Lockout after 5 wrong passwords in 5 minutes; scrypt password hashes; the actual password is also kept in `users.password`
  (owner's decision); sessions stored as SHA-256 only; cross-site writes refused; every request logged with a request id.
- Old sign-in cookies from earlier installs no longer cause a sign-in loop (the valid cookie is used).

### 2.2 Agents
- **15 agent types:** Personal Assistant, Call Assistant (for a person), Customer Support, Telecom Care, Hospital & Healthcare,
  Banking & Finance, Real Estate, Sales, Appointment Booking, Payment Reminder, Feedback Survey, HR & Recruiting, Tutor & Coach,
  Wellness Companion, Other / Custom; each with **templates** (persona, greeting, goal, steps, rules, summary focus) editable by admins.
- **New agent window** in 5 steps: Profile → Voice & AI → Availability → Tools → Review → ✨ Create (progress bar).
- **🤖 Agent studio** with the same tabs, everything **saves by itself**:
  - **Profile:** type (changing it asks first and resets the setup), template, works for, organization, notes, first line.
  - **Voice & AI:** speech-to-text and text-to-speech providers, language, voice, speaking speed (0.5×–2×), ▶ Play; admins also pick the models.
  - **Availability:** 24×7 or days + hours + time zone, public holidays by country, days off, a preview of what the agent is told.
  - **Tools:** 📅 Calendar, 🚨 Emergency contacts, 📘 Playbook (＋ Add), 📨 Call summaries by WhatsApp / email.
- **The New agent window's Tools page is the same as Agent studio's**, including connecting a real calendar and the emergency form.

### 2.3 Conversations
- **📞 Web call:** instant greeting, live captions, accurate transcription (OpenAI, early transcription after 0.4 s of silence),
  barge-in (talk over the agent to interrupt), silence re-asks, automatic hang-up after goodbye, optional recording.
- **💬 Live chat**, **🎤 Voice chat** (hold to talk) and **WhatsApp** (sent through the approved template).
- **Agent replies:** short and human (1–2 sentences), 20 emotions sentence by sentence, mixed languages (e.g. Hinglish),
  intent and mood detected per turn; tag protocol for meetings, messages and hang-up.
- **Cartoon agent** on the call card (man or woman by voice) that listens, thinks and speaks with lip-sync.
- **Messages:** the agent takes messages for the person it works for (name, number, urgency, message).
- **Emergency:** trigger words show a red banner to call / WhatsApp / email the contact; WhatsApp and email contacts get an alert.

### 2.4 Calendar
- Connect **Google** or **Outlook / Microsoft 365** (sign-in, PKCE) or **Yahoo, iCloud, Other** (CalDAV with an app password).
- During a call the agent asks for a day, time and length, **checks the real calendar** (and the availability plan), confirms,
  books it and sends the caller an **invitation** (Google/Outlook/iCloud send it; otherwise the app emails an .ics).
- "Right now" meetings: booked `calendar.immediate-minutes` (5) from now.
- The 📅 switch stays on only when a calendar is connected; the New agent window connects it for real (Google/Outlook in a small
  sign-in window, app passwords checked at once).

### 2.5 After the conversation
- **AI summary** (short line on the page, full summary, stats, downloads), transcript, recording, tokens and timings.
- **Call summaries** list for every channel with filters and counts.
- Summary sent by **WhatsApp and/or email** after every call (per agent).
- **📊 Insights** start page: totals vs. the previous period, conversations per day and channel, busiest hours, top intents,
  how conversations ended, agents with trends, upcoming meetings, messages, recent conversations (7/30/90 days, one or all agents).

### 2.6 Help
- **🧭 Guides = help center:** search, topic chips, 13 topic cards with short steps, **👁 Show me where** (opens the page and
  highlights the place for ~3 s) and **▶ Step-by-step tour** (the card can be dragged out of the way).
- New accounts start with "＋ Create my first agent" and the step-by-step tour.

### 2.7 Administration
- **Admin dashboard:** clickable totals per user, users (add / edit / access / disable / delete), all agents, usage, agent types &
  templates editor, app settings (forms with help per field), 🎨 site theme (8 themes, light/dark, background motion), sign-ins,
  activity log (user / admin / sign-in).
- **SuperAdmin 🗄 Server page:** both apps' settings by category with help and defaults (secrets masked, backups kept), app settings
  in MySQL, live logs of both apps, a database console (risky statements need confirmation), restart backend / web app.

### 2.8 Operations
- One settings file per app (`application.properties`, template `.example`) plus the `app_config` table; no other settings files.
- Logs: `backend.log` / `error.log` (UTC, request ids, slow SQL and requests flagged), `web.log` / `error.log`; rotation.
- Runs at `/` or under a folder (`/smart-ai/`) with no changes; HTTPS by the web app or by the proxy (Apache on live).
- Deployment packages (`SmartAIApps.zip`, small update zips with the built jar), server start scripts, rollback steps.

---

## 3. Not in Phase 1 (Phase 2 candidates)

| Item | Note |
|---|---|
| Phone calls over a real number (SIP / PSTN) | Phase 1 talks in the browser (web call, chats) and WhatsApp |
| Sign-in code by SMS | `otp_enabled_sms` exists but SMS sending isn't built (needs the SMS gateway format) |
| Flash SMS call summaries | Shown as "coming later" |
| Outlook for work accounts | The shared Entra app is registered for personal accounts (`tenant=consumers`); work accounts need it set to "any organization" + `common` |
| Google sign-in for all users | The Google app is in Testing (test users only) until Google verifies it; the live return address must be registered |
| Node 22 check | The web app runs on Node 20 too; `run.sh` asks for 22 (live uses `node server.js` directly) |
| Automated browser tests | Screen checks are manual; the 79 automated cases cover the API |
| Live Google sign-in through the New agent window | Built and tested up to the sign-in; a full sign-in with a real account is to be confirmed on live |

---

## 4. Architecture

![Architecture](images/architecture.png)

| Part | Technology | Port | Role |
|---|---|---|---|
| Browser | Chrome / Edge | – | Pages, microphone, speech playback, live captions (Web Speech API) |
| Proxy (live) | Apache httpd | 443 | HTTPS for tryai.telemune.com, `/smart-ai/` → web app |
| Web app `voice_ai_web` | Node.js, no packages | 8323 (8443 https optional) | Serves the pages, forwards `/api/*` to the backend, logs, calendar sign-in bridge (local only) |
| Backend `voice_ai_backend` | Spring Boot 3.5.6, Java 21 | 8324 | All logic and 80 API routes: accounts, agents, AI, speech, calendar, notifications, admin |
| Database | MySQL 8, database `ai-agent` | 3306 | 19 tables, UTC times |
| Files | `backend/data/users/<id>/recordings/` | – | Call recordings only |

---

## 5. Process flows

### 5.1 Sign in with a code
```
Browser ──POST /api/login (user, password)──▶ backend: lock check → password check
        ◀── {otp, challenge, sentTo} ───────── code made (6 digits) → WhatsApp / email (or test code)
Browser ──POST /api/login/otp (challenge, code)──▶ backend: code check (5 tries, 5 min)
        ◀── session cookie (HttpOnly) ──────────── session saved (SHA-256), sign-in logged
Idle 5 min (no mouse/keys, no call) → warning 30 s → signed out → login.html?expired=1
```

### 5.2 Create an agent (New agent window)
```
＋ New agent → 1 Profile (type, template, name, works for…) → 2 Voice & AI (providers, language, voice, speed, ▶ Play)
→ 3 Availability (optional) → 4 Tools: Calendar · Emergency · Playbook · Call summaries → 5 Review → ✨ Create agent
Create: save agent → open it → save voice / availability / tools → prepare greeting → Conversations page
Calendar on Tools: switch on → Connect a calendar → (agent saved now) → Google/Outlook sign-in window or app password
                   → ✅ connected (switch stays on) · closed without one → switch off · Cancel → the saved agent is deleted
```

### 5.3 One turn of a web call
![Call flow](images/call-flow.png)
```
Start call → greeting (ready-made audio) → listen (VAD) → 0.4 s silence: early transcription
→ 1 s silence: POST /api/chat (streamed reply with tags) → each sentence → TTS stream → played (lip-sync)
→ tags: <intent> <mood> <lang> · <calendar-check> / <calendar> · <message> · <hangup:yes>
→ caller talks over the agent → barge-in: stop speaking, listen
→ end: summary (POST /api/summary) → saved (POST /api/calls + recording) → WhatsApp / email summary in the background
```

### 5.4 Booking a meeting
```
Caller asks → agent asks name, topic, day/time, length → <calendar-check:…> → backend: connected calendar busy times
+ app events + availability plan → FREE (or BUSY + 3 options) → agent says the exact time, asks the email, confirms
→ clear yes → <calendar:TITLE|TIME|MIN|EMAIL> → POST /api/calendar → booked in Google / Outlook / CalDAV (re-checked)
→ invitation (provider, or app emails an .ics) → 📅 chip in the conversation
```

### 5.5 Emergency
```
Caller says a trigger word → red banner (call / WhatsApp / email the contact) → agent tells the caller first
→ WhatsApp / email contact: one server alert per call (emergency_alert_new template / email)
```

### 5.6 Admin and SuperAdmin
```
Admin: add user (+ mobile) → limit features / agent types → user signs in with a code → admin sees totals, usage, activity
SuperAdmin: 🗄 Server → change a setting (saved with a backup) → Restart backend / web app → read live logs → database console
```

### 5.7 Deploy an update (live)
```
Frontend change: copy public/*.js / *.html → Ctrl+Shift+R (no restart)
Backend change:  copy target/smartai-backend.jar (+ settings if new) → ./start-backend.sh → /api/health = {"ok":true}
Always: back up the files (and MySQL before a database change); rollback = put the .bak files back and restart
```

---

## 6. Dependencies

### 6.1 Software on the server
| Software | Version | Used for |
|---|---|---|
| Java (JDK/JRE) | 21 or newer (tested 21, 23) | Running the backend jar |
| Maven | 3.9+ | Building the jar (only where it's built; live receives the built jar) |
| Node.js | 22 recommended (20 works) | The web app (`node server.js`) |
| MySQL | 8.0 (tested 8.0.39) | All data |
| Apache httpd (live) | 2.4 | HTTPS and the `/smart-ai/` folder (proxy to 8323) |
| OpenSSL | any | Self-signed HTTPS certificate when the web app serves https itself |

### 6.2 Backend libraries (`voice_ai_backend/pom.xml`)
| Library | Version | Used for |
|---|---|---|
| spring-boot-starter-web | 3.5.6 (Boot parent) | REST API, embedded Tomcat |
| spring-boot-starter-jdbc | 3.5.6 | JdbcTemplate, HikariCP connection pool |
| spring-boot-starter-mail | 3.5.6 | Email: summaries, codes, invitations, alerts |
| mysql-connector-j | from Boot 3.5.6 | MySQL driver |
| bcprov-jdk18on (Bouncy Castle) | 1.81 | scrypt password hashes |

The web app has **no npm packages** (Node built-ins only); the pages use **no framework and no build step**.

### 6.3 External services
| Service | Used for | Settings (backend `application.properties`) |
|---|---|---|
| OpenAI | Chat replies, summaries, greetings, speech-to-text, text-to-speech | `OPENAI_API_KEY` (+ optional model overrides) |
| AWS (Transcribe, Polly) | Optional speech-to-text and voices (Mumbai `ap-south-1`) | `aws.access-key`, `aws.secret-key`, `aws.region` |
| ElevenLabs | Optional speech-to-text and voices | `elevenlabs.api-key` |
| Cartesia | Optional voices | `cartesia.api-key` |
| Telemune WhatsApp gateway | Sign-in codes, call summaries, typed messages, emergency alerts (approved templates) | `whatsapp.*` |
| SMTP (e.g. Gmail) | Email codes, summaries, invitations, alerts | `spring.mail.*`, `mail.from` |
| Google Calendar API | Connected Google calendars (OAuth) | `calendar.google.*`, `calendar.oauth.redirect-base` |
| Microsoft Graph | Connected Outlook calendars (OAuth) | `calendar.microsoft.*` |
| CalDAV servers | Yahoo, iCloud, other calendars (app passwords, stored encrypted) | `CALENDAR_TOKEN_KEY` |

### 6.4 Browser
Chrome or Edge (live captions use the Web Speech API); microphone allowed; https (or localhost) for the microphone; pop-ups
allowed for the site to sign in to Google/Outlook from the New agent window.

---

## 7. Data (MySQL `ai-agent`, 19 tables)

`roles` · `users` (incl. mobile, real password + hash) · `sessions` · `login_attempts` · `login_otps` · `app_config` ·
`agent_types` · `agent_templates` · `agents` · `emergency_rules` · `playbooks` · `calls` · `call_summaries` · `calendar_events` ·
`calendar_accounts` (encrypted tokens) · `messages` · `activity_logs` · `api_logs` · `country_codes`.
All tables are created and updated by the backend at start (`db/schema.sql`, `db/seed.sql`, `Db.migrate()`); details and SQL
queries in `voice_ai_backend/Troubleshooting.md`.

---

## 8. Configuration in short

| File / place | Holds |
|---|---|
| `backend/application.properties` | Server, database, OpenAI, accounts & security, sign-in & OTP, logging, speech providers, email, WhatsApp, calendar (secrets) |
| `frontend/application.properties` | Port, folder, backend address, https, logs, calendar sign-in bridge (no secrets) |
| MySQL `app_config` | Branding and theme, agent defaults, models, speech-to-text tuning, conversation timing, history, calendar, emergency, sign-up |

Live values (LOCAL / LIVE blocks, what to change on a server): `docs/TelemuneSmartAi-Deployment.md`.

---

## 9. Quality

| Check | Result |
|---|---|
| Automated acceptance tests (`node uat/run-uat.mjs --ai`, with SuperAdmin) | **79 passed, 0 failed, 0 skipped** (4 Dec 2026, run `120411391d1e`) |
| Screen checks | Desktop 1280 px and phone 375 px, light and dark; Guides, Show me where, New agent Tools, calendar pop-up, draggable guide card checked 4 Dec |
| Manual, owner's OK needed | Live web call with microphone, real WhatsApp / email sending (WhatsApp code accepted by the gateway 3 Dec), live Google / Outlook sign-in |
| Known issues | None blocking. The phone header issue (K-1) is fixed |

---

## 10. Deliverables

| Deliverable | Where |
|---|---|
| Source code | github.com/dj8323/Ai-agent, branch `main` |
| Deployment package | `SmartAIApps.zip` (full) and update zips with the built jar |
| User & technical guide | `docs/TelemuneSmartAi-Guide.md` (+ PDF) |
| UAT plan, cases, results, sign-off | `docs/TelemuneSmartAi-UAT.md` (+ PDF), script `uat/run-uat.mjs` |
| Deployment guide | `docs/TelemuneSmartAi-Deployment.md` (+ PDF) |
| Calendar setup guide | `docs/TelemuneSmartAi-Calendar-Setup.md` (+ PDF) |
| Phase 1 completion (this document) | `docs/TelemuneSmartAi-Phase1.md` (+ PDF) |
| Backend reference | `voice_ai_backend/README.md`, `Troubleshooting.md` · Web app reference: `voice_ai_web/README.md` |
| Project notes for developers | `CLAUDE.md` |

---

## 11. Sign-off

| Role | Name | Date | Result | Signature |
|---|---|---|---|---|
| Developed and tested by | DJ | 4 Dec 2026 | Phase 1 complete, UAT 79/79 | |
| Product owner | | | | |
| Approved for release | | | | |
