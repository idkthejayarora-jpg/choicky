// Reel two: the whole app. Evening light, as in the app: near-black, cream, and peach for what you can do.
import { fx, look, on, render, caption, card, Captions, Card, clip, still, W, H } from "./engine.js";
import { set, lights, comment, icon, end, credit, C, SERIF, clamp, lerp, seg, spring, kf, win, bump, bigText, text, glowLine, dot, person, mark, measure, rgba, rr, rng, mapXY, MAP } from "./common.js";

/** A chip from the app's hobby picker, at 2 px to the dp's 1.73. */
const chip = (c, s, x, y, k, onn, size = 46) => { if (k <= .01) return; c.save(); c.translate(x, y); c.scale(k, k); const w = measure(c, s, size, 600) + size * 1.5, h = size * 2; c.shadowColor = "rgba(0,0,0,.5)"; c.shadowBlur = 34; c.shadowOffsetY = 12; c.fillStyle = onn ? C.peach : C.surface; rr(c, -w / 2, -h / 2, w, h, size * .5); c.fill(); c.shadowColor = "transparent"; text(c, s, 0, 2, { size, align: "center", base: "middle", color: onn ? C.onPeach : C.label }); c.restore(); };
/** A row of the Plans tab as a card of its own: the day, the plan, why it might suit you, and how many are going. */
const PW = 1000, PH = 250;
const planRow = (c, [day, date, name, where, why, n]) => { c.fillStyle = C.surface; rr(c, 0, 0, PW, PH, 44); c.fill(); c.strokeStyle = "rgba(245,242,237,.09)"; c.lineWidth = 2; c.stroke(); text(c, day, 96, 96, { size: 36, w: 500, align: "center", alpha: .7 }); text(c, date, 96, 160, { size: 62, w: 700, align: "center" }); text(c, name, 196, 90, { size: 48 }); text(c, where, 196, 146, { size: 38, w: 400, alpha: .72 }); text(c, why, 196, 200, { size: 38, w: 500, color: C.peach }); text(c, n, PW - 50, 146, { size: 40, w: 500, align: "right", alpha: .65 }); };

