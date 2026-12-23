"""Writes the site's four pages (home, how it works, safety, get the app) into web/site.
They share one header, menu and footer; the output is ordinary HTML.

    python3 web/pages/make.py web/site        (needs: pip install qrcode)
"""
import sys
from pathlib import Path

import qrcode

OUT = Path(sys.argv[1])
SITE = "https://choicky-production.up.railway.app"
APK = "https://github.com/idkthejayarora-jpg/choicky/releases/latest/download/choicky.apk"
RULES = "https://github.com/idkthejayarora-jpg/choicky/blob/main/docs/matchmaking.md"

PAGES = [("/", "Home"), ("/how.html", "How it works"), ("/safety.html", "Safety"), ("/get.html", "Get the app")]
REST = [("/get.html#faq", "FAQ"), ("/privacy.html", "Privacy"), ("/terms.html", "Terms"), ("/guidelines.html", "Community guidelines"), ("/child-safety.html", "Child safety"),
        ("/grievances.html", "Contact and grievances"), ("/delete.html", "Delete your account"), ("/licenses.html", "Licences"),
        ("https://github.com/idkthejayarora-jpg/choicky", "Source code")]

MENU_ICON = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true"><path d="M4 9h16M4 15h16"/></svg>'
CLOSE_ICON = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true"><path d="M6 6l12 12M18 6 6 18"/></svg>'

JSONLD = f"""  <script type="application/ld+json">
  {{"@context": "https://schema.org", "@type": "SoftwareApplication", "name": "Choicky",
    "description": "Find people through the things you love doing: small plans in your city, and the people you meet there come first.",
    "applicationCategory": "SocialNetworkingApplication", "operatingSystem": "Android 8.0 or later",
    "url": "{SITE}/", "downloadUrl": "{APK}", "offers": {{"@type": "Offer", "price": "0", "priceCurrency": "INR"}}}}
  </script>
"""


def page(path, file, title, desc, body, ld=False):
    url = SITE + path
    links = "\n        ".join(f'<a href="{h}"{" aria-current=\"page\"" if h == path else ""}>{t}</a>' for h, t in PAGES)
    big = "\n          ".join(f'<li><a href="{h}"{" aria-current=\"page\"" if h == path else ""}><span>0{i + 1}</span>{t}</a></li>' for i, (h, t) in enumerate(PAGES))
    rest = "\n          ".join(f'<a class="chip" href="{h}">{t}</a>' for h, t in REST)
    foot = "\n        ".join(f'<a class="chip" href="{h}">{t}</a>' for h, t in PAGES[1:] + REST)
    html = f"""<!DOCTYPE html>
<html lang="en-IN">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
  <title>{title}</title>
  <meta name="description" content="{desc}">
  <link rel="canonical" href="{url}">
  <meta name="theme-color" content="#0c0b0a">
  <meta property="og:type" content="website">
  <meta property="og:site_name" content="Choicky">
  <meta property="og:url" content="{url}">
  <meta property="og:title" content="{title}">
  <meta property="og:description" content="{desc}">
  <meta property="og:image" content="{SITE}/video/choicky-film.jpg">
  <meta name="twitter:card" content="summary_large_image">
  <link rel="icon" href="/favicon.svg?v=2" type="image/svg+xml">
  <link rel="preload" href="/type/instrument_serif.woff2" as="font" type="font/woff2" crossorigin>
  <link rel="preload" href="/type/inter_regular.woff2" as="font" type="font/woff2" crossorigin>
  <link rel="stylesheet" href="/site.css?v=4">
  <script src="/liquid-glass.js?v=1" defer></script>
  <script src="/site.js?v=4" defer></script>
{JSONLD if ld else ""}</head>
<body>
  <a class="skip" href="#main">Skip to content</a>

  <header class="top">
    <div class="wrap bar">
      <a class="brand" href="/" aria-label="Choicky, home"><img src="/mark.svg" alt="" width="46" height="32">Choicky</a>
      <nav class="pages" aria-label="Pages">
        {links}
      </nav>
      <a class="btn primary get" href="/get.html">Get the app</a>
      <button class="menu-btn" type="button" aria-expanded="false" aria-controls="menu">{MENU_ICON}Menu</button>
    </div>
  </header>

  <div class="sheet" id="menu" role="dialog" aria-modal="true" aria-label="Menu" hidden>
    <div class="wrap">
      <div class="head">
        <a class="brand" href="/"><img src="/mark.svg" alt="" width="46" height="32">Choicky</a>
        <button class="menu-btn menu-close" type="button">{CLOSE_ICON}Close</button>
      </div>
      <nav aria-label="Menu">
        <ul class="big">
          {big}
        </ul>
        <div class="rest">
          {rest}
        </div>
      </nav>
    </div>
  </div>

  <main id="main">
{body}
  </main>

  <footer>
    <div class="wrap">
      <nav class="rest" aria-label="Everything else">
        {foot}
      </nav>
      <div class="fine">
        <span>© <span class="js-year">2026</span> Choicky · Find your people.</span>
        <span>Inter by Rasmus Andersson, Instrument Serif by the Instrument Serif Project (OFL)</span>
      </div>
    </div>
  </footer>
</body>
</html>
"""
    (OUT / file).write_text(html)


