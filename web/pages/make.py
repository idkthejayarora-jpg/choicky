"""Writes the site's four pages (home, how it works, safety, get the app) into web/site, and the
city maps they draw. They share one header and footer; the output is ordinary HTML.

    python3 web/pages/make.py web/site        (needs: pip install qrcode)

The look is the app's (docs/brand.md): flat, one typeface, headings only where they help. What the
pages say is only what the app does. The screens in img/app-*.webp and clip/ are the app's own.
"""
import sys
from pathlib import Path

import qrcode

import city

OUT = Path(sys.argv[1])
SITE = "https://choicky-production.up.railway.app"
APK = "https://github.com/idkthejayarora-jpg/choicky/releases/latest/download/choicky.apk"
RULES = "https://github.com/idkthejayarora-jpg/choicky/blob/main/docs/matchmaking.md"
CORE = Path(__file__).parents[2] / "core/src/main/kotlin/com/choicky/core/social"
HOBBIES = 52

PAGES = [("/how.html", "How it works", ""), ("/safety.html", "Safety", ' class="wide"')]
FOOT = [("/how.html", "How it works"), ("/safety.html", "Safety"), ("/get.html", "Get the app"), ("/get.html#faq", "Questions"), ("/guidelines.html", "Community guidelines"),
        ("/privacy.html", "Privacy"), ("/terms.html", "Terms"), ("/child-safety.html", "Child safety"), ("/grievances.html", "Contact and grievances"),
        ("/delete.html", "Delete your account"), ("/licenses.html", "Licences"), ("https://github.com/idkthejayarora-jpg/choicky", "Source code")]

JSONLD = f"""  <script type="application/ld+json">
  {{"@context": "https://schema.org", "@type": "SoftwareApplication", "name": "Choicky",
    "description": "Small plans near you, built around the things you love doing, and company for the small stuff. In Delhi and Mumbai.",
    "applicationCategory": "SocialNetworkingApplication", "operatingSystem": "Android 8.0 or later",
    "url": "{SITE}/", "downloadUrl": "{APK}", "offers": {{"@type": "Offer", "price": "0", "priceCurrency": "INR"}}}}
  </script>
"""


def page(path, file, title, desc, body, ld=False, scripts=""):
    url = SITE + path
    here = lambda h: ' aria-current="page"' if h == path else ""
    links = "\n        ".join(f'<a href="{h}"{k}{here(h)}>{t}</a>' for h, t, k in PAGES)
    foot = "\n        ".join(f'<a href="{h}">{t}</a>' for h, t in FOOT)
    (OUT / file).write_text(f"""<!DOCTYPE html>
<html lang="en-IN">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
  <title>{title}</title>
  <meta name="description" content="{desc}">
  <link rel="canonical" href="{url}">
  <meta name="theme-color" content="#0f0f0e">
  <meta property="og:type" content="website">
  <meta property="og:site_name" content="Choicky">
  <meta property="og:url" content="{url}">
  <meta property="og:title" content="{title}">
  <meta property="og:description" content="{desc}">
  <meta property="og:image" content="{SITE}/img/og.jpg">
  <meta name="twitter:card" content="summary_large_image">
  <link rel="icon" href="/favicon.svg?v=2" type="image/svg+xml">
  <link rel="preload" href="/type/instrument_sans_bold.woff2" as="font" type="font/woff2" crossorigin>
  <link rel="stylesheet" href="/site.css?v=6">
{scripts}  <script src="/site.js?v=6" defer></script>
{JSONLD if ld else ""}</head>
<body>
  <a class="skip" href="#main">Skip to content</a>
  <header class="top">
    <div class="wrap bar">
      <a class="brand" href="/" aria-label="Choicky, home"><img src="/mark.svg" alt="" width="40" height="28">Choicky</a>
      <nav aria-label="Pages">
        {links}
      </nav>
      <a class="btn" href="/get.html"{here("/get.html")}>Get the app</a>
    </div>
  </header>

  <main id="main">
{body}
  </main>

  <footer>
    <div class="wrap">
      <nav aria-label="Everything else">
        {foot}
      </nav>
      <p>Map data © <a href="https://www.openstreetmap.org/copyright">OpenStreetMap contributors</a>. The app screens show made-up plans and people.</p>
    </div>
  </footer>
</body>
</html>
""")


