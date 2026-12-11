// The Choicky mark, from one set of numbers: two rings. The right one is lit,
// brightest on its right where the light comes from; the left one is its shadow,
// dimmer; where they overlap, the light comes through.
//
// It comes in two versions:
//   the logo     flat, no glow: app icon, favicon, site header, in the app, notifications
//   the glow     the lit ring blooms: the film's ending and the animation on the site
//
//   node brand/make.js
//
// writes brand/ (SVGs and PNGs for stores and press), web/site/favicon.svg, mark.svg and
// icon-192/512.png, web/pages/glowmark.html (the site's animated mark), and the app's
// ic_launcher_foreground/background/monochrome.xml and ic_stat_choicky.xml.
// PNGs need Playwright (Chromium). docs/brand.md says how the mark is meant to be used.
const fs = require("fs");
const path = require("path");

const ROOT = path.resolve(__dirname, "..");
const out = (p, s) => { fs.mkdirSync(path.dirname(path.join(ROOT, p)), { recursive: true }); fs.writeFileSync(path.join(ROOT, p), s); console.log("wrote", p); };

// ---------------------------------------------------------------- geometry
// Two rings of radius 25 whose centres are 26 apart, in a 120 x 80 field.
const R = 25, D = 26;
const S = [60 - D / 2, 40];   // the shadow, left
const L = [60 + D / 2, 40];   // the lit ring, right
const h = Math.sqrt(R * R - (D / 2) ** 2);
const LENS_TOP = [60, 40 - h], LENS_BOTTOM = [60, 40 + h];

// The light: soft peach and cream, from the brand's browns, hot at its brightest.
const C = { hot: "#FFF4E8", gold: "#F7DCC0", peach: "#EBC7A3", tan: "#D2AC87", sand: "#B8987A", dusk: "#8C7360", black: "#0B0907", ink: "#171615" };

const f = (n) => String(+n.toFixed(3));
const pt = (p) => `${f(p[0])} ${f(p[1])}`;
// A ring as a path that starts on its right (where the light is) and runs anticlockwise
const ring = (c, r = R) => `M${f(c[0] + r)} ${f(c[1])}a${f(r)} ${f(r)} 0 1 0 ${f(-2 * r)} 0a${f(r)} ${f(r)} 0 1 0 ${f(2 * r)} 0Z`;
const LENS = `M${pt(LENS_TOP)}A${R} ${R} 0 0 0 ${pt(LENS_BOTTOM)}A${R} ${R} 0 0 0 ${pt(LENS_TOP)}Z`;
const grad = (id, x0, x1, stops) => `<linearGradient id="${id}" x1="${f(x0)}" y1="0" x2="${f(x1)}" y2="0" gradientUnits="userSpaceOnUse">${stops.map(([o, c, a = 1]) => `<stop offset="${o}" stop-color="${c}"${a < 1 ? ` stop-opacity="${a}"` : ""}/>`).join("")}</linearGradient>`;
const LIT_STOPS = [[0, C.tan], [0.55, C.peach], [0.86, C.gold], [1, C.hot]];
const SHADOW_STOPS = [[0, C.dusk], [0.7, C.sand], [1, C.tan]];

