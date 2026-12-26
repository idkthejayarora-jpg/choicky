// What the reels draw with: the app's own parts (slip, dial, gap, stamp, mark, map), redrawn on a
// canvas from the same numbers as Paper.kt, ChoresIntro.kt, Mark.kt and Theme.kt.

export const C = {
  bg: "#0F0F0E", surface: "#1B1A19", surface2: "#282624", surface3: "#3B3835", label: "#F5F2ED",
  peach: "#EBC7A3", glow: "#F7DCC0", hot: "#FFF4E8", onPeach: "#171615", sand: "#B8987A", dusk: "#8C7360",
  room: "#0D1216", paper: "#F1E9DC", ink: "#171615", ink2: "#574A3E", print: "rgba(23,22,21,.2)", stamp: "#245A8D", sky: "#A9CBE3", red: "#FF6A5E",
};
export const FONT = "Instrument Sans", SERIF = "Instrument Serif";
export const font = (px, w = 600, f = FONT) => `${w} ${px}px "${f}"`;

// ---------------------------------------------------------------- time
export const clamp = (x, a = 0, b = 1) => Math.max(a, Math.min(b, x));
export const lerp = (a, b, f) => a + (b - a) * f;
export const E = {
  lin: (x) => x,
  in: (x) => x * x * x,
  out: (x) => 1 - Math.pow(1 - x, 3),
  io: (x) => (x < .5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2),
  sine: (x) => -(Math.cos(Math.PI * x) - 1) / 2,
  expo: (x) => (x >= 1 ? 1 : 1 - Math.pow(2, -10 * x)),
  expoIn: (x) => (x <= 0 ? 0 : Math.pow(2, 10 * x - 10)),
  quint: (x) => (x < .5 ? 16 * x ** 5 : 1 - Math.pow(-2 * x + 2, 5) / 2),
  back: (x) => { const c1 = 1.70158, c3 = c1 + 1; return 1 + c3 * Math.pow(x - 1, 3) + c1 * Math.pow(x - 1, 2); },
  soft: (x) => { const c1 = .9, c3 = c1 + 1; return 1 + c3 * Math.pow(x - 1, 3) + c1 * Math.pow(x - 1, 2); },
};
export const seg = (t, a, b, e = "io") => (E[e] || E.io)(clamp((t - a) / (b - a)));
/** 0, up to 1 at `peak`, back to 0. */
export const bump = (t, a, peak, b) => (t <= a || t >= b ? 0 : t < peak ? E.sine((t - a) / (peak - a)) : 1 - E.sine((t - peak) / (b - peak)));
/** On between a and b, easing over `i` in and `o` out. */
export const win = (t, a, b, i = .3, o = .3, ei = "out", eo = "in") => seg(t, a, a + i, ei) * (1 - seg(t, b - o, b, eo));
/** A spring from 0 to 1, started at t0. */
export function spring(t, t0, f = 2.6, z = .55) {
  const x = t - t0; if (x <= 0) return 0;
  const w = 2 * Math.PI * f, wd = w * Math.sqrt(1 - z * z);
  return 1 - Math.exp(-z * w * x) * (Math.cos(wd * x) + (z * w / wd) * Math.sin(wd * x));
}
/** Keyframes [[t, value, ease]]: the ease shapes the segment ending at that key. */
export function kf(t, keys) {
  if (t <= keys[0][0]) return keys[0][1];
  for (let i = 1; i < keys.length; i++) {
    const [t1, v1, e] = keys[i], [t0, v0] = keys[i - 1];
    if (t <= t1) {
      const f = (E[e] || E.io)(clamp((t - t0) / (t1 - t0 || 1)));
      return Array.isArray(v0) ? v0.map((a, j) => a + (v1[j] - a) * f) : v0 + (v1 - v0) * f;
    }
  }
  return keys[keys.length - 1][1];
}
export function rng(seed) { return () => { seed |= 0; seed = seed + 0x6D2B79F5 | 0; let t = Math.imul(seed ^ seed >>> 15, 1 | seed); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; }; }
export const rgba = (hex, a = 1) => { if (hex.length === 4) hex = "#" + [...hex.slice(1)].map((x) => x + x).join(""); const n = parseInt(hex.slice(1), 16); return `rgba(${n >> 16},${(n >> 8) & 255},${n & 255},${a})`; };