# The glowing mark, drawn by brand/make.js; site.css animates it when it comes into view.
GLOWMARK = (Path(__file__).parent / "glowmark.html").read_text().strip()


def close(line="Somewhere this week, there's a seat <em>saved for you</em>.", cta=True, mark=False):
    button = '<div class="ctas reveal"><a class="btn primary" href="/get.html">Find your people</a></div>' if cta else ""
    glow = f'<div class="glowmark-wrap reveal">{GLOWMARK}</div>\n        ' if mark else ""
    return f"""    <section class="close">
      <div class="wrap">
        {glow}<h2 class="reveal">{line}</h2>
        {button}
      </div>
    </section>"""


# Images are cached for 30 days, so a redrawn screenshot needs a new address: bump this when they change.
IMG_V = 2


def phone(src, alt, h=1214, eager=False):
    load = 'fetchpriority="high"' if eager else 'loading="lazy" decoding="async"'
    return f'<div class="phone"><img src="/img/{src}?v={IMG_V}" alt="{alt}" width="560" height="{h}" {load}></div>'


# ------------------------------------------------------------------ home
home = f"""    <section class="hero">
      <div class="wrap split">
        <div>
          <div class="eyebrow">Friends first. Real life first.</div>
          <h1 style="margin-top:24px">Find your <em>people.</em></h1>
          <p class="lede" style="margin:28px 0 36px">Small plans around the things you love, with people who love them too. Turn up once, and next time someone's saving you a seat.</p>
          <div class="ctas">
            <a class="btn primary" href="/get.html">Find your people</a>
            <a class="btn glassy" href="#film"><svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M8 5.5v13a1 1 0 0 0 1.5.86l11-6.5a1 1 0 0 0 0-1.72l-11-6.5A1 1 0 0 0 8 5.5z"/></svg>Watch the film</a>
          </div>
          <p class="small" style="margin-top:22px">Free on Android · Opening first in Delhi and Mumbai</p>
        </div>
        <div class="hero-art stage">
          <div class="bezel" data-glass><img src="/img/people.webp?v={IMG_V}" alt="Choicky's Discover screen: Kabir, 28, here for friends, who shares bouldering, chess and coding" width="560" height="1214" fetchpriority="high"></div>
          <div class="note" data-glass aria-hidden="true">
            <div class="row1"><img src="/favicon.svg?v=2" alt="" width="18" height="18"><b>Choicky</b><span>now</span></div>
            <p><b>Kabir</b>: Same time next Thursday? I'll save you a spot.</p>
          </div>
          <div class="acts" data-glass aria-hidden="true">
            <span class="a like"><svg viewBox="0 0 24 24"><path d="M12 20.5s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7.6a4.3 4.3 0 0 1 7.5 2.7C19.5 15.9 12 20.5 12 20.5z"/></svg></span>
            <span class="a talk"><svg viewBox="0 0 24 24"><path d="M20.5 3.5 3.8 10.2l6.4 2.6 2.6 6.4z"/><path d="m10.2 12.8 4.4-4.4"/></svg></span>
            <span class="a save"><svg viewBox="0 0 24 24"><path d="M6.5 3.5h11v17L12 16.6l-5.5 3.9z"/></svg></span>
          </div>
        </div>
      </div>
    </section>

    <section class="band" id="film" style="padding-top:20px">
      <div class="wrap">
        <div class="head reveal">
          <div class="eyebrow">The film</div>
          <h2 style="margin-top:22px">From the feed to <em>your people</em>, in 34 seconds.</h2>
        </div>
        <div class="player glass paused reveal js-film">
          <video class="js-video" muted loop playsinline preload="none"
            data-poster="/video/choicky-film.jpg?v=5" data-v="/video/choicky-film-vertical.mp4?v=5" data-poster-v="/video/choicky-film-vertical.jpg?v=5"
            aria-label="A short film: another evening on your phone, a small plan near you, Thursday at 7, saying who came, and strangers becoming regulars.">
            <source src="/video/choicky-film.mp4?v=5" type="video/mp4">
          </video>
          <button class="ctl sound js-sound" type="button" aria-pressed="false" aria-label="Turn the sound on">
            <svg class="i-off" viewBox="0 0 24 24" aria-hidden="true"><path d="M4 9.5h3.5L12 5.5v13l-4.5-4H4z"/><path d="m16 9.5 5 5m0-5-5 5"/></svg>
            <svg class="i-on" viewBox="0 0 24 24" aria-hidden="true"><path d="M4 9.5h3.5L12 5.5v13l-4.5-4H4z"/><path d="M15.5 9a4.2 4.2 0 0 1 0 6M18.3 6.3a8 8 0 0 1 0 11.4"/></svg>
            <span class="t">Tap for sound</span>
          </button>
          <button class="ctl play js-play" type="button" aria-label="Play the film">
            <svg class="i-pause" viewBox="0 0 24 24" aria-hidden="true"><rect x="6" y="5" width="4" height="14" rx="1.2"/><rect x="14" y="5" width="4" height="14" rx="1.2"/></svg>
            <svg class="i-play" viewBox="0 0 24 24" aria-hidden="true"><path d="M8 5.5v13a1 1 0 0 0 1.5.86l11-6.5a1 1 0 0 0 0-1.72l-11-6.5A1 1 0 0 0 8 5.5z"/></svg>
          </button>
        </div>
      </div>
    </section>

    <section class="band" style="padding-top:20px">
      <div class="wrap">
        <div class="head reveal">
          <div class="eyebrow">How it feels</div>
          <h2 style="margin-top:22px">Strangers on Thursday. <em>Regulars</em> by next month.</h2>
        </div>
        <div class="beats">
          <article class="beat glass reveal"><div class="n">i.</div><h3>Pick what you love.</h3><p>Five to ten of 48 hobbies, from badminton to birdwatching.</p></article>
          <article class="beat glass reveal"><div class="n">ii.</div><h3>Join a small plan.</h3><p>Two to twenty people, in a public place, this week.</p></article>
          <article class="beat glass reveal"><div class="n">iii.</div><h3>Become a regular.</h3><p>The people you met come first next time. Soon they're the ones saving you a seat.</p></article>
        </div>
        <p class="reveal" style="margin-top:30px"><a class="link" href="/how.html">See how it works →</a></p>
      </div>
    </section>

{close(mark=True)}"""
page("/", "index.html", "Choicky · Find your people", "Small plans around the things you love, with people who love them too. Free on Android, opening first in Delhi and Mumbai.", home, ld=True)

