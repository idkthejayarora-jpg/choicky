// Reel one: Chores. Its own light, as in the app: a cool room, blue for what you can do, paper for the slips.
import { fx, look, on, render, caption, card, Captions, clip, still, W, H } from "./engine.js";
import { set, slipCard, lights, comment, icon, end, credit, C, clamp, lerp, seg, spring, kf, win, bump, bigText, text, glowLine, curve, dot, person, story, dial, measure, font, rgba } from "./common.js";

export default async function () {
  const S = await set(), { street, city, back, him, front, phone, phone2, delhi } = S, segs = S.cues.chores;
  const caps = new Captions(caption(segs, [
    "If you're ~ standing / at a *metro / or ~ ~ ~ *sharing / a *metro *line",
    "or if you're ~ going / anywhere through / *local also",
    "you have the / *same *path / you can just / *host",
    "~ *the_path",
    "isme maine / *Chores karke / ek feature / add kiya hai",
    "jo bhi tumko / *join karna / chahte ho / kar sakta hai",
    "So if I'm ~ going / *15 *minutes away / from my house",
    "I can have / *someone",
    "We need / *more *users / because tabhi / ye zyada *achhe / se kaam karega",
    "Let's make it / a *hit",
    "*Comment / and I'll send you / the *test *copy",
  ]).concat([
    card("What are you doing *anyway?", 10.45, 11.55), card("Café wait", 11.62, 11.95), card("Market run", 12.0, 12.3), card("Laundry", 12.35, 12.65), card("Queue", 12.7, 13.0),
    card("See who's *asking", 15.1, 16.1), card("Say *yes", 16.18, 16.85), card("*You're *in", 16.95, 17.9),
    card("Company for the *small *stuff", 21.0, 22.38, { size: 66 }),
  ]).sort((a, b) => a.in - b.in), { accent: C.sky });

  const ride = slipCard({ kind: "Train ride", when: "Tomorrow, 9:00 to 9:45 am", where: "Yellow Line, towards Samaypur Badli", who: "You", tally: "Up", start: 0, minutes: 45 }, 44);
  const stack = [
    slipCard({ kind: "Café wait", when: "Today, 5:30 to 5:45 pm", where: "Connaught Place", note: "Waiting for my phone to charge", who: "Kavi", tag: "You're both into pottery", start: 30, minutes: 15 }, 40),
    slipCard({ kind: "Market run", when: "Today, 6:00 to 6:30 pm", where: "Khan Market", note: "Groceries go quicker with two", who: "Meera", tag: "You've matched", start: 0, minutes: 30 }, 42),
    slipCard({ kind: "Laundry", when: "Today, 6:00 to 6:30 pm", where: "Hauz Khas", note: "One spin cycle, I have snacks", who: "You", tally: "Up", start: 0, minutes: 30 }, 44),
    slipCard({ kind: "Queue", when: "Tomorrow, 11:15 to 11:45 am", where: "Karol Bagh", note: "Bank, passport, parcel", who: "Dev", tag: "You're both into chess", start: 15, minutes: 30 }, 46),
  ];
  const ask = ["0", "1", "2"].map((n) => slipCard({ kind: "Laundry", when: "Today, 6:00 to 6:30 pm", where: "Hauz Khas", note: "One spin cycle, I have snacks", who: "You", tally: n === "0" ? "Up" : `${n} asking`, start: 0, minutes: 30 }, 44));
  const mine = slipCard({ kind: "Laundry", when: "Today, 6:00 to 6:30 pm", where: "Hauz Khas", note: "One spin cycle, I have snacks", who: "Asha", start: 0, minutes: 30 }, 66);
  const cafe = slipCard({ kind: "Café wait", when: "Today, 5:30 to 5:45 pm", where: "Connaught Place", who: "You", tag: "1 coming", start: 30, minutes: 15 }, 44);
  const run = [["Café wait", "Connaught Place", 30, 15, "Kavi"], ["Walk", "Lodhi Colony", 0, 30, "Riya"], ["Queue", "Karol Bagh", 15, 30, "Dev"], ["Market run", "Khan Market", 0, 45, "Meera"], ["Repair wait", "Nehru Place", 45, 15, "Neel"], ["Laundry", "Hauz Khas", 0, 30, "Zoya"]].map(([kind, where, start, minutes, who], i) => slipCard({ kind, where, when: ["Today, 5:30 to 5:45 pm", "Today, 7:00 to 7:30 am", "Tomorrow, 11:15 to 11:45 am", "Today, 6:00 to 6:45 pm", "Today, 1:45 to 2:00 pm", "Today, 6:00 to 6:30 pm"][i], start, minutes, who }, 40));
  const cards = [ride, ...stack, ...ask, mine, cafe, ...run];

  const CAM = [
    [0, on(540, 640, 1.34, -.045)], [.5, on(540, 560, 1.02, 0), "expo"], [.96, on(540, 560, 1.05), "lin"], [1.14, on(540, 540, 1.24, .012), "expo"], [1.82, on(540, 540, 1.28, .012), "lin"], [2.04, on(560, 520, 1.0, -.01), "expo"], [2.72, on(560, 520, 1.06, -.01), "lin"],
    [3.1, on(540, 900, 1.0, 0, 0, .10), "io"], [4.2, on(540, 1000, 1.05, 0, 0, .04), "lin"], [4.55, on(500, 1330, 1.22, .01, -.04, -.06), "expo"], [5.3, on(500, 1330, 1.27, .01, -.04, -.08), "lin"],
    [5.72, on(540, 700, 1.0), "io"], [6.95, on(540, 1100, 1.10), "sine"], [7.2, on(540, 1240, 1.22, -.012), "expo"], [8.1, on(540, 1240, 1.27, -.012), "lin"],
    [8.5, on(540, 600, 1.0), "io"], [8.96, on(540, 600, 1.04), "lin"], [9.16, on(540, 500, 1.13), "expo"], [9.9, on(540, 500, 1.0), "sine"], [10.2, on(540, 560, 1.03), "lin"],
    [10.5, on(540, 700, .92, 0, .05, -.16), "io"], [11.0, on(540, 520, 1.22, 0, 0, .03), "io"], [11.5, on(540, 520, 1.27, 0, 0, .05), "lin"], [11.72, on(540, 1200, 1.0, 0, .02, 0), "expo"], [12.95, on(540, 1200, 1.08, 0, .02, -.03), "lin"],
    [13.2, on(540, 560, 1.18), "expo"], [13.7, on(540, 560, 1.12), "lin"], [14.9, on(540, 760, 1.0), "sine"],
    [15.3, on(540, 960, .96, 0, 0, .12), "io"], [15.95, on(560, 1200, 1.02, 0, 0, .05), "lin"], [16.2, on(690, 1420, 1.42), "expo"], [16.72, on(690, 1420, 1.47), "lin"], [16.95, on(540, 1200, 1.0), "io"], [17.02, on(540, 1360, 1.16, .012), "expo"], [17.85, on(540, 1360, 1.1, 0), "lin"],
    [18.15, on(540, 560, 1.22), "expo"], [18.5, on(540, 560, 1.18), "lin"], [19.0, on(540, 600, 1.0), "io"], [20.2, on(540, 700, 1.05), "lin"], [20.5, on(540, 520, 1.13, .012), "expo"], [20.88, on(540, 520, 1.16, .012), "lin"],
    [21.15, on(540, 640, 1.0), "expo"], [22.4, on(540, 640, 1.07), "lin"],
    [22.7, on(540, 600, 1.12), "expo"], [23.7, on(540, 600, 1.06, 0, 0, .05), "lin"], [25.4, on(540, 760, .92, 0, .03, -.05), "sine"], [26.22, on(540, 700, 1.0), "io"], [26.36, on(540, 560, 1.34, -.02), "expo"], [26.6, on(540, 560, 1.36, -.02), "lin"],
    [26.8, on(540, 620, 1.0), "expo"], [28.15, on(540, 760, 1.05), "lin"], [30, on(540, 960, 1.0), "lin"],
  ];
  // Where a shot changes: a push of blur through the middle, and a whoosh (sound.py reads the same list).
  const WHIPS = [2.95, 5.5, 8.3, 10.36, 11.6, 13.1, 15.08, 18.05, 20.96, 22.55, 26.64, 28.28], HITS = [1.02, 1.95, 9.04, 17.0, 20.55, 26.32];

  const metro = curve([[-160, 860], [80, 800], [250, 610], [330, 380], [560, 250], [800, 330], [900, 520], [1010, 700], [1260, 760]], 30);
  const left = curve([[-60, 1760], [130, 1600], [250, 1440], [420, 1340], [525, 1220], [540, 1080]]), right = curve([[1140, 1720], [960, 1640], [820, 1470], [660, 1350], [555, 1220], [540, 1080]]);
  const gapWord = (c, cx, y, size, t, t0) => { // "Chores", with the app's own sign for it standing in for the o
    const f = (s) => measure(c, s, size, 700, undefined, -.045), a = f("Ch"), b = f("res"), o = size * .62, w = a + o + b, x = cx - w / 2, p = spring(t, t0 + .06, 2.4, .6); bigText(c, "Ch", x + a / 2, y, size, t, t0); bigText(c, "res", x + a + o + b / 2 - size * .02, y, size, t, t0 + .1);
    if (p <= .01) return; const r = size * .245, ox = x + a + o / 2 - size * .02, oy = y - size * .262, k = seg(t, t0 + .38, t0 + .68, "back"), rad = (d) => d * Math.PI / 180; c.save(); c.lineCap = "round"; c.globalAlpha = clamp(p * 2); c.lineWidth = size * .1; c.strokeStyle = C.peach; c.beginPath(); c.arc(ox, oy, r * p, rad(8), rad(8 + 254 * clamp(p))); c.stroke();
    const d = (1 - k) * size * .9; c.strokeStyle = C.sky; c.shadowColor = C.sky; c.shadowBlur = 40; c.globalAlpha = clamp((t - t0 - .25) / .12); c.lineWidth = size * .115; c.beginPath(); c.arc(ox + d, oy - d, r, rad(-82), rad(-8)); c.stroke(); c.restore();
  };

  async function frame(t) {
    fx.reset(t); cards.forEach((c) => c.hide()); phone.hide(); phone2.hide(); him.hide(); city.hide();
    let shake = 0; for (const h of HITS) shake = Math.max(shake, t >= h ? Math.exp(-(t - h) * 11) : 0);
    look(t, kf(t, CAM), shake); let zb = 0; for (const w of WHIPS) zb = Math.max(zb, bump(t, w - .13, w, w + .16)); fx.zoomBlur(zb * .30 + shake * .05, 540, 800); fx.split(shake * .8 + zb * .4);

    // ---- light
    const day = kf(t, [[0, .62], [2.7, .52], [3.2, .26], [5.4, .3], [8.3, .24], [8.95, .2], [9.05, .5, "out"], [10.2, .3], [10.4, .07], [13.0, .07], [13.2, .34], [15.0, .3], [15.2, .06], [17.95, .06], [18.2, .36], [20.9, .3], [21.0, .05], [22.4, .05], [22.8, .06], [30, .05]]);
    await street.use("c"); street.u.lum.value = day; street.u.lod.value = 4.2; street.u.tint.value.setRGB(.80, .93, 1.12); street.u.sat.value = .55; street.u.floor_.value.setRGB(.10, .19, .27); street.u.a.value = 1;
    him.u.tint.value.setRGB(.965, 1, 1.05); him.u.rim.value.setRGB(.42, .60, .78);

    // ---- him
    const piece = segs.find((s, i) => t >= (i ? s.t - .06 : 0) && t < (segs[i + 1] && segs[i + 1].t - s.t - (s.b - s.a) < .4 ? segs[i + 1].t - .06 : s.t + s.b - s.a + .1));
    if (piece && t < 28.3) {
      const P = kf(t, [[0, [540, 212, 1.48]], [5.4, [540, 212, 1.48]], [8.2, [540, 205, 1.46]], [8.3, [540, 372, 1.2]], [13, [540, 372, 1.2]], [13.05, [540, 215, 1.42]], [17.9, [540, 215, 1.42]], [18, [540, 250, 1.34]], [22.45, [540, 250, 1.34]], [22.5, [540, 235, 1.38]], [30, [540, 235, 1.38]]]);
      const lift = t > 2.95 && t < 5.45 ? seg(t, 2.95, 3.4) : 0; await him.show(piece.clip, clamp(piece.a + t - piece.t, piece.a - .06, piece.b + .1), { x: P[0], y: P[1] - 50 * lift, s: P[2] * (1 - .08 * lift), exp: .86, fade: [.84, 1] });
    }

    // ---- behind him
    const b = back.begin();
    if (t < 3.3) { // the line, and who's on it
      const d = seg(t, .12, .95, "io"), a = 1 - seg(t, 2.9, 3.25); glowLine(b, metro, { color: C.sky, w: 13, to: d, glow: 46, alpha: a }); glowLine(b, metro, { color: "#FFFFFF", w: 3, to: d, glow: 0, alpha: a * .8 });
      [[.115, "Patel Chowk", -1], [.30, "Rajiv Chowk", -1], [.68, "New Delhi", 1], [.86, "Chandni Chowk", 1]].forEach(([u, s, side], i) => { const p = spring(t, .2 + u * .8, 2.6, .5), q = metro[Math.round(u * (metro.length - 1))]; if (p < .02) return; dot(b, q[0], q[1], 17 * p, C.room, { alpha: a }); b.save(); b.globalAlpha = a; b.strokeStyle = "#fff"; b.lineWidth = 7; b.beginPath(); b.arc(q[0], q[1], 17 * p, 0, 7); b.stroke(); b.restore(); text(b, s, q[0] + (side > 0 ? 36 : -36), q[1] - 26, { size: 34, w: 600, align: side > 0 ? "left" : "right", alpha: a * clamp(p) * .95 }); });
      const go = (u) => metro[clamp(Math.round(u * (metro.length - 1)), 0, metro.length - 1)], u1 = kf(t, [[.9, .30], [1.75, .30], [3.0, .80, "io"]]), me = go(u1), k1 = spring(t, .98, 2.6, .45); dot(b, me[0], me[1], 0, C.peach); person(b, me[0], me[1], 54, "Y", { k: k1, fill: C.peach, color: C.onPeach, alpha: a });
      const k2 = spring(t, 1.9, 2.6, .45), u2 = lerp(u1 - .22, u1 - .085, seg(t, 1.95, 2.45, "out")), yo = go(u2); person(b, yo[0], yo[1], 54, "K", { k: k2, fill: C.sky, color: C.ink, alpha: a });
    }
    if (t > 8.85 && t < 10.5) gapWord(b, 540, 395, 318, t, 8.93);
    if (t > 13 && t < 15.1) { // people, asking
      [[165, 420, 82, "M", 13.45, C.surface2], [915, 330, 92, "D", 13.8, C.surface2], [930, 700, 70, "R", 14.2, C.surface2], [140, 760, 66, "K", 14.45, C.surface2]].forEach(([x, y, r, ch, a0, f], i) => { const k = spring(t, a0, 2.4, .5), h = Math.sin(t * 2 + i * 2) * 10; person(b, x, y + h, r, ch, { k, fill: f, ring: C.sky }); });
    }
    if (t > 17.95 && t < 21) { // an hour, a quarter of it going, and someone to fill it
      const cx = 540, cy = 560, r = 418, a = 1 - seg(t, 20.85, 21), dr = seg(t, 18.05, 18.55), rad = (d) => d * Math.PI / 180; b.save(); b.globalAlpha = a; b.lineCap = "round"; b.strokeStyle = "rgba(245,242,237,.55)"; b.lineWidth = 9; for (let i = 0; i < 12; i++) { if (i / 12 > dr) break; const q = rad(i * 30 - 90), l = i % 3 ? 26 : 48; b.beginPath(); b.moveTo(cx + Math.cos(q) * (r + 44), cy + Math.sin(q) * (r + 44)); b.lineTo(cx + Math.cos(q) * (r + 44 + l), cy + Math.sin(q) * (r + 44 + l)); b.stroke(); }
      b.shadowColor = C.peach; b.shadowBlur = 40; b.strokeStyle = C.peach; b.lineWidth = 34; b.beginPath(); b.arc(cx, cy, r, rad(6), rad(6 + 258 * dr)); b.stroke(); const m = seg(t, 18.5, 19.05, "io"), fill = spring(t, 20.34, 2.2, .55), gone = seg(t, 20.2, 20.34);
      if (m > .01) { b.globalAlpha = a * (1 - gone); b.setLineDash([2, 52]); b.shadowBlur = 0; b.strokeStyle = C.sky; b.lineWidth = 16; b.beginPath(); b.arc(cx, cy, r, rad(-82), rad(-82 + 74 * m)); b.stroke(); b.setLineDash([]); }
      if (fill > .01) { const d = (1 - fill) * 420; b.globalAlpha = a * clamp(fill * 3); b.shadowColor = C.sky; b.shadowBlur = 60; b.strokeStyle = C.sky; b.lineWidth = 46; b.beginPath(); b.arc(cx + d, cy - d, r, rad(-82), rad(-8)); b.stroke(); } b.restore();
      const l = spring(t, 18.52, 2.6, .55); if (l > .02) { b.save(); b.globalAlpha = a * clamp(l); b.translate(900, 262); b.scale(l, l); text(b, "15", 0, 0, { size: 150, w: 700, align: "center", color: C.sky, track: -.05 }); text(b, "min", 0, 56, { size: 50, align: "center", color: C.sky }); b.restore(); }
    }
    if (t > 20.9 && t < 22.62) story(b, 540, 560, 270, (t - 20.98) * 1900, { glow: 34, spread: .92 });
    back.end();

    // ---- phones
    if (t > 2.95 && t < 5.75) { const p = spring(t, 3.02, 1.5, .72), o = seg(t, 5.42, 5.72, "in"); await phone.show({ x: 540, y: lerp(3000, 1800, p) + o * 1300, s: 1.18, rx: lerp(-.9, -.16, p), ry: lerp(.5, .05, p), rz: lerp(.18, 0, p) }, still("trains"), { sheen: seg(t, 3.5, 4.5, "sine") }); }
    if (t > 10.3 && t < 13.1) { const p = spring(t, 10.36, 1.35, .74), k = seg(t, 11.5, 11.8), o = seg(t, 12.9, 13.1, "in"); await phone.show({ x: 540, y: lerp(2700, 1012, p) - k * 150, z: -k * 700 - o * 600, s: 1.2, rx: lerp(-.5, 0, p) + k * .22, ry: lerp(-2.3, 0, p) + Math.sin((t - 10.4) * 1.4) * .05, rz: lerp(-.25, 0, p), a: 1 - o }, still("chores"), { sheen: seg(t, 10.7, 11.6, "sine"), lum: 1 - k * .62 }); }
    if (t > 15 && t < 18) { // the tap lands 1.27 s into the clip
      const p = spring(t, 15.08, 1.4, .74), o = seg(t, 16.72, 17.0), q = seg(t, 17.85, 18, "in"), tap = 16.4; await phone.show({ x: 540, y: lerp(2900, 1032, p) - o * 200, z: -o * 900, s: 1.25, ry: lerp(1.6, 0, p) - o * .2, rx: o * .2, a: 1 - q }, clip("asking", t - tap + 1.27, 108), { sheen: seg(t, 15.4, 16.2, "sine"), lum: 1 - o * .6, tap: t > tap - .16 && t < tap + .4 ? [455, 1053, seg(t, tap, tap + .4, "out"), t < tap ? seg(t, tap - .16, tap, "out") : 1 - seg(t, tap, tap + .4)] : null }); }

    // ---- slips
    if (t > 7.0 && t < 8.6) { const p = kf(t, [[7.08, 0], [7.62, .8, "out"], [7.85, 1, "back"]]), o = seg(t, 8.25, 8.55, "in"), h = 441 * .76; ride.put({ x: 540 + o * 1100, y: 1120 + (p - 1) * h + h / 2 + 14, s: .76, rz: (1 - p) * -.03 + o * .5, cut: o > 0 ? -1 : 1097 }, { dialK: seg(t, 7.45, 8.0, "out"), tagK: spring(t, 7.8, 3, .5) }); }
    if (t > 11.5 && t < 13.2) stack.forEach((c, i) => { const a0 = 11.6 + i * .355, p = spring(t, a0, 2.0, .62), o = seg(t, 12.98, 13.16, "in"); if (p <= 0) return; const over_ = stack.length - 1 - i; const push = stack.slice(i + 1).reduce((n, _, j) => n + spring(t, 11.6 + (i + 1 + j) * .355, 2.2, .7), 0); c.put({ x: 540 + (i % 2 ? 1 : -1) * (1 - p) * 700, y: 1385 - push * 34 + (1 - p) * 900 + o * 900, z: -push * 90 + (1 - p) * 500, s: .84, rz: [-.05, .035, -.02, .03][i] + (1 - p) * (i % 2 ? .7 : -.7), rx: (1 - p) * .6, lum: 1 - push * .16 }, { dialK: seg(t, a0 + .15, a0 + .55, "out") }); });
    if (t > 13 && t < 15.15) { const n = t < 13.95 ? 0 : t < 14.4 ? 1 : 2, a0 = [13.02, 13.95, 14.4][n], p = spring(t, 13.06, 2.2, .65), k = n ? 1 + .07 * bump(t, a0, a0 + .06, a0 + .3) : 1, o = seg(t, 15.0, 15.15, "in"); ask[n].put({ x: 540, y: lerp(2100, 1395, p) + o * 800, s: .84 * k, rz: -.02 }, { tagK: n ? spring(t, a0, 3, .45) : 1 }); }
    if (t > 16.7 && t < 18.05) { const p = spring(t, 16.74, 2.3, .66), st = seg(t, 16.98, 17.06, "in"), o = seg(t, 17.88, 18.04, "in"); mine.put({ x: 540, y: lerp(2200, 1385, p) + 12 * shake + o * 900, z: 60, s: .8 * (1 - .035 * shake), rz: lerp(.3, -.025, p) + o * .4 }, { stampK: st }); }
    if (t > 18.9 && t < 21.1) { const p = spring(t, 18.96, 2.1, .66), o = seg(t, 20.9, 21.1, "in"); cafe.put({ x: 540, y: lerp(2150, 1370, p) + o * 900, s: .74, rz: .018 }, { dialK: seg(t, 19.15, 19.75, "io"), tagK: seg(t, 20.45, 20.6) }); }
    if (t > 20.95 && t < 22.7) { const a = win(t, 20.98, 22.62, .25, .2); run.forEach((c, i) => { const row = i % 2, n = Math.floor(i / 2), u = (t - 20.95) * 520 + (1 - seg(t, 20.95, 21.6, "out")) * -900; const span = 2760, x = ((((row ? -1 : 1) * u + n * 920 + (row ? 300 : 0)) % span) + span) % span - 460; c.put({ x, y: 1310 + row * 340, s: .74, z: row ? 60 : -80, a, rz: row ? -.02 : .02 }); }); }

    // ---- the city
    if (t > 22.5) {
      const cr = kf(t, [[22.9, 0], [25.4, .42, "in"], [26.3, .5], [26.6, 1, "out"]]); city.lights((c) => lights(c, delhi, t, { t0: 22.62, spread: .8, crowd: cr, blue: .6 })); const g = seg(t, 22.55, 23.1, "out"), o = seg(t, 28.2, 28.36);
      city.show({ x: 540, y: 760, z: -760, s: lerp(1.5, 1.12, seg(t, 22.5, 28.3, "sine")) * (1 + .1 * bump(t, 26.28, 26.4, 26.8)), rx: -.62, rz: lerp(-.25, .06, seg(t, 22.5, 30, "lin")), a: g * (1 - .62 * o) }, { reach: seg(t, 22.55, 23.7, "sine") * .8, from: [.5, .455] });
    }
    // ---- in front
    const f = front.begin();
    if (t > 5.4 && t < 7.3) { // two people, one path
      const d = seg(t, 5.55, 6.35, "io"), a = 1 - seg(t, 7.05, 7.25), e1 = glowLine(f, left, { color: C.peach, w: 14, to: d, glow: 40, alpha: a }), e2 = glowLine(f, right, { color: C.sky, w: 14, to: d, glow: 40, alpha: a }); if (e1 && d < .985) { person(f, e1[0], e1[1], 50, "Y", { fill: C.peach, color: C.onPeach, alpha: a }); person(f, e2[0], e2[1], 50, "K", { fill: C.sky, color: C.ink, alpha: a }); }
      const m = bump(t, 6.2, 6.38, 6.9); if (m > 0) dot(f, 540, 1100, 30 * m, "#FFFFFF", { halo: 260 * m });
    }
    if (t > 13.4 && t < 15.05) [[165, 500, 13.55, 13.95], [915, 430, 13.95, 14.4]].forEach(([x, y, a0, a1], i) => { const q = curve([[x, y + 60], [x + (i ? 40 : -40), 900], [i ? 860 : 220, 1180]]), d = seg(t, a0, a1, "io"), o = seg(t, a1, a1 + .25); const e = glowLine(f, q, { color: C.sky, w: 6, from: Math.max(0, d - .45), to: d, glow: 26, alpha: 1 - o }); if (e) dot(f, e[0], e[1], 13, "#fff", { halo: 60, alpha: 1 - o }); });
    front.end();

    // ---- on the glass
    comment(t, 26.72, 27.55, S.icon, { accent: C.sky, y: 1330, end: 28.32 }); icon(t, 27.74, S.icon, { y: 1545, end: 28.32 }); end(t, 28.26, "Comment for the Android test copy"); credit(t, 22.7, 30.5);
    caps.draw(t); fx.light(300 + Math.sin(t * .8) * 240, 220);
    for (const h of HITS) fx.flash(540, h === 17 ? 1400 : 640, .17 * bump(t, h - .03, h + .02, h + .30), .6, "#DCEBF6"); fx.flash(540, 700, .4 * bump(t, 28.18, 28.28, 28.7), 1);
    fx.fade(Math.min(1, 1 - seg(t, 29.8, 30, "in") * .0)); render();
  }
  return { frame, cues: { whips: WHIPS, hits: HITS, pops: [.98, 1.9, 13.45, 13.8, 14.2, 14.45, 18.52, 22.7, 23.1, 23.5, 23.9, 24.2, 24.5, 24.8, 25.05, 25.3], feeds: [7.08, 11.6, 11.955, 12.31, 12.665, 13.06, 16.74, 18.96], taps: [16.4, 27.55], stamp: 17.0, fit: [9.55, 20.45, 21.9], ding: [27.74], type: [26.95, 27.45], end: 28.26 } };
}
