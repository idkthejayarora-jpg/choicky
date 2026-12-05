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

## The download page (Railway)

Railway hosts web services. It can't run an Android app, and a Gradle repo
with no web server fails to deploy there. So the repo includes a small static
download page in `web/`, and `railway.json` tells Railway to build it:

```
railway.json         build web/Dockerfile, health check /healthz
web/Dockerfile       nginx serving web/site/ and the Inter fonts on $PORT
web/site/index.html  the page; its buttons resolve to the latest release APK
```

To deploy it:

1. **Merge this work into `main`**, or switch the branch the Railway service
   deploys from in its settings. Railway only sees the branch it watches.
2. Railway picks up `railway.json` and builds the Dockerfile. In the
   service's networking settings, generate a public domain.
3. The first push to `main` that passes CI creates a release, and the page's
   Download button then serves that APK directly. Until a release exists,
   the button opens the Releases page.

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
              theme, glass components, icons, rings and charts, Yori, screens.
  data/       GameStore: one StateFlow, mutex-guarded, atomic JSON on disk.
  platform/   Permissions, launchable-app catalogue, UsageStats reader, and
              HazeGlass (real backdrop blur on Android 12+).
  service/    Guardian foreground service (polls usage events, raises the Gate,
              finishes focus rounds) + boot receiver.
  gate/       GateActivity, the full-screen interception.
  widget/     Home-screen rings widget (RemoteViews, redrawn on change).
scripts/ci/   Emulator smoke test (installs, onboards, checks the Gate).
web/          Static download page, deployed on Railway.
```

Design choices worth knowing:

- **No AccessibilityService.** Google Play restricts those to accessibility
  tools. Foreground-app detection uses `UsageStatsManager` events instead,
  which costs about 1 second of latency.
- **No `QUERY_ALL_PACKAGES`.** App lists come from launcher `<queries>`.
- **Glass without the battery bill.** Panels blur a still backdrop at half
  resolution; older phones get a solid tint instead.
- **No internet permission.** All state lives in one JSON file in app
  storage.
- **Day totals are re-measured from raw events** at midnight rollover, rather
  than taken from Android's daily usage buckets, which mis-split sessions.

## Licences

No licence file is included yet. Choose one before making the source public. The typeface is Inter by Rasmus Andersson (SIL Open
Font License), subset for size; see `licenses/`. All characters, places and story are original to this project.