# ------------------------------------------------------------------ how it works
how = f"""    <section class="hero" style="padding-bottom:20px">
      <div class="wrap">
        <div class="eyebrow">How it works</div>
        <h1 style="margin-top:24px">From strangers to <em>regulars.</em></h1>
        <p class="lede" style="margin-top:26px">Three steps. The last one happens outside. These are the app's real screens.</p>
      </div>
    </section>

    <section class="band" style="padding-top:20px">
      <div class="wrap">
        <div class="row reveal">
          <div class="copy">
            <div class="n">i.</div>
            <h2>Pick what you <em>love.</em></h2>
            <p class="lede">Choose five to ten of 48 hobbies, from badminton to birdwatching. They're how people find you, and how you find them. The rarer a hobby you share, the more it counts.</p>
          </div>
          {phone("hobbies.webp", "Choicky's hobby picker, What do you love doing?, with chess, coding, books, running and bouldering picked")}
        </div>
        <div class="row flip reveal">
          <div class="copy">
            <div class="n">ii.</div>
            <h2>Join a <em>small</em> plan.</h2>
            <p class="lede">Plans in your city this week: two to twenty people, built around a hobby, in a public place. Only people going can see the venue. Nothing on? Two people is a plan: host one.</p>
          </div>
          {phone("plans.webp", "Choicky's Plans tab: Thursday bouldering, board games and chai, an easy 5k, wheel-throwing and Sunday chess")}
        </div>
        <div class="row reveal">
          <div class="copy">
            <div class="n">iii.</div>
            <h2>Say who <em>came.</em></h2>
            <p class="lede">Afterwards, tick the people you saw. Nobody sees who ticked whom, and nobody can check themselves in. The people you met come first in Discover next time.</p>
          </div>
          {phone("checkin.webp", "After Thursday bouldering: Who came?, with Meera, Kabir and Neel ticked")}
        </div>
      </div>
    </section>

    <section class="band" style="padding-top:0">
      <div class="wrap">
        <div class="head reveal">
          <div class="eyebrow">What makes it different</div>
          <h2 style="margin-top:22px">Friendships grow by <em>turning up.</em></h2>
        </div>
        <ol class="growth reveal">
          <li class="glass"><svg viewBox="0 0 120 80" aria-hidden="true"><circle cx="34" cy="40" r="26" fill="none" stroke="#f1e6d5" stroke-width="1.5"/><circle cx="86" cy="40" r="26" fill="none" stroke="#cdb69a" stroke-width="1.5"/></svg><div><div class="k">A shared hobby</div><p>gives you common ground.</p></div></li>
          <li class="glass"><svg viewBox="0 0 120 80" aria-hidden="true"><clipPath id="g2"><circle cx="40" cy="40" r="26"/></clipPath><circle cx="80" cy="40" r="26" fill="#cdb69a" fill-opacity=".35" clip-path="url(#g2)"/><circle cx="40" cy="40" r="26" fill="none" stroke="#f1e6d5" stroke-width="1.5"/><circle cx="80" cy="40" r="26" fill="none" stroke="#cdb69a" stroke-width="1.5"/></svg><div><div class="k">Showing up</div><p>makes you familiar.</p></div></li>
          <li class="glass"><svg viewBox="0 0 120 80" aria-hidden="true"><clipPath id="g3"><circle cx="47" cy="40" r="26"/></clipPath><circle cx="73" cy="40" r="26" fill="#cdb69a" fill-opacity=".5" clip-path="url(#g3)"/><circle cx="47" cy="40" r="26" fill="none" stroke="#f1e6d5" stroke-width="1.5"/><circle cx="73" cy="40" r="26" fill="none" stroke="#cdb69a" stroke-width="1.5"/></svg><div><div class="k">Doing it again</div><p>turns familiar into connected.</p></div></li>
          <li class="glass"><svg viewBox="0 0 120 80" aria-hidden="true"><clipPath id="g4"><circle cx="53" cy="40" r="26"/></clipPath><circle cx="67" cy="40" r="26" fill="#cdb69a" fill-opacity=".7" clip-path="url(#g4)"/><circle cx="53" cy="40" r="26" fill="none" stroke="#f1e6d5" stroke-width="1.5"/><circle cx="67" cy="40" r="26" fill="none" stroke="#cdb69a" stroke-width="1.5"/></svg><div><div class="k">And one day</div><p>they're just your friend.</p></div></li>
        </ol>
        <p class="statement reveal" style="margin:clamp(80px,11vw,150px) 0">Success means <em>plans attended,</em> not minutes in the app.</p>
        <div class="pair reveal">
          <div class="glass"><h3>Every list ends. <em class="serif">On purpose.</em></h3><p>Discover shows up to 20 people at a time and 30 likes a day, then it stops. There's no endless feed to fall into.</p></div>
          <div class="glass"><h3>It can't invent <em class="serif">common ground.</em></h3><p>People you've met at plans come first, and people who turn up count for more. But showing up only builds on what you already share. <a class="link" href="{RULES}">Every rule is published.</a></p></div>
        </div>
      </div>
    </section>

    <section class="band" style="padding-top:0">
      <div class="wrap">
        <div class="row reveal">
          <div class="copy">
            <div class="eyebrow">Optional</div>
            <h2 style="margin-top:20px">A nudge when the feed <em>runs long.</em></h2>
            <p class="lede">Set a daily limit for social apps if you like. Go past it, and Choicky sends one notification with a plan near you.</p>
            <ul class="facts">
              <li><span><b>Off until you turn it on.</b> Choose 30 minutes to 3 hours, and which apps count.</span></li>
              <li><span><b>Nothing is blocked.</b> At most three notifications a day, half an hour apart.</span></li>
              <li><span><b>It stays on your phone.</b> Usage is read on the device and never uploaded.</span></li>
            </ul>
          </div>
          {phone("screentime.webp", "Choicky's screen-time nudge: a one-hour daily limit, and 1 hour 12 minutes on social apps today")}
        </div>
      </div>
    </section>

{close("Your first plan is the hardest. <em>The second feels like home.</em>")}"""
page("/how.html", "how.html", "How Choicky works · From strangers to regulars", "Pick what you love, join a small plan in your city, say who came. The people you met come first next time.", how)