# Screens that play: a few seconds of the app being used (web/site/clip), over the still one.
CLIPS = {"plans", "hobbies", "area", "host", "came", "asking"}


def phone(name, alt):
    clip = f' data-clip="{name}"' if name in CLIPS else ""
    return f'<div class="screen"><span class="phone"{clip}><img src="/img/app-{name}.webp?v=2" alt="{alt}" width="680" height="1472" loading="lazy" decoding="async"></span></div>'


def row(name, alt, copy, flip=False):
    parts = [f'<div class="copy">{copy}</div>', phone(name, alt)]
    return f'        <div class="row{" flip" if flip else ""}">{"".join(parts[::-1] if flip else parts)}</div>'


def end(line, more=""):
    return f"""    <section class="end">
      <div class="wrap">
        <h2>{line}</h2>
        {more}<div class="go"><a class="btn" href="/get.html">Get the app</a><span class="small">Free, on Android. Open in Delhi and Mumbai.</span></div>
      </div>
    </section>"""


# ------------------------------------------------------------------ home
home = f"""    <section class="city js-city">
      <svg class="map" role="img" aria-label="Map of the city, with a point for each area Choicky knows"></svg>
      <div class="wrap">
        <h1>People to do things with.</h1>
        <p class="lede">Choicky is small plans in your part of town: chess in the park, a slow five, filter coffee. Two to twenty people, somewhere public.</p>
        <div class="go"><a class="btn" href="/get.html">Get the app</a><span class="small">Free, on Android. Open in Delhi and Mumbai.</span></div>
        <div class="finder">
          <div class="ask">
            <div class="seg" role="group" aria-label="City"><button type="button" data-city="mumbai" aria-pressed="true">Mumbai</button><button type="button" data-city="delhi_ncr" aria-pressed="false">Delhi NCR</button></div>
            <label class="sr" for="area">Find your area</label><input class="field" id="area" autocomplete="off" placeholder="Your area, like BKC or HKV">
          </div>
          <p class="said" aria-live="polite">This is the app's own map. Tap a place, or type what you call it.</p>
        </div>
      </div>
      <a class="credit" href="https://www.openstreetmap.org/copyright">© OpenStreetMap contributors</a>
    </section>

    <section class="band">
      <div class="wrap">
{row("plans", "The Plans tab in Mumbai: a map of Juhu and around, then Prithvi, then chai, on Friday, and Tennis-ball cricket at Shivaji Park on Sunday", '''
          <h2>What's on near you, this week.</h2>
          <p class="lede">Every plan is built around one hobby and one place. You see how far it is, how many are going, and why it might suit you.</p>
          <ul class="facts">
            <li><b>Only people going see the venue.</b> Everyone else sees the area.</li>
            <li><b>Nothing on?</b> The app has plans ready to host, right for the month and your part of town.</li>
            <li><b>Two people is a plan.</b> Twenty is the most.</li>
          </ul>
        ''')}
      </div>
    </section>

    <section class="band day">
      <div class="wrap quarter">
        <div>
          <h2>Fifteen minutes to kill?</h2>
          <p class="lede" style="margin-top:20px">A café wait, a market run, a queue at the bank. Put it up, and someone nearby can ask to come. You see who they are, and only a yes shows them the place.</p>
          <div class="kinds" role="group" aria-label="What you're doing"><button type="button" data-kind="cafe" aria-pressed="true">Café wait</button><button type="button" data-kind="market" aria-pressed="false">Market run</button><button type="button" data-kind="queue" aria-pressed="false">Queue</button><button type="button" data-kind="laundry" aria-pressed="false">Laundry</button><button type="button" data-kind="walk" aria-pressed="false">Walk</button></div>
          <div class="slip js-slip" aria-live="polite">
            <div class="body">
              <svg viewBox="0 0 68 68" aria-hidden="true"><circle cx="34" cy="34" r="27.5" fill="none" stroke="rgba(23,22,21,.2)" stroke-width="1.4"/><path class="arc" d="M34 61.5A27.5 27.5 0 0 1 6.5 34" fill="none" stroke="#245a8d" stroke-width="6" stroke-linecap="round"/><text class="mins" x="34" y="35" text-anchor="middle" dominant-baseline="central" font-weight="600" font-size="19" fill="#171615">15</text></svg>
              <div><b>Café wait</b><span class="when">Today, 5:30 to 5:45 pm</span><span class="where">Your area</span></div>
            </div>
            <div class="stub"><span>You</span><i>Not up yet</i></div>
          </div>
          <p class="more"><a href="/how.html#chores">How Chores works</a></p>
        </div>
        <div>
          <svg class="dial js-dial" viewBox="0 0 300 300" role="group" aria-label="The app's clock"></svg>
          <p class="small" style="margin-top:18px;text-align:center">This is the clock in the app. Turn it.</p>
        </div>
      </div>
    </section>

    <section class="band">
      <div class="wrap">
{row("trains", "Same train: the 8:30 am on the Western line towards Churchgate, with a switch for whether you take it", '''
          <h2>You're on the same train every morning.</h2>
          <p class="lede">So are they. Say which line you take and about when, and see how many people here take it too. At three, everyone on it is told, and one of you can suggest riding together.</p>
          <ul class="facts">
            <li><b>It's a number, never a name.</b></li>
            <li><b>We don't ask for your station.</b> That's where you live, or work.</li>
          </ul>
        ''', flip=True)}
      </div>
    </section>

    <section class="band">
      <div class="wrap">
        <div class="head"><h2>Then you put it away.</h2><p class="lede">It works if you go out. So it's built to run out of things to show you.</p></div>
        <div class="plain">
          <div><h3>No feed</h3><p>Discover shows up to 20 people at a time and 30 likes a day. Then it stops.</p></div>
          <div><h3>No score on show</h3><p>Turning up counts, quietly. Nobody can see it, including you. <a href="{RULES}">The rules are published.</a></p></div>
          <div><h3>No streaks</h3><p>Miss a month. Nothing happens.</p></div>
          <div><h3>No ads, no paying to be seen</h3><p>It's free, and your data isn't for sale.</p></div>
        </div>
      </div>
    </section>

{end("See who else is into it.")}"""
page("/", "index.html", "Choicky · People to do things with", "Small plans near you, built around the things you love doing, and company for the small stuff. Free on Android, open in Delhi and Mumbai.", home, ld=True,
     scripts='  <script src="/city.js?v=1" defer></script>\n')

