# TelemuneSmartAi — User Acceptance Testing (UAT)

**Version:** 1.1 (Phase 1 sign-off) · **First run:** 20 Nov 2026 · **Phase 1 run:** 4 Dec 2026 · **Owner:** DJ · **Applies to:** voice_ai_backend + voice_ai_web (`main`)

This document is the UAT plan, the test cases and the results for TelemuneSmartAi. Keep it next to the code: run the
automated part before every release, walk through the screen checks, fill in the sign-off, and add new cases here when a
feature is added.


## 0. Phase 1 result (4 Dec 2026)

| Part | Cases | Passed | Failed | Skipped | Notes |
|---|---|---|---|---|---|
| Automated (API, `UAT_SUPER_USER=… node uat/run-uat.mjs --ai`) | 79 | **79** | 0 | 0 | Run `120411391d1e`, with the SuperAdmin sign-in and the 2 AI cases, test sign-in code on |
| Screen checks (browser) | 30 + Phase 1 checks | all | 0 | 0 | Desktop 1280 px and phone 375 px; see section 5 and "Phase 1 screen checks" below |

**Verdict: Phase 1 accepted.** No blocking issues; K-1 (phone header) fixed on 4 Dec. Still to be confirmed by the owner on live (they
reach real people or accounts): a live web call with the microphone, a real WhatsApp / email code and summary, and a Google / Outlook
calendar sign-in through the New agent window. Phase 1 scope and what's left for Phase 2: `docs/TelemuneSmartAi-Phase1.md`.

**Phase 1 screen checks (4 Dec 2026):** 🧭 Guides help center (13 topics, search, chips) and 👁 Show me where on all 13 topics (outline
on the right place, gone after ~3 s or a click); guide card dragged and put back with a double-click; New agent window: Tools page laid
out like Agent studio, emergency form, playbook ＋ Add, calendar pop-up (app password checked at once, wrong password refused, switch
off when nothing is connected, Cancel deletes the early-saved agent, Create keeps it); Agent studio calendar switch off when closed
without a calendar; sign-in loading steps; phones: no sideways scrolling. All passed.

## 1. Summary of the first run (20 Nov 2026)

| Part | Cases | Passed | Failed | Skipped | Notes |
|---|---|---|---|---|---|
| Automated (API, `uat/run-uat.mjs`) | 66 | 62 | 0 | 4 | Skipped on purpose: 2 SuperAdmin cases (need its sign-in) and 2 AI cases (cost OpenAI tokens) |
| Screen checks (browser) | 30 | 30 | 0 | 0 | Desktop 1280 px, phone 375 px, light and dark |
| **Total** | **96** | **92** | **0** | **4** | No blocking issues. 1 known layout issue on phones (section 7) |

**Verdict:** ready for use. The 4 skipped cases should be run once by the SuperAdmin before a production release (section 3.3).

**Latest automated run (3 Dec 2026, run `120307320d3d`, with the SuperAdmin sign-in, test OTP on):** 79 cases, **77 passed, 0 failed,
2 skipped** (AI-01, AI-02: cost OpenAI tokens). New since the first run: SUP-03 … SUP-08 (live logs, web app settings, database
console, typed password re-hashed), WEB-06 (relative addresses, so the app works under a folder) and OTP-01 … OTP-06 (sign-in code,
idle sign-out, mobile numbers). With `test_otp_enabled=1` the script finishes every code step with `test_otp_pass` (or `UAT_OTP`).
WhatsApp code delivery was checked by hand on 3 Dec (gateway accepted, message id returned).


## 2. Scope

**In scope:** sign-in and sign-up (incl. a password typed straight into the database), roles (SuperAdmin, admin, user) and their limits, agents and Agent studio (profile, voice &
AI, availability, tools), playbooks, calendar, emergency contacts, caller messages, conversations on every channel and call
summaries (with recordings), 📊 Insights, privacy between accounts, the admin dashboard (users, access, agent types,
settings, site theme, sign-ins, activity log), the SuperAdmin's 🗄 Server page (settings of both apps, live logs, database
console), the web app (pages, relative redirects, running under a folder, API proxy),
guides (tours), site themes, light/dark mode and phone layout.