# ------------------------------------------------------------------ safety
safety = f"""    <section class="hero" style="padding-bottom:30px">
      <div class="wrap">
        <div class="eyebrow">Safety</div>
        <h1 style="margin-top:24px">Safe to <em>show up.</em></h1>
        <p class="lede" style="margin-top:26px">Choicky is about meeting people in person. Here's what it does, what it doesn't, and how to look after yourself.</p>
      </div>
    </section>

    <section class="band" style="padding-top:10px">
      <div class="wrap">
        <div class="head reveal" style="margin-bottom:24px"><h2 style="font-size:clamp(32px,3.6vw,46px)">In an emergency</h2></div>
        <div class="lines reveal">
          <div class="glass"><div class="num">112</div><span>Police, fire and ambulance, anywhere in India</span></div>
          <div class="glass"><div class="num">181</div><span>Women's helpline</span></div>
          <div class="glass"><div class="num">1930</div><span>Cyber crime and online fraud, or <a class="link" href="https://cybercrime.gov.in">cybercrime.gov.in</a></span></div>
        </div>
      </div>
    </section>

    <section class="band" style="padding-top:0">
      <div class="wrap">
        <div class="head reveal"><h2>Said <em>plainly.</em></h2></div>
        <div class="two reveal">
          <div class="glass">
            <h3>What Choicky does</h3>
            <ul class="facts">
              <li><span><b>18 and over only.</b> The app won't create a profile with a younger birthday.</span></li>
              <li><span><b>Plans are for public places,</b> and only people going can see the venue.</span></li>
              <li><span><b>Block or report anyone</b> from their profile. A block hides you from each other everywhere; reports are answered within the times on the <a class="link" href="/grievances.html">grievances page</a>.</span></li>
              <li><span><b>Friends first.</b> Say you're here for new friends, and people only looking to date never see you.</span></li>
              <li><span><b>Location stays rough.</b> It's rounded to about a kilometre, and others only see a distance.</span></li>
              <li><span><b>Photos are cleaned.</b> Every upload is saved again without its location data.</span></li>
              <li><span><b>No ads, and no selling your data.</b> <a class="link" href="/delete.html">Delete your account</a> any time.</span></li>
            </ul>
          </div>
          <div class="glass">
            <h3>What it doesn't do</h3>
            <ul class="facts not">
              <li><span><b>No ID or background checks.</b> People are who they say they are, as far as we know.</span></li>
              <li><span><b>Messages aren't end-to-end encrypted.</b> They're stored on our server so they can be delivered.</span></li>
              <li><span><b>Nobody supervises plans.</b> Hosts organise them themselves.</span></li>
            </ul>
            <p class="so"><b>So:</b> meet in public, tell a friend where you're going, and leave whenever you like. You never owe anyone an explanation.</p>
          </div>
        </div>
      </div>
    </section>

    <section class="band" style="padding-top:0">
      <div class="wrap">
        <div class="head reveal"><h2>Before, during, <em>after.</em></h2></div>
        <div class="tips reveal">
          <div class="glass"><h3>Before a plan</h3><ul class="facts">
            <li><span>Look at the plan: a public place, a reasonable time, a clear activity. Skip anything that feels off.</span></li>
            <li><span>Keep chatting in Choicky until you've met. Being pushed to another app quickly is a warning sign.</span></li>
            <li><span>Tell a friend where you're going, when, and with whom.</span></li>
            <li><span>Arrange your own travel, and keep your phone charged.</span></li></ul></div>
          <div class="glass"><h3>Meeting one person, for a chore</h3><ul class="facts">
            <li><span>Look at who's asking before you say yes. If the photos don't look like one real person, say no.</span></li>
            <li><span>Pick a place with staff in it: a café, a shop, a counter with a queue.</span></li>
            <li><span>Use <b>Tell a friend</b> on the slip. It sends who, where and until when.</span></li>
            <li><span><b>If anyone mentions money, leave,</b> and report them. It's never allowed.</span></li></ul></div>
          <div class="glass"><h3>At the plan</h3><ul class="facts">
            <li><span>Stay in public. Don't go somewhere private with someone you've just met.</span></li>
            <li><span>Keep an eye on your drink and your things.</span></li>
            <li><span>Don't share your home address, workplace or bank details.</span></li>
            <li><span>Leave whenever you want, for any reason.</span></li></ul></div>
          <div class="glass"><h3>Online</h3><ul class="facts">
            <li><span><b>Never send money,</b> gift cards or crypto to anyone you met on Choicky, however good the story.</span></li>
            <li><span>Never share passwords or OTPs. Choicky will never ask for them.</span></li>
            <li><span>If someone threatens to share intimate photos, don't pay: block them, keep the evidence, and report it to 1930.</span></li></ul></div>
          <div class="glass" style="grid-column:1/-1"><h3>Afterwards</h3><ul class="facts">
            <li><span>Say who came honestly. It helps everyone know who turns up.</span></li>
            <li><span>If anything felt wrong, block and report the person from their profile. They won't know it was you.</span></li>
            <li><span>If you're in danger or a crime happened, call the police first (112).</span></li></ul></div>
        </div>
        <div class="chips reveal" style="margin-top:40px">
          <a class="chip" href="/guidelines.html">Community guidelines</a>
          <a class="chip" href="/privacy.html">Privacy policy</a>
          <a class="chip" href="/terms.html">Terms of use</a>
          <a class="chip" href="/grievances.html">Contact and grievances</a>
        </div>
      </div>
    </section>

{close("Look after yourself. Then go and find <em>your people.</em>")}"""
page("/safety.html", "safety.html", "Safety · Choicky", "How Choicky keeps meeting people safer, what it doesn't do, how to look after yourself, and helplines in India.", safety)