// ---------------------------------------------------------------- basics
export function rr(c, x, y, w, h, r) { c.beginPath(); c.roundRect(x, y, w, h, Math.min(r, w / 2, h / 2)); }
export function text(c, s, x, y, { size = 40, w = 600, f = FONT, color = C.label, align = "left", base = "alphabetic", track = -.02, alpha = 1 } = {}) {
  c.save(); c.globalAlpha *= alpha; c.font = font(size, w, f); c.textAlign = align; c.textBaseline = base; c.letterSpacing = `${size * track}px`; c.fillStyle = color; c.fillText(s, x, y); c.restore();
}
export function measure(c, s, size, w = 600, f = FONT, track = -.02) { c.save(); c.font = font(size, w, f); c.letterSpacing = `${size * track}px`; const m = c.measureText(s).width; c.restore(); return m; }

/** Big type, letter by letter: each springs up from below its line, `out` drops them. */
export function bigText(c, s, cx, y, size, t, t0, { color = C.label, out = 1e9, w = 700, f = FONT, track = -.045, each = .035, fall = false, alpha = 1, dim = null } = {}) {
  if (t < t0 || t > out + 1.1) return;
  c.save(); c.font = font(size, w, f); c.textBaseline = "alphabetic"; c.textAlign = "left";
  const wds = [...s].map((ch) => c.measureText(ch).width + size * track), full = wds.reduce((a, b) => a + b, 0);
  let x = cx - full / 2;
  const R = rng(s.length * 97 + 3);
  [...s].forEach((ch, i) => {
    const p = spring(t, t0 + i * each, 2.5, .6), o = clamp((t - out - i * .025) / .55), rx = R() - .5, ry = R();
    if (p > 0.001 && o < 1) {
      c.save();
      c.globalAlpha = alpha * clamp(p * 2.2) * (1 - o * (fall ? .6 : 1));
      const dy = (1 - p) * size * .75 + (fall ? E.in(o) * 1500 * (.6 + ry) : -E.in(o) * size * .3);
      c.translate(x + wds[i] / 2 + (fall ? rx * 420 * o : 0), y + dy);
      if (fall) c.rotate(rx * 3.2 * o);
      const k = .82 + .18 * p; c.scale(k, k);
      c.fillStyle = dim ? dim : color; c.textAlign = "center"; c.fillText(ch, 0, 0);
      c.restore();
    }
    x += wds[i];
  });
  c.restore();
}

export function glowLine(c, pts, { color = C.sky, w = 6, from = 0, to = 1, glow = 26, alpha = 1 } = {}) {
  if (to <= from || alpha <= 0) return null;
  const L = [0]; for (let i = 1; i < pts.length; i++) L.push(L[i - 1] + Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]));
  const T = L[L.length - 1], at = (d) => { let i = 1; while (i < L.length - 1 && L[i] < d) i++; const f = clamp((d - L[i - 1]) / (L[i] - L[i - 1] || 1)); return [lerp(pts[i - 1][0], pts[i][0], f), lerp(pts[i - 1][1], pts[i][1], f)]; };
  const a = from * T, b = to * T;
  c.save(); c.globalAlpha *= alpha; c.lineCap = "round"; c.lineJoin = "round"; c.beginPath(); c.moveTo(...at(a));
  for (let i = 0; i < pts.length; i++) if (L[i] > a && L[i] < b) c.lineTo(...pts[i]);
  c.lineTo(...at(b)); c.strokeStyle = color;
  if (glow) { c.shadowColor = color; c.shadowBlur = glow; }
  c.lineWidth = w; c.stroke(); c.restore();
  return at(b);
}
/** A smooth path through points (Catmull-Rom), as many short lines. */
export function curve(p, n = 24) {
  const o = []; for (let i = 0; i < p.length - 1; i++) {
    const a = p[Math.max(0, i - 1)], b = p[i], d = p[i + 1], e = p[Math.min(p.length - 1, i + 2)];
    for (let k = 0; k < n; k++) { const t = k / n, t2 = t * t, t3 = t2 * t; o.push([0, 1].map((j) => .5 * (2 * b[j] + (d[j] - a[j]) * t + (2 * a[j] - 5 * b[j] + 4 * d[j] - e[j]) * t2 + (3 * b[j] - a[j] - 3 * d[j] + e[j]) * t3))); }
  } o.push(p[p.length - 1]); return o;
}
export function dot(c, x, y, r, color, { halo = 0, ring = 0, alpha = 1 } = {}) {
  if (alpha <= 0 || r <= 0) return;
  c.save(); c.globalAlpha *= alpha;
  if (halo) { const g = c.createRadialGradient(x, y, 0, x, y, r + halo); g.addColorStop(0, rgba(color, .55)); g.addColorStop(.35, rgba(color, .2)); g.addColorStop(1, rgba(color, 0)); c.fillStyle = g; c.beginPath(); c.arc(x, y, r + halo, 0, 7); c.fill(); }
  c.fillStyle = color; c.beginPath(); c.arc(x, y, r, 0, 7); c.fill();
  if (ring) { c.strokeStyle = color; c.lineWidth = Math.max(2, r * .22); c.beginPath(); c.arc(x, y, r + ring, 0, 7); c.stroke(); }
  c.restore();
}
/** Someone, the way the app shows them without a photo: their initial on a disc. */
export function person(c, x, y, r, ch, { k = 1, fill = C.surface2, color = C.label, ring = null, alpha = 1 } = {}) {
  if (k <= 0.01 || alpha <= 0) return;
  c.save(); c.globalAlpha *= alpha; c.translate(x, y); c.scale(k, k);
  c.shadowColor = "rgba(0,0,0,.5)"; c.shadowBlur = 30; c.shadowOffsetY = 10; c.fillStyle = fill; c.beginPath(); c.arc(0, 0, r, 0, 7); c.fill(); c.shadowColor = "transparent";
  if (ring) { c.strokeStyle = ring; c.lineWidth = r * .09; c.beginPath(); c.arc(0, 0, r * 1.14, 0, 7); c.stroke(); }
  text(c, ch, 0, r * .04, { size: r * .82, color, align: "center", base: "middle" }); c.restore();
}

