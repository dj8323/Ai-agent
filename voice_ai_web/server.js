// voice_ai_web — the TelemuneSmartAi web app: serves the pages in public/ and forwards every /api/* request to
// voice_ai_backend (backend.url in application.properties / BACKEND_URL, default http://127.0.0.1:8324). No dependencies, no build.
// Settings: application.properties (categories; config.js reads/writes it), overridden by environment variables.
// Logs: logs/web.log (every request) and logs/error.log (problems).
// Same origin for the browser, so the sign-in cookie and live call streaming (SSE) just work.
//
// Pages: signed-out visits to /, /index.html, /admin.html go to login.html; /admin.html is for admins only. Every address
// the pages and these redirects use is relative, so the app works the same at / or under a folder like /smart-ai/.
// SuperAdmin only (role 0, else 404): /web-admin/logs, /web-admin/config, /web-admin/restart (this web app's own logs,
// settings and restart; the backend's are under /api/super/*).
//
// HTTPS (so the microphone works from other computers; browsers allow it only on https or localhost):
// when certs/server.crt + certs/server.key exist (made by scripts/make-cert.sh, which run.sh runs), the same
// app is also served on https://<this machine's IP>:HTTPS_PORT (8443). Visits to http://<IP>:8323 are sent there;
// http://localhost:8323 keeps working as before.
import http from "node:http";
import https from "node:https";
import fs from "node:fs/promises";
import fsSync from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { spawn } from "node:child_process";
import * as SETTINGS from "./config.js";

const ROOT = path.dirname(fileURLToPath(import.meta.url)); // voice_ai_web folder
const PUBLIC_DIR = path.join(ROOT, "public");

// Settings: application.properties in this folder (one file, categories). Environment variables win over it.
// An old config.json + .env is moved into it on the first start.
const migrated = SETTINGS.migrate(ROOT);
const CONF = SETTINGS.read();
const setting = (k) => SETTINGS.get(k, CONF);
const PORT = Number(setting("web.port")) || 8323;
const HTTPS_PORT = Number(setting("web.https-port")) || 8443;
const inRoot = (p) => (path.isAbsolute(p) ? p : path.join(ROOT, p));
const CERT = inRoot(setting("web.https-cert"));
const KEY = inRoot(setting("web.https-key"));
const HTTPS_ON = setting("web.https") !== "off" && fsSync.existsSync(CERT) && fsSync.existsSync(KEY);
const BACKEND = new URL(setting("backend.url"));
// Public folder the proxy in front does NOT strip (e.g. /smart-ai); normally empty because pages use relative addresses.
const BASE_PATH = setting("web.base-path").replace(/\/+$/, "").replace(/^(?=[^/])/, "/");

// ---------- logs ----------
const LOG_DIR = inRoot(setting("web.log-dir"));
fsSync.mkdirSync(LOG_DIR, { recursive: true });
const webLog = fsSync.createWriteStream(path.join(LOG_DIR, "web.log"), { flags: "a" });
const errLog = fsSync.createWriteStream(path.join(LOG_DIR, "error.log"), { flags: "a" });
const stamp = () => new Date().toISOString().replace("T", " ").replace("Z", "Z");
const isStaff = (u) => typeof u?.role === "number" && u.role <= 1; // SuperAdmin (0) or admin (1)
function logLine(level, msg) {
  const line = `${stamp()} ${level.padEnd(5)} ${msg}\n`;
  webLog.write(line);
  if (level !== "INFO") { errLog.write(line); process.stderr.write(line); }
}

const MIME = {
  ".html": "text/html; charset=utf-8", ".js": "text/javascript; charset=utf-8", ".css": "text/css; charset=utf-8",
  ".svg": "image/svg+xml", ".png": "image/png", ".jpg": "image/jpeg", ".ico": "image/x-icon", ".json": "application/json",
  ".webm": "audio/webm", ".mp3": "audio/mpeg", ".woff2": "font/woff2",
};
const PROTECTED = new Set(["/", "/index.html", "/admin.html"]);
const json = (res, status, body) => {
  res.writeHead(status, { "Content-Type": "application/json" });
  res.end(JSON.stringify(body));
};

