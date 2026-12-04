# TelemuneSmartAi — Product & Technical Guide

4 Dec 2026 · Dhananjay · **Phase 1 (version 3.0)**: three roles with sign-in codes, Agent studio and New agent window, 4 channels, connected calendars, Insights, Guides help center, admin & SuperAdmin pages. Phase 1 scope, process flows and dependencies: `TelemuneSmartAi-Phase1.md`

## Contents

1. [Overview](#overview)
2. [Getting started](#getting-started)
3. [Accounts, roles and sign-up](#accounts-roles-and-sign-up)
4. [Agents](#agents)
5. [Main page and the Agent studio menu](#main-page-and-the-my-agents-menu)
6. [Making a call](#making-a-call)
7. [After the call: summaries, recordings and history](#after-the-call-summaries-recordings-and-history)
8. [Admin dashboard](#admin-dashboard)
9. [Data and storage](#data-and-storage)
10. [How it works (architecture)](#how-it-works-architecture)
11. [Settings, security and troubleshooting](#settings-security-and-troubleshooting)

## Overview

TelemuneSmartAi is a web app where you talk to AI voice agents through a call button in the browser: you speak, the agent answers out loud in a natural, emotional voice, and every call ends with a summary, statistics and an optional recording.

Each person signs in with their own account and can build several agents for different jobs: a personal assistant, a call assistant that answers for someone who is busy, a hospital front desk, a bank helpline, an HR recruiter and so on. Every agent keeps its own name, voice, language, AI models, persona and greeting, script, calendar and emergency numbers. An admin sees every user, agent, call and log from one dashboard, and edits the ready-made agent types and templates.

A typical call assistant answers: *"Hello, this is Brown, DJ's assistant. DJ isn't available to take your call right now, but I can schedule a meeting or pass a message on. Which would you like?"* It then books the meeting into the calendar or takes the caller's message for DJ.

The app is two applications: a **Spring Boot backend** (Java) that holds all the logic, the database access and the OpenAI calls, and a small **web frontend** that serves the pages at http://localhost:8323 and passes every request on to the backend. All data lives in a MySQL database called `ai-agent`; OpenAI does the thinking, listening and speaking.

### Features at a glance

| Area | What you get |
| --- | --- |
| Accounts | Sign in with a 6-digit code (WhatsApp / email; test code while testing), self sign-up with mobile number, three roles (SuperAdmin, Admin, User), automatic sign-out when idle, lockout after 5 wrong tries |
| Agents | Many agents per user, 15 agent types with ready-made templates, a 5-step New agent window and 🤖 Agent studio (Profile, Voice & AI, Availability, Tools); everything saves by itself |
| Persona | Each agent says who it works for and for which organization, with a greeting from its template or its own |
| Channels | 📞 Web call, 💬 Live chat, 🎤 Voice chat (hold to talk) and WhatsApp |
| Voice calls | Instant greeting, live captions, accurate speech-to-text, barge-in, emotional replies, automatic hang-up when the caller says goodbye, optional recording |
| Speech | Speech-to-text by OpenAI, ElevenLabs or AWS; voices by OpenAI, AWS Polly, ElevenLabs or Cartesia; speaking speed 0.5×–2× |
| Languages | The languages both chosen providers support, most spoken first (English (India), Hindi, Tamil, Telugu, Bengali, Marathi, … ); callers may mix languages |
| Calendar | Connect Google, Outlook, Yahoo, iCloud or any CalDAV calendar; the agent checks free time, books confirmed meetings and sends invitations |
| Messages | The agent takes messages for the person it works for (caller name, number, urgency, message) |
| Playbooks | Ready-made call scripts per agent type, or write your own |
| Emergency | Trigger words show a banner to call / WhatsApp / email the right contact; WhatsApp and email contacts get an alert |
| After the call | AI summary, transcript, recording, downloads; summary by WhatsApp / email; every channel in Call summaries |
| Insights | 📊 Start page with totals, charts per day and channel, busiest hours, intents, agents, meetings and messages |
| Help | 🧭 Guides help center: search, short steps per topic, 👁 Show me where, step-by-step tours with a draggable card |
| Admin | Dashboard with clickable totals, users and access, every agent, usage, agent types & templates, app settings, site theme, sign-ins, activity log; SuperAdmin: 🗄 Server (settings, live logs, database, restart) |
| Storage | 19 MySQL tables (users, sessions, codes, settings, agent types, templates, agents, playbooks, calls, summaries, calendar, messages, logs, country codes); recordings on disk |
| Look | Telemune branding, light and dark theme, a moving "network" background on every page (dots joined by lines that move away from the mouse), glass cards that rise in and lift on hover, a pill-shaped menu bar, chat bubbles that pop in with typing dots while the agent thinks, a ringing Start call button, a cartoon agent with a headset on the call card: a man when the voice is marked male in the voice list (today Cedar, Ballad, Ash, Echo, Verse), otherwise a woman, switching as soon as you change the voice. New voices need no change in the web app: their label ("… (male)" / "… (female)") decides. It breathes and blinks when idle, leans in with sound waves at the ear while listening, looks up with thought bubbles while thinking, and moves its mouth with the voice while speaking; the face shows each sentence's emotion (smile, eyebrows, blush, eyes) (all motion turns off when the computer's "reduce motion" setting is on) |

## Getting started

The project is two separate applications, each in its own folder with its own settings, run script, logs and README:

| App | Folder | For | Start |
| --- | --- | --- | --- |
| Backend (API) | `voice_ai_backend/` | backend team | `./run.sh` (port 8324) |
| Web app (pages) | `voice_ai_web/` | frontend team | `./run.sh` (ports 8323 http, 8443 https) |

On one computer, `./runScript.sh` in the `voice-assistant` folder starts both; then open http://localhost:8323 in Chrome or Edge.

### What you need

| Item | Detail |
| --- | --- |
| Java | JDK 21 or newer (voice_ai_backend) |
| Maven | Builds voice_ai_backend the first time and after code changes |
| Node.js | Version 22 or newer (voice_ai_web; no packages to install) |
| openssl | Makes voice_ai_web's HTTPS certificate |
| MySQL | Version 8, running locally (the database and tables are created automatically) |
| OpenAI API key | From platform.openai.com; pays for chat, voice and transcription |
| Browser | Chrome or Edge for live captions; any browser with a microphone works for OpenAI speech-to-text |

### Settings: one file per app

Settings live in two places only: each app's **`application.properties`** and the MySQL table **`app_config`**.

The backend's file, `voice_ai_backend/application.properties` (secrets, never committed), is grouped by category, each
starting with a line like `# ===== [Database] =====` (Server, Database, OpenAI, Accounts & security, Logging, Speech: AWS,
Speech: ElevenLabs, Speech: Cartesia, Email (SMTP), WhatsApp, Calendar, Other; plus Sign-in & OTP):

```
# ===== [Server] =====
BACKEND_PORT=8324
BACKEND_HOST=127.0.0.1

# ===== [Database] =====
MYSQL_HOST=localhost
MYSQL_PORT=3306
MYSQL_USER=root
MYSQL_PASSWORD=...
MYSQL_DATABASE=ai-agent

# ===== [OpenAI] =====
OPENAI_API_KEY=sk-...
```

Copy `voice_ai_backend/application.properties.example` to `voice_ai_backend/application.properties` and fill it in
(`run.sh` copies it for you when there is no settings file). The web app's file, `voice_ai_web/application.properties`
(no secrets), holds `web.port`, `web.https-port`, `backend.url` (where the backend runs), `web.base-path` and the HTTPS,
log and calendar-bridge settings; it is made on the first start from its example.
Environment variables with the same names still win. An old `.env` / `keys.env` (backend) or `config.json` / `.env` (web) is
moved into `application.properties` on the first start and renamed `*.migrated-<time>`; the key names are the same.

### Starting the app

1. Run `./runScript.sh`. It starts `voice_ai_backend/run.sh` (checks Java and `application.properties`, builds when the code changed, restarts an older copy, starts on port 8324, logs in `voice_ai_backend/logs/`) and then `voice_ai_web/run.sh` (checks Node, makes the HTTPS certificate, starts on 8323 and 8443, logs in `voice_ai_web/logs/`), and opens Chrome (`NO_OPEN=1 ./runScript.sh` skips the browser). Ctrl+C stops both. Each app can also be started on its own with `./run.sh` in its folder.
2. On every start the backend creates any missing tables, adds the ready-made agent types and templates (`voice_ai_backend/db/seed.sql`) if they're not there yet, copies the default settings (built into the backend, `defaults.json`) into the `app_config` table the first time, and creates the admin account if there are no users.
3. Open http://localhost:8323. Signed-out visitors are sent to the login page.
4. Sign in as **admin / admin@123** and change the password straight away (a banner reminds you).

The page ports are in `voice_ai_web/application.properties` (`web.port`, `web.https-port`); the backend port in `voice_ai_backend/application.properties` as `BACKEND_PORT`. After changing backend code, run `./run.sh` (or `./runScript.sh`) again: it rebuilds and restarts. The backend listens only on this computer by default; the browser always goes through the web app. To run the two on different servers: set `backend.url` in the web app's `application.properties`, and `BACKEND_HOST=0.0.0.0` plus `TRUSTED_PROXIES=<web server IP>` in the backend's.

**Under a folder** (e.g. `https://tryai.telemune.com/smart-ai/`): every address the pages use is relative, so the app works there
with no edits when the proxy in front strips the folder. If the proxy keeps the folder, set `web.base-path=/smart-ai` in the web app.

### Opening the app from other computers (HTTPS)

Browsers only allow the **microphone** on `https://` pages or on `localhost`. So on this computer you use
`http://localhost:8323`, but other computers on the network must use **https**:

1. `voice_ai_web/run.sh` makes an HTTPS certificate for this computer once (`voice_ai_web/certs/server.crt` + `.key`, made by
   `voice_ai_web/scripts/make-cert.sh`; it covers localhost, the computer's name and its current IP addresses) and prints the
   address to share, e.g. `From other computers: https://192.168.0.100:8443`.
2. On the other computer, open that address. Someone who opens `http://192.168.0.100:8323` is sent there automatically.
3. The first time, the browser warns "Your connection is not private" because the certificate is made by this computer,
   not by a public authority. Click **Advanced → Proceed to 192.168.0.100 (unsafe)**. The page opens and the microphone works.

**To remove the warning for good**, copy `voice_ai_web/certs/server.crt` to the other computer and trust it once:

| Computer | How |
| --- | --- |
| Windows | Double-click `server.crt` → Install Certificate → Local Machine → "Place all certificates in the following store" → **Trusted Root Certification Authorities** → Finish. Restart Chrome/Edge |
| Mac | Double-click `server.crt` (opens Keychain Access, add to **System**) → double-click the certificate → Trust → "When using this certificate": **Always Trust**. Restart the browser |
| Android | Settings → Security → Encryption & credentials → Install a certificate → CA certificate → pick `server.crt` |
| iPhone / iPad | Send yourself `server.crt` (AirDrop or mail), install the profile in Settings, then Settings → General → About → Certificate Trust Settings → turn it on |

Good to know:

- **IP address changed** (e.g. a new Wi-Fi)? `voice_ai_web/run.sh` notices and makes a new certificate; computers that trusted
  the old one need the new `server.crt`. `voice_ai_web/scripts/make-cert.sh --force` makes a new one by hand.
- HTTPS port: `web.https-port` in `voice_ai_web/application.properties` (8443). `web.https=off` there turns it off.
  Allow ports 8323 and 8443 in the computer's firewall if other computers can't connect.
- Over https the sign-in cookie is marked **Secure** (never sent over plain http).
- For a real server with a domain name, use a trusted certificate instead (e.g. Caddy or nginx with Let's Encrypt in
  front of port 8323); then no warnings and nothing to install anywhere.

## Accounts, roles and sign-up

Everyone must sign in, and each person sees only their own agents and calls; only an admin sees everyone.

### Two roles

| Role | Number | Lands on | Can do |
| --- | --- | --- | --- |
| Admin | 1 | Admin dashboard (`/admin.html`) | Everything a user can, plus: see every user, agent, call, summary and recording; add users, reset passwords, make admin or user, disable, delete; edit agent types and templates; change app settings; read the sign-in list and activity log |
| User | 2 | The agent page (`/`) | Create and use their own agents, playbooks, calls and calendar; change their own password |

### Signing in

1. Enter username and password on the login page. Tick **Keep me signed in** to stay signed in for 30 days; otherwise the sign-in lasts 12 hours (both adjustable by the admin).
2. **One-time code (OTP):** when a code channel is on (backend settings, category Sign-in & OTP), the page then asks for a 6-digit code.
   It is sent by WhatsApp to the account's mobile number (`otp_enabled_wp=1`), by email (`otp_enabled_mail=1`) or by SMS
   (`otp_enabled_sms=1`, not built yet), valid for 5 minutes. Codes are always 6 digits (numbers only). The code waiting for each
   account can be read in the database, table `login_otps`, column `otp` (for support). Five wrong codes end it; **Send a new code** works after 30 seconds.
   In test mode (`test_otp_enabled=1`) nothing is sent and the code is `test_otp_pass` (123456). The sign-in finishes only after the right code.
3. Admins go to the dashboard, users go to their agents.
4. **Signed out when idle:** after `session_timeout_minutes` (5) without activity (mouse, keys, touch; a live call counts as activity), the page
   warns 30 seconds before and then signs out ("You were signed out after a few minutes without activity"). A closed tab ends on the server after the same time.
5. Five wrong passwords for the same username from the same computer lock it for 5 minutes. Every attempt, successful or not, is recorded in the database (`login_attempts`) and listed for the admin.
6. **Sign out** and **Change password** are in the user menu at the top right.

### Creating an account (self sign-up)

1. On the login page, open the **Create account** tab.
2. Enter full name, a username (suggested from the name; 3–32 letters, numbers, dot, dash or underscore), an optional email, the **mobile number**
   (country code from the list, `country_code_default` = +91 picked first; the number must have the country's length, e.g. 10 digits for India) and a password of at least 6 characters, twice.
3. With a code channel on, the code step follows (it also confirms the number). The new account is a **User** and is then signed in. It starts with **no agents**: the "Create your first agent" **guided tour** starts by itself, and the main page shows a **＋ Create my first agent** button.

The admin can turn self sign-up off in **Admin dashboard → App settings**; the tab then disappears. At most 5 accounts can be created per computer per hour.

### Accounts the admin creates

The admin picks name, username, role and a temporary password (a Generate button makes one and copies the details). The new user must choose their own password after first sign-in. When the admin resets a password or disables an account, that person is signed out everywhere at once.

### Safety rules built in

- Each user's real password is kept in `users.password` (readable and changeable with SQL or the SuperAdmin's 🗃 Database tab),
  next to its scrypt hash in `password_hash`. Anyone with database access, or a copy of the database, can read every password, so keep
  the database and its backups protected. A plain password typed into `password_hash` also works.
- Sessions are a random token in a secure cookie; the database stores only its SHA-256 fingerprint.
- There is always at least one active admin: the last admin cannot be demoted, disabled or deleted, and admins cannot remove their own access.
- Deleting a user hides the account and frees the username, but keeps their agents, calls and recordings in the database so nothing is lost by mistake.

## Agents

An agent is one AI voice persona with its own job and setup; each user can create up to 20 (the admin sets the limit), and changing one agent never changes another agent or another user's agents.

### Agent types

The type gives the agent its default persona and greeting, and offers ready-made **templates** (persona, greeting, goal, steps, rules and summary focus). Types and templates are stored in the database (`agent_types`, `agent_templates`) and the admin can change them or add new ones; an agent uses its template live, so an edit reaches every agent using it on its next call.

| Type | Default role | Ready-made templates |
| --- | --- | --- |
| Personal Assistant | Sharp, friendly personal assistant | Daily planner, Reminders & to-dos, Message drafting |
| Call Assistant (for a person) | Someone's polite, discreet call assistant | Message & meeting desk (pre-selected), Call screening, Out of office |
| Customer Support | Patient support agent | Order issue & returns, Technical troubleshooting, Complaint handling |
| Telecom Care | Mobile network care executive | Recharge & data packs, VAS / caller tune deactivation, Network complaint |
| Hospital & Healthcare | Calm hospital front desk and patient care | OPD appointment, Lab report status, Discharge follow-up |
| Banking & Finance | Trustworthy bank service officer | Card block & dispute, Loan enquiry, Account & KYC help |
| Real Estate | Friendly property advisor (calendar on, for site visits) | Property enquiry (pre-selected), Site visit booking, Rental & tenant support, Sell or list a property |
| Sales | Friendly, non-pushy sales rep | Lead qualification, Demo booking, Upsell / renewal |
| Appointment Booking | Warm receptionist | Clinic booking, Salon booking, Reschedule / cancel |
| Payment Reminder | Polite billing reminder | Overdue bill reminder, EMI reminder |
| Feedback Survey | Upbeat survey caller | NPS survey, Post-service feedback |
| HR & Recruiting | Friendly recruiter | Candidate screening, Interview scheduling |
| Tutor & Coach | Encouraging tutor | Speaking practice, Mock interview |
| Wellness Companion | Supportive listener (not therapy) | Stress check-in, Sleep wind-down |
| Other / Custom | Helpful voice agent | Write your own |

Safety rules travel with the types: the hospital agent never diagnoses and sends chest pain or heavy bleeding to emergency; the banking agent never asks for a full card number, CVV, PIN, OTP or password.

### Creating and switching agents

1. On the main page, the **Agent for this call** dropdown switches agents. **🤖 Agent studio** in the menu lists them all; ★ marks the one that opens first.
2. **＋ New agent** (on the main page or in Agent studio) opens a step-by-step window. The numbered steps and a bar at the top show where you are; **Next →** / **← Back** move between steps, and you can click an earlier step to go back to it:
    1. **Profile**: the **Agent type** dropdown (for example Call Assistant; its description shows underneath) and **template** (the type's usual one is pre-selected, or "No template: free conversation"), a **name** (for example "Brown"), **Works for** (required for the Call Assistant), **Organization** and what it's for. A preview shows the first line the agent will say.
    2. **Voice & AI**: speech providers, language, voice, and the **⏩ Speed** bar beside **▶ Play** (plays a short hello in that voice at that speed).
    3. **Availability** (optional): days, hours and time zone when the person can take meetings.
    4. **Tools** (all optional), laid out exactly like Agent studio → Tools: **📅 Calendar** · **🚨 Emergency contacts** · **📘 Playbook** · **📨 Call summaries** (WhatsApp, Email, Flash SMS later). Switching **📅 Calendar** on opens the same **Connect a calendar** window and really connects it: Google / Outlook sign in in a **small window** (allow pop-ups for the site; the New agent window stays open with everything you typed), Yahoo / iCloud / Other connect with your **full email address** and an app password, checked by the calendar server at once. A calendar belongs to an agent, so connecting one saves the new agent at that moment; **Cancel** afterwards deletes it again. The switch **stays on only when a calendar is connected**: closing the window without one, or after a refused password, switches it off (the same in Agent studio when you've just switched it on). Emergency contacts use the same form as Agent studio; **＋ Add** writes a new playbook for this agent.
    5. **Review**: everything in one list, each with **Edit**. **✨ Create agent** then makes the agent with a progress bar (creating → opening → saving the settings → preparing its greeting → ready) and takes you to the call page with it selected.
   🧭 Guides → **Create your first agent** walks through all five steps. The steps are the same as the Agent studio tabs.
3. Switching loads that agent's settings everywhere. Switching is locked during a call.
4. In Agent studio, **☆ Default** makes the agent open first next time and **🗑** deletes it (its past calls stay in Call summaries).
5. To change what an agent is, pick a new **Agent type** in **Agent studio → 👤 Profile**. A new type is a new job, so a dialog first shows what will be reset and asks for approval; **Cancel** changes nothing. After **Change type and reset**, the database is updated in one step: template, greeting and description go to the new type's defaults; works for, organization and availability are cleared; the playbook is removed; the calendar and emergency settings go back to the defaults. Name, language, voice, AI models and past calls are kept. If the new type works for a person, fill in **Works for**.

The app remembers the last agent each user had open. A new account starts with no agents; nothing is created for it automatically.

### What belongs to an agent and what to the user

| Belongs to each agent | Shared by all of a user's agents |
| --- | --- |
| Name, language, voice | Saved playbooks (any agent can pick one) |
| LLM, speech-to-text and text-to-speech models | Call summaries list and totals (each call is labelled with its agent) |
| Selected playbook, template, works for, organization, availability, greeting | Calendar events (each records which agent added it) |
| Calendar on/off, emergency on/off and contacts (phone or email) | Account and password |
| Messages callers left with it | |

## Main page and the Agent studio menu

The menu at the top right has three buttons: **💬 Conversations** (the main page), **🤖 Agent studio**, which opens a pop-up window over the call page to create and edit agents, and **🧭 Guides**.

### 🧭 Guides

**🧭 Guides** is a **help center** (since 4 December 2026). At the top: a **search box** (for example *calendar*, *voice*, *WhatsApp*,
*password*) and chips **All · Getting started · Agent setup · Calls & chats · Account**. Each topic is a card with 3–5 short numbered steps
you can read at a glance, and two buttons:

- **👁 Show me where** closes Guides, opens the right page (for example Agent studio → Tools) and outlines the place with a one-line note.
  The outline goes away by itself after about 3 seconds, or at your next click, key, mouse-wheel or swipe. Nothing waits for you.
- **▶ Step-by-step tour** (small link) starts the guided tour of that topic, for anyone who wants to be walked through every click:
  the thing to click is highlighted, a card says what to do and the tour moves on when you've done it (**Back**, **Skip tour**, **Show me again**). If the card covers what you need, **drag it** anywhere by its ⠿ top line (mouse or finger); it stays there for the rest of the tour, and a double-click on that line puts it back next to the highlight.

Topics (each with its tour): Create your first agent, Your insights, Make a web call, Live chat / voice chat / WhatsApp, Profile & greeting, Voice & AI, Availability, Calendar, Emergency contacts, Playbooks, Summaries by WhatsApp & email, Call summaries and Your account (which also explains the sign-in code and the automatic sign-out). Each tour shows only when the account can use that part of the app. Tours you've finished get a ✓ on their card. A user with no agents gets "Create your first agent" automatically the first time they sign in.

### The main page (💬 Conversations)

The main page only has what you need to make a call:

1. **Agent for this call**: a dropdown at the top of the call card lists your agents ("Brown · for DJ"). ＋ creates a new one (hover it to see "Create a new agent").
2. **Start call**: the green button. Mute and record (●) sit next to it.
3. **About this agent**: a short card under it shows the basics: works for, organization, availability, language and voice, and the AI models.
4. **Playbook**: pick a script for this agent, or keep "Default: the agent's template". **✕** next to it removes the selected playbook (back to the template).
5. Small chips show whether the calendar and emergency detection are on; tap one to open that setting.
6. **✎ Edit agent** opens the agent in Agent studio.

On the right are the conversation and the call summaries.

### Agent studio (create and edit)

**🤖 Agent studio** opens as a pop-up window over the call page (close it with ✕, Escape or a click outside). Your agents are listed on the left (★ = the one that opens first) with **＋ New agent** below them. The selected agent's settings are on the right, under its name. The header holds **💬 Conversations** (back to the main page with this agent), **☆ Default** and **🗑 Delete**.

Every change saves itself within a second: there is no Save button. A small pill in the header shows **Saving…**, then **✓ Saved**. The next reply already uses the new setup.

| Tab | What you set |
| --- | --- |
| 👤 Profile | **Agent type** (change it any time, for example Personal Assistant → Call Assistant); Template; **Works for** (required for a Call Assistant); Organization; **Others** (optional: anything else the agent should know, added to its instructions); **First line of every call** (empty = the template's) |
| 🧠 Voice & AI | Three cards: 🎙 **Speech-to-text** (hears the caller: OpenAI, ElevenLabs Scribe, AWS Transcribe), 🔊 **Text-to-speech** (the agent's voice: OpenAI, AWS Polly, ElevenLabs, Cartesia) and 🧠 **LLM** (thinks and replies). **Only admins** pick the models; users see the default LLM. Below: 🌐 **Language** (only those both providers support, most spoken first) and 🗣 **Voice** (the cartoon agent becomes a man or a woman to match), then the **⏩ Speed** bar (0.5× to 2×) with **▶ Play** on the right. A provider without keys shows "not set up"; if one fails during a call, the agent quietly switches to OpenAI |
| 🕒 Availability | Quick picks **🌐 24×7** (every day, all day), Weekdays, Every day, None; days (Mon … Sun), From and To, time zone. **🎉 Off on public holidays** with the country (the agent knows that country's national holidays and today's date, and suggests the next working day). **🏖 Days off**: pick single dates (leave, office closed); past ones drop off by themselves. An optional other note. The agent only offers meeting times inside these hours |
| 🧰 Tools | 📅 **Calendar**: just a switch. Switching it on asks **where you keep meetings**: Google Calendar, Outlook, Yahoo, Apple or other; each booked meeting then gets a one-click **＋ Add** button for that calendar (no account link needed), plus .ics export. 🚨 **Emergency contacts**: a compact form on the left (related to, 📞 phone / 💬 WhatsApp / ✉️ email, country code from the database or ☎ Local for numbers like 108, keywords) and the saved contacts as cards on the right (✎ edit, 🗑 remove). 📘 **Playbook**: pick, add, remove. 📨 **Call summaries**: WhatsApp, Email and Flash SMS (later) cards that light up when switched on |

### Playbooks

A playbook is your own script: role, goal, steps, rules and what the summary should focus on.

- With no playbook selected, the agent runs its template, or its type's default role if it has no template.
- **📘 Playbooks → ＋ Add playbook** → pick an agent type → pick a ready-made script or Custom → edit the fields → save.
- Choose the playbook for a call from the **Playbook** dropdown on the main page or in the Playbooks tab. Playbooks belong to the user, so all of their agents can use them; each agent remembers its own choice.

### Typing in the app

Every text box and dropdown reacts as you use it: placeholders gently breathe while empty, the box lifts with a glowing ring in the theme colours when you click into it, and its border tints on hover. It works in light and dark mode and switches off when the computer asks for reduced motion.

### Call summaries by WhatsApp and email

In **🧰 Tools → 📨 Call summaries**, switch on **WhatsApp** and/or **Email** and enter the number (with country code) or
email address (several: separate with commas). After every call the AI summary is sent there automatically, in the
background; it also stays in Call summaries as always. Email uses the Gmail account in `voice_ai_backend/application.properties`;
WhatsApp uses the Telemune WhatsApp gateway (template `ai_message_summary`). **Flash SMS** is shown and will be added later.
A channel the server isn't set up for shows "not set up on the server yet".

### Emergency contacts

In **🧰 Tools → 🚨 Emergency contacts**, turn it on and an **＋ Add emergency contact** form appears:

1. **Related to**: Ambulance, Police, Fire, Women helpline, Mental-health helpline, Child helpline, Disaster, All emergencies or Other (give it a name).
2. **Contact by**: 📞 Phone, 💬 WhatsApp or ✉️ Email.
3. **Number** or **Email**: a phone number is filled in for the chosen service (108, 100, 101, 1091, 14416, 1098, 1078, 112) and editable; for email, type the address (for example the office security desk).
4. **Keywords**: tap suggestions or type your own (for example "chest pain", "bachao", "intruder").

Adding the same service again updates it instead of duplicating it. During a call, a matching word shows a red 🚨 banner with a tap-to-call, WhatsApp-chat or email link, and the agent leads its reply with that contact. A WhatsApp or email contact also gets an **alert message from the server** (once per call): the WhatsApp emergency template, or an email saying which word was heard. The agent also spots emergencies described in other words or languages.

## Making a call

A call is a loop: the agent listens until you pause, turns your speech into text, writes a short reply and speaks it, then listens again until you say goodbye.

![One call: 7 steps, 1 decision](images/call-flow.png)

The agent always speaks first, and the loop repeats for every turn; saying goodbye ends the call and saves it.

### Step by step

1. **Start call.** Pick the agent in **Agent for this call**, then press the green button. The app opens the microphone, starts recording (if ● is on), clears the previous conversation and starts the visualizer.
2. **Greeting.** The agent greets you first, straight away: its greeting (and the audio) is prepared as soon as the agent is selected, so it starts speaking the moment you press Start call. It speaks in its language (a non-English greeting is translated once and remembered), for example "Hello, this is Brown, DJ's assistant. DJ isn't available to take your call right now, but I can schedule a meeting or pass a message on."
3. **Listening.** Your speech is recorded from the first word. As soon as you start talking your bubble appears in the chat with a 🎙 and ripples that grow with your voice ("Listening…"), and your words write in live (Chrome and Edge), and a voice detector checks the mic level every 50 ms.
4. **Transcribing.** After a short pause (0.4 s) the recording is already sent to OpenAI `gpt-4o-transcribe`, so the text is ready when the agent decides you've finished (after 1 second of silence; if you keep talking, that early text is thrown away). It goes with a hint about the language and the agent's last sentence so names and numbers come out right. This accurate text replaces the live words in your bubble at once; words it changed flash softly for a moment. Pure noise is ignored.
5. **Thinking.** The text goes to the agent's LLM along with the recent conversation and its instructions (role, playbook, language, calendar and emergency rules). The reply streams back word by word, and the agent starts speaking as soon as the first phrase is written (it may end at a comma).
6. **Speaking.** Each finished sentence is sent to text-to-speech in the emotion the agent chose for it and streamed: it starts playing while the audio is still arriving, in order, at the agent's speaking speed, while the next one is prepared. **You can talk over the agent:** the mic keeps listening while it speaks, and when you speak for about a third of a second it stops at once and listens (an "✋ interrupted" chip marks its reply). Your first words are kept. Tapping the avatar also interrupts. Each agent bubble ends with just the agent's name, the time and ⏱ how long until you heard it (hover it for first words / voice / full reply); meeting, message and interrupted chips still show.
7. **Goodbye.** When you clearly want to end ("bye", "that's all", "rakhta hoon" in any language), the agent says one short goodbye and hangs up by itself 0.8 seconds later. You can also press End call at any time.

### How the agent talks

- Short and human: one or two sentences, about 25 words, one question at a time.
- No bot phrases ("As an AI", "I'd be happy to assist") and no lists.
- If you correct something ("no, I meant Saturday"), the correction wins and the agent confirms it.
- If a word sounds misheard, the agent checks ("Sorry, did you say Friday?").
- It matches your language, including mixes like Hinglish, and your mood: soft when you're upset, upbeat when you're happy.

### What you see on each turn

Each of your messages gets chips for **intent** (what you want, in a few words), **mood**, **language** and **reply time**; each agent message shows the emotions used. A box above the chat keeps it short: 🎯 what the caller wants and the turn count while you talk, then 📋 the AI summary in up to three lines when the call or chat ends. **More ▾** opens the full summary, its statistics and the download buttons (summary + transcript, recording); the summary is not repeated inside the chat. The **− 100% +** buttons next to Clear zoom the conversation out (smaller, so you see more older messages at once) or in (bigger text); your choice is remembered in this browser. The ring around the avatar moves with your voice (green) and the agent's voice (the colour of its current emotion), with orbiting dots while it thinks.

The agent has 20 emotions: neutral, happy, excited, cheerful, calm, empathetic, sad, apologetic, encouraging, confident, serious, curious, surprised, thoughtful, concerned, reassuring, grateful, playful, urgent, proud.

### During a call, if enabled

- **Calendar**: once a booking or meeting is confirmed, the agent adds it (with the caller's name in the title), a 📅 chip appears on the reply and the event shows in the Calendar section.
- **Messages**: when the caller wants to leave a message, the agent takes their name, callback number and message, reads it back, and after they confirm saves it: a "📨 message saved for DJ" chip appears, and the message is saved with the call (in its transcript and summary file). Urgent messages are marked.
- **Emergency**: a matching keyword shows a red banner with the number to call, and the agent tells you to call it first.

- **Silence**: if you say nothing for 8 seconds, the agent checks in ("Are you still there?"). After 2 check-ins with no answer it says a short goodbye and ends the call ("no answer from the caller"). Both numbers are set in Admin → App settings.

### Four ways to talk to the agent

At the bottom of the **Conversation** area, **Talk by** offers four options. **Web call** is selected by default (its
Start call button stays on the call card). Choosing another option **ends what's running** (a call is hung up and a chat
is saved with its summary, as if you had pressed End) and **clears the conversation**, so the new channel starts empty.

| Option | How it works |
| --- | --- |
| 📞 **Web call** | The live voice call described above |
| 💬 **Live chat** | Type a message; the agent greets you and answers in text straight away (no microphone needed). **End chat** saves it to Call summaries with an AI summary, and sends the summary by WhatsApp/email if switched on |
| 🎤 **Voice chat** | **Hold** the mic button, speak, **let go**: the agent hears you (with its speech-to-text provider) and answers out loud and in text. **🎙 Mute / unmute** switches the microphone off and on; the red **End** button (shown once it has started) ends it and saves it like a call |
| WhatsApp | Pick the **country code** (🇮🇳 +91 India first, then 🇺🇸 +1, 🇦🇪 +971 …; the list is the `country_codes` table) and type the mobile number on the first row, then the message and **Send on WhatsApp** on the second row: it goes from your WhatsApp business number through the Telemune gateway. It is sent inside the approved **Conversation Summary** template, so it arrives even if the person has never written to that number (WhatsApp drops plain typed text outside 24 hours of the person's last message) |

## After the call: summaries, recordings and history

When a call ends, the app writes an AI summary, saves the call to the database with its transcript and statistics, uploads the recording if one was made, and shows it at the top of **Call summaries**.

### The call summary

The summary is written by the chat model in fixed sections, so every call reads the same way:

- **Summary**: two or three sentences on what happened.
- **Caller intent**: the main thing the caller wanted.
- **Caller mood**: at the start and at the end.
- **Key details**: the facts that matter, focused by the playbook (for example mobile number, plan, refund reference).
- **Action items** and **Outcome**.

The downloadable summary file adds the header (call ID, agent, start time, playbook, duration, turns, average reply, languages, mood path, tokens, emergencies, calendar events, messages taken) and the full annotated transcript.

### Call summaries panel

Call summaries keeps **every kind of conversation**: 📞 web calls, 💬 live chats, 🎤 voice chats and the WhatsApp messages you send from the Conversation card. Five tiles show your totals across all your agents: records, talk time, tokens used, average reply time and recordings. Click any tile, or **Show all**, to open the list.

Filter buttons at the top of the list (**All · 📞 Calls · 💬 Live chat · 🎤 Voice chat · WhatsApp**, each with its count) show one kind at a time. Each row has a badge for its kind, the agent's name, the playbook, date, duration, turns, mood path and whether there is a recording; a WhatsApp row shows the number it went to, whether it was sent, and the message. Click a row to see the full summary, statistics, the recording player and the transcript with intent, mood, language and emotion chips; download the summary file or recording; or 🗑 delete the call (its summary and recording go with it). The list is paged, 5 calls per page by default.

### Recordings

The ● button records both sides of the call (your microphone and the agent's voice) as a .webm audio file. Recordings are stored as files on the server, one folder per user, and the database keeps their names and sizes. The upload limit is 100 MB per recording.

### Tokens and costs

Token totals count the chat replies and the summary. Text-to-speech audio is not included because OpenAI doesn't report it as tokens.

## The agent card on Conversations

Under the call card, the agent card shows who the agent works for, its availability, language and voice, and **AI models** as three tags: **STT** (who hears), **TTS** (who speaks) and **LLM** (who thinks), each with its provider. **Tools** shows three chips: 📅 Calendar, 🚨 Emergency and 📘 Playbook. Click one to open Agent studio → Tools right at that section, where you can switch it on, add contacts, or pick or add a playbook.

Before the first call or chat, the conversation area plays a short looping chat. It clears as soon as a conversation starts.

## 📊 Insights

The **📊 Insights** is the first page after you sign in (users with at least one agent). Pick **7, 30 or 90 days** and **all agents or one**; everything on the page follows that choice.

- **Totals:** conversations, talk time, average reply, meetings booked, messages taken and AI tokens, each with the change against the period before and a small trend line.
- **Conversations per day**, coloured by channel (web call, live chat, voice chat, WhatsApp). Hover a day for the numbers, or press **Show as table**.
- **How people reach you:** the share of each channel. **Reply speed:** the average reply per day against a 3.5-second goal.
- **Busiest times:** a weekday × hour grid in your own time zone; darker squares are busier.
- **What callers want:** the most common caller intents. **How conversations ended:** caller said goodbye, ended from the page, chat closed, and so on.
- **Your agents:** conversations, trend, average reply, meetings and the last conversation for each agent.
- **Upcoming meetings**, **messages for you** (urgent ones marked) and **recent conversations** (click one to open its summary).

An admin can switch the Dashboard off for a user in ✏️ Edit → access (📊 Insights); the user then starts on 💬 Conversations. The guide "Your insights" walks through the page.

## 📅 Connected calendar

Switch on **📅 Calendar** (Agent studio → Tools) and the **Connect a calendar** window opens. It has two steps: **1** choose **Google, Outlook, Yahoo, iCloud or Other**; **2** connect it: Google and Outlook open a sign-in, Yahoo and iCloud show three short steps for making an app password, and Other (Zoho, Fastmail, Nextcloud, any CalDAV calendar) also asks for its CalDAV address. The window only connects the calendar; it no longer lists meetings. Once connected, the agent asks the caller for a day and time, checks it is free in that calendar (and inside the owner's working hours), books it straight in, and offers up to three free times when it is taken. If the caller wants it **right now**, it is booked a few minutes from now (5 by default, set by the SuperAdmin: `calendar.immediate-minutes`). Setup steps for the SuperAdmin and every provider: `docs/TelemuneSmartAi-Calendar-Setup.md`.

## Site theme

An admin with **⚙️ Settings** picks one look for the whole site in **Settings → 🎨 Theme**. It applies to the login page, the call page and the admin dashboard, for every user, straight away. Each theme has its own colours for light and dark mode, its own moving background and its own way cards come in:

| Theme | Feel | Background | Cards come in |
|---|---|---|---|
| Telemune Violet | The original look | Network lines | Rise up |
| Ocean Breeze | Calm, fresh | Flowing waves | Slide in |
| Sunset Coral | Warm, friendly | Aurora glow | Zoom in |
| Emerald Grove | Health, finance | Rising fireflies | Rise up |
| Midnight Gold | Premium | Twinkling stars | Blur fade |
| Corporate Blue | Clean, quiet | Soft drift | Blur fade |
| Neon Pulse | Bold, techy | Neon grid | Tilt in |
| Rose Quartz | Soft, playful | Floating bubbles | Pop |

**Moving background** turns the animation off for everyone (a still background). People whose device asks for less motion never see it move. Each person still chooses light or dark with the 🌙 button.

## SuperAdmin

Above the admins there is one **SuperAdmin** (role 0). It is set up on the server, not in the browser (steps in `voice_ai_backend/README.md` → SuperAdmin: two lines in `application.properties`, restart, sign in, change the password, remove the password line). It is an ordinary row in `users` with `role_id` 0.

**Hidden from everyone else.** Admins and users never see the SuperAdmin: it is left out of the users list, the totals, Created by, Calls & usage, template counts, the activity log and the sign-in list. Opening it by id answers "User not found", and the SuperAdmin pages answer "Not found". Messages to admins never name it.

The SuperAdmin sees everything an admin sees, plus:

| Where | What |
| --- | --- |
| 🛡 Admins | Every admin with email, status, last sign-in, who created them, the dashboard sections they can open, what is switched off for them, and **the users each admin created**. **＋ Add admin**; **✏️ Edit & access** changes their details and ticks which **dashboard sections** they see (Overview, Users, Agents, Calls & usage, Templates, Settings, Sign-ins, Activity) and which **app features** they get |
| 🗄 Server | Three tabs, see **The Server page** below |
| 🔄 Restart backend | In the dashboard header, on the Server page and in the main page's user menu. The page waits and reloads when the backend is back (about 10 seconds) |

### The Server page (SuperAdmin only)

Admin dashboard → **🗄 Server** has three tabs and two buttons, **🔄 Restart web app** and **🔄 Restart backend**:

| Tab | What |
| --- | --- |
| ⚙️ Settings | Both settings files, `voice_ai_backend/application.properties` and `voice_ai_web/application.properties`, grouped by category, **one row per setting** with what it does, its default and an input that fits (a drop-down for fixed values such as 1/0, true/false, DEBUG/INFO; a number box; a text box). Settings that are not in the file yet are listed too ("not in the file · default …"): choose or type a value to add them. Passwords and keys show as •••• and only change when you type a new value; 🗑 removes a line; a search box filters. Below them, the **app_config** table, one form per section, again one field per setting with its description (switches for on/off, number boxes, a small JSON box for lists); **{ } JSON** edits a whole section as text. Saving a file keeps a backup in `config-backups/` and asks for a restart; app_config changes apply at once |
| 📜 Live logs | The backend's `backend.log`, `error.log`, `restart.log` and the web app's `web.log`, `error.log`, `restart.log`, following new lines live. Filter by text, WARN / ERROR only, pause, clear the view. Watching does not add lines to the logs |
| 🗃 Database | Every table: browse, search, sort, edit, add and delete rows. A SQL box runs one statement at a time (reads show up to 500 rows). DROP, TRUNCATE, ALTER, RENAME, GRANT, REVOKE, MySQL user changes and UPDATE or DELETE without WHERE ask a second time first. A password typed into `users.password_hash` here is stored hashed |

Every change is in the activity log (`server.config`, `server.restart`, `db.update`, `db.insert`, `db.delete`, `db.sql`). For
everyone else these pages and their addresses answer "Not found".

**Who sees what.** Admins create users (only the SuperAdmin creates admins). In **✏️ Edit** an admin ticks what each user can see in the app: the talk channels (Web call, Live chat, Voice chat, WhatsApp), the Agent studio tabs (Profile, Voice & AI, Availability, Tools) and the tools inside (Calendar, Emergency, Playbook, Call summaries delivery), the Call summaries list, and whether they may create or delete agents. An admin can only give what it has itself; the SuperAdmin sets that for each admin. The same window also limits **which agent types** a user (or admin) can pick and **which playbook types** they can add, with a count such as *3 of 15*; ticking every box means all types, including ones added later. A user made by an admin never gets more types or features than that admin has, even if its access was never edited or the admin was limited later. The 🛡 Admins cards show each admin's counts. The **Created by** column in Users shows who made each account.

## Admin dashboard

Admins land on `/admin.html`, a single page that shows every user, every agent and every call, with tools to manage accounts and app settings. **Open my agent** at the top takes the admin to their own agents.

### Menu

A pill menu at the top (it stays in view while scrolling) opens one section at a time: **📊 Overview · 👥 Users · 🤖 Agents · 📈 Usage · 🧩 Agent types · ⚙️ Settings · 🔐 Sign-ins · 📜 Activity**. Each section has its own link (for example `/admin.html#users`).

### 📊 Overview

Totals grouped by category: **👥 People** (users, agents), **📞 Conversations** (records, talk time, average reply, recordings), **🔢 AI usage** (tokens) and **📚 Content** (playbooks, booked events, new messages, templates). **Click any tile** to see it user by user (for example Records shows calls, live chats, voice chats and WhatsApp messages per user; Tokens shows input and output); click a user there to open everything about them. Below: the five most active users and the latest activity.

### 👥 Users

A table with each user's role, status, agents, records, talk time, tokens and last sign-in, a filter (all, admins, users, disabled) and search. Row buttons:

| Button | What it does |
| --- | --- |
| 👁 View | Every agent with its language, voice, providers, playbook, calendar and emergency setup; playbooks; usage; the user's calls, chats and WhatsApp messages page by page. Click one for its summary, recording and transcript |
| ✏️ Edit | Change the **name, username, email, role (user/admin) and status (active/disabled)**, or **🔑 Reset password** (a new temporary password; the user is signed out and must change it). Disabling signs the user out at once. You can't remove your own admin access, and there is always at least one active admin |
| 🗑 Delete | Hides the account (data is kept in the database) |
| ＋ Add user | Creates an account with a temporary password (no agents; the user creates their own) |

### 📜 Activity

Opens on **👤 User activity**: what people did in the app (agents created and set up, calls and chats saved, playbooks, messages taken, WhatsApp sent, emergency alerts). The other filters are **🛡 Admin & settings** (accounts, access, templates, app and server settings, restarts), **🔐 Sign-ins** and **All**, plus a user picker. The Overview's *Latest activity* shows user activity too.

### 🤖 Agents and 📈 Usage

**Agents** lists every agent of every user: owner, type, language and voice, providers (speech-to-text · text-to-speech · LLM, with the model), tools (📅 calendar, 🚨 emergency contacts, 📘 playbook) and booked events. **Calls & usage** shows per user: records split into 📞 calls, 💬 chats, 🎤 voice chats and WhatsApp, talk time, turns, tokens, average reply, recordings and the last call. Click a row to open that user.

Admins can read other users' agents and calls; they edit accounts, not another user's agents or calls.

### Agent types & templates

**🧩 Agent types** in the menu lists every type on the left. Pick one to edit:

- **The type**: name, icon, description, the persona used when an agent has no template, the greeting, and three switches: *Ask "works for whom?"* (makes it required), *Calendar on for new agents*, and *Available to users*.
- **Its templates**, one panel each: name, persona, greeting, goal, steps and rules (one per line), what the summary should cover, *Pre-selected for new agents* and *Available to users*. Each shows how many agents use it. Save or 🗑 delete (agents using a deleted template go back to free conversation).
- **＋ New template** and **＋ New type** add new ones.

Every greeting box shows a live example (with Brown, DJ and Telemune). In any text `{agent}` is the agent's name, `{owner}` who it works for and `{org}` the organization; a part in `[[ … ]]` is left out when a value inside it is empty, so `Thank you for calling[[ {org}]]` reads well with or without an organization.

### App settings

| Setting | Default | Meaning |
| --- | --- | --- |
| Self sign-up | On | Shows Create account on the login page |
| Session length | 12 hours | How long a sign-in lasts without Keep me signed in |
| Keep me signed in | 30 days | How long a remembered sign-in lasts |
| Agents per user | 20 | Most agents one user can create |
| Re-ask after silence (seconds) | 8 | How long the caller may stay silent before the agent checks in (0 = never) |
| Re-asks before hanging up | 2 | Check-ins with no answer before the agent says goodbye and ends the call |

Changes are saved to the database and apply immediately.

### Sign-ins

Every sign-in attempt, newest first: username, ✓ or ✕ with the reason (ok, wrong password, unknown user, disabled, locked) and the time.

### Activity log

A paged list, newest first, of who did what and when: sign-in, sign-out, failed sign-in, sign-up, password change, users added, changed or deleted, agents created, edited or deleted, agent setup changes, playbooks added or removed, calls saved or deleted, calendar events, messages taken or handled, template and type changes, and app-setting changes. Above it, a line shows API requests, errors and average response time for the last 24 hours.

## Data and storage

All data and settings live in the MySQL database `ai-agent` (16 tables); only call recordings are kept as audio files on disk.

The tables are defined in `db/schema.sql` and the ready-made types and templates in `db/seed.sql`; the backend runs both on every start (only adding what's missing). All times are stored in UTC.

### Tables

| Table | Holds | Main columns |
| --- | --- | --- |
| `roles` | The two roles | id (1 admin, 2 user), name, description |
| `users` | Accounts | id, username, name, email, role_id, password_hash, must_change_password, disabled, signup_source (setup, admin, self, import), last_login_at, deleted_at |
| `sessions` | Who is signed in | token_hash, user_id, ip, user_agent, expires_at |
| `login_attempts` | Every sign-in attempt | username, user_id, ip, user_agent, success, reason, created_at |
| `app_config` | Shared settings, one JSON document per section | section (branding, agent, models, speechToText, conversation, history, calendar, emergency, auth), value |
| `agent_types` | The agent types | type_key, name, icon, description, role (persona), greeting, needs_owner, default_calendar, sort_order, active |
| `agent_templates` | Ready-made scripts per type | id, type_key, name, role (persona), greeting, goal, steps, rules, summary_focus, is_default, active |
| `agents` | Each agent's own setup | id, user_id, name, agent_type, template_id, owner_name, organization, owner_availability, availability_plan, meeting_minutes, speech_speed, greeting, description, language, voice, chat_model, tts_model, stt_engine, stt_model, playbook_id, calendar_enabled, emergency_enabled, is_default |
| `emergency_rules` | Emergency contacts per agent | agent_id, label, contact_type (phone or email), number (or email), keywords (JSON), sort_order |
| `playbooks` | Users' saved call scripts | id, user_id, agent_type, name, role, goal, steps, rules, summary_focus |
| `calls` | Every finished call, live chat, voice chat and sent WhatsApp message (`channel`: call, chat, voice, whatsapp) | id, user_id, agent_id, agent_name, channel, started_at, ended_at, duration, turns, tokens, avg_response_ms, stats, transcript, recording file details |
| `call_summaries` | The AI summary and the full summary file text | call_id, summary, full_text |
| `calendar_events` | Events agents booked | id, user_id, agent_id, title, start_at, duration_min, notes |
| `messages` | Messages callers left | id, user_id, agent_id, agent_name, for_name, caller_name, caller_number, urgency, message, status (new, done) |
| `activity_logs` | Who did what | user_id, username, action, target, details, ip, created_at |
| `api_logs` | Every API request | user_id, agent_id, method, path, status, duration_ms, created_at |

Deleting an agent keeps its calls, events and messages (their agent link is cleared). Logs have no links to other tables, so history survives when users are deleted.

### Files on disk

| Location | Contents |
| --- | --- |
| `voice_ai_backend/data/users/<userId>/recordings/` | Call recordings (.webm) |
| `backups/pre-mysql-2026-11-17/` | Full copy of the old file-based data before the move to MySQL |
| `backups/pre-login-2026-11-17/` | Older copy from before accounts were added |
| `voice_ai_backend/application.properties` | All backend server settings and secrets: OpenAI key, MySQL login, port, logging, provider keys (never committed) |
| `voice_ai_backend/config-backups/`, `voice_ai_web/config-backups/` | A copy of the settings file before each save from 🗄 Server |
| `voice_ai_backend/logs/backend.log`, `error.log` | The backend's logs: everything / problems only |
| `voice_ai_web/application.properties` | Page ports, the backend address, base path, HTTPS (never committed) |
| `voice_ai_web/logs/web.log`, `error.log` | The web app's logs: every request / problems only |
| `voice_ai_web/certs/` | The HTTPS certificate (never committed) |

### Version history (git)

The code is in a git repository and every change is committed first, so any earlier version can be restored. Secrets, recordings (`voice_ai_backend/data/`), logs, certificates and backups are excluded from git.

## How it works (architecture)

The browser talks only to the web frontend; the frontend passes every `/api` request to the Spring Boot backend, which checks who is signed in, picks the right agent and its template, calls OpenAI, and reads and writes MySQL and the recording files.

![Architecture: browser, web frontend, Spring Boot backend, OpenAI, MySQL, disk](images/architecture.png)

| App | Folder | Built with | Job |
| --- | --- | --- | --- |
| Web app | `voice_ai_web/` | Node.js, no packages; plain HTML, CSS and JavaScript, no build step | Serves the pages, sends signed-out visitors to the login page, forwards `/api` (including the streamed replies) to the backend |
| Backend | `voice_ai_backend/` | Spring Boot 3.5, Java 21, JdbcTemplate, MySQL Connector/J | Accounts, agents, templates, calls, messages, calendar, admin, logs; OpenAI chat, voice, transcription and summaries |

Because the browser sees one address, the sign-in cookie and the live reply stream work without extra setup, and the backend stays private to the computer.

### What happens on every request

1. The page sends the request with the session cookie and an `X-Agent-Id` header naming the selected agent.
2. The frontend forwards it to the backend, whose request filter checks the session (no session: a 401 error, and the page goes to sign-in) and blocks data-changing requests from other websites.
3. Admin-only routes are refused for users. An admin may read another user's data with `?as=<userId>` (read-only).
4. The backend loads the agent, but only if it belongs to that user; otherwise it uses their default agent. Its template and persona build the role and greeting part of the instructions.
5. Settings are layered: built-in defaults, then `app_config` from MySQL, then the agent's own setup.
6. The handler runs, then the request is written to `api_logs`; important actions also go to `activity_logs`.

### The reply format the agent uses

The LLM starts every reply with tags the page reads and removes before showing or speaking it, and puts an emotion before every sentence:

```
<intent:refund for caller tune charge><mood:angry><lang:Hinglish>[apologetic] Oh no, sorry about that. [curious] Which number is it?
<intent:end call><mood:satisfied><lang:English><hangup:yes>[grateful] Glad I could help, bye!
<intent:book dental cleaning><mood:neutral><lang:English><calendar:Dental cleaning|2026-11-21T18:30|30>[happy] Done, it's on your calendar.
```

| Tag | Used for |
| --- | --- |
| intent, mood, lang | The chips under each caller message and the bar above the chat |
| [emotion] | How text-to-speech says that sentence |
| hangup:yes | Ends the call after the goodbye |
| calendar:TITLE\|DATE TIME\|MINUTES | Adds a calendar event (only when Calendar is on) |
| message:NAME\|NUMBER\|URGENCY\|MESSAGE | Saves a message the caller left |

### Main API routes

| Route | Purpose |
| --- | --- |
| POST /api/login, /api/logout, /api/signup | Sign in, sign out, create account |
| GET /api/me, POST /api/me/password | Who is signed in, change password |
| GET, POST, PATCH, DELETE /api/agents | List, create, edit, delete agents |
| GET /api/config, POST /api/settings | Read and auto-save the selected agent's setup |
| POST /api/chat | Streamed reply (server-sent events) |
| POST /api/transcribe, /api/tts | Speech to text, text to speech |
| POST /api/greeting | The agent's first line, ready to speak (translated once when needed) |
| POST /api/summary | Write the call summary |
| GET, POST, DELETE /api/calls | Call list (`?channel=call|chat|voice|whatsapp`), save, details, delete; recording upload and download; summary file |
| GET, POST, DELETE /api/playbooks, /api/calendar | Playbooks; calendar events and .ics export |
| GET /api/templates | Agent types and templates for the New agent dialog |
| GET, POST, PATCH, DELETE /api/messages | Messages callers left: list, save, mark done, delete |
| GET /api/models | Models available on the OpenAI account |
| /api/admin/overview, users, logs, logins, config | Admin dashboard data and actions |
| /api/admin/templates, /api/admin/types | Edit agent types and templates |

## Settings, security and troubleshooting

Shared settings live in the `app_config` table; each agent's own choices (name, language, voice, models, template and persona, playbook, calendar, emergency) live in `agents` and override them.

### Settings reference (`app_config`)

| Setting | Default | Meaning |
| --- | --- | --- |
| branding.appName / tagline / footer | TelemuneSmartAi · … · Powered by Telemune © 2027 · Designed by DJ | Header title, subtitle, footer |
| branding.theme.primary / secondary / tertiary | #7c3aed / #ec4899 / #06b6d4 | Brand colours used in every gradient |
| agent.defaultName / defaultLanguage / defaultVoice | Riya / en-US / cedar | Starting name, language and voice for new agents |
| agent.maxReplyWords | 25 | Target length of a spoken reply |
| agent.speechSpeed | 1.0 | Speaking speed for agents that have none set |
| agent.maxAgentsPerUser | 20 | Agent limit per user |
| models.chat / tts / reasoningEffort | gpt-4.1-mini / gpt-4o-mini-tts / none | Default models for new agents (gpt-4.1-mini answers fastest; reasoningEffort only applies to gpt-5 models) |
| models.maxReplyTokens / maxSummaryTokens | 1024 / 2048 | Output limits |
| speechToText.engine / model | openai / gpt-4o-transcribe | How the caller is heard |
| speechToText.vadThreshold | 0.015 | Mic loudness counted as speech; raise in noisy rooms |
| speechToText.minSpeechMs / maxUtteranceSeconds | 250 / 60 | Shortest speech that counts / longest single utterance |
| conversation.responseDelayMs | 1000 | Silence before the agent replies (lower = faster, but it may answer before you finish a slow sentence) |
| conversation.hangupDelayMs | 800 | Pause after the goodbye before disconnecting |
| conversation.silenceRetrySeconds / silenceRetries | 8 / 2 | If the caller says nothing for this many seconds the agent checks in; after this many check-ins it says goodbye and hangs up (0 seconds = never). Editable in Admin → App settings |
| conversation.bargeIn / bargeInMs / bargeInLevel | true / 300 / 0.035 | Let the caller interrupt; how long and how loud they must speak to stop the agent (raise the level if the agent stops by itself on loudspeakers) |
| conversation.historyTurnsSentToModel | 30 | Recent messages sent to the model |
| history.pageSize / maxRecordingMB | 5 / 100 | Calls per page / recording size limit |
| calendar.defaultDurationMin | 30 | Event length when none is given |
| auth.allowSignup / sessionHours / rememberDays | true / 12 / 30 | Sign-up and sign-in length |

The auth, agent-limit and silence settings are editable in the admin dashboard; others are changed in the database, for example `UPDATE app_config SET value = JSON_SET(value, '$.responseDelayMs', 1500) WHERE section = 'conversation';`. Optional environment overrides: `PORT`, `BACKEND_PORT`, `OPENAI_MODEL`, `OPENAI_TTS_MODEL`, `OPENAI_REASONING_EFFORT`.

### Security notes

- Passwords are hashed with scrypt; session tokens are stored only as SHA-256 fingerprints.
- Requests that change data from another website are rejected.
- Users can only reach their own rows: every database query filters by the signed-in user, and an agent id sent by the page is accepted only if it belongs to that user.
- The app currently runs over plain http on localhost. Before others use it over a network, put it behind https so passwords are not sent in the clear.
- Change the default admin password (admin@123) after first sign-in.

### Logs

The backend writes two log files in `voice_ai_backend/logs/` (times in UTC, like the database):

| File | What's in it |
| --- | --- |
| `backend.log` | Everything: every request with its status and time, sign-ins, user actions, every OpenAI call with timings and tokens, what the caller said, what the agent replied, and every database query with its values (passwords and tokens hidden) |
| `error.log` | Problems only (failed sign-ins, errors, OpenAI and database failures). Look here first |

Every line has a **request id**, e.g. `[08c2f1f2]`. The browser gets the same id in the `X-Request-Id` header, and it is
saved in the `api_logs` and `activity_logs` tables, so `grep 08c2f1f2 voice_ai_backend/logs/backend.log` shows one request from start to end. The web app keeps its own
`voice_ai_web/logs/web.log` (one line per request, ending with the same `[08c2f1f2]`) and `error.log`.
Set `LOG_LEVEL=INFO` / `SQL_LOG=INFO` in the backend's `application.properties` for less detail. **voice_ai_backend/Troubleshooting.md** lists every table and
ready-made SQL queries for sign-in, error, speed, call and agent problems.

### Troubleshooting

| Symptom | Fix |
| --- | --- |
| "The microphone needs https or localhost" | You opened the page by IP over http. Use the https address the web app prints (e.g. `https://192.168.0.100:8443`); see *Opening the app from other computers* |
| "The backend stopped while starting" | Start MySQL and check the `MYSQL_*` values in `voice_ai_backend/application.properties`; details in `voice_ai_backend/logs/error.log` |
| "The backend isn't running" page or error | Start voice_ai_backend (`./run.sh` in its folder) or everything with `./runScript.sh`; check `backend.url` in `voice_ai_web/application.properties` |
| "Backend build failed" | Install a JDK 21+ and Maven, then run `./runScript.sh` again |
| "Server is missing a valid OPENAI_API_KEY" | Add the key to `voice_ai_backend/application.properties` (or SuperAdmin → 🗄 Server) and restart the backend |
| Anything else | Open `voice_ai_backend/logs/error.log`, take the request id from the line, then `grep <id> voice_ai_backend/logs/*.log voice_ai_web/logs/*.log` (see voice_ai_backend/Troubleshooting.md) |
| "Rate limited or out of credit" | Check OpenAI billing |
| Microphone doesn't work | Use Chrome or Edge at http://localhost (the Claude in-app browser blocks the mic) |
| Agent cuts in too early or waits too long | Change `conversation.responseDelayMs` |
| Agent stops talking by itself (no one spoke) | Its own voice from the speakers is heard as an interruption: use headphones, or raise `conversation.bargeInLevel` |
| Background noise triggers replies | Raise `speechToText.vadThreshold` |
| Create account tab is missing | Self sign-up is off: Admin dashboard → App settings |
| Account locked | Wait 5 minutes after 5 wrong passwords, or ask an admin to reset it |
| Can't switch agents | Switching is locked during a call; end the call first |
| "Who does this … work for?" | The Call Assistant type needs the person's name in *Works for* |
| A template is missing in the New agent dialog | The admin switched it (or its type) off in 🧩 Agent types & templates |