export default async function () {
  const S = await set(), { street, city, back, him, front, phone, phone2, delhi } = S, segs = S.cues.app;
  const caps = new Captions(caption(segs, [
    "All the *cool *kids / or the *popular / group of the school / ~ *nowhere / to be seen",
    "My people / jo thode *nerdish the",
    "jinke *ek-do ~ hi / dost the",
    "they are / *killing *it",
    "I have built / this platform / called *Choicky / jisme tum / kisi ke saath bhi / *socialize / kar sakte ho",
    "Your profile / is *boosted / the more you / *show *up",
    "Not like any other / socializing app / jahan pe",
    "they make you / *stuck in a / *pay *loop",
    "Let's get off / ~ social media",
    "and use / *real *world / activities / to *bond / over time",
    "*Comment / and I'll send you / the *test *copy",
  ]).concat([card("Pick what you *love", 11.95, 13.2), card("Find a *small *plan", 13.3, 14.2), card("*You're *in", 14.42, 15.42)]).sort((a, b) => a.in - b.in), { accent: C.peach });
  const plans = [["Sat", "26", "Blankets at Sunder Nursery", "3:30 pm · Nizamuddin", "Close to you", "4/8"], ["Sun", "27", "Filter coffee crawl", "9:00 am · Khan Market", "One more makes it a group", "2/6"], ["Sun", "27", "Sunday chess", "10:00 am · Lodhi Colony", "People you've met are going", "3/6"], ["Thu", "31", "Open mic in Hauz Khas", "8:00 pm · Hauz Khas", "You're both into poetry", "8/12"]].map((d, i) => { const c = new Card(PW, PH, 40 + i * 2, { radius: 44 }); c.d = d; return c; });

  const CAM = [
    [0, on(540, 640, 1.34, .045)], [.45, on(540, 560, 1.02), "expo"], [.5, on(540, 560, 1.02), "lin"], [.68, on(540, 520, 1.2, -.012), "expo"], [1.35, on(540, 520, 1.23, -.012), "lin"], [1.52, on(540, 560, 1.0, .01), "expo"], [2.8, on(540, 560, 1.05, .01), "lin"], [3.0, on(540, 540, .93), "expo"], [3.75, on(540, 540, .97), "lin"],
    [4.05, on(540, 600, 1.16), "expo"], [4.78, on(540, 600, 1.12), "lin"], [4.98, on(540, 560, 1.0, 0, 0, .05), "expo"], [5.4, on(540, 560, 1.03, 0, 0, .03), "lin"], [5.8, on(540, 560, 1.14, .012, 0, -.04), "io"], [6.6, on(540, 560, 1.17, .012, 0, -.06), "lin"], [6.98, on(540, 560, 1.0), "io"], [7.16, on(540, 540, 1.42, -.022), "expo"], [7.7, on(540, 540, 1.46, -.022), "lin"],
    [8.05, on(540, 620, 1.0, 0, .02, 0), "expo"], [9.0, on(540, 620, 1.05, 0, .02, .03), "lin"], [9.28, on(540, 440, 1.1), "expo"], [9.75, on(540, 440, 1.07), "lin"], [10.6, on(540, 700, 1.0, 0, 0, -.05), "sine"], [10.95, on(540, 620, 1.1, 0, 0, 0), "expo"], [11.75, on(540, 620, 1.13), "lin"],
    [12.15, on(540, 760, .97, 0, 0, .10), "io"], [12.6, on(540, 640, 1.2, 0, 0, .03), "expo"], [13.2, on(540, 600, 1.27, 0, 0, 0), "lin"], [13.45, on(540, 900, .98, 0, .02, -.06), "expo"], [13.8, on(540, 640, 1.12), "io"], [14.1, [540, 1400, 1.22, 0, 0, 0], "expo"], [14.36, [540, 1468, 1.36, 0, 0, 0], "expo"], [14.5, [540, 1460, 1.32, 0, 0, 0], "lin"], [14.85, on(540, 700, 1.05), "expo"], [15.84, on(540, 700, 1.13), "lin"],
    [16.02, on(540, 600, 1.0), "expo"], [16.34, on(540, 600, 1.02), "lin"], [16.52, on(540, 540, 1.12, .012), "expo"], [17.15, on(540, 640, 1.06), "io"], [17.8, on(540, 900, 1.12), "sine"],
    [18.1, on(540, 560, 1.12, -.01), "expo"], [19.5, on(540, 560, 1.02, .01), "lin"], [20.2, on(540, 600, .95, .03), "io"], [21.08, on(540, 600, 1.0, -.03), "sine"], [21.26, on(540, 560, 1.26, -.05), "expo"], [21.74, on(540, 560, 1.18, .02), "io"], [21.95, on(540, 560, 1.34, .05), "expo"], [22.24, on(540, 560, 1.38, .06), "lin"],
    [22.5, on(540, 700, 1.0), "expo"], [23.15, on(540, 700, 1.04), "lin"], [23.35, on(540, 1250, 1.1, -.01), "expo"], [23.72, on(540, 1000, 1.04), "io"], [24.2, on(540, 700, 1.0), "expo"], [25.1, on(540, 800, 1.05, 0, 0, .04), "lin"], [25.35, on(540, 540, 1.13), "expo"], [26.0, on(540, 540, 1.17), "lin"],
    [26.3, on(540, 620, 1.0), "expo"], [27.75, on(540, 760, 1.05), "lin"], [30, on(540, 960, 1.0), "lin"],
  ];
  const WHIPS = [3.86, 7.88, 11.88, 13.26, 15.92, 17.92, 22.34, 23.74, 26.12, 27.86], HITS = [.58, 7.1, 9.3, 14.42, 16.42, 21.96, 25.3];
  const CROWD_ = [[168, 400, 80, "R", 0], [322, 240, 92, "V", 1], [762, 232, 96, "S", 2], [918, 410, 84, "A", 3], [142, 640, 64, "T", 4], [944, 660, 68, "N", 5]];
  const CHIPS = [["Chess", 190, 385, 1, 0], ["Coding", 885, 330, 0, .09], ["Speedcubing", 330, 205, 0, .2], ["Board games", 770, 190, 1, .3], ["Puzzles", 160, 590, 1, .42], ["Books", 930, 560, 0, .5]];
  const loop = (a, r = 290) => { const s = Math.sin(a), k = 1 / (1 + s * s); return [540 + 1.62 * r * Math.cos(a) * k, 545 + 1.95 * r * s * Math.cos(a) * k]; }; // a loop you don't get out of
  const LOOP = Array.from({ length: 181 }, (_, i) => loop((i / 180) * Math.PI * 2)), rr2 = rng(9);

  async function frame(t) {
    fx.reset(t); plans.forEach((c) => c.hide()); phone.hide(); phone2.hide(); him.hide(); city.hide();
    let shake = 0; for (const h of HITS) shake = Math.max(shake, t >= h ? Math.exp(-(t - h) * 11) : 0);
    look(t, kf(t, CAM), shake); let zb = 0; for (const w of WHIPS) zb = Math.max(zb, bump(t, w - .13, w, w + .16)); fx.zoomBlur(zb * .30 + shake * .05, 540, 800); fx.split(shake * .8 + zb * .4);

    // ---- light: the street is on until the app comes in; then the city is what's lit
    const lum = kf(t, [[0, .62], [2.9, .56], [3.4, .3, "out"], [3.9, .32], [7.0, .3], [7.12, .62, "out"], [7.8, .5], [7.98, .05, "out"], [15.8, .05], [15.96, .3], [17.8, .26], [18.0, .34], [21.9, .24], [22.3, .12], [22.5, .2], [23.7, .1], [24, .05], [30, .05]]);
    const piece = segs.find((s, i) => t >= (i ? s.t - .06 : 0) && t < (segs[i + 1] && segs[i + 1].t - s.t - (s.b - s.a) < .4 ? segs[i + 1].t - .06 : s.t + s.b - s.a + .1)) || (t < .1 ? segs[0] : null);
    const evil = seg(t, 18.1, 19.0) * (1 - seg(t, 22.2, 22.45));
    await street.use(t < 7.88 ? "a" : "c"); street.u.lum.value = lum; street.u.lod.value = 4.2; street.u.tint.value.setRGB(1.10, .97, .86); street.u.sat.value = .5; street.u.floor_.value.setRGB(.27 + .10 * evil, .19 - .10 * evil, .13 - .08 * evil);
    him.u.tint.value.setRGB(1.03, .99, .95); him.u.rim.value.setRGB(.86, .62, .42);
    if (piece && t < 27.9 && !(t > 15.4 && t < 15.86)) { // his voice comes in over the screen before he does
     
      const P = kf(t, [[0, [540, 212, 1.5]], [7.84, [540, 212, 1.5]], [7.9, [540, 385, 1.2]], [11.9, [540, 385, 1.2]], [15.5, [540, 215, 1.54]], [17.9, [540, 215, 1.54]], [18, [540, 235, 1.38]], [30, [540, 235, 1.38]]]);
      await him.show(piece.clip, clamp(piece.a + t - piece.t, piece.a - .06, piece.b + .1), { x: P[0], y: P[1], s: P[2], exp: .86, fade: [.84, 1], top: t > 15.4 && t < 17.9 });
    }

    // ---- behind him
    const b = back.begin();
    if (t < 4.2) { // the popular group; then they're nowhere to be seen
      const g = 2.87; CROWD_.forEach(([x, y, r, ch, i]) => { const k = spring(t, .30 + i * .07, 2.4, .5), o = clamp((t - g - i * .03) / .28), h = Math.sin(t * 2.1 + i) * 9; person(b, x, y + h, r, ch, { k: k * (1 + o * .5), fill: C.peach, color: C.onPeach, alpha: 1 - o });
        if (o > 0) { b.save(); b.globalAlpha = .5 * seg(t, g + i * .05, g + .3 + i * .05) * (1 - seg(t, 3.75, 4.0)); b.strokeStyle = C.label; b.lineWidth = 5; b.setLineDash([12, 16]); b.beginPath(); b.arc(x, y + h, r, 0, 7); b.stroke(); b.restore(); } });
      const w = CROWD_; b.save(); b.globalAlpha = .55 * seg(t, .8, 1.3) * (1 - seg(t, g, g + .2)); b.strokeStyle = C.peach; b.lineWidth = 5; for (const [p, q] of [[0, 1], [1, 2], [2, 3], [0, 4], [3, 5]]) { b.beginPath(); b.moveTo(w[p][0], w[p][1]); b.lineTo(w[q][0], w[q][1]); b.stroke(); } b.restore();
    }
    if (t > 4.5 && t < 7.2) { const o = 1 - seg(t, 6.86, 7.06, "in"); CHIPS.forEach(([s, x, y, f, d], i) => chip(b, s, 540 + (x - 540) * lerp(.4, 1, spring(t, 4.72 + d, 2, .6)), y + Math.sin(t * 1.9 + i * 1.4) * 9, spring(t, 4.72 + d, 2.4, .55) * o, f && t > 5.0 + d)); }
    if (t > 7.0 && t < 8.0) { const g = seg(t, 7.05, 7.35, "out"), a = 1 - seg(t, 7.8, 7.95); b.save(); b.globalAlpha = a * .9; b.translate(540, 560); for (let i = 0; i < 36; i++) { const q = i / 36 * 6.283, r0 = 400 + 120 * g, l = (i % 3 ? 90 : 200) * g; b.strokeStyle = i % 2 ? C.peach : C.hot; b.lineWidth = i % 3 ? 7 : 13; b.lineCap = "round"; b.beginPath(); b.moveTo(Math.cos(q) * r0, Math.sin(q) * r0); b.lineTo(Math.cos(q) * (r0 + l), Math.sin(q) * (r0 + l)); b.stroke(); } b.restore(); }
    if (t > 9.1 && t < 12) { // the name, as it's said
      const a = 1 - seg(t, 11.75, 11.95), n = spring(t, 9.2, 2.2, .6); if (n > .01) { b.save(); b.globalAlpha = a * clamp(n * 2); b.shadowColor = "#F2C99C"; b.shadowBlur = 70 * bump(t, 9.2, 9.5, 11.2) + 12; text(b, "Choicky", 540, 385 + (1 - n) * 220, { size: 330, w: 400, f: SERIF, align: "center", track: -.02, color: C.hot }); b.restore(); }
      [["M", 150, 590, 66, 10.05], ["K", 932, 570, 72, 10.2], ["R", 128, 800, 58, 10.35], ["Z", 955, 790, 60, 10.5]].forEach(([ch, x, y, r, a0], i) => { const k = spring(t, a0, 2.4, .5); if (k < .02) return; const q = seg(t, a0 + .25, a0 + .75); glowLine(b, [[x, y], [540, 700]], { color: C.peach, w: 5, to: q, glow: 24, alpha: a * .8 }); person(b, x, y + Math.sin(t * 2 + i) * 8, r, ch, { k, ring: C.peach, alpha: a }); });
    }
    if (t > 15.86 && t < 18) { // turning up lifts you
      const a = win(t, 15.9, 17.92, .2, .12), up = [16.42, 17.36, 17.58].reduce((n, x) => n + spring(t, x, 2, .6) / 3, 0), x = 128, y0 = 800, y1 = 300; b.save(); b.globalAlpha = a; b.lineCap = "round"; b.strokeStyle = "rgba(245,242,237,.16)"; b.lineWidth = 26; b.beginPath(); b.moveTo(x, y0); b.lineTo(x, y1); b.stroke(); const y = lerp(y0, y1, clamp(.06 + up * .94, 0, 1.03)); b.strokeStyle = C.peach; b.shadowColor = C.peach; b.shadowBlur = 40; b.beginPath(); b.moveTo(x, y0); b.lineTo(x, y); b.stroke(); b.shadowBlur = 0; b.restore(); person(b, x, y, 60, "Y", { fill: C.peach, color: C.onPeach, alpha: a });
      [["K", .28], ["N", .58], ["Z", .84]].forEach(([ch, u], i) => { const py = lerp(y0, y1, u), pass = clamp((up - u) * 8); person(b, 958, py + pass * 90, 54, ch, { k: spring(t, 15.98 + i * .06, 2.4, .6) * (1 - pass * .12), alpha: a * (1 - pass * .45), ring: null }); });
      const yy = lerp(y0, y1, clamp(.06 + up * .94, 0, 1.03)); person(b, 958, yy, 68, "Y", { k: spring(t, 15.94, 2.4, .6), fill: C.peach, color: C.onPeach, ring: C.hot, alpha: a });
    }
    if (t > 17.9 && t < 22.7) { // the loop you pay to stay in
      const d = seg(t, 18.0, 19.0, "io"), brk = seg(t, 22.22, 22.6, "in"), a = 1 - brk; b.save(); if (brk > 0) { b.translate(540, 545); b.scale(1 + brk * .9, 1 + brk * .9); b.rotate(brk * .4); b.translate(-540, -545); }
      const n = Math.floor(LOOP.length * d); if (n > 1) { b.globalAlpha = a; b.lineCap = b.lineJoin = "round"; b.strokeStyle = C.surface3; b.lineWidth = 70; b.beginPath(); LOOP.slice(0, n).forEach((p, i) => (i ? b.lineTo(...p) : b.moveTo(...p))); b.stroke(); b.strokeStyle = "#0F0F0E"; b.lineWidth = 56; b.stroke(); b.strokeStyle = "rgba(255,106,94,.85)"; b.lineWidth = 6; b.setLineDash([26, 30]); b.lineDashOffset = -t * (160 + 420 * seg(t, 20.4, 22)); b.shadowColor = C.red; b.shadowBlur = 24; b.stroke(); b.setLineDash([]); b.shadowBlur = 0; }
      const sp = .55 * (t - 18) + 1.6 * Math.pow(Math.max(0, t - 20), 1.7); for (let i = 0; i < 7; i++) { const k = spring(t, 18.7 + i * .12, 2.4, .55) * a, p = loop(sp + (i / 7) * 6.283); if (k > .02) { b.save(); b.translate(...p); b.scale(k, k); b.shadowColor = "rgba(0,0,0,.6)"; b.shadowBlur = 22; b.fillStyle = "#E8A867"; b.beginPath(); b.arc(0, 0, 47, 0, 7); b.fill(); b.shadowBlur = 0; b.strokeStyle = "#8A5A25"; b.lineWidth = 5; b.beginPath(); b.arc(0, 0, 37, 0, 7); b.stroke(); text(b, "₹", 0, 3, { size: 50, w: 700, color: "#5B3710", align: "center", base: "middle" }); b.restore(); } } b.restore();
    }
    if (t > 24.95 && t < 26.3) { const u = seg(t, 25.0, 25.5, "io"), a = 1 - seg(t, 26.05, 26.2); b.save(); b.globalAlpha = a; mark(b, 540, 520, 12.6, seg(t, 24.98, 25.32, "sine"), seg(t, 25.24, 25.62, "back"), { glow: .9 }); b.restore(); void u; }
    back.end();

    // ---- the city, spreading from where he's standing
    if (t > 7.9 && t < 16.2) { const g = seg(t, 7.95, 8.3, "out"), o = seg(t, 15.8, 15.95), far = seg(t, 11.8, 12.2); city.lights((c) => lights(c, delhi, t, { t0: 8.1, spread: 1.0, crowd: kf(t, [[10.8, 0], [11.6, .7, "out"]]), blue: .25 })); city.show({ x: 540, y: 800, z: -760, s: lerp(1.75, 1.25, seg(t, 7.9, 12, "sine")), rx: -.62, rz: lerp(-.3, .12, seg(t, 7.9, 15.5, "lin")), a: g * (1 - o) * (1 - far * .55) }, { reach: seg(t, 8.0, 9.5, "sine") * .8, from: [.5, .455] }); }
    if (t > 23.6) { const g = seg(t, 23.7, 24.1), o = seg(t, 27.8, 27.95); city.lights((c) => lights(c, delhi, t, { t0: 23.75, spread: .7, crowd: kf(t, [[24.6, 0], [26, .8, "out"], [27, 1]]), blue: .3 })); city.show({ x: 540, y: 780, z: -760, s: lerp(1.45, 1.12, seg(t, 23.6, 28, "sine")), rx: -.62, rz: lerp(.2, -.12, seg(t, 23.6, 30, "lin")), a: g * (1 - .62 * o) }, { reach: seg(t, 23.7, 24.6, "sine") * .8, from: [.5, .455] }); }

    // ---- the app itself
    if (t > 11.85 && t < 13.5) { const p = spring(t, 11.9, 1.4, .74), o = seg(t, 13.24, 13.48, "in"); await phone.show({ x: 540 - o * 1300, y: lerp(2700, 1040, p), s: 1.24, rx: lerp(-.5, 0, p), ry: lerp(-2.2, 0, p) - o * .9, rz: lerp(-.2, 0, p) }, clip("hobbies", .55 + (t - 12.05) * 1.9, 126), { sheen: seg(t, 12.2, 13.0, "sine") }); }
    if (t > 13.2 && t < 16) { // Join is pressed 2.05 s into the clip
      const p = spring(t, 13.28, 1.7, .76), o = seg(t, 15.8, 15.96, "in"), tm = kf(t, [[13.3, .9], [13.75, 1.28, "lin"], [14.2, 1.9, "lin"], [14.42, 2.2, "lin"], [14.6, 2.56, "lin"], [16, 3.5, "lin"]]); const tap = 14.38;
      await phone2.show({ x: lerp(1900, 540, p), y: 1010 + o * 1300, s: 1.16, ry: lerp(.9, 0, p) }, clip("plans", tm, 147), { sheen: seg(t, 14.5, 15.2, "sine"), tap: t > tap - .14 && t < tap + .4 ? [340, 1378, seg(t, tap, tap + .4, "out"), t < tap ? seg(t, tap - .14, tap, "out") : 1 - seg(t, tap, tap + .4)] : null });
    }
    if (t > 16.8 && t < 18.05) { const p = spring(t, 16.86, 1.7, .74), o = seg(t, 17.88, 18.04, "in"); await phone.show({ x: 540, y: lerp(2700, 690, p) + o * 1300, s: 1.18, rx: lerp(-.8, -.10, p), rz: lerp(.15, 0, p) }, clip("came", .15 + (t - 17.0) * 2.2, 78), { sheen: seg(t, 17.1, 17.8, "sine") }); }
    if (t > 22.7 && t < 24.2) { const p = spring(t, 22.86, 1.9, .78), o = seg(t, 23.6, 24.05, "in"); await phone.show({ x: 540 + o * 300, y: lerp(3000, 1105, p) + o * 1900, z: 0, s: 1.24, rx: lerp(-.8, 0, p) - o * .6, rz: lerp(.12, 0, p) + o * .7 }, still("nudge"), { sheen: seg(t, 23.0, 23.7, "sine"), sa: 0 }); }
    if (t > 24.0 && t < 26.3) plans.forEach((c, i) => { const a0 = 24.12 + i * .2, p = spring(t, a0, 1.9, .64), o = seg(t, 26.02 + i * .02, 26.2 + i * .02, "in"); if (p <= 0) return; const push = plans.slice(i + 1).reduce((n, _, j) => n + spring(t, 24.12 + (i + 1 + j) * .2, 2.2, .72), 0); c.show({ x: 540 + (i % 2 ? 1 : -1) * (1 - p) * 800, y: 1500 - push * 62 + (1 - p) * 700 + o * 800, z: -push * 130 + 40, s: .88, rz: (1 - p) * (i % 2 ? .6 : -.6), a: 1, lum: 1 - push * .15 }, "x", (x) => planRow(x, c.d)); });

    // ---- in front
    const f = front.begin();
    if (t > 5.6 && t < 7.1) { const o = 1 - seg(t, 6.86, 7.04, "in"); [["K", 5.78, 330], ["M", 5.98, 750]].forEach(([ch, a0, x], i) => { const k = spring(t, a0, 2.4, .5) * o; if (k > .02) { const q = seg(t, a0 + .15, a0 + .5); glowLine(f, [[540, 1130], [x, 1330]], { color: C.peach, w: 7, to: q, glow: 26, alpha: o }); person(f, x, 1330 + Math.sin(t * 3 + i * 2) * 7, 92, ch, { k, ring: C.peach }); } }); }
    if (t > 14.4 && t < 15.6) { const r = rng(21), u = t - 14.42; for (let i = 0; i < 46; i++) { const q = r() * 6.283, v = 500 + r() * 1100, s = 7 + r() * 13, k = E_(u, .9 + r() * .3); if (k >= 1 || u < 0) continue; dot(f, 540 + Math.cos(q) * v * (1 - Math.pow(1 - k, 2.4)), 1330 + Math.sin(q) * v * .8 * (1 - Math.pow(1 - k, 2.4)) + 500 * k * k, s * (1 - k), i % 3 ? C.peach : C.hot, { halo: 26 * (1 - k) }); } }
    front.end();

    // ---- on the glass
    if (t > 18.6 && t < 22.5) { const p = spring(t, 18.95, 2.2, .6), o = seg(t, 22.22, 22.42, "in"), press = [20.05, 20.75, 21.3, 21.6, 21.85, 22.02].reduce((m, x) => Math.max(m, bump(t, x - .05, x, x + .16)), 0), a = clamp(p * 2) * (1 - o), c = fx.c, y = 1390 + (1 - p) * 200; if (a > 0) { const left = kf(t, [[19.6, .12], [20.05, .12], [20.12, .9, "out"], [20.7, .2, "lin"], [20.8, .9, "out"], [21.25, .3, "lin"], [21.34, .9, "out"], [21.6, .5, "lin"], [21.66, .92, "out"], [22.3, .05, "lin"]]); fx.pane(540, y, 760, 236, { r: 54, dark: .72, frost: 18, a }); c.save(); c.globalAlpha = a; text(c, "Someone else's app", 220, y - 60, { size: 34, w: 500, alpha: .6 }); c.fillStyle = "rgba(245,242,237,.14)"; rr(c, 220, y - 32, 390, 22, 11); c.fill(); c.fillStyle = left > .3 ? "#E8A867" : C.red; rr(c, 220, y - 32, Math.max(22, 390 * left), 22, 11); c.fill(); text(c, left > .3 ? "You're visible" : "Nobody sees you", 220, y + 58, { size: 48, w: 600, color: left > .3 ? C.label : C.red }); const k = 1 - press * .12; c.translate(760, y); c.scale(k, k); c.fillStyle = C.red; rr(c, -108, -52, 216, 104, 30); c.fill(); text(c, "Pay ₹", 0, 3, { size: 46, w: 700, color: "#2A0B08", align: "center", base: "middle" }); c.restore(); } }
    comment(t, 26.27, 27.1, S.icon, { accent: C.peach, y: 1330, end: 27.92 }); icon(t, 27.29, S.icon, { y: 1545, end: 27.92 }); end(t, 27.86, "Comment for the Android test copy"); credit(t, 8.1, 11.9); credit(t, 26.2, 30.5);
    caps.draw(t); fx.light(300 + Math.sin(t * .8) * 240, 220);
    for (const h of HITS) fx.flash(540, h === 14.42 ? 1500 : 640, .17 * bump(t, h - .03, h + .02, h + .30), .6); if (evil > 0) fx.flash(540, 560, .05 * evil, .3, "#FF6A5E"); fx.flash(540, 700, .4 * bump(t, 27.78, 27.88, 28.3), 1);
    render();
  }
  const E_ = (u, d) => clamp(u / d);
  return { frame, cues: { whips: WHIPS, hits: HITS, pops: [.30, .37, .44, .51, .58, .65, 4.72, 4.81, 4.92, 5.02, 5.14, 5.22, 5.78, 5.98, 10.05, 10.2, 10.35, 10.5, 18.95], feeds: [11.9, 13.28, 16.86, 22.8, 24.12, 24.32, 24.52, 24.72], taps: [12.42, 12.9, 13.72, 14.38, 27.1], coins: [20.05, 20.75, 21.3, 21.6, 21.85, 22.02], rise: [16.42, 17.36, 17.58], vanish: 2.87, brk: 22.22, fit: [25.45], ding: [27.29], type: [26.5, 27.0], end: 27.86 } };
}