# ------------------------------------------------------------------ how it works
how = f"""    <section class="page-head">
      <div class="wrap">
        <h1>How it works</h1>
        <p class="lede">You pick what you love, go to something small near you, and see the same people again. These are the app's real screens, filled in with made-up plans.</p>
      </div>
    </section>

    <section class="band" style="padding-top:0">
      <div class="wrap">
{row("hobbies", "Sign-up: What do you love doing?, with chess, books, running and cricket picked", f'''
          <h2>Pick what you love.</h2>
          <p class="lede">Your name, birthday, city, the parts of town you're usually in, and three to ten of {HOBBIES} hobbies. That's enough for Plans, so you're in within a minute or two.</p>
          <ul class="facts"><li><b>Rare ones count for more.</b> Two people into calligraphy matter more to each other than two people into films.</li></ul>
        ''')}
{row("area", "Hauz Khas on the map of Delhi NCR, with what it's known for, and an open mic to host there", '''
          <h2>Find your part of town.</h2>
          <p class="lede">Both cities are mapped, right out to their edges, by the names people use. Each area says what it's known for, where people meet, and what you could put on there this month.</p>
          <ul class="facts"><li><b>Say where you're usually around</b> and everything shows how far it is. Nobody else sees which areas are yours.</li></ul>
        ''', flip=True)}
{row("host", "Hosting Blankets at Sunder Nursery: a strip of days, a clock set to 2 pm, and a note to check the AQI", '''
          <h2>Join a plan, or put one on.</h2>
          <p class="lede">Joining is one tap. Hosting is a day, a time on the clock and a place, and the app has ideas with all of it filled in.</p>
          <ul class="facts"><li><b>It knows the season.</b> No morning runs in Delhi's winter air, and plans for the rain in Mumbai's.</li><li><b>Everyone going gets a group chat,</b> for running late and which gate.</li></ul>
        ''')}
{row("came", "After Sunday chess at Shivaji Park: Who came?, with Neel and Riya ticked", '''
          <h2>Say who came.</h2>
          <p class="lede">Afterwards, tick the people you saw. You count as there when others say so, so nobody can check themselves in, and nobody sees who ticked whom.</p>
          <ul class="facts"><li><b>People you've met come first,</b> in Discover and in which plans you're shown. That's how strangers turn into the usual lot.</li></ul>
        ''', flip=True)}
{row("matches", "Matches: a new match with Riya, and chats with Kabir, Meera and Neel", '''
          <h2>Get to know one of them.</h2>
          <p class="lede">Discover is for meeting one person rather than a group. It opens once you've added four photos and three short answers, because everyone in it has.</p>
          <ul class="facts"><li><b>Say what you're here for.</b> If it's new friends, people only looking to date never see you.</li><li><b>Ask a match along.</b> Any plan you're going to can be sent in the chat.</li></ul>
        ''')}
      </div>
    </section>

    <section class="band day" id="chores">
      <div class="wrap">
{row("asking", "A chore you've put up: thirty minutes of laundry, and Meera, 26, asking to come, with No and Yes, come", '''
          <h2>Chores: company for the small stuff.</h2>
          <p class="lede">Something you're doing anyway, for 15 minutes to an hour, today or tomorrow. People ask to come. You look at who they are and say yes or no.</p>
          <ul class="facts"><li><b>Only a yes shows the place.</b> A no isn't announced; they see that you're sorted.</li><li><b>Always public, always in the daytime.</b> Homes and hotel rooms are refused.</li><li><b>Nobody pays anybody.</b> Asking for money is a reason to report someone, and it's near the top of our list.</li></ul>
        ''')}
{row("trains", "Same train: three trains, each with how many people take it", '''
          <h2>Same train.</h2>
          <p class="lede">Your line, your direction, about when. You see how many people here take it, and at three everyone on it is told. It lapses by itself after 45 days.</p>
        ''', flip=True)}
      </div>
    </section>

    <section class="band">
      <div class="wrap">
{row("nudge", "The screen-time nudge: on, after 1 hour a day, with 1 hour 12 minutes used today", '''
          <h2>A nudge, if you want one.</h2>
          <p class="lede">Set a daily limit for social apps, from 30 minutes to 3 hours. Go past it, and Choicky sends one notification with a plan near you.</p>
          <ul class="facts"><li><b>It's off until you turn it on,</b> and nothing is ever blocked.</li><li><b>It stays on your phone.</b> What you use is never uploaded.</li></ul>
        ''')}
        <div class="head" style="margin-top:clamp(80px,11vw,150px)"><h2>How it decides what you see</h2><p class="lede">By what you share, how near it is, whether people you've met are going, and who turns up. It's all written down, with the numbers. <a href="{RULES}">Read the rules.</a></p></div>
      </div>
    </section>

{end("The first one's the hardest. Then you know someone.")}"""
page("/how.html", "how.html", "How Choicky works", "Pick what you love, join a small plan near you, say who came. And Chores: company for a café wait, a market run or the train.", how)

