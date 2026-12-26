// What both reels share: the set, the comment bar, the end.
import { Street, Presenter, Phone, Card, City, Sheet, W, H, fx, load, project } from "./engine.js";
import { C, SERIF, clamp, lerp, seg, spring, kf, win, bump, rng, rgba, rr, text, measure, dot, person, mark, slip, slipH, SLIP_W, cityBase, mapXY, MAP } from "./draw.js";

export async function set() {
  const [track, cues, icon] = await Promise.all([fetch("/_a/track.json").then((r) => r.json()), fetch("cues.json").then((r) => r.json()), load("/brand/png/choicky-icon-512.png")]); icon._keep = 1;
  const base = document.createElement("canvas"); base.width = base.height = MAP.size; const delhi = window.CITY.delhi_ncr; cityBase(base.getContext("2d"), delhi);
  return { cues, icon, delhi, street: new Street(), city: new City(MAP.size, base), back: new Sheet({ pad: 160, z: -260, order: 10 }), him: new Presenter(track), front: new Sheet({ pad: 100, z: 120, order: 60 }), phone: new Phone(30), phone2: new Phone(24) };
}
export const slipCard = (d, order) => { const c = new Card(SLIP_W, slipH(d), order, { radius: 30 }); c.d = d; c.put = (p, k = {}) => c.show(p, JSON.stringify(k), (x) => slip(x, d, k)); return c; };

/** The city's lights: [x, y, on] per area, on 0..1, blue for chores and peach for plans. */
const R = rng(77), CROWD = Array.from({ length: 260 }, () => { const a = R() * 6.283, d = Math.pow(R(), .62) * 108; return [8.8 + Math.cos(a) * d * 1.02, 8 + Math.sin(a) * d * 1.2, R(), R()]; });
export function lights(c, delhi, t, { t0, spread = 1.1, areas = 1, crowd = 0, blue = .5, from = [8.8, -18], names = [] }) {
  delhi.areas.forEach((a, i) => { const d = Math.hypot(a.x - from[0], a.y - from[1]) / 120, p = spring(t, t0 + d * spread, 2.2, .5); if (p <= .01) return; const [x, y] = mapXY(a.x, a.y), col = ((i * 37) % 100) / 100 < blue ? C.sky : C.peach, big = i % 3 === 0; dot(c, x, y, (big ? 13 : 9) * p * areas, col, { halo: (big ? 120 : 70) * p }); if (names.includes(a.id)) { text(c, a.name, x + 24, y + 9, { size: 27, w: 500, alpha: clamp(p) * .92 }); } });
  CROWD.forEach(([x0, y0, r, h]) => { if (r > crowd) return; const [x, y] = mapXY(x0, y0), k = clamp((crowd - r) * 12); dot(c, x, y, 7.5 * k, h < blue ? C.sky : C.peach, { halo: 44 * k, alpha: .95 }); });
}
/** Instagram's own gesture, in glass: a comment typed and sent. */
export function comment(t, t0, sent, icon, { y = 1330, accent = C.peach, words = "Count me in", end = 99 } = {}) {
  const p = spring(t, t0, 2.2, .66), o = seg(t, end - .25, end, "in"), a = clamp(p * 2) * (1 - o); if (a <= 0) return; const c = fx.c, w = lerp(240, 860, p), cy = y + (1 - p) * 170 + o * 120, h = 132;
  fx.pane(W / 2, cy, w, h, { dark: .7, frost: 18, a }); c.save(); c.globalAlpha = a; rr(c, W / 2 - w / 2, cy - h / 2, w, h, h / 2); c.clip(); const x0 = W / 2 - w / 2;
  person(c, x0 + 66, cy, 40, "Y", { fill: "#3B3835" }); const n = Math.floor(clamp((t - t0 - .25) / Math.max(.2, sent - t0 - .4)) * words.length + .001), s = words.slice(0, n);
  if (n) text(c, s, x0 + 130, cy + 2, { size: 46, w: 500, base: "middle" }); else text(c, "Add a comment", x0 + 130, cy + 2, { size: 46, w: 400, base: "middle", alpha: .5 });
  if (t < sent && (t * 2.4) % 1 < .6) { c.fillStyle = accent; c.fillRect(x0 + 134 + (n ? measure(c, s, 46, 500) : 0), cy - 27, 4, 54); }
  const k = spring(t, sent, 3, .45), bx = x0 + w - 66; dot(c, bx, cy, 44 * (1 + .18 * Math.sin(Math.PI * clamp((t - sent) / .25))), n ? accent : C.surface3); c.save(); c.translate(bx, cy - k * 0); c.strokeStyle = n ? C.onPeach : "#8b857c"; c.lineWidth = 7; c.lineCap = c.lineJoin = "round"; c.beginPath(); c.moveTo(0, 18); c.lineTo(0, -18); c.moveTo(-15, -3); c.lineTo(0, -18); c.lineTo(15, -3); c.stroke(); c.restore(); c.restore();
}
/** The test copy arrives: the app's icon, dropped in with a ring. */
export function icon(t, t0, img, { x = W / 2, y = 1560, s = 230, end = 99 } = {}) {
  const p = spring(t, t0, 2.4, .5), a = clamp(p * 2) * (1 - seg(t, end - .2, end, "in")); if (a <= 0) return; const c = fx.c, r = seg(t, t0 + .05, t0 + .7, "out"); c.save(); c.globalAlpha = a * (1 - r); c.strokeStyle = C.peach; c.lineWidth = 6; rr(c, x - s * (.5 + r * .4), y - s * (.5 + r * .4), s * (1 + r * .8), s * (1 + r * .8), s * (.24 + r * .2)); c.stroke();
  c.globalAlpha = a; c.translate(x, y); c.rotate((1 - p) * .5); c.scale(p, p); c.shadowColor = "rgba(0,0,0,.6)"; c.shadowBlur = 50; c.shadowOffsetY = 20; rr(c, -s / 2, -s / 2, s, s, s * .235); c.fillStyle = "#171615"; c.fill(); c.shadowColor = "transparent"; c.clip(); c.drawImage(img, -s / 2, -s / 2, s, s); c.restore();
}
/** The end: the lit ring draws itself and casts the second, then the name. */
export function end(t, t0, line, tag = "People to do things with.") {
  if (t < t0) return; const c = fx.c, u = t - t0, draw = seg(u, .05, .55, "sine"), cast = seg(u, .45, .85, "out"); mark(c, W / 2, 640, 7.2 * (1 + .03 * u), draw, cast, { glow: seg(u, .2, .8) });
  const n = seg(u, .45, .85, "out"); if (n > 0) text(c, "Choicky", W / 2, 1065 + (1 - n) * 60, { size: 210, w: 400, f: SERIF, align: "center", track: -.02, alpha: n });
  const g = seg(u, .62, 1, "out"); if (g > 0) text(c, tag, W / 2, 1160 + (1 - g) * 30, { size: 50, w: 500, align: "center", alpha: g * .8 });
  const l = spring(u, .8, 2.2, .7); if (l > 0) { const s = 44, w = measure(c, line, s, 600) + 100; fx.pane(W / 2, 1290, lerp(110, w, l), 108, { dark: .35, frost: 10, a: clamp(l * 2) }); text(c, line, W / 2, 1292, { size: s, align: "center", base: "middle", alpha: seg(u, .92, 1.15), color: C.glow }); }
}
export const credit = (t, a, b) => { const k = win(t, a, b, .3, .3); if (k > 0) text(fx.c, "Map © OpenStreetMap contributors", 48, 1535, { size: 22, w: 400, alpha: .55 * k, track: 0 }); };
export * from "./draw.js";
