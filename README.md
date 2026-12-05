# Choicky

*Every urge is a choice.*

Choicky is an Android app that turns cutting screen time into an RPG, with
an anime companion and a clean, dark, Apple-style glass interface. You don't level up by tapping around inside Choicky. You level up by
**not** opening the apps that drain you, by doing focused work, and by
building real-life skills. Everything runs on the device; nothing is
collected.

- **The Gate 門.** Open a "Hollow" app (one you picked) and a breathing screen
  covers it. Turn back for XP, do a 30-second micro-quest, spend Ki to buy a
  few minutes (each unlock costs more), or wait out a 45-second emergency
  override. The breathing delay grows with every repeat visit that day.
- **Focus 道.** Focus rounds against named foes, 50+ minute Raids, and a
  weekly boss with 300 focus-minutes of HP that resets every Monday.
- **Training and Skill Paths 技.** Twelve real-world actions feed six stats:
  集 Focus, 知 Intellect, 体 Vitality, 心 Spirit, 創 Craft and 絆 Bond. Seven
  21-check-in programmes cover reading, movement, meditation, language,
  craft, mornings and relationships.
- **Quests 任.** Three a day (build, live, hold back), plus a fixed-reward
  Trial Chest.
- **Yori.** An original spirit-fox companion, drawn entirely in code. It
  evolves only through focus minutes and reacts to how your day is going.
- **Today and Insights 録.** Activity rings (Focus, Train, Quests), a Screen
  Time-style card for your Hollow apps, your real 7-day baseline from
  Android's usage data, week-over-week change, and an original story that
  unlocks as you rank up from E to S. A home-screen widget shows the rings
  without opening anything.

The full design, including the psychology, the counter-arguments, the
roadmap, the Play-policy risks and the publishing checklist, is in
**[PLAN.md](PLAN.md)**.

**Choicky Social** is a hobby-first social layer, in the tabs **Plans**,
**People** and **Chats**: hobby profiles, small plans to do things together
in your city this week, six daily picks, and likes that point at one hobby
or one answer. It is designed so that success means plans attended, not
minutes in the app. There is no feed. The design, the counter-arguments,
safety and policy are in **[SOCIAL.md](SOCIAL.md)**. It needs the server
below; without one, the social tabs explain how to connect and the rest of
the app works as before. Screen-time data never leaves the phone.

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

On first launch, grant:

- **Usage access**: required. It is how Choicky sees which app is open and
  measures screen time.
- **Display over other apps**: lets the Gate appear over a Hollow app.
- **Notifications**: the focus timer and victory alerts.

On Xiaomi, Huawei, Oppo and some Samsung phones, also exempt Choicky from
battery optimisation (Settings → *Battery*), or the system may stop the
Guardian.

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
   or type the address into the app under *You → Settings → Social*.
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
./gradlew :core:test           # game-engine unit tests (pure JVM, fast)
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
core/   Pure Kotlin, no Android. The whole game: XP curve, ranks, Ki economy,
        Gate rules, focus sessions, quests, skill paths, streaks, story, and
        the usage-event maths. Unit-tested on the JVM.
app/    Android + Jetpack Compose.
  ui/         Android-free Compose UI (also renders on desktop for previews):
              theme, glass components, icons, rings and charts, Yori, screens,
              and the social tabs (Plans, People, Chats, You).
  net/        Social client: state, actions, and a java.net HTTP client. No
              Android imports, so the server's tests drive it end to end.
  data/       GameStore: one StateFlow, mutex-guarded, atomic JSON on disk.
  platform/   Permissions, launchable-app catalogue, UsageStats reader, and
              HazeGlass (real backdrop blur on Android 12+).
  service/    Guardian foreground service (polls usage events, raises the Gate,
              finishes focus rounds) + boot receiver.
  gate/       GateActivity, the full-screen interception.
  widget/     Home-screen rings widget (RemoteViews, redrawn on change).
server/       Social API (Ktor + Postgres): profiles, plans, daily picks, likes,
              matches, chat, blocking, reports. It compiles core's sources, so
              the app and the server share one set of types and limits.
scripts/ci/   Emulator smoke test (installs, onboards, checks the Gate).
web/site/     Download page, served by the server on Railway.
```

Design choices worth knowing:

- **No AccessibilityService.** Google Play restricts those to accessibility
  tools. Foreground-app detection uses `UsageStatsManager` events instead,
  which costs about 1 second of latency.
- **No `QUERY_ALL_PACKAGES`.** App lists come from launcher `<queries>`.
- **Glass without the battery bill.** Panels blur a still backdrop at half
  resolution; older phones get a solid tint instead.
- **The network is for Choicky Social only.** The game, screen time, Hollow
  apps and Gate history live in one JSON file in app storage and are never
  sent anywhere. The server only receives what you put on your social
  profile, your plans, likes and messages. The session token is excluded
  from cloud backup, and release builds allow HTTPS only.
- **Day totals are re-measured from raw events** at midnight rollover, rather
  than taken from Android's daily usage buckets, which mis-split sessions.

## Licences

No licence file is included yet. Choose one before making the source public. The typeface is Inter by Rasmus Andersson (SIL Open
Font License), subset for size; see `licenses/`. All characters, places and story are original to this project.
