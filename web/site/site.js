// Shared by the four pages: the menu, arrivals, the film, and the download line.
document.documentElement.classList.add("js");

// Links to the old one-page site keep working.
(() => {
  if (location.pathname !== "/" && location.pathname !== "/index.html") return;
  const to = { "#get": "/get.html", "#install": "/get.html", "#faq": "/get.html#faq", "#how": "/how.html", "#activities": "/how.html",
    "#circle": "/how.html", "#safety": "/safety.html", "#stories": "/", "#note": "/" }[location.hash];
  if (to && to !== "/") location.replace(to);
})();

window.addEventListener("DOMContentLoaded", () => {
  document.querySelectorAll(".js-year").forEach((e) => { e.textContent = new Date().getFullYear(); });

  // Real glass: each section that has glass gets its own canvas, which paints a warm glow and bends it
  // through the glass cards, frames and buttons in it. The canvas scrolls with its section, so nothing
  // has to be redrawn while the page scrolls (one fixed canvas for the whole page lagged on phones,
  // with the glass trailing its cards). Without WebGL2 they stay frosted CSS glass.
  if (window.LiquidGlass) {
    const phone = matchMedia("(pointer: coarse)").matches;
    const areas = new Set();
    document.querySelectorAll("main .glass, main .btn.glassy").forEach((el) => {
      const host = el.closest("main > section");
      if (!host) return;
      el.setAttribute("data-glass", "");
      areas.add(host);
    });
    areas.forEach((host) => {
      host.classList.add("glass-area");
      host.style.overflow = "clip"; // clip, not hidden, so sticky headings inside still stick
      const b = host.getBoundingClientRect();
      const glow = b.height > b.width ? "/img/glow-page-v.webp?v=1" : "/img/glow-page-h.webp?v=1";
      const glass = LiquidGlass.create(host, { background: glow, maxDpr: phone ? 1 : 1.5 });
      if (glass.supported) document.documentElement.classList.add("lg");
    });
  }

  // The menu: everything that isn't one of the four pages lives here (and in the footer).
  const btn = document.querySelector(".menu-btn"), sheet = document.getElementById("menu");
  if (btn && sheet) {
    const close = sheet.querySelector(".menu-close");
    const open = (yes) => {
      sheet.hidden = !yes;
      btn.setAttribute("aria-expanded", String(yes));
      document.body.classList.toggle("locked", yes);
      (yes ? close : btn).focus();
    };
    btn.addEventListener("click", () => open(true));
    close.addEventListener("click", () => open(false));
    sheet.addEventListener("keydown", (e) => {
      if (e.key === "Escape") open(false);
      if (e.key === "Tab") { // keep focus inside the open sheet
        const f = [...sheet.querySelectorAll("a, button")]; const first = f[0], last = f[f.length - 1];
        if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus(); }
        else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
      }
    });
    sheet.querySelectorAll("a").forEach((a) => a.addEventListener("click", () => { if (a.hash && a.pathname === location.pathname) open(false); }));
  }

  // Sections arrive softly (with reduced motion, the CSS shows them at once).
  const io = "IntersectionObserver" in window && new IntersectionObserver((entries) => {
    entries.forEach((e) => { if (e.isIntersecting) { e.target.classList.add("in"); io.unobserve(e.target); } });
  }, { rootMargin: "0px 0px -8% 0px" });
  document.querySelectorAll(".reveal").forEach((el) => (io ? io.observe(el) : el.classList.add("in")));

  // The film: plays muted while on screen, with a button for sound. Phones get the vertical cut and its poster.
  const film = document.querySelector(".js-film"), video = document.querySelector(".js-video"), play = document.querySelector(".js-play");
  if (film && video && play) {
    if (matchMedia("(max-width: 640px)").matches) {
      video.poster = video.dataset.posterV;
      video.querySelector("source").src = video.dataset.v;
      video.load();
    } else {
      video.poster = video.dataset.poster;
    }
    let userPaused = matchMedia("(prefers-reduced-motion: reduce)").matches;
    const sync = () => {
      film.classList.toggle("paused", video.paused);
      play.setAttribute("aria-label", video.paused ? "Play the film" : "Pause the film");
    };
    video.addEventListener("play", sync); video.addEventListener("pause", sync); sync();
    play.addEventListener("click", () => {
      if (video.paused) { userPaused = false; video.play().catch(() => {}); } else { userPaused = true; video.pause(); }
    });
    // Browsers only autoplay muted. Sound on restarts the film, because the sound is cut to the picture.
    const sound = document.querySelector(".js-sound");
    sound.addEventListener("click", () => {
      video.muted = !video.muted;
      film.classList.toggle("loud", !video.muted);
      sound.setAttribute("aria-pressed", String(!video.muted));
      sound.setAttribute("aria-label", video.muted ? "Turn the sound on" : "Mute the film");
      if (!video.muted) {
        if (video.currentTime > 1) video.currentTime = 0;
        userPaused = false;
        video.play().catch(() => {});
      }
    });
    if ("IntersectionObserver" in window) {
      new IntersectionObserver(([e]) => {
        if (e.isIntersecting && !userPaused) video.play().catch(() => sync());
        else if (!e.isIntersecting && !video.paused) video.pause();
      }, { threshold: .35 }).observe(video);
    }
  }

  // Not on Android: say so by the download button (the download still works, for sending the file on).
  if (!/Android/i.test(navigator.userAgent)) document.querySelectorAll(".js-platform").forEach((p) => { p.hidden = false; });

  // The download links to releases/latest/download/choicky.apk, which GitHub redirects to the newest APK,
  // so it works without this. This only fills in the version line.
  const meta = document.querySelectorAll(".js-meta");
  if (meta.length) {
    fetch("https://api.github.com/repos/idkthejayarora-jpg/choicky/releases/latest", { headers: { Accept: "application/vnd.github+json" } })
      .then((r) => (r.ok ? r.json() : null))
      .then((rel) => {
        const apk = rel && (rel.assets || []).find((a) => a.name.endsWith(".apk"));
        if (!apk) return;
        const version = rel.tag_name.replace(/^v/, "").replace(/-build\.\d+$/, "");
        meta.forEach((m) => { m.textContent = `Version ${version} · ${(apk.size / 1048576).toFixed(1)} MB · Android 8.0 and up`; });
      })
      .catch(() => { /* offline or rate-limited: the line keeps its default */ });
  }
});