// ---------------------------------------------------------------- the logo: flat
// `w` is the ring's line in field units.
function logo(id, w) {
  return {
    defs: grad(`${id}lit`, L[0] - R, L[0] + R, LIT_STOPS),
    body: `<path d="${LENS}" fill="${C.peach}" fill-opacity=".24"/><path d="${ring(S)}" fill="none" stroke="${C.sand}" stroke-width="${f(w)}"/><path d="${ring(L)}" fill="none" stroke="url(#${id}lit)" stroke-width="${f(w)}"/>`,
  };
}
const LOGO_W = 3;
const LOGO_BOX = `${f(S[0] - R - LOGO_W)} ${f(40 - R - LOGO_W)} ${f(2 * R + D + 2 * LOGO_W)} ${f(2 * R + 2 * LOGO_W)}`;
const logoSvg = () => { const l = logo("l", LOGO_W); return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${LOGO_BOX}"><title>Choicky</title><defs>${l.defs}</defs>${l.body}</svg>\n`; };
const monoSvg = (fill) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${LOGO_BOX}"><title>Choicky</title><path d="${LENS}" fill="${fill}" fill-opacity=".28"/><path d="${ring(S)}" fill="none" stroke="${fill}" stroke-opacity=".55" stroke-width="${LOGO_W}"/><path d="${ring(L)}" fill="none" stroke="${fill}" stroke-width="${LOGO_W}"/></svg>\n`;
// The icon: the logo on black, warmed from the right. The rings span 74% of the width.
const ICON_SCALE = 64 * 0.74 / (2 * R + D);
function iconSvg(rounded) {
  const l = logo("i", 3.6);
  const bg = `<radialGradient id="room" cx="${f(32 + (D / 2) * ICON_SCALE + 6)}" cy="32" r="40" gradientUnits="userSpaceOnUse"><stop offset="0" stop-color="#211A15"/><stop offset=".5" stop-color="#120F0D"/><stop offset="1" stop-color="${C.black}"/></radialGradient>`;
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><title>Choicky</title><defs>${bg}${l.defs}</defs>
${rounded ? `<rect width="64" height="64" rx="14" fill="url(#room)"/><rect x=".5" y=".5" width="63" height="63" rx="13.5" fill="none" stroke="#F1E6D5" stroke-opacity=".08"/>` : `<rect width="64" height="64" fill="url(#room)"/>`}
<g transform="translate(${f(32 - 60 * ICON_SCALE)} ${f(32 - 40 * ICON_SCALE)}) scale(${f(ICON_SCALE)})">${l.body}</g></svg>\n`;
}

// ---------------------------------------------------------------- the glow: for the film and the site
// The lit ring is sharp and glowing. The shadow ring is drawn plainly where it stands alone, and
// goes soft, out of focus, where it passes inside the lit ring and merges into its light. The
// switch happens under the lit ring's line, so there's no seam.
function glow(id, w = 1.35) {
  const blur = (name, n, pad = 40) => `<filter id="${id}${name}" x="-${pad}%" y="-${pad}%" width="${100 + 2 * pad}%" height="${100 + 2 * pad}%"><feGaussianBlur stdDeviation="${n}"/></filter>`;
  const field = `maskUnits="userSpaceOnUse" x="0" y="0" width="120" height="80"`;
  const disc = (fill) => `<circle cx="${f(L[0])}" cy="${f(L[1])}" r="${R}" fill="${fill}" filter="url(#${id}feather)"/>`;
  return {
    defs: [
      grad(`${id}lit`, L[0] - R, L[0] + R, LIT_STOPS),
      grad(`${id}sh`, S[0] - R, S[0] + R, SHADOW_STOPS),
      grad(`${id}merge`, S[0] - R, S[0] + R, [[0, C.sand, 0.58], [0.75, C.sand, 0.7], [1, C.tan, 0.76]]),
      grad(`${id}glow`, L[0] - R, L[0] + R + 4, [[0, C.tan, 0.12], [0.6, C.tan, 0.35], [1, C.peach, 0.95]]),
      grad(`${id}lens`, L[0] - R, S[0] + R, [[0, C.tan, 0], [0.55, C.tan, 0.16], [1, C.peach, 0.62]]),
      blur("soft", 1.2), blur("bloom", 3.2), blur("edge", 0.35), blur("defocus", 1.3, 30), blur("feather", 0.8, 10),
      // Inside the lit ring, and everywhere else
      `<mask id="${id}in" ${field}>${disc("#fff")}</mask>`,
      `<mask id="${id}out" ${field}><rect width="120" height="80" fill="#fff"/>${disc("#000")}</mask>`,
    ].join(""),
    // Classes name the parts the site and the film animate (both halves of the shadow are gm-shadow).
    body: `<path class="gm-lens" d="${LENS}" fill="url(#${id}lens)" filter="url(#${id}soft)"/>
  <g mask="url(#${id}out)"><path class="gm-shadow" d="${ring(S)}" fill="none" stroke="url(#${id}sh)" stroke-width="${f(w * 0.92)}" stroke-opacity=".92" filter="url(#${id}edge)"/></g>
  <g mask="url(#${id}in)"><path class="gm-shadow" d="${ring(S)}" fill="none" stroke="url(#${id}merge)" stroke-width="${f(w * 1.9)}" filter="url(#${id}defocus)"/></g>
  <g class="gm-glow"><path d="${ring(L)}" fill="none" stroke="url(#${id}glow)" stroke-width="${f(w * 3.4)}" filter="url(#${id}bloom)"/><path d="${ring(L)}" fill="none" stroke="url(#${id}lit)" stroke-width="${f(w * 1.8)}" stroke-opacity=".45" filter="url(#${id}soft)"/></g>
  <path class="gm-lit" d="${ring(L)}" pathLength="1" fill="none" stroke="url(#${id}lit)" stroke-width="${f(w)}"/>`,
  };
}
const GLOW_BOX = "14 8 92 64";
const glowSvg = () => { const g = glow("g"); return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${GLOW_BOX}"><title>Choicky</title><defs>${g.defs}</defs>${g.body}</svg>\n`; };

out("brand/choicky-mark.svg", logoSvg());
out("brand/choicky-mark-white.svg", monoSvg("#FFFFFF"));
out("brand/choicky-mark-ink.svg", monoSvg(C.ink));
out("brand/choicky-mark-glow.svg", glowSvg());
out("brand/choicky-icon.svg", iconSvg(true));
out("brand/choicky-icon-square.svg", iconSvg(false));
out("web/site/favicon.svg", iconSvg(true));
out("web/site/mark.svg", logoSvg());
{
  const g = glow("gm");
  out("web/pages/glowmark.html", `<svg class="glowmark" viewBox="${GLOW_BOX}" aria-hidden="true" focusable="false"><defs>${g.defs}</defs>
  ${g.body}</svg>\n`);
}

// ---------------------------------------------------------------- Android: the logo
const vec = (w, body, note) => `<?xml version="1.0" encoding="utf-8"?>
<!-- ${note} Made by brand/make.js: edit that, not this. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="${w}dp"
    android:height="${w}dp"
    android:viewportWidth="${w}"
    android:viewportHeight="${w}">
${body}
</vector>
`;
const group = (w, scale, inner) => `    <group
        android:scaleX="${f(scale)}"
        android:scaleY="${f(scale)}"
        android:translateX="${f(w / 2 - 60 * scale)}"
        android:translateY="${f(w / 2 - 40 * scale)}">
${inner}
    </group>`;
const argb = (hex, a = 1) => `#${Math.round(a * 255).toString(16).padStart(2, "0").toUpperCase()}${hex.slice(1).toUpperCase()}`;
const W_ICON = 3.4;
// The rings reach 76 units across; at 0.66dp a unit they span 50dp, inside the 66dp safe zone.
out("app/src/main/res/drawable/ic_launcher_foreground.xml", vec(108, group(108, 0.66, `        <path android:fillColor="${argb(C.peach, 0.24)}" android:pathData="${LENS}" />
        <path android:strokeColor="${argb(C.sand)}" android:strokeWidth="${f(W_ICON)}" android:pathData="${ring(S)}" />
        <path android:strokeWidth="${f(W_ICON)}" android:pathData="${ring(L)}">
            <aapt:attr name="android:strokeColor">
                <gradient
                    android:type="linear"
                    android:startX="${f(L[0] - R)}"
                    android:startY="40"
                    android:endX="${f(L[0] + R)}"
                    android:endY="40">
${LIT_STOPS.map(([o, c]) => `                    <item android:color="${argb(c)}" android:offset="${o}" />`).join("\n")}
                </gradient>
            </aapt:attr>
        </path>`), "The logo: a lit ring and its shadow."));
out("app/src/main/res/drawable/ic_launcher_background.xml", vec(108, `    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="radial"
                android:centerX="70"
                android:centerY="54"
                android:gradientRadius="72">
                <item android:color="#FF211A15" android:offset="0" />
                <item android:color="#FF120F0D" android:offset="0.5" />
                <item android:color="${argb(C.black)}" android:offset="1" />
            </gradient>
        </aapt:attr>
    </path>`, "Black, warmed from the right by the lit ring."));
const monoXml = (w, scale, stroke) => group(w, scale, `        <path android:fillColor="#FFFFFFFF" android:fillAlpha="0.28" android:pathData="${LENS}" />
        <path android:strokeColor="#FFFFFFFF" android:strokeAlpha="0.55" android:strokeWidth="${f(stroke)}" android:pathData="${ring(S)}" />
        <path android:strokeColor="#FFFFFFFF" android:strokeWidth="${f(stroke)}" android:pathData="${ring(L)}" />`);
out("app/src/main/res/drawable/ic_launcher_monochrome.xml", vec(108, monoXml(108, 0.66, W_ICON), "The logo in one colour, for themed icons."));
// Notification: the rings fill 22 of 24dp, with a 2dp line
const NS = 22 / (2 * R + D + 3);
out("app/src/main/res/drawable/ic_stat_choicky.xml", vec(24, monoXml(24, NS, 2 / NS), "Notification icon: the logo in one colour."));

// ---------------------------------------------------------------- PNGs
(async () => {
  let chromium;
  try { ({ chromium } = require("playwright")); } catch { console.log("no Playwright: PNGs skipped"); return; }
  const b = await chromium.launch();
  const png = async (svg, file, w, hh = w, bg = "transparent") => {
    const p = await b.newPage({ viewport: { width: w, height: hh }, deviceScaleFactor: 1 });
    await p.setContent(`<html><body style="margin:0;background:${bg}">${svg.replace("<svg ", `<svg width="${w}" height="${hh}" `)}</body></html>`);
    await p.screenshot({ path: path.join(ROOT, file), omitBackground: bg === "transparent" });
    await p.close();
    console.log("wrote", file);
  };
  const logoH = (w) => Math.round(w * (2 * R + 2 * LOGO_W) / (2 * R + D + 2 * LOGO_W));
  await png(iconSvg(false), "brand/png/choicky-icon-512.png", 512);    // Google Play: square, the store rounds it
  await png(iconSvg(false), "brand/png/choicky-icon-1024.png", 1024);
  await png(logoSvg(), "brand/png/choicky-mark-1024.png", 1024, logoH(1024));
  await png(monoSvg("#FFFFFF"), "brand/png/choicky-mark-white-1024.png", 1024, logoH(1024));
  await png(glowSvg(), "brand/png/choicky-mark-glow-1024.png", 1024, 712, C.black);
  await png(iconSvg(true), "web/site/icon-192.png", 192);
  await png(iconSvg(true), "web/site/icon-512.png", 512);
  await b.close();
})();
