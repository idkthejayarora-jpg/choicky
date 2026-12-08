// Renders web/film/film.html to MP4, frame by frame, so every run gives the same film,
// with the soundtrack from sound.py on the same timeline.
//   node web/film/render.js [h|v|both] [--fps 30] [--from 0 --to 35] [--stills 4,12.5,...]
//   node web/film/render.js audio      re-make the soundtrack and swap it into the existing MP4s
// Needs Playwright (Chromium), ffmpeg, and Python with numpy and scipy.
// Writes web/site/video/choicky-film[-vertical].mp4 and a poster.
const { chromium } = require("playwright");
const http = require("http");
const fs = require("fs");
const path = require("path");
const { execFileSync } = require("child_process");

const ROOT = path.resolve(__dirname, "../..");
const OUT = path.join(ROOT, "web/site/video");
const args = process.argv.slice(2);
const opt = (name, d) => { const i = args.indexOf("--" + name); return i >= 0 ? args[i + 1] : d; };
const which = ["h", "v", "both", "audio"].includes(args[0]) ? args[0] : "both";
const FPS = Number(opt("fps", 30));
const stills = opt("stills", null);
const TYPES = { ".html": "text/html", ".webp": "image/webp", ".otf": "font/otf", ".woff2": "font/woff2", ".svg": "image/svg+xml", ".js": "text/javascript" };

const server = http.createServer((req, res) => {
  const p = path.join(ROOT, decodeURIComponent(new URL(req.url, "http://x").pathname));
  if (!p.startsWith(ROOT) || !fs.existsSync(p) || fs.statSync(p).isDirectory()) { res.writeHead(404); return res.end(); }
  res.writeHead(200, { "Content-Type": TYPES[path.extname(p)] || "application/octet-stream" });
  fs.createReadStream(p).pipe(res);
});

const NAMES = { h: "choicky-film", v: "choicky-film-vertical" };
const AAC = ["-c:a", "aac", "-b:a", "192k", "-ar", "48000"];

function soundtrack() {
  const wav = path.join(require("os").tmpdir(), `choicky-film-${process.pid}.wav`);
  execFileSync("python3", [path.join(__dirname, "sound.py"), wav], { stdio: "inherit" });
  return wav;
}

if (which === "audio") {
  const wav = soundtrack();
  for (const name of Object.values(NAMES)) {
    const mp4 = path.join(OUT, name + ".mp4"), tmp = mp4 + ".tmp.mp4";
    execFileSync("ffmpeg", ["-y", "-loglevel", "error", "-i", mp4, "-i", wav, "-map", "0:v:0", "-map", "1:a:0",
      "-c:v", "copy", ...AAC, "-shortest", "-movflags", "+faststart", tmp], { stdio: "inherit" });
    fs.renameSync(tmp, mp4);
    console.log("sound in:", name + ".mp4");
  }
  fs.rmSync(wav);
  process.exit(0);
}

(async () => {
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const wav = stills ? null : soundtrack();
  const base = `http://127.0.0.1:${server.address().port}/web/film/film.html`;
  const browser = await chromium.launch();
  fs.mkdirSync(OUT, { recursive: true });
  for (const fmt of which === "both" ? ["h", "v"] : [which]) {
    const [w, h] = fmt === "v" ? [1080, 1920] : [1920, 1080];
    const page = await browser.newPage({ viewport: { width: w, height: h }, deviceScaleFactor: 1 });
    page.on("pageerror", (e) => console.error("page error:", e.message));
    await page.goto(`${base}?fmt=${fmt}`);
    await page.evaluate(() => window.ready);
    const dur = await page.evaluate(() => window.DUR);
    if (stills) {
      for (const t of stills.split(",").map(Number)) {
        await page.evaluate((t) => window.seek(t), t);
        await page.screenshot({ path: path.join(process.env.STILLS || path.join(__dirname), `still-${fmt}-${t}.png`) });
      }
      console.log(fmt, "stills written");
      await page.close();
      continue;
    }
    const dir = fs.mkdtempSync(path.join(require("os").tmpdir(), "film-"));
    const from = Number(opt("from", 0)), to = Number(opt("to", dur));
    const n = Math.round((to - from) * FPS);
    const t0 = Date.now();
    for (let i = 0; i < n; i++) {
      await page.evaluate((t) => window.seek(t), from + i / FPS);
      await page.screenshot({ path: path.join(dir, `f${String(i).padStart(5, "0")}.jpg`), type: "jpeg", quality: 94 });
      if (i % 150 === 0) console.log(fmt, `frame ${i}/${n}`, `${((Date.now() - t0) / 1000).toFixed(0)}s`);
    }
    const name = NAMES[fmt];
    execFileSync("ffmpeg", ["-y", "-loglevel", "error", "-framerate", String(FPS), "-i", path.join(dir, "f%05d.jpg"),
      "-ss", String(from), "-t", String(to - from), "-i", wav,
      "-map", "0:v:0", "-map", "1:a:0", "-c:v", "libx264", "-preset", "slow",
      // The grain is lovely and expensive: smooth it a touch and cap the rate, so the film stays about 10 MB
      "-vf", "hqdn3d=1.2:1.2:5:5", "-crf", "23", "-maxrate", "2800k", "-bufsize", "5600k",
      "-pix_fmt", "yuv420p", ...AAC, "-shortest", "-movflags", "+faststart",
      path.join(OUT, name + ".mp4")], { stdio: "inherit" });
    // Poster: plans near you, in the warm light.
    await page.evaluate((t) => window.seek(t), 7.2);
    await page.screenshot({ path: path.join(OUT, name + ".jpg"), type: "jpeg", quality: 86 });
    fs.rmSync(dir, { recursive: true, force: true });
    console.log(fmt, "done:", name + ".mp4", (fs.statSync(path.join(OUT, name + ".mp4")).size / 1048576).toFixed(1), "MB");
    await page.close();
  }
  await browser.close();
  server.close();
  if (wav) fs.rmSync(wav);
})().catch((e) => { console.error(e); process.exit(1); });
