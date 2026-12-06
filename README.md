# Choicky

*Plans and people around the things you like doing.*

Choicky is an Android app for meeting people through hobbies: a mix of a
hobby-first dating and friends app and a local plans app. It has a clean,
dark, Apple-style glass interface. Success means plans attended, not
minutes in the app, so there is no feed.

- **Plans.** The home tab. Small plans in your city this week (a Thursday
  climb, a Sunday chess table), filtered by kind of hobby. Join one, or host
  your own for 2 to 20 people. The venue is only shown to people who join.
- **People.** Six picks a day, chosen by shared hobbies. A profile is
  hobbies plus up to three prompt answers, no photos. You like one hobby or
  one answer, with an optional line of comment, and you have eight likes a
  day.
- **Chats.** When a like goes both ways, you can talk. There are no read
  receipts and no typing dots, so there's nothing to keep checking.
- **You.** Your profile as others see it, your account, and the screen-time
  nudge.
- **Screen-time nudge.** Optional. Choose a daily limit (30 minutes to 3
  hours) and Choicky sends one notification when the social apps on your
  phone (Instagram, YouTube, Reddit and 17 others) pass it, then a reminder
  every 30 minutes, at most 3 a day. The notification names your next plan
  if you have one. Nothing is blocked, and usage data never leaves the
  phone.

The social design, with the counter-arguments, safety and policy, is in
**[SOCIAL.md](SOCIAL.md)**, and the engine behind it is written up in
**[docs/social-engine.html](docs/social-engine.html)**. The app needs the
server below; without one, the welcome screen asks for a server address.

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
3. Install `apk/debug/app-debug.apk` on your phone. Allow "install unknown
   apps" for your browser or file manager when Android asks.

`apk/release/` holds a release build. It is only **signed**, and so
installable, once you add a signing key. See *Signing* below. The
**`smoke-screens`** artifact has screenshots from an emulator run of the
real app.

The app asks for nothing at first launch. Only if you turn on the
screen-time nudge (*You → Screen time*) does it ask for:

- **Usage access**: to read how long each social app was open today.
- **Notifications**: to send the nudge.

## Railway: the download page and the social API

Railway can't run an Android app, so `railway.json` builds one web service
from `server/Dockerfile`: the download page plus the social API
([SOCIAL.md](SOCIAL.md)).

```
railway.json        build server/Dockerfile, health check /healthz
server/             Ktor + Postgres API; also serves the download page
web/site/           the page; its buttons resolve to the latest release APK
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
5. Point the app at it. Either add a repository variable
   `CHOICKY_API_URL` = `https://<your-domain>` (*Settings → Secrets and
   variables → Actions → Variables*) so every APK built from then on has it,
   or type the address into the app: on the welcome screen when the build
   has none, or under *You → Settings → Server*.
6. To try sign-in before SMS is set up, set `OTP_DEV_MODE=true`: the app
   then shows the code on screen. Turn it off before anyone else joins.

| Variable | When | What it does |
|---|---|---|
| `DATABASE_URL` | for the API | The Railway reference to Postgres |
| `OTP_DEV_MODE` | testing only | `true` shows sign-in codes in the app instead of texting them. Anyone can then sign in as any number, so never turn it on with real users |
| `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN`, `TWILIO_FROM` | real sign-in | Sends codes by SMS through Twilio. Indian numbers need DLT registration first (SOCIAL.md §4) |
| `REVIEW_LOGIN` | Play review | A fixed `number:code` pair, such as `+910000000000:246810`, for the Play reviewer |
| `APP_TIMEZONE` | optional | When "today" starts for daily picks and likes. Default `Asia/Kolkata` |

CI builds the same image on every push. It checks that the image serves the
page without a database, and the API with one.

Releases are public because the repository is public. They are only created
by pushes to `main`, never by branch builds.

## Build locally

You need JDK 17 and the Android SDK (API 36). Android Studio provides both.

```bash
./gradlew :core:test           # shared-code unit tests (pure JVM, fast)
./gradlew :app:assembleDebug   # → app/build/outputs/apk/debug/app-debug.apk
```

## Signing (for sharing or Google Play)

```bash
keytool -genkeypair -v -keystore choicky.jks -alias choicky \
  -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 choicky.jks > choicky.jks.b64     # macOS: base64 -i choicky.jks
```

Add these repository secrets under *Settings → Secrets and variables →
Actions*:

| Secret | Value |
|---|---|
| `CHOICKY_KEYSTORE_B64` | contents of `choicky.jks.b64` |
| `CHOICKY_KEYSTORE_PASSWORD` | keystore password |
| `CHOICKY_KEY_ALIAS` | `choicky` |
| `CHOICKY_KEY_PASSWORD` | key password |

The next run then produces a signed `app-release.apk` and the
`app-release.aab` that Google Play needs. Back up the keystore: you can't
publish updates without it. Never commit it (it is in `.gitignore`).

## Architecture

```
core/   Pure Kotlin, no Android, shared by the app and the server: the social
        API types and limits, the hobby catalogue, the screen-time nudge rules
        and the usage-event maths. Unit-tested on the JVM.
app/    Android + Jetpack Compose.
  ui/         Android-free Compose UI (also renders on desktop for previews):
              theme, glass components, icons, the welcome and sign-in flow,
              the tabs (Plans, People, Chats, You) and the nudge settings.
  net/        Social client: state, actions, and a java.net HTTP client. No
              Android imports, so the server's tests drive it end to end.
  platform/   Permissions, the installed social apps, the usage-events reader,
              nudge settings, session storage, and HazeGlass (real backdrop
              blur on Android 12+).
  service/    The nudge: an inexact 15-minute alarm and its receiver.
server/       Social API (Ktor + Postgres): profiles, plans, daily picks, likes,
              matches, chat, blocking, reports. It compiles core's sources, so
              the app and the server share one set of types and limits.
scripts/ci/   Emulator smoke test (welcome, sign-in against an unreachable
              server, and the nudge notification).
web/site/     Download page, served by the server on Railway.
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
- **Glass without the battery bill.** Panels blur a still backdrop at half
  resolution; older phones get a solid tint instead.
- **Screen time stays on the phone.** Usage is read on the device and never
  sent anywhere. The server only receives what you put on your profile,
  your plans, likes and messages. The session token is excluded from cloud
  backup, and release builds allow HTTPS only.
- **Usage is measured from raw events**, rather than from Android's daily
  usage buckets, which mis-split sessions across midnight.

## Licences

No licence file is included yet. Choose one before making the source public. The typeface is Inter by Rasmus Andersson (SIL Open
Font License), subset for size; see `licenses/`.
