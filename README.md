# Choicky

*Plans and people around the things you like doing.*

Choicky is an Android app for meeting people through hobbies: a mix of a
hobby-first dating and friends app and a local plans app. It has a quiet,
dark, flat interface: cream on near-black, one typeface and one peach accent
([docs/brand.md](docs/brand.md)).

**Launching it:** [LAUNCH.md](LAUNCH.md) is the plan: what's ready, what only
the owner can do, and in what order.

- **Your profile.** Email and password, then five questions (name, birthday,
  gender, city and **3 to 10 hobbies**) and you're in, on Plans. Discover asks
  the rest when you open it: who you want to meet, what you're looking for,
  religion (optional), **4 to 6 photos** and **3 prompts**. Nobody appears in
  Discover until all of it is done.
- **Discover.** A swipe deck. Drag a card right to like, left to pass, or
  use the buttons; tap a photo's edges to flip through photos, or its
  lower part for the whole profile. People who share your hobbies come
  first, and a rare shared hobby (pottery) counts for more than a common
  one (cafés), and the deck doesn't deal the same hobby in a row. A card may say
  one true thing about the two of you ("You're two of 4 people here into
  pottery"). Thirty likes a day; passing is never limited, the last pass can be
  taken back, and people you passed come round again after 45 days.
- **Filters.** Who you want to meet, age, distance, what they're looking
  for and religion. Filters apply both ways: you only see people whose own
  filters include you.
- **Match.** When a like goes both ways, both faces swing in and overlap
  like the logo, and you can send a message straight away.
- **Plans.** Small plans in your city this week (a Thursday climb, a Sunday
  chess table). Join one, or host your own for 2 to 20 people. The venue
  is only shown to people who join. Women can host **women-only plans**,
  which only women can see or join. When there are many, a few are picked for
  you with the reason ("Someone you've met is going"). People on a plan have a
  **group chat**.
- **Sparks.** For a hobby people here share and nobody is hosting, say "I'm in".
  At three there's a group, everyone in is told, and someone picks a time.
- **Passport.** A stamp for each hobby you turned up for, from plans other
  people saw you at. No points, no streak, and only you see it.
- **Who came?** After a plan starts, everyone on it ticks who they saw.
  People who turn up rank higher in Discover, people met at a plan rank
  near the top ("Met at Thursday bouldering"), and a match made with
  someone from a plan counts for more. A hidden credit score, built only
  from showing up, scales how much shared hobbies count. How every number
  works is in **[docs/matchmaking.md](docs/matchmaking.md)**.
- **Matches.** New matches, then conversations. No read receipts and no
  typing dots, so there's nothing to keep checking.
- **Screen-time nudge.** Optional. Choose a daily limit (30 minutes to 3
  hours) and Choicky sends one notification when the social apps on your
  phone (Instagram, YouTube, Reddit and 17 others) pass it, then a reminder
  every 30 minutes, at most 3 a day. The notification names your next plan
  if you have one. Nothing is blocked, and usage data never leaves the
  phone.

The social design, with the counter-arguments, safety and policy, is in
**[SOCIAL.md](SOCIAL.md)**, and the engine behind it is written up in
**[docs/social-engine.html](docs/social-engine.html)**. The app talks to
the server below. Its address is built into the APK (`CHOICKY_API_URL`);
there is no server setting in the app. A build without one says so on its
welcome screen.

The app started as a gamified screen-time reducer. [PLAN.md](PLAN.md)
records that design and why it was replaced.

## Get the APK

**Releases.** Every push to `main` that passes the emulator smoke test is
published under **Releases** as `choicky.apk`. The download page (below)
always links to the newest one.

**Any branch.** Every push also builds the app on GitHub Actions:

1. Open the repo's **Actions** tab and pick the latest green **Build APK**
   run.
2. Download the **`choicky-apk`** artifact (a zip).
3. Install `apk/site/debug/app-site-debug.apk` on your phone. Allow "install unknown
   apps" for your browser or file manager when Android asks.

`apk/site/release/` holds the release build the website offers, and
`bundle/playRelease/` the bundle for Google Play. Without your signing key (see
*Signing* below) the APK is signed with a key made for that one build, so the
next one can't install over it; `signing.txt` says which it was. The
**`smoke-screens`** artifact has screenshots from an emulator run of the
real app.

The app asks for nothing at first launch. It asks when a feature needs it:

- **Photos**: through Android's photo picker, so it only ever sees the
  photos you choose.
- **Approximate location** (optional): when you tap *Use my location* for
  distances. It's rounded to about a kilometre on the phone.
- **Usage access** and **notifications**: only if you turn on the
  screen-time nudge (*Profile → Screen-time nudge*).

## Railway: the download page and the social API

Railway can't run an Android app, so `railway.json` builds one web service
from `server/Dockerfile`: the download page plus the social API
([SOCIAL.md](SOCIAL.md)).

```
railway.json        build server/Dockerfile, health check /healthz
server/             Ktor + Postgres API; also serves the download page
web/site/           the site: four pages (Home, How it works, Safety, Get the app);
                    the policies, contact, account deletion and licences are in the
                    footer. The app links to the policies from Profile and sign-up.
                    The download button resolves to the latest release APK
web/pages/make.py   writes the four pages and runs city.py
web/pages/city.py   reads both cities' maps out of the app's source into city.js
web/pages/og.js     draws the picture a shared link shows (img/og.jpg)
web/site/clip/      six clips of the app being used, under five seconds each, as mp4 and
                    webm. They play once, when you reach them, over the still picture;
                    with motion turned off or data saving on, the picture is all there is
web/film/           a 34-second film of an older version of the app, not on the site any
                    more; node web/film/render.js re-renders it
web/film/reels/     two 30-second Instagram reels, one on Chores and one on the whole app: the
                    presenter cut out of the street, the app's own screens, glass captions.
                    prep/prep.sh makes what they need from the clips, render.js draws them,
                    sound.py scores them. The clips aren't here: this repo is public
brand/              the mark: node brand/make.js draws every version of it, for the
                    app, the site, the film and the stores (see docs/brand.md)
```

To deploy it:

1. **Merge this work into `main`**, or switch the branch the Railway service
   deploys from in its settings. Railway only sees the branch it watches.
2. In the service's networking settings, generate a public domain. Without
   a database, the service serves the download page and the API answers
   503, so it is safe to deploy before step 3.
3. Add Postgres to the project (*New → Database → PostgreSQL*). In the
   service's *Variables*, set `DATABASE_URL` to `${{Postgres.DATABASE_URL}}`.
   The server creates its tables when it starts.
4. Open `https://<your-domain>/api/health` and check that it shows
   `"database":"ok"`.
5. **Point the app at it**: CI bakes `https://choicky-production.up.railway.app`
   into every APK. For another domain, add a repository variable
   `CHOICKY_API_URL` = `https://<your-domain>` (*Settings → Secrets and
   variables → Actions → Variables*); builds after that talk to it. Each
   release's notes say which server its APK talks to and whether that
   server and its database were up when it shipped.

| Variable | When | What it does |
|---|---|---|
| `DATABASE_URL` | for the API | The Railway reference to Postgres |
| `APP_TIMEZONE` | optional | When "today" starts for the daily like limit. Default `Asia/Kolkata` |
| `OPEN_CITIES` | optional | Cities taking new people, by id: `delhi_ncr,mumbai` unless you say otherwise. Adding one opens it without an app update, and emails everyone waiting for it. Ids are in `Catalog.kt` |
| `ADMIN_TOKEN` | before launch | Opens the admin console at `/admin` (at least 24 characters). Without it the console stays off, and nobody can decide reports |
| `RESEND_API_KEY`, `MAIL_FROM` | before launch | Email through [Resend](https://resend.com): forgotten passwords, and confirming an address before hosting. `MAIL_FROM` is an address on a domain you've verified there, like `Choicky <hello@choicky.app>`. Without them nobody can reset a password, and hosting asks for nothing |
| `FCM_SERVICE_ACCOUNT` | for push | The Firebase service account's JSON key, whole. Without it, phones hear news from their own check, about every 15 minutes |
| `ANDROID_CERT_SHA256` | with a permanent key | The SHA-256 fingerprint of the app's signing certificate (and Google Play's, comma-separated), so shared plan links open in the app without asking |

**The site.** Drawn like the app ([docs/brand.md](docs/brand.md)): flat, one typeface,
one accent. The home page opens on the app's own map, and Chores is the app's clock, both
in `site.js`. It never shows invented people, numbers or stories as if they were real: the
app screens in `img/app-*.webp` and `clip/` are the app's own, filled with made-up plans, and the footer says so.
Edit `web/pages/make.py` and run `python3 web/pages/make.py web/site` to change the four
pages. Run it too when the app's areas, train lines or hobbies change.

**Admin console.** Open `https://<your-domain>/admin` on a computer and paste
`ADMIN_TOKEN`. It shows the server's and database's health, sign-ups,
activity, matches, plans and reports over time, and tables of people, plans
and reports with CSV export. **Launch gates** on
the first page measure what [LAUNCH.md](LAUNCH.md) decides on. **Reports** is a
queue, most serious first: dismiss,
uphold or suspend. Suspending signs someone out, hides them everywhere, cancels
their plans and keeps their address from signing up again, and can be undone;
deleting can't. It can also remove a photo. Everything is logged. It shows how
many messages exist, never their contents, except a conversation its own
reporter chose to send. In Chrome or
Edge, *Install page as app* gives it its own desktop window.

Photos are stored in Postgres, re-encoded by the server (which also drops
any location tags). That is fine for a pilot; past a few thousand people,
move them to object storage.

**Push notifications.** Off until you make a Firebase project, which is free. Google carries
only a knock ("there's news"), never who or what: the phone then asks this server.

1. At [console.firebase.google.com](https://console.firebase.google.com), create a project.
   Say no to Analytics; nothing here uses it.
2. Add an Android app with the package name `com.choicky.app`. Skip the config file it offers.
3. In *Project settings → General*, copy the **Project ID** and **Web API key**, and the
   app's **App ID**. In *Cloud Messaging*, copy the **Sender ID**. Add them on GitHub under
   *Settings → Secrets and variables → Actions → Variables* as `FCM_PROJECT_ID`,
   `FCM_API_KEY`, `FCM_APP_ID` and `FCM_SENDER_ID`. They ship inside every app, so they
   aren't secret.
4. In *Project settings → Service accounts*, generate a new private key. **That file is a
   secret**: paste its whole contents into Railway as `FCM_SERVICE_ACCOUNT`, and nowhere else.
5. The next build from `main` has push on. In
   [Google Cloud](https://console.cloud.google.com/apis/credentials), restrict the API key to
   the package name and your signing key's SHA-1.

**Testing against another server.** Debug builds accept the address as an
intent extra, and so does the `smoke` build, which is the release (optimised, not
debuggable) that the emulator test runs on and that is never published:
`adb shell am start -n com.choicky.app.debug/com.choicky.app.MainActivity --es server http://10.0.2.2:8080`
(an empty value goes back to the built-in one). Release builds ignore it.

CI builds the same image on every push. It checks that the image serves the
page without a database, and the API with one.

Releases are public because the repository is public. They are only created
by pushes to `main`, never by branch builds.

## Build locally

You need JDK 17 and the Android SDK (API 36). Android Studio provides both.

```bash
./gradlew :core:test               # shared-code unit tests (pure JVM, fast)
./gradlew :app:assembleSiteDebug   # → app/build/outputs/apk/site/debug/app-site-debug.apk
```

There are two flavours of one app. **`site`** is the APK from the website, which
updates itself from this repository's releases. **`play`** is for Google Play,
which updates it; its policy forbids an app that updates itself, so that build
has neither the updater's code nor the permission to install packages, and CI
fails if either appears.

The server's tests need a Postgres to wipe:

```bash
TEST_DATABASE_URL=postgresql://user:pass@localhost:5432/choicky_test ./gradlew -p server test
```

## Signing (for sharing or Google Play)

```bash
keytool -genkeypair -v -keystore choicky.p12 -storetype PKCS12 -alias choicky \
  -keyalg RSA -keysize 4096 -validity 10950
base64 -w0 choicky.p12 > choicky.p12.b64     # macOS: base64 -i choicky.p12
```

Add two repository secrets under *Settings → Secrets and variables →
Actions*:

| Secret | Value |
|---|---|
| `CHOICKY_KEYSTORE_B64` | contents of `choicky.p12.b64` |
| `CHOICKY_KEYSTORE_PASSWORD` | the keystore password |

The key alias defaults to `choicky`, and the key password to the keystore
password (a PKCS12 keystore has one password). `CHOICKY_KEY_ALIAS` and
`CHOICKY_KEY_PASSWORD` override them for a keystore made differently.

`choicky.p12.b64` is one long line of about 5,700 characters. If the build warns
that the key is unreadable, something else was pasted (a password, or the file's
name).

The next run then produces a signed `app-site-release.apk` and the
`app-play-release.aab` that Google Play needs. Back up the keystore: you can't
publish updates without it. Never commit it (`*.jks`, `*.p12` and `*.keystore` are in `.gitignore`).

## Architecture

```
core/   Pure Kotlin, no Android, shared by the app and the server: the social
        API types and limits, the hobby catalogue, Delhi and Mumbai (areas, places,
        plan ideas, seasons, trains and the map's outlines), the screen-time nudge rules
        and the usage-event maths. Unit-tested on the JVM.
app/    Android + Jetpack Compose.
  ui/         Android-free Compose UI (also renders on desktop for previews):
              theme, a small iOS-style kit, icons, sign-up, the profile
              builder, the tabs (Discover, Plans, Chores, Matches, Profile), chats
              with a match and on a plan, sparks and the passport, the filters
              sheet, the match moment and the nudge settings.
  net/        Social client: state, actions, and a java.net HTTP client. No
              Android imports, so the server's tests drive it end to end.
  platform/   Permissions, photo picking and re-encoding, approximate
              location, the photo cache, the installed social apps, the
              usage-events reader, nudge settings and session storage.
  service/    The nudge: an inexact 15-minute alarm and its receiver; reminders;
              the check for news, and push, which runs it at once.
server/       Social API (Ktor + Postgres): email accounts, photos, profiles,
              filters, the ranked deck, swipes, matches, chat, plans and their
              group chats, sparks, chores, push, blocking, reports and moderation, email codes. It compiles core's sources, so the app and
              the server share one set of types and limits.
scripts/ci/   Emulator smoke test: against the real server, signs up, builds
              a profile, matches by swiping, chats, joins plans and talks on
              one; then the nudge.
web/site/     Download page, served by the server on Railway.
web/film/     The film: one HTML timeline over real app screens, lit like a
              scene (a beam with dust, sweeps of light that reveal each line,
              blooms and focus pulls between scenes, film grain), rendered
              frame by frame with Playwright and encoded with ffmpeg. Its
              score and sound (sound.py) are synthesised on the same timeline
              with numpy and scipy: no samples, nothing to license.
```

Design choices worth knowing:

- **A nudge, not a block.** The app used to cover "Hollow" apps with a
  full-screen Gate. That needed overlay permission and a foreground service
  polling every second. The nudge needs neither: an inexact alarm checks
  about every 15 minutes, which also means a nudge can arrive up to about
  15 minutes after you pass the limit.
- **No `QUERY_ALL_PACKAGES`.** The app can only see the 20 social apps the
  nudge counts, listed in the manifest's `<queries>`. A test keeps that list
  in step with the catalogue in `core`.
- **Swipes that never wait.** A thrown card leaves on its own animation and
  the next card is live at once, so fast swiping never queues behind an
  animation. The like is sent optimistically and the card comes back if
  the server refuses it.
- **Matching is per pair, under a lock.** Two people liking each other in
  the same instant still match: swipes between a pair take a Postgres
  advisory lock, and a test races eight pairs to prove it.
- **Screen time stays on the phone.** Usage is read on the device and never
  sent anywhere. The server only receives what you put on your profile,
  your photos (re-encoded on the phone, so no camera or GPS tags), your
  location rounded to about a kilometre if you share it, your plans,
  swipes and messages. The session token is excluded from cloud
  backup, and release builds allow HTTPS only.
- **Usage is measured from raw events**, rather than from Android's daily
  usage buckets, which mis-split sessions across midnight.

## Licences

No licence file is included yet. Choose one before making the source public. The typeface is Inter by Rasmus Andersson (SIL Open
Font License), subset for size; see `licenses/`.