/** Forward one request to the backend, streaming both ways (uploads, recordings, SSE replies). */
function proxy(req, res) {
  const secure = !!req.socket.encrypted;
  const headers = { ...req.headers, "x-forwarded-for": req.socket.remoteAddress || "", "x-forwarded-proto": secure ? "https" : "http" };
  const up = http.request(
    { protocol: BACKEND.protocol, hostname: BACKEND.hostname, port: BACKEND.port, method: req.method, path: req.url, headers },
    (r) => {
      // Over https the sign-in cookie is marked Secure, so it is never sent over plain http.
      if (secure && r.headers["set-cookie"]) r.headers["set-cookie"] = r.headers["set-cookie"].map((c) => (/;\s*secure/i.test(c) ? c : c + "; Secure"));
      res.reqId = r.headers["x-request-id"];
      res.writeHead(r.statusCode || 502, r.headers);
      r.pipe(res);
    },
  );
  let callerLeft = false;
  up.on("error", (e) => {
    if (callerLeft) return; // the browser stopped the request (barge-in, hang-up): not a backend problem
    logLine("ERROR", `backend unreachable at ${BACKEND.origin}: ${e.code || e.message} (${req.method} ${req.url.split("?")[0]})`);
    if (!res.headersSent) json(res, 502, { error: "The backend isn't running. Start voice_ai_backend (./run.sh in that folder)." });
    else res.end();
  });
  res.on("close", () => { if (!res.writableFinished) callerLeft = true; up.destroy(); }); // caller hung up mid-stream → stop the backend work too
  req.pipe(up);
}

/** Who is signed in (asks the backend with the browser's cookie): user, null (signed out) or "down". */
function whoAmI(req, quiet = false) {
  return new Promise((resolve) => {
    const r = http.request(
      { hostname: BACKEND.hostname, port: BACKEND.port, path: quiet ? "/api/me?quiet=logs" : "/api/me", method: "GET",
        headers: { cookie: req.headers.cookie || "", host: req.headers.host || "", "x-forwarded-for": req.socket.remoteAddress || "" } },
      (resp) => {
        let body = "";
        resp.on("data", (c) => (body += c));
        resp.on("end", () => {
          if (resp.statusCode !== 200) return resolve(null);
          try { resolve(JSON.parse(body).user || null); } catch { resolve(null); }
        });
      },
    );
    r.on("error", () => resolve("down"));
    r.setTimeout(5000, () => { r.destroy(); resolve("down"); });
    r.end();
  });
}

function redirect(res, to) {
  res.writeHead(302, { Location: to, "Cache-Control": "no-store" });
  res.end();
}

async function serveFile(res, p) {
  const file = path.normalize(path.join(PUBLIC_DIR, p === "/" ? "index.html" : decodeURIComponent(p)));
  if (!file.startsWith(PUBLIC_DIR + path.sep)) return res.writeHead(403).end();
  try {
    const content = await fs.readFile(file);
    const headers = { "Content-Type": MIME[path.extname(file)] || "application/octet-stream" };
    if (file.endsWith(".html")) headers["Cache-Control"] = "no-store"; // pages depend on who is signed in
    res.writeHead(200, headers);
    res.end(content);
  } catch {
    res.writeHead(404, { "Content-Type": "text/plain" }).end("Not found");
  }
}

const isLocal = (host) => /^(localhost|127\.0\.0\.1|\[::1\])(:\d+)?$/i.test(host || "");

// One line per request in logs/web.log: method, path (no query: it can hold spoken text), status, time, caller IP and
// the backend's request id (the same id is in voice_ai_backend/logs/backend.log).
function logRequest(req, res) {
  const t0 = process.hrtime.bigint();
  res.on("finish", () => {
    const ms = Number((process.hrtime.bigint() - t0) / 1000000n);
    const rid = res.reqId;
    // the SuperAdmin live log viewer's polls stay out of the log it is watching
    if (res.statusCode < 400 && /^\/(web-admin|api\/super)\/logs$/.test(req.url.split("?")[0])) return;
    const msg = `${req.socket.encrypted ? "https" : "http"} ${req.method} ${req.url.split("?")[0]} ${res.statusCode} in ${ms} ms from ${req.socket.remoteAddress || "-"}${rid ? ` [${rid}]` : ""}`;
    logLine(res.statusCode >= 500 ? "ERROR" : "INFO", msg);
  });
}

// ---------- SuperAdmin: this web app's logs, settings and restart ----------
const LOG_FILES = { web: "web.log", error: "error.log", restart: "restart.log" };
const readBody = (req) => new Promise((ok, bad) => {
  let b = "";
  req.on("data", (c) => { b += c; if (b.length > 1e6) { bad(new Error("too big")); req.destroy(); } });
  req.on("end", () => { try { ok(b ? JSON.parse(b) : {}); } catch (e) { bad(e); } });
});