**Not run automatically (they cost money or reach real people):** a live web call with a microphone, AI replies, speech
providers (OpenAI, AWS, ElevenLabs, Cartesia), WhatsApp and email sending, emergency alerts, backend restart. They are in
the manual list (section 6) and need the owner's OK before they are run, because they send real messages or use paid APIs.


## 3. How to run

### 3.1 Environment

- Backend running (`cd voice_ai_backend && ./run.sh`, port 8324) and web app running (`cd voice_ai_web && ./run.sh`, port 8323), or both with `./runScript.sh`.
- On the same server: Node 22+, the `mysql` command-line client, and `voice_ai_backend/application.properties` (MySQL settings; an old `.env` is still read if it is there). The script reads it locally and never prints it.
- Browser for the screen checks: Chrome or Edge.

### 3.2 Tester accounts and agents

The script makes its own testers on every run and deletes them at the end, so nothing is left behind and real users are
never touched. Names end in the run id, e.g. `uat.user.11201113b338`.

| Tester | Role | What it is used for |
|---|---|---|
| `uat.user.<run>` | User (self sign-up) | Owns 3 agents: **UAT Brown** (Call Assistant for DJ), **UAT Riya** (Support), **UAT Max** (Appointment, changed to Support in AGT-08). Has playbooks, a meeting, emergency contacts, a caller message and 6 sample conversations on 3 channels over 40 days |
| `uat.admin.<run>` | Admin | Admin dashboard, creating users, access limits, site theme |
| `uat.made.<run>` | User created by the admin | Checks that a user never gets more than its admin |
| `uat.other.<run>` | User | Privacy: can't see the first user's data |
| `uat.lock.<run>` | User | Sign-in lock after 5 wrong passwords |

### 3.3 Commands

```bash
node uat/run-uat.mjs                                  # all free tests; deletes the testers at the end
node uat/run-uat.mjs --keep                           # keep the testers for the screen checks (sign-ins printed once)
UAT_PASSWORD='Your-Test-Pass-1!' node uat/run-uat.mjs --keep   # choose the testers' password yourself
node uat/run-uat.mjs --cleanup <run>                  # remove the testers a --keep run left (or: --cleanup all)
UAT_SUPER_USER=superadmin UAT_SUPER_PASS='…' node uat/run-uat.mjs   # also the SuperAdmin cases (SUP-01 … SUP-06)
node uat/run-uat.mjs --ai                             # also AI-01/AI-02 (one greeting + one short speech, a few tokens)
UAT_BACKEND=http://10.0.0.5:8324 UAT_WEB=http://10.0.0.5:8323 node uat/run-uat.mjs   # another server
```

- Results print on screen and are saved to `uat/reports/UAT-<run>.md` (not committed).
- Exit code: 0 = all passed, 1 = something failed, 2 = could not run (backend or MySQL not reachable).
- The one shared setting it changes (the site theme, ADM-11) is put back at once.
- After `--keep`, a user created by an admin is also asked to change its password on first sign-in; that is normal.


## 4. Automated test cases and results

Result of run `11201113b338` on 20 Nov 2026; the SuperAdmin cases and WEB-06 from run `1202063974c4` on 2 Dec 2026.

