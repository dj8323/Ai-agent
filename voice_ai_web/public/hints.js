// ⓘ hints: a small "ⓘ" next to a field; hover, focus or tap it for one line of help. No tours, nothing blocks the page.
// HINTS: [field selector, text]. The ⓘ goes on the field's label (label[for], the .mini / .speed-bar caption, the switch's
// bold title, or the card heading). Labels the app rewrites (e.g. "Works for *") get their ⓘ back automatically.
(() => {
  const HINTS = [
    // ---- New agent window · 1 Profile
    ["#naType", "The agent's job, e.g. Call Assistant (answers for a busy person), Customer Support, Hospital front desk. It sets the persona and the greeting."],
    ["#naTemplate", "The script it follows: what it asks and in which order. Keep the suggested one or pick another."],
    ["#naName", "What the agent calls itself on calls, e.g. Brown."],
    ["#naOwner", "The person it answers for, e.g. DJ. It introduces itself as their assistant. Required for a Call Assistant."],
    ["#naOrg", "The company or place it answers for. Optional."],
    ["#naDesc", "Anything else it should know, e.g. Answers DJ's calls during meetings. Optional."],
    // ---- 2 Voice & AI
    ["#naSttProv", "Who hears the caller and turns speech into text. OpenAI is the most accurate for Indian callers."],
    ["#naTtsProv", "Who speaks for the agent. Only OpenAI voices change their tone with the emotion."],
    ["#naLang", "The language it speaks. Only languages both providers support are listed, most spoken first. It also follows callers who mix languages."],
    ["#naVoice", "Its voice. Male voices show a man on the call page, the others a woman. ▶ Play to hear it."],
    ["#naSpeed", "How fast it talks, 0.5× to 2×. ▶ Play to hear it at this speed."],
    // ---- 3 Availability
    ["#naDays", "Days the person can take meetings. 🌐 24×7, Weekdays or Every day fill them in. Leave empty and the agent asks the caller for a time."],
    ["#naFrom", "Start of the hours the agent may book, in the time zone on the right."],
    ["#naTz", "The time zone of these hours. Callers in other zones are offered times converted correctly."],
    ["#naHol", "No meetings on the chosen country's national holidays; the agent suggests the next working day."],
    ["#naAvNote", "A short extra instruction, e.g. Prefers afternoon meetings."],
    // ---- 4 Tools
    ["#naCal", "The agent books confirmed meetings. Right after Create you connect Google, Outlook, Yahoo, iCloud or another calendar."],
    ["#naEmg", "When a caller says a trigger word, the page shows a banner to call or email the contact, and the agent points the caller there."],
    ["#naAddPb", "A playbook is your own call script (goal, steps, rules) used instead of the template."],
    ["#naNfWa", "After every call, its AI summary is sent to this WhatsApp number."],
    ["#naNfMail", "After every call, its AI summary is emailed to this address (several: separate with commas)."],

    // ---- Agent studio · Profile
    ["#pType", "The agent's job. Changing it resets the setup to the new type's defaults, so it asks you first."],
    ["#pTemplate", "The script it follows. Pick one for this type, or free conversation."],
    ["#pOwner", "The person it answers for. It introduces itself as their assistant."],
    ["#pOrg", "The company or place it answers for."],
    ["#pDesc", "Anything else the agent should know, e.g. Answers DJ's calls during meetings."],
    ["#pGreeting", "The first thing it says on every call. Empty = the template's greeting. {agent}, {owner} and {org} are filled in for you."],
    // ---- Agent studio · Voice & AI
    ["#sttProv", "Speech-to-text: who hears the caller (OpenAI, ElevenLabs or AWS). OpenAI is the most accurate for Indian callers."],
    ["#ttsProv", "Text-to-speech: who speaks for the agent (OpenAI, AWS Polly, ElevenLabs or Cartesia). Only OpenAI voices change tone with the emotion."],
    ["#llmProv", "The AI that thinks and writes the replies. Admins can pick the model; gpt-4.1-mini answers fastest."],
    ["#lang", "The language it speaks. Only languages both providers support are listed, most spoken first."],
    ["#voice", "Its voice. The cartoon agent on the call page follows: a man for male voices, a woman for the others."],
    ["#speedRange", "How fast it talks, 0.5× to 2×. ▶ Play to hear it."],
    // ---- Agent studio · Availability
    ["#avDays", "Days the person can take meetings. The agent only offers times inside them."],
    ["#avFrom", "Start of the bookable hours, in the time zone on the right."],
    ["#avTz", "The time zone of these hours."],
    ["#avHol", "No meetings on the chosen country's national holidays; the agent suggests the next working day."],
    ["#avOffDate", "Pick a date and ＋ Add day for leave or office closures. Past days drop off by themselves."],
    ["#avNote", "A short extra instruction, e.g. Prefers afternoon meetings."],
    // ---- Agent studio · Tools
    ["#calToggle", "The agent checks the calendar for free time and books confirmed meetings into it. Switching it on opens Connect a calendar."],
    ["#emgToggle", "When a caller says a trigger word, the page shows a banner to call or email the contact, and the agent tells the caller first."],
    ["#addPbBtn", "A playbook is your own call script (goal, steps, rules) used instead of the template. Click one to use it for this agent."],
    ["#nfWa", "After every call, its AI summary is sent to this WhatsApp number."],
    ["#nfMail", "After every call, its AI summary is emailed to this address."],
    // ---- Emergency contact form (Agent studio and the New agent window)
    ["#emgType", "What the contact is for. Ambulance, Police, Fire… fill in the usual number and keywords; Other lets you name it."],
    ["#emgVia", "How to reach it. WhatsApp and email contacts also get an alert from the server when a trigger word is heard."],
    ["#emgKwInput", "Words that trigger it. Tap suggestions or type your own and press Enter."],
  ];

  let pop = null, owner = null;
  function show(btn) {
    if (!pop) {
      pop = document.createElement("div");
      pop.className = "hint-pop"; pop.setAttribute("role", "tooltip"); pop.id = "hintPop";
      document.body.appendChild(pop);
    }
    owner = btn;
    pop.textContent = btn.dataset.hint;
    pop.hidden = false;
    btn.setAttribute("aria-describedby", "hintPop");
    const vw = document.documentElement.clientWidth || innerWidth; // the visible width (innerWidth counts a scrollbar)
    const r = btn.getBoundingClientRect(), w = Math.min(300, vw - 24);
    pop.style.width = w + "px";
    const left = Math.max(12, Math.min(vw - w - 12, r.left + r.width / 2 - w / 2));
    pop.style.left = left + "px";
    const below = r.bottom + 8, h = pop.offsetHeight;
    pop.style.top = (below + h > innerHeight - 8 ? Math.max(8, r.top - h - 8) : below) + "px";
  }
  function hide() { if (pop) pop.hidden = true; owner?.removeAttribute("aria-describedby"); owner = null; }

  function anchorFor(el) {
    const lab = el.id && document.querySelector(`label[for="${el.id}"]`);
    if (lab) return lab.querySelector(".ts-title, .nf-name, b") || lab;
    const wrap = el.closest(".mini, .speed-bar");
    if (wrap) return wrap.querySelector(":scope > span");
    const card = el.closest(".va-card");
    if (card) return card.querySelector(".va-head b");
    if (el.matches("button")) return el.closest("h4") || null;
    return null;
  }
  function addButton(anchor, text) {
    if ([...anchor.children].some((c) => c.classList.contains("hint-i"))) return;
    const b = document.createElement("button");
    b.type = "button"; b.className = "hint-i"; b.textContent = "ⓘ"; b.dataset.hint = text;
    b.setAttribute("aria-label", "What is this?");
    // inside a <label> a click would also toggle its switch: keep the click to the hint
    if (anchor.closest("h4")) anchor.closest("h4").insertBefore(b, anchor.closest("h4").querySelector("button:not(.hint-i)"));
    else anchor.appendChild(b);
  }
  function init() {
    for (const [sel, text] of HINTS) {
      const el = document.querySelector(sel);
      const anchor = el && anchorFor(el);
      if (!anchor) continue;
      addButton(anchor, text);
      // the app rewrites some labels (e.g. "Works for *"): put the ⓘ back when that happens
      new MutationObserver(() => addButton(anchor, text)).observe(anchor, { childList: true });
    }
  }

  document.addEventListener("click", (e) => {
    const b = e.target.closest(".hint-i");
    if (b) { e.preventDefault(); e.stopPropagation(); owner === b && !pop?.hidden ? hide() : show(b); return; }
    if (!e.target.closest(".hint-pop")) hide();
  }, true);
  document.addEventListener("mouseover", (e) => { const b = e.target.closest?.(".hint-i"); if (b && matchMedia("(hover: hover)").matches) show(b); });
  document.addEventListener("mouseout", (e) => { if (e.target.closest?.(".hint-i") && matchMedia("(hover: hover)").matches) hide(); });
  document.addEventListener("focusin", (e) => { if (e.target.classList?.contains("hint-i")) show(e.target); });
  document.addEventListener("focusout", (e) => { if (e.target.classList?.contains("hint-i")) hide(); });
  document.addEventListener("keydown", (e) => { if (e.key === "Escape" && pop && !pop.hidden) { hide(); e.stopPropagation(); } }, true);
  addEventListener("scroll", hide, true);
  addEventListener("resize", hide);
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", init); else init();
})();