# ------------------------------------------------------------------ safety


def facts(*items):
    return '<ul class="facts">' + "".join(f"<li>{i}</li>" for i in items) + "</ul>"


safety = f"""    <section class="page-head" style="padding-bottom:0">
      <div class="wrap">
        <h1>Safety</h1>
        <p class="lede">Choicky is about meeting people in person. Here's what it does, what it doesn't, and how to look after yourself.</p>
        <div class="call">
          <a href="tel:112"><b>112</b>Police, fire and ambulance, anywhere in India</a>
          <a href="tel:181"><b>181</b>Women's helpline</a>
          <a href="tel:1930"><b>1930</b>Cyber crime and online fraud</a>
        </div>
      </div>
    </section>

    <section class="band">
      <div class="wrap">
        <div class="two">
          <div><h2>What Choicky does</h2>{facts(
            "<b>18 and over only.</b> The app won't create a profile with a younger birthday.",
            "<b>Plans are for public places,</b> and only people going see the venue.",
            "<b>A chore's place is shown only to people you say yes to.</b> Homes and hotel rooms are refused, and it's 6 am to 10 pm.",
            "<b>Women-only plans and chores,</b> which only women can see or join.",
            'You can <b>block or report anyone</b> from their profile. A block hides you from each other everywhere. Reports are answered within the times on the <a href="/grievances.html">grievances page</a>.',
            "<b>Friends means friends.</b> Say that's what you're here for, and people only looking to date never see you.",
            "<b>Location stays rough.</b> Others see whole kilometres. The areas you're usually around and the train you take are never shown to anyone.",
            "<b>Photos are cleaned.</b> Every upload is saved again without its location data.",
            '<b>No ads, and no selling your data.</b> <a href="/delete.html">Delete your account</a> any time.')}</div>
          <div><h2>What it doesn't</h2>{facts(
            "<b>No ID or background checks.</b> People are who they say they are, as far as we know.",
            "<b>Messages aren't end-to-end encrypted.</b> They're stored on our server so they can be delivered.",
            "<b>Nobody supervises plans.</b> Hosts run them themselves.")}
            <p class="lede" style="margin-top:28px">So meet in public, tell a friend where you're going, and leave whenever you like. You never owe anyone an explanation.</p></div>
        </div>
      </div>
    </section>

    <section class="band">
      <div class="wrap">
        <h2>Looking after yourself</h2>
        <div class="two">
          <div><h3>Before a plan</h3>{facts(
            "Look at it: a public place, a reasonable time, a clear activity. Skip anything that feels off.",
            "Keep chatting in Choicky until you've met. Being pushed to another app quickly is a warning sign.",
            "Tell a friend where you're going, when, and with whom.",
            "Arrange your own travel, and keep your phone charged.")}</div>
          <div><h3>Meeting one person, for a chore</h3>{facts(
            "Look at who's asking before you say yes. If the photos don't look like one real person, say no.",
            "Pick a place with staff in it: a café, a shop, a counter with a queue.",
            "Use <b>Tell a friend where you'll be</b>. It sends who, where and until when.",
            "<b>If anyone mentions money, leave,</b> and report them. It's never allowed.")}</div>
          <div><h3>When you're there</h3>{facts(
            "Stay in public. Don't go somewhere private with someone you've just met.",
            "Keep an eye on your drink and your things.",
            "Don't share your home address, workplace or bank details.",
            "Leave whenever you want, for any reason.")}</div>
          <div><h3>Online</h3>{facts(
            "<b>Never send money,</b> gift cards or crypto to anyone you met on Choicky, however good the story.",
            "Never share passwords or OTPs. Choicky will never ask for them.",
            "If someone threatens to share intimate photos, don't pay. Block them, keep the evidence, and report it to 1930 or <a href=\"https://cybercrime.gov.in\">cybercrime.gov.in</a>.")}</div>
          <div><h3>Afterwards</h3>{facts(
            "Say who came, honestly. It helps everyone know who turns up.",
            "If anything felt wrong, block and report the person from their profile. They won't know it was you.",
            "If you're in danger or a crime happened, call the police first: 112.")}</div>
        </div>
        <p class="more" style="margin-top:48px"><a href="/guidelines.html">Community guidelines</a></p>
      </div>
    </section>"""