| ID | Area | Test | Result 20 Nov 2026 | Notes |
|---|---|---|---|---|
| AUTH-01 | Public pages and sign-in | Health check answers without signing in | ✅ PASS |  |
| AUTH-02 | Public pages and sign-in | Sign-in options are public and include the site theme | ✅ PASS | theme violet, sign-up open |
| AUTH-03 | Public pages and sign-in | Signed-out API calls get 401 | ✅ PASS |  |
| AUTH-04 | Public pages and sign-in | Self sign-up creates a user (role 2) and signs in | ✅ PASS |  |
| AUTH-05 | Public pages and sign-in | New accounts start with no agents | ✅ PASS |  |
| AUTH-06 | Public pages and sign-in | Wrong password is refused | ✅ PASS |  |
| AUTH-07 | Public pages and sign-in | Correct password signs in | ✅ PASS |  |
| AUTH-08 | Public pages and sign-in | 5 wrong passwords lock the account for a while | ✅ PASS | Too many attempts. Wait 5 minutes and try again. |
| AUTH-09 | Public pages and sign-in | A change from another site (Origin) is blocked | ✅ PASS |  |
| AGT-01 | Agents and Agent studio | Agent types and templates are listed | ✅ PASS | 15 types |
| AGT-02 | Agents and Agent studio | Create a Call Assistant agent that works for someone | ✅ PASS |  |
| AGT-03 | Agents and Agent studio | Create a Support agent and an Appointment agent | ✅ PASS |  |
| AGT-04 | Agents and Agent studio | The agent list has all three | ✅ PASS |  |
| AGT-05 | Agents and Agent studio | Make an agent the default | ✅ PASS |  |
| AGT-06 | Agents and Agent studio | Auto-save the profile, availability and calendar (POST /api/settings) | ✅ PASS |  |
| AGT-07 | Agents and Agent studio | A user can't pick AI models (they go back to the defaults) | ✅ PASS |  |
| AGT-08 | Agents and Agent studio | Changing the agent type resets its profile | ✅ PASS |  |
| AGT-09 | Agents and Agent studio | The page config has voices, languages, providers and country codes | ✅ PASS |  |
| TOOL-01 | Tools: playbooks, calendar, emergency, messages | Add, list and delete a playbook | ✅ PASS |  |
| TOOL-02 | Tools: playbooks, calendar, emergency, messages | Put the playbook on an agent | ✅ PASS |  |
| TOOL-03 | Tools: playbooks, calendar, emergency, messages | Book a calendar event (calendar on) and export it | ✅ PASS |  |
| TOOL-04 | Tools: playbooks, calendar, emergency, messages | Calendar off refuses new events | ✅ PASS |  |
| CAL-01 | Tools: playbooks, calendar, emergency, messages | Calendar status: providers and 'right now' minutes | ✅ PASS | google/microsoft "not set up" until the keys are added |
| CAL-02 | Tools: playbooks, calendar, emergency, messages | Slot check: outside working hours gives 3 free options | ✅ PASS |  |
| CAL-03 | Tools: playbooks, calendar, emergency, messages | Book a free slot by local time; the same slot then clashes (409 + options) | ✅ PASS |  |
| CAL-04 | Tools: playbooks, calendar, emergency, messages | 'Right now' books in the agent's set minutes | ✅ PASS | 6.4 min with 6 set |
| CAL-05 | Tools: playbooks, calendar, emergency, messages | A wrong CalDAV address is refused with a clear message | ✅ PASS |  |
| TOOL-05 | Tools: playbooks, calendar, emergency, messages | Emergency contacts save with keywords | ✅ PASS |  |
| TOOL-06 | Tools: playbooks, calendar, emergency, messages | A caller's message: add, list, mark done, delete | ✅ PASS |  |
| CALL-01 | Conversations and call summaries (every channel) | Save conversations on every channel (call, live chat, voice chat) | ✅ PASS | 6 saved |
| CALL-02 | Conversations and call summaries (every channel) | Call summaries filter by channel | ✅ PASS |  |
| CALL-03 | Conversations and call summaries (every channel) | Totals per channel add up | ✅ PASS |  |
| CALL-04 | Conversations and call summaries (every channel) | Open one conversation with its summary and transcript | ✅ PASS |  |
| CALL-05 | Conversations and call summaries (every channel) | Store and play back a recording | ✅ PASS |  |
| CALL-06 | Conversations and call summaries (every channel) | Delete a conversation | ✅ PASS |  |
| DASH-01 | 📊 Insights (dashboard) | 30 days: totals, previous period, channels, heat, intents | ✅ PASS | top intent "billing question" ×2 |
| DASH-02 | 📊 Insights (dashboard) | 7 days and 90 days change the numbers | ✅ PASS |  |
| DASH-03 | 📊 Insights (dashboard) | One agent only | ✅ PASS |  |
| DASH-04 | 📊 Insights (dashboard) | Someone else's agent id is refused | ✅ PASS |  |
| PRIV-01 | Privacy between accounts | Another user can't open my conversation | ✅ PASS |  |
| PRIV-02 | Privacy between accounts | Another user's X-Agent-Id doesn't give my agent | ✅ PASS |  |
| PRIV-03 | Privacy between accounts | A user can't use the admin API | ✅ PASS |  |
| ADM-01 | Admin dashboard | Make a tester admin (role 1) and sign in | ✅ PASS |  |
| ADM-02 | Admin dashboard | Overview lists the users, never the SuperAdmin | ✅ PASS | 8 users seen |
| ADM-03 | Admin dashboard | Open one user's details (👁 View) | ✅ PASS |  |
| ADM-04 | Admin dashboard | Read a user's data read-only (?as=) | ✅ PASS |  |
| ADM-05 | Admin dashboard | Limit the admin to 2 agent types, then it creates a user | ✅ PASS |  |
| ADM-06 | Admin dashboard | The new user never gets more types than the admin | ✅ PASS | secretary, support |
| ADM-07 | Admin dashboard | An admin can't create admins or change roles | ✅ PASS |  |
| ADM-08 | Admin dashboard | Switch 📊 Insights off for a user: the server refuses it | ✅ PASS |  |
| ADM-09 | Admin dashboard | Activity log: user activity, sign-ins, admin changes | ✅ PASS |  |
| ADM-10 | Admin dashboard | The SuperAdmin can't be found by an admin | ✅ PASS |  |
| ADM-11 | Admin dashboard | Site theme: change it, the public options follow, put it back | ✅ PASS | violet → rose → violet |
| ADM-12 | Admin dashboard | Limit the admin's sections: others are refused | ✅ PASS |  |
| ADM-13 | Admin dashboard | Delete a user: it can't sign in any more | ✅ PASS |  |
| SUP-01 | SuperAdmin (only with UAT_SUPER_USER / UAT_SUPER_PASS) | Server settings show, with secrets masked | ✅ PASS | 2 Dec: 12 secrets masked (20 Nov: skipped, no sign-in) |
| SUP-02 | SuperAdmin (only with UAT_SUPER_USER / UAT_SUPER_PASS) | The SuperAdmin sees the admins | ✅ PASS | 2 Dec (20 Nov: skipped) |
| SUP-03 | SuperAdmin (only with UAT_SUPER_USER / UAT_SUPER_PASS) | Live logs: backend and web app, read from an offset | ✅ PASS | 2 Dec; other files refused (400) |
| SUP-04 | SuperAdmin (only with UAT_SUPER_USER / UAT_SUPER_PASS) | Web app settings by category; only the SuperAdmin | ✅ PASS | 2 Dec; admin, user and signed out get 404 |
| SUP-05 | SuperAdmin (only with UAT_SUPER_USER / UAT_SUPER_PASS) | Database: tables, a page of rows, and SQL | ✅ PASS | 2 Dec; DELETE without WHERE → 409, two statements → 400, admin → 404 |
| SUP-06 | SuperAdmin (only with UAT_SUPER_USER / UAT_SUPER_PASS) | A password typed into password_hash works and is stored hashed (and in password) | ✅ PASS | 3 Dec; both by the console and by hand in SQL |
| SUP-08 | SuperAdmin (only with UAT_SUPER_USER / UAT_SUPER_PASS) | Every setting has a description (both files and app_config); right-now minutes in the file | ✅ PASS | 3 Dec; 56 backend + 12 web settings, 42 app_config fields |
| SUP-07 | SuperAdmin (only with UAT_SUPER_USER / UAT_SUPER_PASS) | The real password is kept in users.password and can be changed there | ✅ PASS | 3 Dec; runs without a SuperAdmin sign-in too |
| OTP-01 | Sign-in code (OTP), idle sign-out, mobile numbers | Sign-in settings are public: OTP on, idle minutes, default country code | ✅ PASS | 3 Dec |
| OTP-02 | Sign-in code (OTP), idle sign-out, mobile numbers | Sign-up asks for a valid mobile number | ✅ PASS | 3 Dec; none / too short / unknown code → 400 |
| OTP-03 | Sign-in code (OTP), idle sign-out, mobile numbers | Password first, then a 6-digit code (stored in login_otps.otp): no session until it is right | ✅ PASS | 3 Dec; letters / 5 digits 422, wrong code 401, resend too soon 429, code works once |
| OTP-04 | Sign-in code (OTP), idle sign-out, mobile numbers | Five wrong codes end the code | ✅ PASS | 3 Dec; wrong codes count toward the 5-minute lock |
| OTP-05 | Sign-in code (OTP), idle sign-out, mobile numbers | Idle sign-out after session_timeout_minutes | ✅ PASS | 3 Dec |
| OTP-06 | Sign-in code (OTP), idle sign-out, mobile numbers | Mobile number saved at sign-up, shown in /api/me, changed by an admin | ✅ PASS | 3 Dec |
| WEB-01 | Web app (pages, files, proxy) | Signed out, the main page goes to the login page | ✅ PASS |  |
| WEB-02 | Web app (pages, files, proxy) | Login page and the shared scripts load | ✅ PASS |  |
| WEB-03 | Web app (pages, files, proxy) | The API works through the web app (same origin) | ✅ PASS |  |
| WEB-04 | Web app (pages, files, proxy) | A user is sent away from the admin page | ✅ PASS |  |
| WEB-05 | Web app (pages, files, proxy) | An admin opens the admin page | ✅ PASS |  |
| WEB-06 | Web app (pages, files, proxy) | Redirects and sign-in answers are relative (works under a folder like /smart-ai/) | ✅ PASS | 2 Dec |
| AI-01 | AI (only with --ai; costs a few OpenAI tokens) | Greeting text for an agent | ⏭ SKIP | run with --ai |
| AI-02 | AI (only with --ai; costs a few OpenAI tokens) | Text to speech returns audio | ⏭ SKIP | run with --ai |
| ACC-01 | Account | Change my password: the old one stops working | ✅ PASS |  |
| ACC-02 | Account | Sign out ends the session | ✅ PASS |  |