# ------------------------------------------------------------------ get the app
qr = qrcode.QRCode(error_correction=qrcode.constants.ERROR_CORRECT_M, border=0)
qr.add_data(SITE + "/get.html"); qr.make(fit=True)
m = qr.get_matrix(); n = len(m)
qr_svg = f'<svg viewBox="0 0 {n} {n}" role="img" aria-label="QR code that opens this page on your phone" shape-rendering="crispEdges"><path d="' + "".join(
    f"M{x},{y}h1v1h-1z" for y, row in enumerate(m) for x, v in enumerate(row) if v) + '"/></svg>'

FAQ = [
 ("What is Choicky?", "An app for making friends through hobbies. Pick what you love doing, join small plans in your city built around those things, and the people you meet there come first when you're looking for people to know."),
 ("Who is it for?", "Anyone 18 or over who'd like more people to do things with: people new to a city, people whose friends have scattered, and people who find it hard to meet anyone new. A plan gives you a reason to be there and something to talk about."),
 ("Is it a dating app?", "It's friends first. You say what you're here for, and if it's new friends, people only looking to date never see you. Some people are open to more, and that's up to them."),
 ("Is it free?", "Yes. No ads, no subscription, and nobody pays to be seen."),
 ("Which cities?", "Delhi and Mumbai first, right out to their edges: Gurugram, Noida, Ghaziabad and Faridabad; Thane, Kalyan and Navi Mumbai. We open one or two at a time, because a meeting app with nobody in it is no use to anyone. Somewhere else? Sign up, say where, and we'll tell you when it opens."),
 ("Is it on Google Play or the App Store?", "Not yet. Choicky is in testing on Android, installed from this page. iPhone comes later."),
 ("Android says the app is from an unknown source.", "That's standard for any app installed outside Google Play. Choicky's source code is public on <a href=\"https://github.com/idkthejayarora-jpg/choicky\">GitHub</a>, and every APK is built there automatically."),
 ("Android says \"App not installed\".", "If you have an earlier test build of Choicky, uninstall it first, then install the new one. Early test builds were signed differently, and Android won't update an app across signatures."),
 ("Why would it ask for Usage Access?", "Only if you turn on the screen-time nudge. It lets Choicky see how long each social app was open today. That's read on your phone and never uploaded."),
 ("Is there a score?", f"Not one anyone can see, including you. Discover ranks people by the hobbies you share, lifts people you've met at plans, and favours people who turn up. <a href=\"{RULES}\">Every rule is published.</a>"),
 ("How does \"Who came?\" work?", "Once a plan starts, everyone on it can tick the people they saw, for three days. You count as there when other people who were there tick you, so nobody can check themselves in. Nobody sees who ticked whom."),
]
faq = "\n          ".join(f"<details><summary>{q}</summary><div class=\"a\"><p>{a}</p></div></details>" for q, a in FAQ)
get = f"""    <section class="hero">
      <div class="wrap split" style="align-items:start">
        <div>
          <div class="eyebrow">Get the app</div>
          <h1 style="margin-top:24px">Your seat is <em>saved.</em></h1>
          <div class="status"><span class="test">In testing</span><span>Android 8.0 and up</span><span>Free</span><span>Delhi and Mumbai</span></div>
          <p class="lede">Choicky is being tested, so it isn't on Google Play or the App Store yet. On Android, you install it straight from this page.</p>
          <div class="ctas" style="margin-top:32px">
            <a class="btn primary" href="{APK}"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 4v11m0 0-4.5-4.5M12 15l4.5-4.5M5 20h14"/></svg>Download for Android</a>
          </div>
          <p class="meta js-meta">Free · Android 8.0 and up</p>
          <p class="platform js-platform" hidden>You're not on Android. Open this page on your Android phone to install Choicky.</p>
          <div class="qr glass"><div class="code">{qr_svg}</div><p><b>On a computer?</b> Scan this with your Android phone's camera to open this page there.</p></div>
        </div>
        <ol class="steps glass">
          <li><div><b>Download</b><span>Tap Download for Android. Your browser may ask you to confirm.</span></div></li>
          <li><div><b>Allow the install</b><span>Open the file. If Android asks, let your browser install apps, then tap Install. That's normal outside Google Play.</span></div></li>
          <li><div><b>Make your profile</b><span>Four photos, five hobbies and three short prompts. About ten minutes.</span></div></li>
          <li><div><b>Go to something</b><span>Join a plan this week, or say hi to someone who shares a hobby. Then go.</span></div></li>
        </ol>
      </div>
    </section>

    <section class="band" id="faq" style="padding-top:20px">
      <div class="wrap faq">
        <div class="head reveal">
          <div class="eyebrow">FAQ</div>
          <h2 style="margin-top:22px">Questions, <em>answered.</em></h2>
          <p class="lede">Something else? <a class="link" href="/grievances.html">Get in touch.</a></p>
        </div>
        <div class="qa reveal">
          {faq}
        </div>
      </div>
    </section>"""
page("/get.html", "get.html", "Get Choicky · Your seat is saved", "Download Choicky for Android: free, in testing in Delhi and Mumbai. How to install it, and answers to common questions.", get, ld=True)
print("wrote index.html, how.html, safety.html, get.html")