// ---------------------------------------------------------------- Chores
const rad = (d) => (d * Math.PI) / 180;
/** The dial: an hour, with the minutes drawn where they really fall (Paper.kt, drawDial). */
export function dial(c, x, y, s, start, minutes, { ink = C.stamp, print = C.print, txt = C.ink, k = 1, label = true, num = null } = {}) {
  const r = s * .41, w = s * .092; c.save(); c.lineCap = "round"; c.strokeStyle = print; c.lineWidth = s * .016;
  for (let i = 0; i < 12; i++) { const a = rad(i * 30), d = [Math.sin(a), -Math.cos(a)], l = i % 3 === 0 ? .085 : .06; c.beginPath(); c.moveTo(x + d[0] * (r - s * l), y + d[1] * (r - s * l)); c.lineTo(x + d[0] * (r - s * .03), y + d[1] * (r - s * .03)); c.stroke(); }
  c.lineWidth = s * .018; c.beginPath(); c.arc(x, y, r, 0, 7); c.stroke();
  const sweep = minutes * 6 * k, cap = (w / 2 / r) * 180 / Math.PI;
  if (sweep > cap * 2 + .5) { c.strokeStyle = ink; c.lineWidth = w; c.beginPath(); c.arc(x, y, r, rad(start * 6 - 90 + cap), rad(start * 6 - 90 + sweep - cap)); c.stroke(); }
  if (label) text(c, String(num ?? minutes), x, y + s * .01, { size: s * .3, color: txt, align: "center", base: "middle" });
  c.restore();
}
/** A slip, at 3 px to the dp, 361 dp wide. Returns its height in px. `d` = {kind, when, where, note, who, tag, tally, start, minutes}. */
export const SLIP_W = 361 * 3;
export const slipH = (d) => (d.note ? 178 : 147) * 3;
export function slip(c, d, { dialK = 1, stampK = 0, tagK = 1 } = {}) {
  const S = 3, w = SLIP_W, h = slipH(d), y = h - 54 * S, b = 7 * S;
  c.save(); c.clearRect(0, 0, w, h);
  c.beginPath(); c.roundRect(0, 0, w, h, 10 * S); c.fillStyle = C.paper; c.fill();
  const g = c.createLinearGradient(0, 0, w, h); g.addColorStop(0, "rgba(255,255,255,.22)"); g.addColorStop(1, "rgba(120,96,70,.10)"); c.fillStyle = g; c.fill();
  c.globalCompositeOperation = "destination-out"; c.fillStyle = "#000"; for (const x of [0, w]) { c.beginPath(); c.arc(x, y, b, 0, 7); c.fill(); } c.globalCompositeOperation = "source-over";
  c.strokeStyle = C.print; c.lineWidth = 1.5 * S; c.setLineDash([4 * S, 4 * S]); c.beginPath(); c.moveTo(13 * S, y); c.lineTo(w - 13 * S, y); c.stroke(); c.setLineDash([]);
  dial(c, 46 * S, 47 * S, 60 * S, d.start, d.minutes, { k: dialK });
  text(c, d.kind, 91 * S, 35 * S, { size: 18 * S, color: C.ink });
  text(c, d.when, 91 * S, 54 * S, { size: 14.5 * S, w: 500, color: C.ink, track: -.012 });
  text(c, d.where, 91 * S, 72 * S, { size: 14.5 * S, w: 400, color: C.ink2, track: -.012 });
  if (d.note) text(c, d.note, 16 * S, 105 * S, { size: 16 * S, w: 400, color: C.ink, track: -.012 });
  const my = y + 27 * S; c.fillStyle = "#2A2725"; c.beginPath(); c.arc(31 * S, my, 15 * S, 0, 7); c.fill();
  text(c, d.who[0], 31 * S, my + S, { size: 13 * S, color: "#D8D2C8", align: "center", base: "middle" });
  text(c, d.who, 56 * S, my + S, { size: 15 * S, color: C.ink, base: "middle" });
  if (d.tag && stampK <= 0) text(c, d.tag, w - 16 * S, my + S, { size: 15 * S, color: C.stamp, align: "right", base: "middle", alpha: tagK });
  if (d.tally && stampK <= 0) { const s = 13.5 * S, tw = measure(c, d.tally, s) + 20 * S; c.save(); c.translate(w - 16 * S - tw / 2, my); c.scale(tagK, tagK); c.fillStyle = C.stamp; rr(c, -tw / 2, -14 * S, tw, 28 * S, 7 * S); c.fill(); text(c, d.tally, 0, S, { size: s, color: "#fff", align: "center", base: "middle" }); c.restore(); }
  if (stampK > 0) stamp(c, "You're in", w - 76 * S, my - 2 * S, 17 * S, stampK);
  c.restore(); return h;
}
/** "You're in", stamped: down from above, a little crooked (Paper.kt, Stamped). */
export function stamp(c, s, x, y, size, k, { color = C.stamp } = {}) {
  if (k <= 0) return; const e = 1 + (1 - k) * 1.4; c.save(); c.globalAlpha *= clamp(k * 1.4); c.translate(x, y); c.rotate(rad(-6)); c.scale(e, e);
  const w = measure(c, s, size, 700) + size * 1.35; c.strokeStyle = color; c.lineWidth = size * .14; rr(c, -w / 2, -size * .92, w, size * 1.84, size * .36); c.stroke();
  text(c, s, 0, size * .05, { size, w: 700, color, align: "center", base: "middle" }); c.restore();
}
const GLIDE = (x) => 1 - Math.pow(1 - x, 4);
/** ChoresIntro.kt's story(): your hour with a quarter spare, and someone else's quarter crossing over to fill it. `now` in its own ms. */
export function story(c, cx, cy, r, now, { glow = 24, you = C.peach, them = C.sky, spread = 1 } = {}) {
  const LIFT = 420, OTHER = 760, CROSS = 1300, HOME = 1800, DONE = 2300, w = r * .12, S = (a, b, e = E.io) => e(clamp((now - a) / (b - a)));
  const arc = (col, x, y, from, sw, wd, al) => { if (sw <= 0 || al <= 0) return; c.save(); c.globalAlpha *= clamp(al); c.strokeStyle = col; c.lineWidth = wd; c.lineCap = "round"; if (glow) { c.shadowColor = col; c.shadowBlur = glow; } c.beginPath(); c.arc(x, y, r, rad(from), rad(from + sw)); c.stroke(); c.restore(); };
  const ticks = (x, y, col, al) => { if (al <= 0) return; c.save(); c.globalAlpha *= clamp(al); c.strokeStyle = col; c.lineWidth = r * .024; c.lineCap = "round"; for (let i = 0; i < 12; i++) { const a = i * Math.PI / 6, d = [Math.sin(a), -Math.cos(a)], e = i % 3 === 0 ? 1.28 : 1.23; c.beginPath(); c.moveTo(x + d[0] * r * 1.17, y + d[1] * r * 1.17); c.lineTo(x + d[0] * r * e, y + d[1] * r * e); c.stroke(); } c.restore(); };
  const near = S(OTHER, OTHER + 420), leave = S(HOME, DONE), x = cx - r * .85 * near * (1 - leave) * spread, draw = S(0, LIFT), lift = S(LIFT, LIFT + 260);
  ticks(x, cy, "rgba(245,242,237,.58)", draw);
  arc(you, x, cy, 5, 260 * clamp((draw - .25) / .75), w, 1);
  arc(you, x + r * .2 * lift, cy - r * .2 * lift, -85, 80 * clamp(draw / .25), w, 1 - lift);
  const ox = cx + r * (2.6 - 1.3 * near + .9 * leave) * spread, oy = cy + r * .4;
  ticks(ox, oy, them, .5 * near * (1 - leave)); arc(them, ox, oy, 5, 260, w * .8, .5 * near * (1 - leave));
  const cr = S(CROSS, HOME, GLIDE); arc(them, lerp(ox, x, cr), lerp(oy, cy, cr) - Math.sin(cr * Math.PI) * r * .45, -85, 80, w * 1.5, near);
}