### Calendar connection tests (20 Nov 2026)

Run against a real CalDAV server (Radicale on the test machine) and a test double of Google's and Microsoft's sign-in and calendar
APIs: 33 checks, all passed. Covered: CalDAV discovery, wrong password refused, password stored encrypted (`v1:…`), busy and free
slots, options that skip the busy hour, booking onto the CalDAV server, clash → 409 with options; Google and Microsoft sign-in
with PKCE, the return link only for its owner and only once, free/busy, booking with the access token, token refresh when it
expires; "right now" in the agent's minutes; disconnect. In the browser: connect CalDAV through the form, Sign in with Google
round trip back to the window, and a full chat (busy time → options → pick one → booked in Google Calendar). With the real
AI model the agent checked before booking, offered the free times, and used NOW for an urgent request. Real Google/Microsoft
accounts need the console keys first (MAN-11, MAN-12).

## 5. Screen checks (browser)

Run after `node uat/run-uat.mjs --keep`, signed in as the tester user and then the tester admin. Result of 20 Nov 2026.

| ID | Screen | Steps | Expected | Result |
|---|---|---|---|---|
| UI-01 | Login | Open `/login.html` | Sign in and Create account tabs; name, username, email, password fields | ✅ PASS |
| UI-02 | Start page | Sign in as a user with agents | Lands on **📊 Insights** (no hash in the address) | ✅ PASS |
| UI-03 | Insights | Look at the page | Slim greeting bar with agent picker and 7/30/90 days in one row; 6 tiles; daily stacked chart; channel mix; reply speed; busiest-times grid; intents; endings; agents table; meetings; messages; recent conversations | ✅ PASS |
| UI-04 | Insights | Hover a day, a heat square, the reply line | Tooltips with the numbers | ✅ PASS |
| UI-05 | Insights | Switch 7 / 30 / 90 days and pick one agent | Every part changes; headline names the agent | ✅ PASS |
| UI-06 | Insights | Click a recent conversation | Its summary opens | ✅ PASS |
| UI-07 | Menu | Read the top menu | 📊 Insights · 💬 Conversations · 🤖 Agent studio · 🧭 Guides | ✅ PASS |
| UI-08 | Conversations | Open before any call | The looping chat shows (hello, reply, typing dots) with "Start a call or a chat…" | ✅ PASS |
| UI-09 | Conversations | Start a chat or add the first message, then Clear | The looping chat disappears at the first message and comes back after Clear | ✅ PASS |
| UI-10 | Conversations | Agent card | AI models as **STT / TTS / LLM** tags with the provider; Tools chips 📅 Calendar, 🚨 Emergency, 📘 Playbook | ✅ PASS |
| UI-11 | Conversations | Click 🚨 Emergency (or 📘 Playbook) | Agent studio opens at Tools → that section, which glows; the cursor is on its first control | ✅ PASS |
| UI-12 | Conversations | Pick a playbook in Agent studio | The 📘 chip shows its name; with none it shows "＋ Add a playbook" | ✅ PASS |
| UI-13 | Conversations | Click Web call, Live chat, Voice chat, WhatsApp | Each shows its own panel; WhatsApp has country code + number on row 1, message + send on row 2 | ✅ PASS |
| UI-14 | Call summaries | Filter chips and a row | Chips All / Calls / Live chat / Voice chat / WhatsApp with counts; a row opens the record | ✅ PASS |
| UI-15 | Agent studio | Open each tab | Profile, Voice & AI, Availability, Tools all open | ✅ PASS |
| UI-16 | Agent studio | Close with ✕ | Goes back to the page you came from | ✅ PASS |
| UI-17 | New agent | ＋ New agent | Wizard steps Profile → Voice & AI → Availability → Tools → Review | ✅ PASS |
| UI-18 | Guides help center | Open 🧭 Guides; search "whatsapp"; chip Account; 👁 Show me where on Calendar; ▶ Step-by-step tour on Your insights | 13 topic cards; search and chips filter; Show me opens Agent studio → Tools and outlines 📅 Calendar for ~3 s; the tour starts at step 1 | ✅ PASS (2026-12-04) |
| UI-19 | Theme | Light/dark button | Every page follows; charts stay readable | ✅ PASS |
| UI-20 | Phone | Width 375 px | Cards stack in one column; no broken screens (see known issue K-1) | ✅ PASS |
| UI-21 | Admin | Sign in as admin | Lands on the admin dashboard | ✅ PASS |
| UI-22 | Admin | Menu | Overview · Users · Agents · 📈 Usage · 🧩 Agent types · Settings · Sign-ins · 📜 Activity log | ✅ PASS |
| UI-23 | Admin | Click a KPI tile | A user-by-user table opens | ✅ PASS |
| UI-24 | Admin | Users list | Testers listed; the SuperAdmin never appears | ✅ PASS |
| UI-25 | Admin | ✏️ Edit a user | Edit window with details and access (sections, features, agent and playbook types, 📊 Insights page) | ✅ PASS |
| UI-26 | Admin | Settings → 🎨 Theme | 8 theme cards; the current one marked; Moving background switch | ✅ PASS |
| UI-27 | Admin | Activity log | 👤 User activity first; filters Admin & settings, Sign-ins, All, by user | ✅ PASS |
| UI-28 | Admin | 📈 Usage | "Usage by user" table | ✅ PASS |
| UI-29 | Admin | Dark mode on a phone | Readable; menu wraps | ✅ PASS |
| UI-30 | All | Browser console | No errors on any page | ✅ PASS |


