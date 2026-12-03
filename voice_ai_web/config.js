// voice_ai_web settings: ONE file, application.properties in this folder, grouped by category ("# ===== [Server] =====").
// Environment variables (PORT, HTTPS_PORT, BACKEND_URL, …) still win over a line in the file.
// An old config.json + .env is moved into application.properties once (they are renamed *.migrated-<time>).
// Also a tiny CLI for run.sh:  node config.js get <key>   → the effective value.
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

export const ROOT = path.dirname(fileURLToPath(import.meta.url));
export const FILE = path.join(ROOT, "application.properties");

/** key → [default, environment variable, comment] */
export const KEYS = {
  "web.port": ["8323", "PORT", "Page port for this machine (http://localhost:<port>)."],
  "web.base-path": ["", "BASE_PATH", "Only when the public address has a folder and the proxy in front does NOT strip it, e.g. /smart-ai.\nLeave empty when the proxy strips it (pages use relative addresses, so they work under any folder)."],
  "backend.url": ["http://127.0.0.1:8324", "BACKEND_URL", "Where voice_ai_backend runs. Every /api/* request is forwarded there."],
  "web.https": ["on", "HTTPS", "on = also serve https on web.https-port for other computers (the microphone needs https off localhost); off = http only."],
  "web.https-port": ["8443", "HTTPS_PORT", "Port for https (other computers open https://<this machine's IP>:<port>)."],
  "web.https-cert": ["certs/server.crt", "HTTPS_CERT", "Made by scripts/make-cert.sh (run.sh runs it). Use your own trusted certificate in production."],
  "web.https-key": ["certs/server.key", "HTTPS_KEY", "Private key of that certificate."],
  "web.log-dir": ["logs", "LOG_DIR", "logs/web.log (every request) and logs/error.log (problems)."],
  "calendar.bridge.enabled": ["true", "OAUTH_BRIDGE", "Passes a calendar sign-in that comes back to another app's registered localhost address on to this app.\nfalse when that port is busy or on a live server (see docs/TelemuneSmartAi-Calendar-Setup.md)."],
  "calendar.bridge.port": ["8080", "OAUTH_BRIDGE_PORT", "Local port of that registered return address (https)."],
  "calendar.bridge.google": ["/voiceAi/voiceApi/calendar/oauth2/callback", "", "Path of the registered Google return address on that port (empty = not bridged)."],
  "calendar.bridge.microsoft": ["/voiceAi/voiceApi/calendar/oauth2/callback/outlook", "", "Path of the registered Microsoft return address on that port (empty = not bridged)."],
};

/** Input type for the SuperAdmin's settings page: number | choice (choices) | url | text (default). */
export const TYPES = {
  "web.port": { type: "number" },
  "backend.url": { type: "url" },
  "web.https": { type: "choice", choices: ["on", "off"] },
  "web.https-port": { type: "number" },
  "calendar.bridge.enabled": { type: "choice", choices: ["true", "false"] },
  "calendar.bridge.port": { type: "number" },
};

export const CATEGORIES = [
  ["Server", "Where the pages are served.", (k) => k === "web.port" || k === "web.base-path"],
  ["Backend", "", (k) => k.startsWith("backend.")],
  ["HTTPS", "", (k) => k.startsWith("web.https")],
  ["Logging", "", (k) => k.startsWith("web.log")],
  ["Calendar sign-in bridge", "Only for local testing with a localhost return address registered for another app.", (k) => k.startsWith("calendar.")],
  ["Other", "", () => true],
];

const HEADER = /^#\s*=+\s*\[(.+?)\]\s*=*\s*$/;
const ENTRY = /^\s*([A-Za-z0-9_.\-]+)\s*[=:]\s?(.*)$/;

export const categoryOf = (k) => CATEGORIES.find(([, , m]) => m(k))[0];