/** Last part of a log from a byte offset (live view polls with ?from=<size it got last time>). */
async function tailLog(file, from, maxBytes = 200000) {
  const f = path.join(LOG_DIR, file);
  let size = 0;
  try { size = (await fs.stat(f)).size; } catch { return { size: 0, from: 0, text: "" }; }
  let start = Number.isFinite(from) && from >= 0 && from <= size ? from : Math.max(0, size - maxBytes);
  if (size - start > maxBytes) start = size - maxBytes;
  const fh = await fs.open(f, "r");
  try {
    const buf = Buffer.alloc(size - start);
    await fh.read(buf, 0, buf.length, start);
    return { size, from: start, text: buf.toString("utf8") };
  } finally { await fh.close(); }
}

async function webAdmin(req, res, p) {
  const user = await whoAmI(req, p === "/web-admin/logs"); // the live log viewer's polls aren't logged
  if (!user || user === "down" || user.role !== 0) return json(res, 404, { error: "Not found" }); // hidden from everyone else
  const q = new URL(req.url, "http://x").searchParams;
  if (p === "/web-admin/logs" && req.method === "GET") {
    const name = q.get("file") || "web";
    if (!LOG_FILES[name]) return json(res, 400, { error: "Unknown log" });
    const from = q.has("from") ? Number(q.get("from")) : -1;
    return json(res, 200, { file: LOG_FILES[name], files: Object.keys(LOG_FILES), ...(await tailLog(LOG_FILES[name], from)) });
  }
  if (p === "/web-admin/config" && req.method === "GET") {
    return json(res, 200, { file: "voice_ai_web/application.properties", sections: SETTINGS.sections(),
      known: Object.fromEntries(Object.entries(SETTINGS.KEYS).map(([k, [d, e, c]]) => [k, { default: d, env: e, help: c, ...(SETTINGS.TYPES[k] || { type: "text" }), category: SETTINGS.categoryOf(k) }])),
      categories: SETTINGS.CATEGORIES.map(([n]) => n), notes: Object.fromEntries(SETTINGS.CATEGORIES.map(([n, note]) => [n, note])),
      overriddenByEnv: Object.entries(SETTINGS.KEYS).filter(([, [, e]]) => e && process.env[e]).map(([k]) => k) });
  }
  if (p === "/web-admin/config" && req.method === "PUT") {
    let body;
    try { body = await readBody(req); } catch { return json(res, 400, { error: "Bad request" }); }
    const changes = body.changes || {}, remove = body.remove || [];
    for (const k of [...Object.keys(changes), ...remove]) if (!/^[A-Za-z0-9_.\-]{1,100}$/.test(k)) return json(res, 400, { error: `Bad key: ${k}` });
    for (const v of Object.values(changes)) if (/[\r\n]/.test(String(v))) return json(res, 400, { error: "Values must be one line" });
    SETTINGS.update(changes, remove);
    logLine("INFO", `settings: ${user.username} changed ${[...Object.keys(changes), ...remove.map((r) => "-" + r)].join(", ")} in application.properties`);
    return json(res, 200, { ok: true, sections: SETTINGS.sections(), note: "Saved. Restart the web app to use the new settings." });
  }
  if (p === "/web-admin/restart" && req.method === "POST") {
    logLine("INFO", `restart asked by ${user.username}`);
    json(res, 200, { ok: true, note: "The web app restarts in a moment; the page reloads by itself." });
    const out = fsSync.openSync(path.join(LOG_DIR, "restart.log"), "a");
    fsSync.writeSync(out, `\n${stamp()} restart asked by ${user.username}\n`);
    // run.sh stops this copy (same folder) and starts a new one, detached from this process.
    spawn("bash", ["-c", "sleep 1; exec ./run.sh"], { cwd: ROOT, detached: true, stdio: ["ignore", out, out], env: { ...process.env, NO_OPEN: "1" } }).unref();
    return;
  }
  return json(res, 404, { error: "Not found" });
}