## 6. Manual cases that need the owner's OK

These use paid services or reach real people, so they are run by hand, on purpose, with the owner's agreement.

| ID | Case | Steps | Expected |
|---|---|---|---|
| MAN-01 | Live web call | Chrome, allow the microphone, 💬 Conversations → Start call, speak two sentences, say goodbye | Greeting plays at once; replies in about 3–4 s; the face lip-syncs; hang-up after goodbye; summary at the top; record saved with recording |
| MAN-02 | Barge-in | Talk while the agent speaks | Agent stops; ✋ chip; your words are used |
| MAN-03 | Silence | Say nothing for 8 s, twice | Agent checks in, then says goodbye and ends |
| MAN-04 | Live chat / voice chat | Type, or hold to talk | Replies; End & save writes a summary |
| MAN-05 | Speech providers | Switch STT/TTS to AWS, ElevenLabs, Cartesia (if keys are set) and press ▶ Play | Voice plays; on an error it falls back to OpenAI |
| MAN-06 | WhatsApp send | Send a test message to the owner's own number | Accepted by the gateway; record in Call summaries |
| MAN-07 | Summary by WhatsApp / email | Switch on in Tools, make a short call | Summary arrives on the owner's phone / mailbox |
| MAN-08 | Emergency | Say a keyword during a call | Banner with the contact; WhatsApp/email alert once |
| MAN-09 | SuperAdmin restart | 🔄 Restart backend, then 🔄 Restart web app (🗄 Server) | Back in 10–20 s; the page waits and reloads; output in each app's `logs/restart.log` |
| MAN-15 | Under a folder | Behind the live proxy at `https://tryai.telemune.com/smart-ai/` (folder stripped; or `web.base-path=/smart-ai` if kept): sign in, open Conversations, Agent studio, admin, connect a calendar | Every page, API call and redirect stays inside `/smart-ai/` |
| MAN-10 | HTTPS from another computer | Open `https://<server-ip>:8443` | Certificate warning once, then the mic works |
| MAN-11 | Google Calendar | SuperAdmin adds Google keys (Calendar Setup guide); a user connects with Sign in with Google; in a call, ask for a busy time, then a free one | Busy time refused with free options; free time booked and visible in Google Calendar |
| MAN-12 | Outlook / Microsoft 365 | Same with the Microsoft keys and an Outlook.com or work account | Same, visible in Outlook |
| MAN-13 | Yahoo / iCloud / Other (CalDAV, e.g. Zoho) | Connect with an app password; book a meeting in a call | Meeting appears in that calendar |
| MAN-14 | Right now | Caller: "book me right now" | Booked `calendar.immediate-minutes` from now (backend settings, default 5) if that time is free |