export function read(file = FILE) {
  const out = {};
  if (!fs.existsSync(file)) return out;
  for (const line of fs.readFileSync(file, "utf8").split(/\r?\n/)) {
    if (/^\s*[#!]/.test(line)) continue;
    const m = line.match(ENTRY);
    if (m) out[m[1]] = m[2].trim();
  }
  return out;
}

/** [{name, note, entries:[{key, value, comment}]}] in file order. */
export function sections(file = FILE) {
  const by = new Map();
  let cur = "Other", comment = "";
  const sec = (n) => {
    if (!by.has(n)) by.set(n, { name: n, note: (CATEGORIES.find((c) => c[0] === n) || [, ""])[1], entries: [] });
    return by.get(n);
  };
  if (fs.existsSync(file)) {
    for (const line of fs.readFileSync(file, "utf8").split(/\r?\n/)) {
      const t = line.trim();
      const h = t.match(HEADER);
      if (h) { cur = h[1].trim(); comment = ""; continue; }
      if (!t) { comment = ""; continue; }
      if (t.startsWith("#")) {
        const c = t.replace(/^#+\s?/, "");
        if (!comment && c === sec(cur).note) continue; // the category's own note line
        comment = comment ? comment + "\n" + c : c;
        continue;
      }
      const m = line.match(ENTRY);
      if (!m) { comment = ""; continue; }
      sec(cur).entries.push({ key: m[1], value: m[2].trim(), comment });
      comment = "";
    }
  }
  return [...by.values()].filter((x) => x.entries.length);
}

/** Change keys in place, drop keys, add new keys at the end of their category. Keeps a copy in config-backups/. */
export function update(changes = {}, remove = [], file = FILE) {
  const lines = fs.existsSync(file) ? fs.readFileSync(file, "utf8").split(/\r?\n/) : [];
  if (fs.existsSync(file)) {
    const dir = path.join(path.dirname(file), "config-backups");
    fs.mkdirSync(dir, { recursive: true });
    fs.copyFileSync(file, path.join(dir, "application.properties-" + new Date().toISOString().replace(/[-:]/g, "").replace("T", "-").replace(".", "-").slice(0, 19)));
  }
  const left = { ...changes };
  const clean = (v) => String(v ?? "").replace(/[\r\n]+/g, " ").trim();
  const out = [];
  for (const line of lines) {
    const m = /^\s*#/.test(line) ? null : line.match(ENTRY);
    if (m) {
      if (remove.includes(m[1])) continue;
      if (m[1] in left) { out.push(`${m[1]}=${clean(left[m[1]])}`); delete left[m[1]]; continue; }
    }
    out.push(line);
  }
  for (const [k, v] of Object.entries(left)) {
    const cat = categoryOf(k), line = `${k}=${clean(v)}`;
    const start = out.findIndex((l) => (l.trim().match(HEADER) || [])[1]?.trim() === cat);
    if (start < 0) { // new category: before the first header that comes later in CATEGORIES (else at the end)
      const rank = (n) => { const i = CATEGORIES.findIndex((c) => c[0] === n); return i < 0 ? CATEGORIES.length - 1 : i; };
      let at = out.findIndex((l) => { const h = l.trim().match(HEADER); return h && rank(h[1].trim()) > rank(cat); });
      const note = CATEGORIES[rank(cat)][1];
      const block = [`# ===== [${cat}] =====`, ...(note ? [`# ${note}`] : []), line, ""];
      if (at < 0) { at = out.length; if (out.length && out[out.length - 1].trim()) block.unshift(""); }
      out.splice(at, 0, ...block);
      continue;
    }
    let end = out.findIndex((l, i) => i > start && HEADER.test(l.trim()));
    if (end < 0) end = out.length;
    while (end > start + 1 && !out[end - 1].trim()) end--;
    out.splice(end, 0, line);
  }
  // drop category headers left with no settings after a removal
  const kept = [];
  for (let i = 0; i < out.length; i++) {
    if (remove.length && HEADER.test(out[i].trim())) {
      let j = i + 1, any = false;
      for (; j < out.length && !HEADER.test(out[j].trim()); j++) if (!/^\s*#/.test(out[j]) && ENTRY.test(out[j])) any = true;
      if (!any) { i = j - 1; continue; }
    }
    kept.push(out[i]);
  }
  fs.writeFileSync(file, kept.join("\n").replace(/\n{3,}/g, "\n\n").replace(/\n*$/, "\n"));
}

/** A new file: every key under its category with its comment (values given win over the defaults). */
export function render(values = {}) {
  let s = "# TelemuneSmartAi web app settings (voice_ai_web). No secrets here.\n"
    + "# The SuperAdmin can change this file in the app (SuperAdmin → Server) and restart the web app from there.\n"
    + "# Environment variables (PORT, HTTPS_PORT, BACKEND_URL, BASE_PATH, HTTPS, LOG_DIR, OAUTH_BRIDGE, OAUTH_BRIDGE_PORT) still win.\n";
  const all = { ...Object.fromEntries(Object.entries(KEYS).map(([k, [d]]) => [k, d])), ...values };
  for (const [name, note] of CATEGORIES) {
    const mine = Object.keys(all).filter((k) => categoryOf(k) === name);
    if (!mine.length) continue;
    s += `\n# ===== [${name}] =====\n` + (note ? `# ${note}\n` : "");
    for (const k of mine) {
      const c = KEYS[k]?.[2];
      if (c) for (const l of c.split("\n")) s += `# ${l}\n`;
      s += `${k}=${all[k]}\n`;
    }
  }
  return s;
}

/** Once: build application.properties from config.json + .env (if there), else from the example / defaults. */
export function migrate(root = ROOT) {
  const file = path.join(root, "application.properties");
  if (fs.existsSync(file)) return null;
  const cfgFile = path.join(root, "config.json"), envFile = path.join(root, ".env");
  if (!fs.existsSync(cfgFile) && !fs.existsSync(envFile)) {
    const ex = path.join(root, "application.properties.example");
    fs.writeFileSync(file, fs.existsSync(ex) ? fs.readFileSync(ex, "utf8") : render());
    return "Created application.properties with the default settings";
  }
  const v = {};
  try {
    const c = JSON.parse(fs.readFileSync(cfgFile, "utf8"));
    if (c.port) v["web.port"] = c.port;
    if (c.httpsPort) v["web.https-port"] = c.httpsPort;
    if (c.backendUrl) v["backend.url"] = c.backendUrl;
    const b = c.oauthBridge;
    if (b) {
      if (b.port) v["calendar.bridge.port"] = b.port;
      v["calendar.bridge.google"] = Object.keys(b.routes || {}).find((p) => b.routes[p] === "google") || "";
      v["calendar.bridge.microsoft"] = Object.keys(b.routes || {}).find((p) => b.routes[p] === "microsoft") || "";
    }
  } catch {}
  if (fs.existsSync(envFile)) {
    const byEnv = Object.fromEntries(Object.entries(KEYS).filter(([, [, e]]) => e).map(([k, [, e]]) => [e, k]));
    for (const line of fs.readFileSync(envFile, "utf8").split(/\r?\n/)) {
      const m = line.match(/^\s*([A-Z0-9_]+)\s*=\s*(.*?)\s*$/);
      if (m && byEnv[m[1]]) v[byEnv[m[1]]] = m[1] === "OAUTH_BRIDGE" ? String(m[2] !== "off") : m[2].replace(/^(['"])(.*)\1$/, "$2");
    }
  }
  fs.writeFileSync(file, render(v));
  const stamp = new Date().toISOString().replace(/[-:]/g, "").replace("T", "-").slice(0, 15);
  for (const f of [cfgFile, envFile]) if (fs.existsSync(f)) fs.renameSync(f, `${f}.migrated-${stamp}`);
  return `Moved config.json/.env into application.properties (old files kept as *.migrated-${stamp})`;
}

/** The value in effect: environment variable, then the file, then the default. */
export function get(key, values = read()) {
  const [def, envName] = KEYS[key] || [""];
  let v = envName && process.env[envName] !== undefined && process.env[envName] !== "" ? process.env[envName] : values[key];
  if (key === "calendar.bridge.enabled" && envName && process.env[envName] === "off") v = "false";
  return v === undefined || v === "" ? def : v;
}

// CLI for run.sh
if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const [cmd, key] = process.argv.slice(2);
  if (cmd === "migrate") { const n = migrate(); if (n) console.log(n); }
  else if (cmd === "get") process.stdout.write(String(get(key)));
  else if (cmd === "example") process.stdout.write(render());
}
