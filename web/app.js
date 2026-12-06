/* KL Cooking web: view a shared recipe and cook it step by step with timers.
   Recipes are read straight from Google Drive (files shared "anyone with the link"). */
(function () {
  "use strict";
  var CFG = window.KL_CONFIG || {};
  var KEY = CFG.API_KEY || "";
  var app = document.getElementById("app");
  var cookEl = document.getElementById("cook");

  // ---------- tiny DOM helper (never uses innerHTML, so recipe text can't inject markup) ----------
  function h(tag, attrs, kids) {
    var el = document.createElement(tag);
    if (attrs) Object.keys(attrs).forEach(function (k) {
      var v = attrs[k];
      if (v === false || v == null) return;
      if (k === "class") el.className = v;
      else if (k === "text") el.textContent = v;
      else if (k.slice(0, 2) === "on") el.addEventListener(k.slice(2), v);
      else el.setAttribute(k, v === true ? "" : v);
    });
    (kids || []).forEach(function (c) {
      if (c == null || c === false) return;
      el.appendChild(typeof c === "string" ? document.createTextNode(c) : c);
    });
    return el;
  }
  function clear(el) { while (el.firstChild) el.removeChild(el.firstChild); }

  // ---------- formatting (same rules as the Android app) ----------
  function fmtTimer(sec) {
    sec = Math.max(0, Math.floor(sec));
    var hh = Math.floor(sec / 3600), m = Math.floor((sec % 3600) / 60), s = sec % 60;
    var p = function (n) { return (n < 10 ? "0" : "") + n; };
    return hh > 0 ? hh + ":" + p(m) + ":" + p(s) : p(m) + ":" + p(s);
  }
  function fmtMinutes(min) {
    if (!min || min <= 0) return "";
    var hh = Math.floor(min / 60), m = min % 60;
    if (hh > 0 && m > 0) return hh + " hr " + m + " min";
    if (hh > 0) return hh + " hr";
    return m + " min";
  }
  function fmtWords(sec) {
    var m = Math.floor(sec / 60), s = sec % 60;
    if (m > 0 && s > 0) return m + " min " + s + " sec";
    if (m > 0) return m + " min";
    return s + " sec";
  }

  // ---------- Drive ----------
  var FILE_ID = /^[A-Za-z0-9_-]{10,}$/;
  function parseId(input) {
    var s = String(input || "").trim();
    var m = /[#&?]r=([A-Za-z0-9_-]+)/.exec(s) || /klcooking:\/\/r\/([A-Za-z0-9_-]+)/.exec(s) ||
      /\/d\/([A-Za-z0-9_-]+)/.exec(s) || /[?&]id=([A-Za-z0-9_-]+)/.exec(s);
    if (m) return m[1];
    return FILE_ID.test(s) && s.length >= 20 ? s : null;
  }
  function mediaUrl(id) {
    return "https://www.googleapis.com/drive/v3/files/" + encodeURIComponent(id) + "?alt=media&key=" + encodeURIComponent(KEY);
  }
  function photoSrc(p) { return p && p.d ? mediaUrl(p.d) : null; }

  function loadRecipe(id) {
    if (!KEY || KEY.indexOf("PASTE_") === 0) {
      return Promise.reject(new Error("This site isn't set up yet: add your Google API key to config.js."));
    }
    return fetch(mediaUrl(id)).then(function (r) {
      if (r.status === 404 || r.status === 403) throw new Error("This recipe isn't available. The link may be wrong, or sharing was turned off.");
      if (!r.ok) throw new Error("Couldn't load the recipe (error " + r.status + "). Please try again.");
      return r.json();
    });
  }

  // ---------- views ----------
  function setTitle(t) { document.title = t ? t + " · KL Cooking" : "KL Cooking"; }

  function renderLanding(message) {
    setTitle("");
    clear(app);
    var input = h("input", { type: "text", id: "link", placeholder: "Paste a KL Cooking link", "aria-label": "Recipe link" });
    var err = h("p", { class: "err", id: "linkerr", text: message || "" });
    function go() {
      var id = parseId(input.value);
      if (!id) { err.textContent = "That doesn't look like a KL Cooking link."; return; }
      location.hash = "r=" + id;
    }
    input.addEventListener("keydown", function (e) { if (e.key === "Enter") go(); });
    app.appendChild(h("div", { class: "center" }, [
      h("h1", { text: "Cook along with KL Cooking" }),
      h("p", { class: "muted", text: "Open a recipe someone shared with you, then cook it step by step with timers." }),
      input, err,
      h("button", { class: "btn", id: "open", onclick: go, text: "Open recipe" }),
      CFG.APP_LINK ? h("p", {}, [h("a", { href: CFG.APP_LINK, text: "Get the KL Cooking app" })]) : null,
    ]));
  }

  function renderLoading() {
    clear(app);
    app.appendChild(h("div", { class: "spinner", role: "status", "aria-label": "Loading" }));
  }

  function renderError(msg) {
    setTitle("");
    clear(app);
    app.appendChild(h("div", { class: "center" }, [
      h("h1", { text: "Couldn't open that recipe" }),
      h("p", { class: "err", id: "error", text: msg }),
      h("a", { class: "btn outline", href: "./", text: "Try another link" }),
    ]));
  }

  function photoBlock(p, cls) {
    var src = photoSrc(p);
    if (!src) return null;
    var wrap = h("div", {});
    wrap.appendChild(h("img", { class: cls, src: src, alt: p.n || "", loading: "lazy" }));
    if (p.n && p.n.trim()) wrap.appendChild(h("p", { class: "note", text: p.n.trim() }));
    return wrap;
  }

  var current = null;

  function renderRecipe(r, id) {
    current = r;
    setTitle(r.title);
    clear(app);
    var total = (r.prepMin || 0) + (r.cookMin || 0);
    var chips = [];
    if (r.servings) chips.push("Serves " + r.servings);
    if (r.prepMin > 0) chips.push("Prep " + fmtMinutes(r.prepMin));
    if (r.cookMin > 0) chips.push("Cook " + fmtMinutes(r.cookMin));
    if (total > 0 && r.prepMin > 0 && r.cookMin > 0) chips.push("Total " + fmtMinutes(total));
    (r.tags || []).forEach(function (t) { chips.push("#" + t); });

    var coverBlock = photoBlock(r.cover, "hero");
    if (coverBlock) app.appendChild(coverBlock);
    app.appendChild(h("h1", { id: "title", text: r.title || "Untitled" }));
    if (r.description) app.appendChild(h("p", { class: "muted", text: r.description }));
    app.appendChild(h("div", { class: "chips" }, chips.map(function (c) { return h("span", { class: "chip", text: c }); })));

    var steps = r.steps || [];
    var acts = [
      h("button", { class: "btn outline", onclick: function () { window.print(); }, text: "Print" }),
      h("button", { class: "btn outline", id: "copy", onclick: function (e) {
        var b = e.currentTarget;
        var done = function () { b.textContent = "Link copied"; setTimeout(function () { b.textContent = "Copy link"; }, 1800); };
        if (navigator.clipboard) navigator.clipboard.writeText(location.href).then(done, done); else done();
      }, text: "Copy link" }),
      h("a", { class: "btn outline", href: "klcooking://r/" + encodeURIComponent(id), text: "Open in the app" }),
    ];
    app.appendChild(h("div", { class: "actions" }, acts));

    var ings = r.ingredients || [];
    if (ings.length) {
      app.appendChild(h("h2", { text: "Ingredients" }));
      app.appendChild(h("div", { class: "card", id: "ingredients" }, ings.map(function (i) {
        return h("div", { class: "ing" }, [h("span", { class: "amt", text: i.amount || "" }), h("span", { text: i.name || "" })]);
      })));
    }
    if (steps.length) {
      app.appendChild(h("h2", { text: "Steps" }));
      steps.forEach(function (s, i) {
        app.appendChild(h("div", { class: "step" }, [
          h("div", { class: "badge", text: String(i + 1) }),
          h("div", { class: "body" }, [
            h("div", { text: s.text || "" }),
            s.timerSec > 0 ? h("div", { class: "timer-label", text: "Timer: " + fmtWords(s.timerSec) }) : null,
            photoBlock(s.photo, ""),
          ]),
        ]));
      });
      app.appendChild(h("div", { class: "sticky" }, [
        h("button", { class: "btn", id: "start", onclick: function () { startCook(r); }, text: "Start cooking" }),
      ]));
    }
  }

  // ---------- timers ----------
  var timers = []; // {id,label,total,endAt,remaining,running,finished}
  var tick = null, audioCtx = null, beepTimer = null, wakeLock = null;

  function now() { return Date.now(); }
  function remainingMs(t) { return t.running ? Math.max(0, t.endAt - now()) : t.remaining; }
  function getTimer(id) { for (var i = 0; i < timers.length; i++) if (timers[i].id === id) return timers[i]; return null; }

  function ensureTick() {
    if (tick) return;
    tick = setInterval(function () {
      var rang = false;
      timers.forEach(function (t) {
        if (t.running && t.endAt <= now()) { t.running = false; t.finished = true; t.remaining = 0; rang = true; }
      });
      if (rang) ring();
      if (cookState) renderCookLive();
    }, 250);
  }

  function startTimer(id, label, sec) {
    askNotifications();
    timers = timers.filter(function (t) { return t.id !== id; });
    timers.push({ id: id, label: label, total: sec * 1000, endAt: now() + sec * 1000, remaining: sec * 1000, running: true, finished: false });
    ensureTick(); renderCook();
  }
  function pauseTimer(id) { var t = getTimer(id); if (t && t.running) { t.remaining = remainingMs(t); t.running = false; } renderCook(); }
  function resumeTimer(id) { var t = getTimer(id); if (t && !t.running && !t.finished) { t.endAt = now() + t.remaining; t.running = true; } renderCook(); }
  function dismissTimer(id) {
    timers = timers.filter(function (t) { return t.id !== id; });
    if (!timers.some(function (t) { return t.finished; })) stopRing();
    renderCook();
  }

  function askNotifications() {
    try { if ("Notification" in window && Notification.permission === "default") Notification.requestPermission(); } catch (e) {}
  }

  function beepOnce() {
    try {
      audioCtx = audioCtx || new (window.AudioContext || window.webkitAudioContext)();
      var o = audioCtx.createOscillator(), g = audioCtx.createGain();
      o.type = "sine"; o.frequency.value = 880; g.gain.value = 0.25;
      o.connect(g); g.connect(audioCtx.destination);
      o.start(); o.stop(audioCtx.currentTime + 0.25);
    } catch (e) {}
  }
  function ring() {
    var done = timers.filter(function (t) { return t.finished; }).pop();
    try {
      if ("Notification" in window && Notification.permission === "granted" && document.hidden) {
        new Notification("Timer done", { body: done ? done.label : "Your timer has finished" });
      }
    } catch (e) {}
    if (navigator.vibrate) navigator.vibrate([400, 200, 400, 200, 400]);
    if (beepTimer) return;
    var n = 0;
    beepOnce();
    beepTimer = setInterval(function () { if (++n > 40) stopRing(); else beepOnce(); }, 1000);
  }
  function stopRing() { if (beepTimer) { clearInterval(beepTimer); beepTimer = null; } }

  // ---------- cook mode ----------
  var cookState = null; // {r, step, done, sheet, checked:{}}

  function startCook(r) {
    cookState = { r: r, step: 0, done: false, sheet: null, checked: {} };
    cookEl.hidden = false;
    document.body.style.overflow = "hidden";
    try { if (navigator.wakeLock) navigator.wakeLock.request("screen").then(function (l) { wakeLock = l; }, function () {}); } catch (e) {}
    ensureTick();
    renderCook();
  }
  function closeCook() {
    cookState = null;
    cookEl.hidden = true;
    document.body.style.overflow = "";
    try { if (wakeLock) wakeLock.release(); } catch (e) {}
    wakeLock = null;
    clear(cookEl);
  }
  document.addEventListener("visibilitychange", function () {
    // wake lock is dropped when the tab is hidden; take it again when we come back
    if (!document.hidden && cookState && navigator.wakeLock) {
      try { navigator.wakeLock.request("screen").then(function (l) { wakeLock = l; }, function () {}); } catch (e) {}
    }
  });

  function timerId(i) { return cookState.r.id + ":" + i; }

  function stripFor(t) {
    var sec = Math.ceil(remainingMs(t) / 1000);
    var st = cookState;
    return h("div", { class: "strip" + (t.finished ? " done" : ""), role: "button", tabindex: "0", onclick: function () {
      var idx = parseInt(t.id.split(":")[1], 10);
      if (t.id.indexOf(st.r.id + ":") === 0 && !isNaN(idx)) { st.step = idx; st.done = false; renderCook(); }
    } }, [
      h("span", { class: "l", text: t.label }),
      h("b", { "data-live": t.id, text: t.finished ? "Done!" : fmtTimer(sec) + (t.running ? "" : " (paused)") }),
      h("button", { class: "icon", "aria-label": "Dismiss timer", onclick: function (e) { e.stopPropagation(); dismissTimer(t.id); }, text: "✕" }),
    ]);
  }

  // update only the numbers every tick so buttons aren't rebuilt under the user's finger
  function renderCookLive() {
    if (!cookState) return;
    var finishedNow = timers.some(function (t) { return t.finished; });
    if (cookEl.getAttribute("data-fin") !== String(finishedNow)) { renderCook(); return; }
    timers.forEach(function (t) {
      var nodes = cookEl.querySelectorAll('[data-live="' + t.id + '"]');
      var sec = Math.ceil(remainingMs(t) / 1000);
      for (var i = 0; i < nodes.length; i++) {
        nodes[i].textContent = nodes[i].classList.contains("big") ? fmtTimer(sec)
          : (t.finished ? "Done!" : fmtTimer(sec) + (t.running ? "" : " (paused)"));
      }
    });
  }

  function renderCook() {
    var st = cookState;
    if (!st) return;
    var r = st.r, steps = r.steps || [], i = st.step, s = steps[i] || {};
    clear(cookEl);
    cookEl.setAttribute("data-fin", String(timers.some(function (t) { return t.finished; })));

    var top = h("div", { class: "cook-top" }, [
      h("button", { class: "icon", id: "cookclose", "aria-label": "Close", onclick: function () {
        if (!st.done && timers.some(function (t) { return t.running; }) && !confirm("Leave cook mode? Your timers keep running.")) return;
        closeCook();
      }, text: "✕" }),
      h("div", { class: "ttl" }, [
        h("b", { text: r.title || "" }),
        h("span", { class: "muted", id: "stepof", text: st.done ? "All done" : "Step " + (i + 1) + " of " + steps.length }),
      ]),
      h("button", { class: "icon", id: "quick", "aria-label": "Add a timer", onclick: function () { st.sheet = "quick"; renderCook(); }, text: "⏱" }),
      (r.ingredients || []).length ? h("button", { class: "icon", id: "ingbtn", "aria-label": "Ingredients", onclick: function () { st.sheet = "ing"; renderCook(); }, text: "☰" }) : null,
    ]);
    cookEl.appendChild(top);
    cookEl.appendChild(h("div", { class: "progress" }, [h("i", { style: "width:" + (st.done ? 100 : Math.round(((i + 1) / steps.length) * 100)) + "%" })]));
    if (timers.length) cookEl.appendChild(h("div", { class: "strips" }, timers.map(stripFor)));

    if (st.done) {
      cookEl.appendChild(h("div", { class: "cook-body" }, [h("div", { class: "done-screen" }, [
        h("div", { class: "ok", text: "✓" }),
        h("h1", { id: "enjoy", text: "Enjoy your " + (r.title || "meal") + "!" }),
        h("p", {}, [h("button", { class: "btn", onclick: closeCook, text: "Back to recipe" })]),
        h("p", {}, [h("button", { class: "btn text", onclick: function () { st.done = false; st.step = 0; renderCook(); }, text: "Cook it again" })]),
      ])]));
    } else {
      var body = h("div", { class: "cook-body" });
      var pb = photoBlock(s.photo, "");
      if (pb) body.appendChild(pb);
      body.appendChild(h("div", { class: "cook-text", id: "steptext", text: s.text || "" }));
      if (s.timerSec > 0) body.appendChild(timerCard(i, s));
      cookEl.appendChild(body);
      var last = i === steps.length - 1;
      cookEl.appendChild(h("div", { class: "cook-nav" }, [h("div", {}, [
        h("button", { class: "btn outline", id: "back", disabled: i === 0, onclick: function () { st.step--; renderCook(); }, text: "← Back" }),
        h("button", { class: "btn", id: "next", onclick: function () { if (last) st.done = true; else st.step++; renderCook(); }, text: last ? "Finish ✓" : "Next step →" }),
      ])]));
    }
    if (st.sheet) cookEl.appendChild(sheet(st));
  }

  function timerCard(i, s) {
    var id = timerId(i), t = getTimer(id);
    var sec = t ? Math.ceil(remainingMs(t) / 1000) : s.timerSec;
    var fin = t && t.finished;
    var btns = [];
    var label = "Step " + (i + 1) + ": " + String(s.text || "").slice(0, 40);
    if (!t) btns.push(h("button", { class: "btn herb", id: "tstart", onclick: function () { startTimer(id, label, s.timerSec); }, text: "▶ Start timer" }));
    else if (fin) btns.push(h("button", { class: "btn", id: "tdismiss", onclick: function () { dismissTimer(id); }, text: "Dismiss" }));
    else {
      btns.push(t.running
        ? h("button", { class: "btn herb", id: "tpause", onclick: function () { pauseTimer(id); }, text: "❚❚ Pause" })
        : h("button", { class: "btn herb", id: "tresume", onclick: function () { resumeTimer(id); }, text: "▶ Resume" }));
      btns.push(h("button", { class: "btn outline", id: "treset", onclick: function () { dismissTimer(id); }, text: "↺ Reset" }));
    }
    return h("div", { class: "timer-card" + (fin ? " done" : "") }, [
      h("div", { text: fin ? "Time's up!" : "Timer" }),
      h("div", { class: "big", id: "tbig", "data-live": id, text: fmtTimer(sec) }),
      h("div", { class: "row" }, btns),
    ]);
  }

  function sheet(st) {
    var r = st.r, content;
    function close() { st.sheet = null; renderCook(); }
    if (st.sheet === "ing") {
      content = [h("h2", { text: "Ingredients", style: "margin-top:0" }), h("p", { class: "muted", text: "Tick things off as you gather them." })];
      (r.ingredients || []).forEach(function (ing, idx) {
        var cb = h("input", { type: "checkbox", checked: !!st.checked[idx], onchange: function (e) {
          st.checked[idx] = e.target.checked; e.target.parentNode.className = e.target.checked ? "on" : "";
        } });
        content.push(h("label", { class: st.checked[idx] ? "on" : "" }, [cb, h("span", { text: ((ing.amount || "") + " " + (ing.name || "")).trim() })]));
      });
    } else {
      var mi = h("input", { type: "text", inputmode: "numeric", placeholder: "Minutes", id: "qmin", "aria-label": "Minutes" });
      var si = h("input", { type: "text", inputmode: "numeric", placeholder: "Seconds", id: "qsec", "aria-label": "Seconds" });
      content = [
        h("h2", { text: "Start a timer", style: "margin-top:0" }),
        h("div", { class: "pair" }, [mi, si]),
        h("div", { class: "actions" }, [
          h("button", { class: "btn", id: "qgo", onclick: function () {
            var total = (parseInt(mi.value, 10) || 0) * 60 + (parseInt(si.value, 10) || 0);
            if (total <= 0) return;
            st.sheet = null;
            startTimer("quick:" + Date.now(), "Timer " + fmtWords(total), total);
          }, text: "Start" }),
          h("button", { class: "btn text", onclick: close, text: "Cancel" }),
        ]),
      ];
    }
    content.push(h("div", { class: "actions" }, [h("button", { class: "btn text", onclick: close, text: "Close" })]));
    return h("div", { class: "sheet-bg", onclick: function (e) { if (e.target === e.currentTarget) close(); } }, [h("div", { class: "sheet", role: "dialog" }, content)]);
  }

  // ---------- routing ----------
  var loadingFor = null;
  function route() {
    if (cookState) closeCook();
    var id = parseId(location.hash.replace(/^#/, "#"));
    if (!location.hash || location.hash === "#") { renderLanding(); return; }
    if (!id) { renderLanding("That doesn't look like a KL Cooking link."); return; }
    loadingFor = id;
    renderLoading();
    loadRecipe(id).then(function (r) {
      if (loadingFor !== id) return;
      if (!r || !Array.isArray(r.steps)) throw new Error("That file isn't a KL Cooking recipe.");
      renderRecipe(r, id);
      window.scrollTo(0, 0);
    }).catch(function (e) {
      if (loadingFor === id) renderError(e && e.message ? e.message : "Something went wrong.");
    });
  }
  window.addEventListener("hashchange", route);
  route();

  // exposed for tests
  window.__kl = { fmtTimer: fmtTimer, fmtMinutes: fmtMinutes, parseId: parseId };
})();