## 7. Known issues and notes

| ID | Severity | Issue | Status |
|---|---|---|---|
| K-1 | Low | On phones (375 px), the pages lay out about 440–460 px wide because the header (logo, menu, user button) doesn't shrink; the browser zooms out a little | **Fixed 4 Dec 2026** (menu row may scroll sideways; page fits 375 px) |
| N-1 | Info | In the API's "last 24 h" line on the admin page, errors include the 4xx answers the UAT causes on purpose (wrong password, refused access) | Expected |
| N-2 | Info | A conversation saved without `stats.avgResponse` text shows "avg reply —" in its record; the app always sends it, only hand-made records lack it | Expected |


## 8. Adding a test case

1. Add a `test("AREA-NN", "What a person checks", async () => { … })` in `uat/run-uat.mjs`, in the right `section(…)`. Use the tester sessions (`S.user`, `S.admin`, `S.other`, `S.made`) and `ok`/`eq`; `skip("why")` when it can't run.
2. Anything the test creates must belong to a tester, so the clean-up removes it. Never change real users' data; put shared settings back at the end of the test (see ADM-11).
3. Add the case to section 4 or 5 of this document, run it, and fill in the result.


## 9. Sign-off

| Role | Name | Date | Result | Signature |
|---|---|---|---|---|
| Tested by | DJ | 4 Dec 2026 | Phase 1: 79/79 automated, screen checks passed | |
| Product owner | | | | |
| Approved for release | | | | |
