/* The app's map and the app's clock, on the page. Everything else is ordinary HTML and works without this. */
(() => {
  const NS = "http://www.w3.org/2000/svg";
  const make = (tag, attrs, parent, text) => { const e = document.createElementNS(NS, tag); for (const k in attrs) e.setAttribute(k, attrs[k]); if (text != null) e.textContent = text; if (parent) parent.append(e); return e; };

  // ---------------------------------------------------------------- the city: its areas, by any name people use
  const root = document.querySelector(".js-city");
  if (root && window.CITY) {
    const svg = root.querySelector(".map"), said = root.querySelector(".said"), field = root.querySelector(".field"), tabs = [...root.querySelectorAll("[data-city]")];
    const hint = said.textContent;
    let city = "mumbai", chosen = null, at = () => ({ x: 0, y: 0 });

    const draw = () => {
      const c = CITY[city], W = svg.clientWidth, H = svg.clientHeight, wide = W > 860;
      const xs = c.areas.map((a) => a.x), ys = c.areas.map((a) => a.y), x0 = Math.min(...xs), x1 = Math.max(...xs), y0 = Math.min(...ys), y1 = Math.max(...ys);
      const k = Math.min((H * (wide ? .8 : .84)) / (y1 - y0), (W * (wide ? .46 : .82)) / (x1 - x0));
      const ox = W * (parseFloat(getComputedStyle(svg).getPropertyValue("--at")) || .5) - ((x0 + x1) / 2) * k, oy = H / 2 - ((y0 + y1) / 2) * k;
      at = (a) => ({ x: ox + a.x * k, y: oy + a.y * k });
      svg.replaceChildren(); svg.setAttribute("viewBox", `0 0 ${W} ${H}`);
      const land = make("g", { transform: `translate(${ox} ${oy}) scale(${k})` }, svg);
      make("path", { class: "water", d: c.water }, land); make("path", { class: "coast", d: c.water }, land); make("path", { class: "rail", d: c.lines }, land);
      for (const a of c.areas) { const p = at(a); make("circle", { class: a.named ? "spot named" : "spot", cx: p.x, cy: p.y, r: a.named ? 4 : 2.6 }, svg); }
      const label = (a, on) => {
        // Beside its point: to seaward in Mumbai, and always inside the map.
        const p = at(a), off = on ? 18 : 11, t = make("text", { y: p.y + 4.5, class: on ? "on" : "" }, svg, a.name), w = t.getComputedTextLength();
        const left = p.x + off + w > W - 8 || (city === "mumbai" && a.x < -30 && p.x - off - w > 6);
        t.setAttribute("x", p.x + (left ? -off - w : off));
      };
      const pick = chosen && c.areas.find((a) => a.id === chosen);
      const clear = (a) => !pick || a.id === pick.id || Math.hypot(at(a).x - at(pick).x, at(a).y - at(pick).y) > 60;
      c.areas.filter((a) => a.named && a !== pick && clear(a)).forEach((a) => label(a));
      if (pick) { const p = at(pick); make("circle", { class: "chosen", cx: p.x, cy: p.y, r: 11 }, svg); label(pick, true); }
    };
    const choose = (id) => {
      chosen = id; const a = CITY[city].areas.find((x) => x.id === id);
      if (a) { said.replaceChildren(Object.assign(document.createElement("b"), { textContent: a.name }), a.line + "."); } else said.textContent = hint;
      draw();
    };
    const show = (to) => { city = to; tabs.forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.city === to))); };
    tabs.forEach((b) => b.addEventListener("click", () => { show(b.dataset.city); field.value = ""; choose(null); }));
    const nearest = (e, reach) => {
      const box = svg.getBoundingClientRect(), x = e.clientX - box.left, y = e.clientY - box.top;
      const [d, a] = CITY[city].areas.map((q) => [Math.hypot(at(q).x - x, at(q).y - y), q]).sort((p, q) => p[0] - q[0])[0];
      return d < reach ? a : null;
    };
    svg.addEventListener("pointermove", (e) => { svg.style.cursor = nearest(e, 22) ? "pointer" : ""; });
    svg.addEventListener("click", (e) => { const a = nearest(e, 34); if (a) { field.value = ""; choose(a.id); } });
    // As the app does it: an exact name first, then what starts with it, then what has it in.
    field.addEventListener("input", () => {
      const q = field.value.trim().toLowerCase();
      if (q.length < 2) return choose(null);
      const here = Object.keys(CITY).sort((a) => (a === city ? -1 : 1)).flatMap((c) => CITY[c].areas.map((a) => ({ c, a, names: [a.name, ...a.also].map((n) => n.toLowerCase()) })));
      const hit = here.find((x) => x.names.includes(q)) || here.find((x) => x.names[0].startsWith(q)) || here.find((x) => x.names.some((n) => n.startsWith(q))) || (q.length > 2 && here.find((x) => x.names.some((n) => n.includes(q))));
      if (!hit) { choose(null); said.textContent = "Nothing by that name yet. Try a bigger place nearby."; return; }
      show(hit.c); choose(hit.a.id);
    });
    new ResizeObserver(draw).observe(svg);
    draw();
  }

  // ---------------------------------------------------------------- the clock: hours outside, minutes inside
  const dial = document.querySelector(".js-dial");
  if (dial) {
    const FROM = 6 * 60, STEP = 15, HOURS = 122, MINUTES = 79, KINDS = { cafe: "Café wait", market: "Market run", queue: "Queue", laundry: "Laundry", walk: "Walk" };
    const slip = document.querySelector(".js-slip");
    let time = 17 * 60 + 30, long = 15;
    const last = () => 22 * 60 - long;
    const dir = (deg, r) => { const a = (deg * Math.PI) / 180; return [150 + Math.sin(a) * r, 150 - Math.cos(a) * r]; };
    const name = (m) => `${((Math.floor(m / 60) + 11) % 12) + 1}:${String(m % 60).padStart(2, "0")}`, half = (m) => (m < 720 ? "am" : "pm");
    const arc = (from, span, r, c = 150) => { const p = (d) => { const a = (d * Math.PI) / 180; return `${c + Math.sin(a) * r} ${c - Math.cos(a) * r}`; }; return span >= 360 ? `M${p(from)}A${r} ${r} 0 1 1 ${p(from + 180)}A${r} ${r} 0 1 1 ${p(from + 360)}` : `M${p(from)}A${r} ${r} 0 ${span > 180 ? 1 : 0} 1 ${p(from + span)}`; };

    make("circle", { class: "face", cx: 150, cy: 150, r: 150 }, dial);
    for (let i = 0; i < 48; i++) if (i % 4) { const [x, y] = dir(i * 7.5, HOURS); make("circle", { class: "tick", cx: x, cy: y, r: 1.4 }, dial); }
    const track = make("circle", { class: "track", cx: 150, cy: 150, r: MINUTES }, dial), span = make("path", { class: "span" }, dial), hand = make("line", { class: "hand" }, dial);
    const grip = (cls, label, min, max, r, seen) => { const g = make("g", { class: cls, tabindex: 0, role: "slider", "aria-label": label, "aria-valuemin": min, "aria-valuemax": max }, dial); make("circle", { class: "hit", r }, g); if (cls === "end") make("circle", { class: "rim", r: seen + 3 }, g); make("circle", { r: seen }, g); return g; };
    const end = grip("end", "How long", 15, 60, 24, 12), knob = grip("knob", "Time", FROM, 22 * 60 - 15, 34, 21);
    const nums = Array.from({ length: 12 }, (_, h) => { const [x, y] = dir(h * 30, HOURS); const t = make("text", { class: "num", x, y }, dial, h || 12); t.addEventListener("click", () => tap(h * 60)); return t; });
    const clock = make("text", { class: "time", x: 150, y: 150 }, dial), am = make("text", { class: "half", x: 133, y: 174 }, dial, "am"), pm = make("text", { class: "half", x: 167, y: 174 }, dial, "pm"), mins = make("text", { class: "long", x: 150, y: 196 }, dial);
    am.addEventListener("click", () => time >= 720 && set(time - 720)); pm.addEventListener("click", () => time < 720 && set(time + 720));

    const place = (g, [x, y]) => g.setAttribute("transform", `translate(${x} ${y})`);
    const draw = () => {
      place(knob, dir(time / 2, HOURS)); place(end, dir((time + long) * 6, MINUTES));
      const [x1, y1] = dir(time / 2, MINUTES + 9), [x2, y2] = dir(time / 2, HOURS); hand.setAttribute("x1", x1); hand.setAttribute("y1", y1); hand.setAttribute("x2", x2); hand.setAttribute("y2", y2);
      span.setAttribute("d", arc((time % 60) * 6, long * 6, MINUTES));
      const base = time < 720 ? 0 : 720;
      nums.forEach((n, h) => { const t = base + h * 60; n.classList.toggle("shut", t + 59 < FROM || t > last()); const off = Math.abs(((time - h * 60) % 720 + 1080) % 720 - 360); n.classList.toggle("under", off <= 15); });
      clock.textContent = name(time); am.classList.toggle("on", time < 720); pm.classList.toggle("on", time >= 720); mins.textContent = long === 60 ? "1 hour" : `${long} min`;
      knob.setAttribute("aria-valuenow", time); knob.setAttribute("aria-valuetext", `${name(time)} ${half(time)}`); end.setAttribute("aria-valuenow", long); end.setAttribute("aria-valuetext", long === 60 ? "An hour" : `${long} minutes`);
      const to = time + long; slip.querySelector(".when").textContent = `Today, ${name(time)}${half(time) === half(to) ? "" : " " + half(time)} to ${name(to)} ${half(to)}`;
      slip.querySelector(".arc").setAttribute("d", arc((time % 60) * 6, long * 6, 27.5, 34)); slip.querySelector(".mins").textContent = long;
    };
    const set = (m) => { time = Math.min(Math.max(Math.round(m / STEP) * STEP, FROM), last()); draw(); };
    const stretch = (m) => { long = [15, 30, 45, 60].reduce((a, b) => (Math.abs(b - m) < Math.abs(a - m) ? b : a)); time = Math.min(time, last()); draw(); };
    const tap = (m) => { const here = (time < 720 ? 0 : 720) + m, there = here < 720 ? here + 720 : here - 720, ok = (t) => t >= FROM && t <= last(); set(ok(here) ? here : ok(there) ? there : here); };
    const angle = (e) => { const b = dial.getBoundingClientRect(); return ((Math.atan2(e.clientX - b.left - b.width / 2, -(e.clientY - b.top - b.height / 2)) * 180) / Math.PI + 360) % 360; };
    const drag = (g, start, per, move) => g.addEventListener("pointerdown", (e) => {
      e.preventDefault(); g.focus({ preventScroll: true }); g.setPointerCapture(e.pointerId); let was = angle(e), raw = start();
      const on = (ev) => { const now = angle(ev); raw += (((now - was + 540) % 360) - 180) * per; was = now; move(raw); };
      const off = () => { g.removeEventListener("pointermove", on); g.removeEventListener("pointerup", off); g.removeEventListener("pointercancel", off); };
      g.addEventListener("pointermove", on); g.addEventListener("pointerup", off); g.addEventListener("pointercancel", off);
    });
    drag(knob, () => time, 2, set); drag(end, () => long, 1 / 6, (m) => stretch(Math.min(Math.max(m, 15), 60)));
    const keys = (g, by) => g.addEventListener("keydown", (e) => { const d = { ArrowRight: 1, ArrowUp: 1, ArrowLeft: -1, ArrowDown: -1 }[e.key]; if (d) { e.preventDefault(); by(d); } });
    keys(knob, (d) => set(time + d * STEP)); keys(end, (d) => stretch(long + d * 15));
    document.querySelectorAll("[data-kind]").forEach((b, _, all) => b.addEventListener("click", () => { all.forEach((x) => x.setAttribute("aria-pressed", String(x === b))); slip.querySelector("b").textContent = KINDS[b.dataset.kind]; }));
    draw();
  }

  // ---------------------------------------------------------------- getting the app
  if (!/Android/i.test(navigator.userAgent)) document.querySelectorAll(".js-platform").forEach((p) => { p.hidden = false; });
  // The link goes to the newest APK by itself; this only says which it is.
  const meta = document.querySelector(".js-meta");
  if (meta) fetch("https://api.github.com/repos/idkthejayarora-jpg/choicky/releases/latest", { headers: { Accept: "application/vnd.github+json" } })
    .then((r) => (r.ok ? r.json() : null)).then((rel) => {
      const apk = rel && (rel.assets || []).find((a) => a.name.endsWith(".apk"));
      if (apk) meta.textContent = `Version ${rel.tag_name.replace(/^v/, "").replace(/-build\.\d+$/, "")} · ${(apk.size / 1048576).toFixed(1)} MB · Android 8.0 and up`;
    }).catch(() => { /* offline or rate-limited: the line keeps its default */ });
})();