// ---------------------------------------------------------------- the mark
/** The mark, lit: the right ring draws itself, then casts the left one. `s` is px per unit of its 120 x 80 field; it's centred on (cx, cy). */
export function mark(c, cx, cy, s, draw, cast, { glow = 1, lens = null } = {}) {
  if (draw <= 0) return; const R = 25 * s, rx = cx + 13 * s, lx = lerp(rx, cx - 13 * s, cast), w = 1.7 * s; c.save();
  const lit = c.createLinearGradient(rx - R, 0, rx + R, 0); lit.addColorStop(0, "#D2AC87"); lit.addColorStop(.55, "#EBC7A3"); lit.addColorStop(.86, "#F7DCC0"); lit.addColorStop(1, "#FFF4E8");
  if (cast > 0) {
    c.save(); c.globalAlpha *= clamp(cast * 1.5) * .85; c.strokeStyle = C.sand; c.lineWidth = w * .95; c.beginPath(); c.arc(lx, cy, R, 0, 7); c.stroke(); c.restore();
    const l = lens ?? seg(cast, .6, 1); if (l > 0) { c.save(); c.beginPath(); c.arc(lx, cy, R, 0, 7); c.clip(); const g = c.createLinearGradient(rx - R, 0, lx + R, 0); g.addColorStop(0, "rgba(210,172,135,0)"); g.addColorStop(1, "rgba(235,199,163,.6)"); c.globalAlpha *= l; c.fillStyle = g; c.beginPath(); c.arc(rx, cy, R, 0, 7); c.fill(); c.restore(); }
  }
  c.lineCap = "round"; c.strokeStyle = lit; const a1 = -2 * Math.PI * draw;
  if (glow) for (const [b, wd, al] of [[60, 2.4, .5 * glow], [24, 1.5, .8 * glow]]) { c.save(); c.shadowColor = "#F2C99C"; c.shadowBlur = b; c.globalAlpha *= al; c.lineWidth = w * wd; c.beginPath(); c.arc(rx, cy, R, 0, a1, true); c.stroke(); c.restore(); }
  c.lineWidth = w; c.beginPath(); c.arc(rx, cy, R, 0, a1, true); c.stroke();
  if (draw < 1) dot(c, rx + R * Math.cos(a1), cy + R * Math.sin(a1), w * 1.1, "#FFFFFF", { halo: w * 9 });
  c.restore();
}

// ---------------------------------------------------------------- the city
/** The app's own map of Delhi NCR (web/site/city.js): water a shade cooler, train lines as faint wire. */
export const MAP = { size: 2048, k: 9.2, ox: 8.8, oy: 2 };
export const mapXY = (x, y) => [MAP.size / 2 + (x - MAP.ox) * MAP.k, MAP.size / 2 + (y - MAP.oy) * MAP.k];
export function cityBase(c, city, { water = "#1E4562", line = "rgba(226,214,198,.62)", land = null } = {}) {
  c.clearRect(0, 0, MAP.size, MAP.size); if (land) { c.fillStyle = land; c.fillRect(0, 0, MAP.size, MAP.size); }
  c.save(); c.translate(MAP.size / 2 - MAP.ox * MAP.k, MAP.size / 2 - MAP.oy * MAP.k); c.scale(MAP.k, MAP.k);
  c.fillStyle = water; c.fill(new Path2D(city.water)); c.strokeStyle = line; c.lineWidth = .72; c.lineJoin = "round"; c.stroke(new Path2D(city.lines)); c.restore();
}
