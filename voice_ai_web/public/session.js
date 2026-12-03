// Sign-out after a few minutes without activity (session_timeout_minutes in the backend application.properties, default 5; 0 = off).
// Activity = mouse, keys, touch, scroll, or a page that says it is busy (window.tsaBusy(), e.g. a live call in app.js).
// While the person is active the page pings the backend about once a minute, so the server keeps the session too;
// a closed tab stops pinging and the backend ends the session by itself after the same time.
(() => {
  let minutes = 0, last = Date.now(), lastPing = Date.now(), done = false, warned = false;
  const busy = () => { try { return typeof window.tsaBusy === "function" && !!window.tsaBusy(); } catch { return false; } };
  const touch = () => { last = Date.now(); if (warned) hideWarn(); };
  for (const ev of ["mousemove", "mousedown", "keydown", "touchstart", "wheel", "scroll"]) addEventListener(ev, touch, { passive: true, capture: true });
  addEventListener("visibilitychange", () => { if (!document.hidden) tick(); });

  let bar = null;
  function warn(sec) {
    if (!bar) {
      bar = document.createElement("div");
      bar.setAttribute("role", "alert");
      bar.style.cssText = "position:fixed;left:50%;bottom:22px;transform:translateX(-50%);z-index:99999;max-width:calc(100% - 32px);padding:12px 16px;border-radius:12px;"
        + "background:var(--panel,#fff);color:var(--text,#111);border:1px solid var(--border,#ddd);box-shadow:0 12px 32px #0004;font:600 14px system-ui,sans-serif;"
        + "display:flex;gap:12px;align-items:center";
      bar.innerHTML = '<span>⏱ <span data-t></span></span><button type="button" style="border:none;border-radius:9px;padding:7px 12px;font:inherit;cursor:pointer;color:#fff;background:var(--grad,#7c3aed)">Stay signed in</button>';
      bar.querySelector("button").onclick = () => { touch(); ping(); };
      document.body.appendChild(bar);
    }
    bar.querySelector("[data-t]").textContent = `No activity: you'll be signed out in ${sec}s.`;
    bar.hidden = false; warned = true;
  }
  function hideWarn() { if (bar) bar.hidden = true; warned = false; }

  function ping() {
    lastPing = Date.now();
    fetch("api/me?quiet=logs", { credentials: "same-origin" }).then((r) => { if (r.status === 401) out(); }).catch(() => {});
  }
  async function out() {
    if (done) return;
    done = true;
    try { await fetch("api/logout", { method: "POST", credentials: "same-origin" }); } catch {}
    location.replace("login.html?expired=1");
  }
  function tick() {
    if (!minutes || done) return;
    if (busy()) touch();
    const idle = Date.now() - last, limit = minutes * 60000;
    if (idle >= limit) return out();
    if (limit - idle <= 30000) warn(Math.ceil((limit - idle) / 1000));
    else if (warned) hideWarn();
    // active since the last ping and a minute has passed: tell the server (keeps the backend session alive)
    if (last > lastPing && Date.now() - lastPing >= 60000) ping();
  }
  fetch("api/auth-options").then((r) => r.json()).then((o) => {
    minutes = Number(o.signIn?.sessionTimeoutMinutes) || 0;
    if (minutes > 0) setInterval(tick, 1000);
  }).catch(() => {});
})();