async function handle(req, res) {
  logRequest(req, res);
  try {
    if (BASE_PATH && BASE_PATH !== "/") {
      const raw = req.url.split("?")[0];
      if (raw === BASE_PATH) return redirect(res, BASE_PATH + "/" + (req.url.includes("?") ? req.url.slice(req.url.indexOf("?")) : ""));
      if (req.url.startsWith(BASE_PATH + "/")) req.url = req.url.slice(BASE_PATH.length);
    }
    const p = new URL(req.url, "http://x").pathname;
    if (p.startsWith("/web-admin/")) return webAdmin(req, res, p);
    // Opened from another computer over plain http: move to https, where the microphone is allowed.
    if (HTTPS_ON && !req.socket.encrypted && !isLocal(req.headers.host) && !p.startsWith("/api/") && (req.method === "GET" || req.method === "HEAD")) {
      const hostname = (req.headers.host || "").replace(/:\d+$/, "");
      return redirect(res, `https://${hostname}:${HTTPS_PORT}${req.url}`);
    }
    if (p.startsWith("/api/")) return proxy(req, res);
    if (req.method !== "GET" && req.method !== "HEAD") return res.writeHead(405).end();

    if (PROTECTED.has(p) || p === "/login.html") {
      const user = await whoAmI(req);
      if (user === "down") {
        res.writeHead(503, { "Content-Type": "text/html; charset=utf-8" });
        return res.end(`<!doctype html><meta charset="utf-8"><title>Starting…</title><body style="font-family:system-ui;padding:40px">
          <h2>The backend isn't running yet</h2><p>Start voice_ai_backend (<code>./run.sh</code> in its folder), then reload this page.</p>`);
      }
      if (p === "/login.html") {
        if (user) return redirect(res, isStaff(user) ? "admin.html" : "./"); // 0 = SuperAdmin, 1 = admin (relative: works under any folder)
      } else if (!user) {
        return redirect(res, "login.html");
      } else if (p === "/admin.html" && !isStaff(user)) {
        return redirect(res, "./");
      }
    }
    return serveFile(res, p);
  } catch (err) {
    logLine("ERROR", `${req.method} ${req.url.split("?")[0]} failed: ${err.stack || err}`);
    if (!res.headersSent) json(res, 500, { error: "Server error" });
    else res.end();
  }
}

if (migrated) logLine("INFO", migrated);
http.createServer(handle).listen(PORT, () => {
  const msg = `voice_ai_web at http://localhost:${PORT}  (API → ${BACKEND.origin})`;
  logLine("INFO", msg); console.log(msg);
});
if (HTTPS_ON) {
  https.createServer({ cert: fsSync.readFileSync(CERT), key: fsSync.readFileSync(KEY) }, handle).listen(HTTPS_PORT, () => {
    const msg = `voice_ai_web at https://<this machine's IP>:${HTTPS_PORT}  (for other computers; microphone allowed)`;
    logLine("INFO", msg); console.log(msg);
  });
}

// ---------- calendar sign-in bridge (this computer only) ----------
// Google/Microsoft send the person back only to addresses registered in their console. When the registered one is a
// localhost address of another app (e.g. https://localhost:8080/voiceAi/voiceApi/calendar/oauth2/callback), this small
// https listener receives it and passes the browser on, with the same code and state, to our own
// http://localhost:<port>/api/calendar-oauth/<provider>/callback. The backend must use the same address
// (calendar.google.redirect-uri in voice_ai_backend/application.properties). Here: calendar.bridge.* in application.properties
// (enabled, port, google, microsoft paths). Live, use the live address instead (docs/TelemuneSmartAi-Calendar-Setup.md).
const BRIDGE_PORT = Number(setting("calendar.bridge.port")) || 0;
const BRIDGE_ROUTES = Object.fromEntries(["google", "microsoft"].map((pr) => [setting("calendar.bridge." + pr).replace(/\/+$/, ""), pr]).filter(([k]) => k));
if (setting("calendar.bridge.enabled") !== "false" && BRIDGE_PORT && Object.keys(BRIDGE_ROUTES).length) {
  const bridge = (req, res) => {
    const u = new URL(req.url, "https://localhost");
    const provider = BRIDGE_ROUTES[u.pathname.replace(/\/+$/, "")];
    if (!provider || !/^(google|microsoft)$/.test(provider)) { res.writeHead(404, { "Content-Type": "text/plain" }); return res.end("Not found"); }
    const to = `http://localhost:${PORT}/api/calendar-oauth/${provider}/callback${u.search}`;
    logLine("INFO", `bridge ${provider} sign-in → /api/calendar-oauth/${provider}/callback`); // never the code
    redirect(res, to);
  };
  const server = HTTPS_ON ? https.createServer({ cert: fsSync.readFileSync(CERT), key: fsSync.readFileSync(KEY) }, bridge) : http.createServer(bridge);
  server.on("error", (e) => logLine("WARN", `calendar sign-in bridge couldn't use port ${BRIDGE_PORT}: ${e.code || e.message} (is another app on it?)`));
  server.listen(BRIDGE_PORT, "127.0.0.1", () => {
    const msg = `calendar sign-in bridge at ${HTTPS_ON ? "https" : "http"}://localhost:${BRIDGE_PORT} (${Object.keys(BRIDGE_ROUTES).join(", ")})`;
    logLine("INFO", msg); console.log(msg);
  });
}