page("/safety.html", "safety.html", "Safety · Choicky", "How Choicky keeps meeting people safer, what it doesn't do, how to look after yourself, and helplines in India.", safety)

# ------------------------------------------------------------------ get the app
qr = qrcode.QRCode(error_correction=qrcode.constants.ERROR_CORRECT_M, border=0)
qr.add_data(SITE + "/get.html"); qr.make(fit=True)
m = qr.get_matrix(); n = len(m)
qr_svg = f'<svg viewBox="0 0 {n} {n}" role="img" aria-label="QR code that opens this page on your phone" shape-rendering="crispEdges"><path d="' + "".join(
    f"M{x},{y}h1v1h-1z" for y, line in enumerate(m) for x, v in enumerate(line) if v) + '"/></svg>'

FAQ = [
 ("What is Choicky?", "An app for finding people to do things with. Pick what you love doing, join small plans near you built around those things, and the people you meet come first after that. There's also Chores, for company on a café wait, a market run or the train."),
 ("Who is it for?", "Anyone 18 or over who'd like more people to do things with: people new to a city, people whose friends have scattered, and people who find it hard to meet anyone new. A plan gives you a reason to be there and something to talk about."),
 ("Is it a dating app?", "Plans and Chores aren't. In Discover you say what you're here for, and if it's new friends, people only looking to date never see you. Some people are open to more, and that's up to them."),
 ("Is it free?", "Yes. No ads, no subscription, and nobody pays to be seen."),
 ("Which cities?", "Delhi and Mumbai, right out to their edges: Gurugram, Noida, Ghaziabad and Faridabad; Thane, Kalyan and Navi Mumbai. We open one or two at a time, because a meeting app with nobody in it is no use to anyone. Somewhere else? Sign up and say where, and we'll tell you when it opens."),
 ("Do I need photos?", "Not for Plans. To post a chore or ask to join one you need at least one, because it's one person meeting another. Discover needs four, and three short answers."),
 ("What does it know about where I am?", "What you choose to say: up to three areas you're usually around, and a train if you like. Nobody else sees either. If you share your phone's location it's rounded to about a kilometre, and others only ever see a distance."),
 ("Is it on Google Play or the App Store?", "Not yet. Choicky is in testing on Android, installed from this page. iPhone comes later."),
 ("Android says the app is from an unknown source.", 'That\'s standard for any app installed outside Google Play. Choicky\'s source code is public on <a href="https://github.com/idkthejayarora-jpg/choicky">GitHub</a>, and every APK is built there automatically.'),
 ('Android says "App not installed".', "Uninstall the Choicky you have, then install the new one and sign in. Test builds have been signed differently, and Android won't update an app across signatures. Your account is on the server, so nothing is lost."),
 ("Why would it ask for Usage Access?", "Only if you turn on the screen-time nudge. It lets Choicky see how long each social app was open today. That's read on your phone and never uploaded."),
 ("Is there a score?", f'Not one anyone can see, including you. People are ordered by the hobbies you share, whether you\'ve met, and who turns up. <a href="{RULES}">Every rule is published.</a>'),
]
faq = "\n          ".join(f"<details><summary>{q}</summary><p>{a}</p></details>" for q, a in FAQ)
get = f"""    <section class="page-head">
      <div class="wrap get">
        <div>
          <h1>Get Choicky</h1>
          <p class="lede">It's in testing, so it isn't on Google Play yet. On Android, you install it straight from here. It's free, and open in Delhi and Mumbai.</p>
          <div class="go"><a class="btn" href="{APK}"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 4v11m0 0-4.5-4.5M12 15l4.5-4.5M5 20h14"/></svg>Download for Android</a></div>
          <p class="small meta js-meta">Android 8.0 and up</p>
          <div class="js-platform" hidden><div class="qr">{qr_svg}<p>You're not on Android. Scan this with your Android phone to open this page there.</p></div></div>
        </div>
        <ol class="steps">
          <li><div><b>Download</b>Your browser may ask you to confirm.</div></li>
          <li><div><b>Allow the install</b>Open the file. If Android asks, let your browser install apps, then tap Install. That's normal outside Google Play.</div></li>
          <li><div><b>Sign up</b>Your name, birthday, city and three hobbies. A minute or two.</div></li>
          <li><div><b>Go to something</b>Join a plan this week. Or put one on.</div></li>
        </ol>
      </div>
    </section>

    <section class="band" id="faq" style="padding-top:0">
      <div class="wrap faq">
        <div class="head"><h2>Questions</h2><p class="lede">Something else? <a href="/grievances.html">Get in touch.</a></p></div>
        <div class="qa">
          {faq}
        </div>
      </div>
    </section>"""
page("/get.html", "get.html", "Get Choicky for Android", "Download Choicky for Android: free, in testing in Delhi and Mumbai. How to install it, and answers to common questions.", get, ld=True)

# What the pages say has to be what the app has.
assert len(__import__("re").findall(r'Hobby\("', (CORE / "Catalog.kt").read_text())) == HOBBIES, "the number of hobbies changed"
city.write(OUT)
print("wrote index.html, how.html, safety.html, get.html, city.js")
