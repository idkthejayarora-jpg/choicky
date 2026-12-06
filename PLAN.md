# Choicky: product and game-design plan (superseded)

> **This design is no longer in the app.** Version 0.3.0 removed the game:
> the Gate, focus rounds, quests, Skill Paths, ranks, Ki and the companion.
> Choicky is now a hobby social app, described in [SOCIAL.md](SOCIAL.md).
> The only screen-time feature left is an optional notification when social
> apps pass a daily limit (SOCIAL.md §3). The code this file refers to, such
> as `Balance.kt`, has been deleted. The file is kept as the record of the
> original design.

This is the design brief for Choicky: what each "sector" of the app does, why
it is built that way, where the design can fail, and how to tell whether it
works. The numbers below are the ones in `core/…/Balance.kt`. If you change one,
change both.

---

## 0. Pressure-testing the premise

**The core paradox.** A gamified app can easily become one more screen to
check. If Choicky pays XP for *being inside Choicky*, it turns into a slower
Instagram with better values. So the main rule is:

> **XP comes from time away from the screen, not from time in the app.**

The app should take under 5 minutes a day: start a focus round, log what you
did, claim quests in the evening. Every sector below is checked against that
rule.

**Counter-arguments considered, and how the design answers them:**

| Objection | Holds? | Response in the design |
|---|---|---|
| *Extrinsic rewards crowd out intrinsic motivation* (overjustification; Deci, Koestner & Ryan 1999 meta-analysis) | **Partly.** Expected, tangible rewards for activities you already enjoy do lower later free-choice interest. | XP is framed as *feedback on competence*, not payment. Reading 10 pages earns 25 XP, which is not worth gaming. Skill Paths end in a **title** (identity), not a currency dump. Plan to **taper** rewards after graduation (see §6). |
| *Self-reported actions can be faked* | **Yes.** | Daily caps per action (1–3), modest XP. The only person you can cheat is yourself. There is deliberately no anti-cheat; the real metric (measured Hollow minutes) cannot be self-reported. |
| *Friction gets bypassed: you'll revoke the permission or uninstall* | **Yes, eventually.** Commitment devices work only while you keep consenting. | The Gate costs a few seconds, not a lockout. A 45-second emergency override always exists, so there is never a reason to rage-uninstall. Breathing delay escalates per repeat visit, so the friction scales with the compulsion, not with normal use. |
| *You'll just move to another app (substitution)* | **Yes, and it is the biggest blind spot.** Cut Instagram and the browser absorbs the time. | Insights tracks **total screen time** as well as Hollow time, so substitution shows up. Website-level blocking would need an AccessibilityService or a local VPN, and both are Play-policy minefields (§7). Add the browser to Hollow apps if it becomes the leak. |
| *Streaks cause anxiety, and one miss triggers a binge* (the "what-the-hell" effect, Polivy & Herman) | **Yes.** | **Streak shields**: earn one per 7 clean days, hold up to 3, and they auto-absorb a missed day. The weekly boss resets every Monday (fresh-start effect, Dai, Milkman & Riis 2014), so a bad week never compounds. |
| *Buying feed time with Ki makes the feed a prize* | **Yes, a real risk.** Using screen time as a reward raises its perceived value. | The "buy" price rises with each unlock (×1.5, ×2, …), doubles when over budget and doubles again at bedtime, so it reads as a tax, not a treat. The copy never calls it a reward. **Open question:** remove "buy" entirely after graduation. |
| *Variable rewards are what make feeds addictive; don't copy them* | **Agreed.** | No random loot. The trial chest pays a fixed, known amount. Surprise comes only from story chapters, which are finite and unlock by level. |
| *An anime companion is a dark-pattern guilt-trip (cf. a sad mascot)* | **Partly.** | Yori's moods respond to the day, but Yori is **never** shown as sad because of you, and the companion lines never shame. "Low" mood is tired, not hurt. Guilt drives relapse cycles; competence drives retention. |

**What would change the plan:** if after 4 weeks of use, Hollow minutes are
not at least 25–30% under the 7-day baseline, *or* total screen minutes are flat
(pure substitution), then the Gate is not working and the next step is
stronger friction (fixed daily caps per app), not more game content.

---

## 1. The loop

```
           ┌─────────────────────────── DAILY ───────────────────────────┐
 morning → │ 3 quests drawn (Focus · Real-world · Restraint)              │
           │   ↓                                                          │
  urge  →  │ GATE  ─ resist → +XP/Ki, home   ─ micro-quest → +stat       │
           │       ─ buy minutes (Ki, rising)  ─ override (45 s, 5 min)   │
           │   ↓                                                          │
  work  →  │ DOJO focus round → XP + Ki + weekly-boss damage              │
           │   ↓                                                          │
  life  →  │ TRAINING log (read / walk / call …) → stat XP               │
           │ SKILL PATH check-in (21 per path)                            │
           │   ↓                                                          │
 8 PM   →  │ restraint quests become claimable → TRIAL CHEST if all 3     │
 midnight→ │ ROLLOVER: re-measure day, streak/shield, clean-day bonus     │
           └──────────────────────────────────────────────────────────────┘
 WEEKLY : boss with 300 focus-minute HP, resets Monday
 MONTHLY: rank-ups (E→S), companion evolution, story chapters
 ~66 DAYS: S-rank pacing ≈ median habit-automaticity time (Lally et al. 2010)
```

---

## 2. The sectors

Each sector lists its **purpose**, **mechanic**, the **lever** it pulls, how it
**fails**, and its **status** in this build.

### Sector 1: The Gate 門 (restraint, the core)

- **Purpose.** Break the *automatic* open, the thumb reaching for the app
  before you decide. The aim is not to forbid the app but to put a decision
  back in the loop.
- **Mechanic.** The Guardian service polls OS usage events about once a
  second while the screen is on. When a **Hollow app** (one you chose) comes
  to the foreground, the Gate covers it:
  1. A breathing ring with a delay of `base + 4 s × opens today`, capped at
     30 s. The first open is cheap; the eighth is not.
  2. Choices: **Turn back** (resist), a **micro-quest** (water, squats,
     breaths), **buy minutes** with Ki, or **break the seal** (45 s wait, then
     5 minutes).
- **Rewards.** Resisting pays 15 XP + 3 Ki for the first 5 a day, 7 XP for
  the next 5, then 0. The taper stops anyone farming XP by tapping
  Instagram on purpose.
- **Lever.** Friction interventions are among the best-supported tools here.
  In a six-week field study of the "one sec" app (Grüning et al., *PNAS*
  2023), a short breathing delay cut attempts to open the target apps by
  roughly half, and in about a third of attempts the user closed the app
  instead of continuing. *Treat those as approximate: they come from one
  study of one app with self-selected users.*
- **Failure modes.**
  - Delay fatigue, where you learn to wait it out mindlessly. Mitigations:
    escalating delay, a rotating mentor line, and the app's minutes-today
    shown on the Gate.
  - OEM battery killers stopping the service (Xiaomi, Huawei, some Samsung).
    Mitigation: a battery-optimisation shortcut in Settings, and BOOT +
    package-replaced restart.
  - Detection lag of about 1–2 s on some devices, so you see a flash of the
    feed first. This is acceptable for a nudge; an AccessibilityService
    would be instant but is a policy risk.
- **Status:** ✅ built.

### Sector 2: The Dojo 道 (focus)

- **Purpose.** Protected deep-work blocks. Hollow apps are sealed during a
  round, and the seal cannot be bought out, only abandoned.
- **Mechanic.** Pick 5–180 minutes (default 25). Each round has a named foe,
  and rounds of 50+ minutes are **Raids** (+60 XP). Completed: `2 XP/min + 25%` and
  `1 Ki per 5 min`. Abandoned after 5+ minutes: half XP, no Ki, so honesty
  still gets partial credit.
- **Weekly boss.** It has 300 focus-minutes of HP, which is 12 standard
  rounds, or about 2 a weekday. Defeat pays 300 XP + 50 Ki. It resets every
  Monday.
- **Lever.** Goal-gradient (effort rises near a visible finish line), the
  Pomodoro-style commitment of a fixed block, and the fresh start each week.
- **Failure modes.**
  - Starting a round and then using the phone for non-Hollow distraction. The
    status notification says "Put the phone down", but there is no
    enforcement. Roadmap: count *any* foreground use during focus as damage
    taken.
  - Timer anxiety. The default is 25 minutes, not 50.
- **Status:** ✅ built (auto-finish and the victory notification run in the
  service).

### Sector 3: Training Grounds 技 (real-world actions → six stats)

- **Purpose.** Replace, don't just remove. Cutting a habit leaves a gap, and
  people who fill the cue with a new routine do better than people who only
  abstain.
- **Mechanic.** Twelve logged actions feed six stats, each with a kanji seal:

  | Stat | Kanji | Fed by |
  |---|---|---|
  | Focus | 集 | Dojo minutes |
  | Intellect | 知 | read 10 pages, study a lesson |
  | Vitality | 体 | workout, 20-minute walk, 7 h sleep, cook/tidy |
  | Spirit | 心 | meditate, journal, resisting the Gate |
  | Craft | 創 | 20 minutes of deliberate practice, make something |
  | Bond | 絆 | a real conversation, helping someone |

  Each action has a daily cap (1–3) so no single habit dominates. Stats level
  on their own curve (`60 + 30 × (L−1)`) and show on a radar chart.
- **Lever.** The Self-Determination Theory needs: *competence* (stat
  levels), *autonomy* (you choose what to log), *relatedness* (the Bond stat
  and companion).
- **Failure modes.** Self-report gaming (see §0). Low-effort logging, where
  "logging" itself becomes the habit. Logging is one tap by design; the
  only reward that matters is the stat radar slowly filling out.
- **Status:** ✅ built.

### Sector 4: Skill Paths 路 (upskilling)

- **Purpose.** Turn "best life upskilling" into concrete, finishable
  programmes rather than vague intent.
- **Mechanic.** Seven paths, each 21 check-ins in three escalating phases.
  The check-ins do **not** have to be consecutive. Each check-in pays 40 XP
  + 8 Ki; completion pays 300 XP + 60 Ki and a title.

  | Path | Stat | Phase 1 → 2 → 3 |
  |---|---|---|
  | The Reader's Path 読 | 知 | 5 pages on paper → 10 pages + one sentence on what stuck → 15 pages without checking anything |
  | Iron Body 鉄 | 体 | 10 min movement → 20 min run/class/circuit → 30 min, one set past comfortable |
  | Still Water 静 | 心 | 3 min breath meditation, phone in another room → 5 min → 10 min + note one urge you watched pass |
  | Polyglot's Path 言 | 知 | 3 words said aloud in sentences → 5 words + review from paper cards → 8 words, describe your day |
  | The Maker's Forge 創 | 創 | 15 min on the hardest small part → 20 min copying a master, then your way → 30 min, finish one piece |
  | Dawn Protocol 暁 | 心 | no phone for the first 15 min after waking → 30 min (light, water, movement) → 45 min + plan the day on paper |
  | Bonds of Kairos 絆 | 絆 | 5+ min call → meet in person or a phone-free meal → ask a real question and hear the whole answer |

  Phases advance every 7 check-ins. One path is active at a time.

- **Why 21 and not 66.** Twenty-one finishes inside a month, which keeps the
  win reachable. The *habit* takes longer (Lally: median about 66 days,
  range 18–254). A finished path should therefore lead into "walk it again"
  at a harder tier rather than declaring you done. That is not built yet.
- **Lever.** Implementation intentions ("when X, I will Y"; Gollwitzer &
  Sheeran 2006 meta-analysis, medium-to-large effects), scaffolding through
  phases, and a progress bar that never resets on a missed day.
- **Roadmap.**
  - Let users write a custom path (title, daily action, three phases).
  - Attach a **when-then plan** to each path at start.
  - Optional evidence such as a photo or note. It should stay private and
    never be required.
- **Status:** ✅ seven paths built; custom paths and when-then plans on the
  roadmap.

### Sector 5: Quests & Trials 任 (daily structure)

- **Purpose.** Each day asks you to **build, live, and hold back**. That
  balance stops the game rewarding only one axis.
- **Mechanic.** Three daily quests, drawn deterministically from the date, one
  of each kind:
  - **Focus**: 25 or 50 minutes, or two rounds.
  - **Real-world**: log 2–3 actions, 2 micro-quests, or the path check-in.
  - **Restraint**: stay under the Hollow budget, use no overrides, or *hold
    the Gate* (buy no time). These become claimable after 20:00, once the day
    has actually been held.

  Each quest pays 50 XP + 10 Ki + 20 stat XP. Claiming all three opens the
  **Trial Chest** (+60 XP, +15 Ki, fixed and never random).
- **Design correction made during build.** An early draft had "Turn back at
  the Gate 3 times". That quest **required opening a Hollow app three
  times**, which rewards the exact behaviour the app exists to reduce. It was
  replaced with "Hold the Gate: buy no time and break no seal". A day with zero
  Gate encounters also completes it, and that is the best outcome. A unit test
  locks in that no restraint quest has a target count.
- **Status:** ✅ built.

### Sector 6: Today 灯 and Yori (companion)

- **Purpose.** An emotional anchor and a glanceable home screen. You should
  read the day in about 2 seconds and leave.
- **Mechanic.** Yori, an original spirit-fox, is drawn entirely in code. It
  evolves through 5 stages by *lifetime focus minutes* (0 / 120 / 600 /
  1,800 / 4,800), so it can only be grown by focusing. At about 50 focus
  minutes a day that is day one, about a week, about a month, a season and
  half a year. It has 7 moods driven by the day:
  - *fired up* during a focus round
  - *sleepy* at bedtime
  - *radiant* after 25+ focus minutes or 2 actions
  - *happy* once you've done anything
  - *calm* by default
  - *worried* at budget
  - *drained* at 1.5× budget

  The Today tab reads like an iPhone summary screen:
  - three **activity rings**: Focus (50 minutes), Train (2 real-world
    actions or a path check-in) and Quests (all three claimed)
  - a **Screen Time-style Hollow card**: minutes against budget, a stacked
    bar of the top three Hollow apps, and the change against your 7-day
    average (or your pre-Choicky baseline in week one)
  - level, rank and streak, the weekly boss, and the daily quests

  A **home-screen widget** shows the same three rings and today's Hollow
  minutes. The point is fewer opens: the home screen is already in view
  every time you unlock, so the check costs no app launch. It redraws only
  when a number it shows changes, never on a timer of its own.
- **Rule.** Yori is never used to guilt you (see §0). Over-budget lines talk
  about the fog and offer one off-screen action. They never say Yori is
  hurt or disappointed. An early draft broke this rule ("I'm not mad, just
  dim") and was rewritten.
- **Status:** ✅ built (code-drawn; see §8 for the art pipeline).

### Sector 7: Downtime 月 (sleep)

- **Purpose.** Late-night scrolling is the highest-cost screen time because it
  eats sleep, and sleep debt makes tomorrow's impulse control worse.
- **Mechanic.** Configurable Downtime hours (default 23:00–06:00, wrapping
  midnight correctly; the name borrows the iOS term people already know). During them, allowance prices double again and Yori is
  sleepy. "Slept 7+ hours" is a Vitality action.
- **Roadmap.** A wind-down prompt 30 minutes before bedtime, and Health
  Connect sleep import to replace self-report.
- **Status:** ✅ pricing and mood built; wind-down prompt on the roadmap.

### Sector 8: Insights 録 (measurement and story)

- **Purpose.** Make the data honest and make progress visible.
- **Mechanic.**
  - The 7-day baseline is read from the OS at onboarding, before you change
    anything, so your "before" is real.
  - "Before vs now" against that baseline.
  - A Week/Day segmented control. Week: daily average, change from the
    previous week, and Screen Time-style day bars (all apps vs Hollow, with
    the goal line). Day: pickups, Gate visits, turn-back rate and the most
    used apps.
  - Today's resist rate and days kept (history holds the last 120 days).
  - The weekly boss lives on Today.
  - **Story chapters**: seven chapters of an original story (the city of
    Kairos, the Drift fog, six mentors) unlocking at levels 1, 3, 5, 10, 15,
    20 and 30. They are finite and authored, a payoff rather than a slot
    machine.
- **Measurement detail.** Daily totals are re-measured from raw
  RESUMED/PAUSED events at rollover rather than taken from Android's daily
  buckets, which are known to mis-split sessions across midnight.
- **Status:** ✅ built.

### Sector 9: Economy (XP, Ki, ranks)

- **XP → level.** Each level costs `100 + 60 × (L−1)` XP. Level 30 (S rank)
  needs 27,260 XP in total.
- **A solid day** is about 500–600 XP: a 50-minute raid (185), 3 quests +
  chest (210), 2–3 actions (~75), a path check-in (40) and a clean day (100).
  **S rank therefore lands in roughly 8 weeks**, which is deliberately close
  to the ~66-day median for automaticity. The game ends about when the habit
  should be self-running.
- **Ranks.** E (1) → D (5) → C (10) → B (15) → A (20) → S (30). Each rank comes
  with a title and a celebration.
- **Ki (soft currency).** It is earned by focus, quests, clean days and paths,
  and **spent only on Gate allowances**. Price:
  `minutes × 1.6 × (1 + 0.5 × unlocks today)`, ×2 if over budget, ×2 at
  bedtime. Ten minutes costs 16 Ki first, 24 second, 32 third, and 128 when
  over budget at 1 AM.
- **Clean day** (Hollow minutes at or under budget, re-measured at midnight):
  +100 XP and +20 Ki; extends the streak. Overrides are already limited by the
  "Unbroken Seal" quest and the 45-second wait, so they don't also void the day. Shields come at 1 per 7 clean days, up to 3.
- **Deliberately absent:** paid currency, loot boxes, energy timers, and
  anything that pulls you back into the app.

---

## 3. Onboarding (6 steps)

1. Meet Yori.
2. Name yourself and pick up to 3 stats to emphasise.
3. **Permissions**, each with a plain-language reason:
   - Usage Access (required)
   - Display over other apps (for the Gate)
   - Notifications (timer and victories)

   This step comes before app selection because the baseline cannot be read
   without Usage Access.
4. **Choose Hollow apps.** Each app shows its real recent minutes. Known time
   sinks found on the device are pre-ticked; you decide.
5. **Baseline and budget.** Your 7-day averages are read from the OS, before
   you change anything, so the "before" is honest. The suggested Hollow budget
   is **75% of baseline** and the screen goal **80%**. A 25% first cut is
   achievable; a 70% cut leads to override spam and uninstall.
6. Begin.

---

## 4. Built vs roadmap

| Area | In this build | Next |
|---|---|---|
| Gate | Usage-event detection, escalating breath, 4 exits, taper | Per-app daily hard cap option; "intent" prompt ("why are you opening this?") with a weekly review of answers |
| Focus | Rounds, raids, weekly boss, auto-finish, chronometer notification | Count any phone use during focus as damage; ambient sound; Quick Settings tile |
| Training | 12 actions, 6 stats, caps, radar | Custom actions; Health Connect (steps, sleep, workouts) to replace self-report |
| Paths | 7 × 21 check-ins, 3 phases | Custom paths; when-then plans; "walk it again" at a harder tier |
| Quests | 3/day, evening restraint claims, chest | Weekly quest; quests weighted to your weakest stat |
| Companion | 5 evolutions, 7 moods, code-drawn | Commissioned art and animation (§8); outfits unlocked by titles only |
| Insights | Baseline, week/day views, week-over-week, 7 chapters | Monthly report card; CSV export; more chapters |
| Social | none | Opt-in "guild" of 3–5 friends sharing *only* clean-day ticks (needs a backend; privacy design first) |
| Graduation | not yet | See §6 |

---

## 5. Success metrics

Choicky's first user is you, so treat it as an **N-of-1 experiment**:

- **Primary:** mean daily *Hollow* minutes in weeks 3–4 vs the 7-day
  baseline. Target: −30%.
- **Guardrail (substitution):** mean daily *total* screen minutes. If Hollow
  falls and total does not, the time moved rather than disappeared.
- **Secondary:** pickups per day; Gate resist rate (`resists / encounters`);
  focus minutes per week.
- **Engagement sanity:** minutes per day spent *inside Choicky*. Above ~5
  means the app is becoming the habit.
- **Graduation rate** (if published): the share of users who reach S rank and
  keep Hollow under budget for 4 more weeks with the Gate in Rest mode.

Expect a **novelty bump and decay**. Most habit apps look great in week 1. The
week-4 to week-8 numbers are the real test.

---

## 6. Graduation (the endgame)

A screen-time app's success condition is being needed less. Proposed design
(not yet built):

- At **S rank + 28 clean days in the last 35**, offer **Rest mode**. The Gate
  becomes a 3-second breath with no choices, quests drop to one a day, and Yori
  "keeps watch" from the status bar.
- In Rest mode, Ki purchases are removed entirely. This answers the
  "feed-as-prize" objection in §0.
- If Hollow minutes drift back above budget for 5 of 7 days, offer, but do
  not force, a return to Training mode.

---

## 7. Platform and policy risks (read before publishing)

| Risk | Severity | Notes |
|---|---|---|
| **AccessibilityService** | Avoided | Play restricts it to genuine accessibility tools. Many blockers were removed for this. Choicky does not use it. |
| **QUERY_ALL_PACKAGES** | Avoided | Uses `<queries>` for launcher/home intents instead, which is enough to list launchable apps. |
| **Foreground service `specialUse`** (Android 14+) | Medium | Play Console requires a declaration of foreground service types with a justification, and may ask for a demo video. Describe it as "monitors foreground app to show a user-configured pause screen; user-initiated, always-visible notification". |
| **SYSTEM_ALERT_WINDOW** | Medium | No special form, but reviewers look at it. It is used only to let the Gate launch from the background, and the store listing must say so. |
| **PACKAGE_USAGE_STATS** | Low–medium | Granted by the user in Settings, not at install. Disclose it in the Data Safety form. All data stays on the device. |
| **OEM background killing** | Product risk | Xiaomi/MIUI, Huawei, Oppo and some Samsung builds kill services aggressively. The app links to battery settings; also point users at dontkillmyapp.com. |
| **Data Safety form** | Required | The screen-time side collects nothing off-device: no analytics, and usage data never leaves the phone. Choicky Social does collect data (phone number, name, date of birth, city, optional gender, hobbies, answers, plans, likes, messages) for app functionality only; see SOCIAL.md §6 for the exact declaration. |
| **Original IP** | Hard rule | Characters, city, story and art are original. Do **not** add licensed characters or name-drop real anime. The store listing can say "anime-inspired", but not "featuring X". |

*Policy details change. Re-read the current Google Play Developer Policy
Center pages for Permissions, Foreground Services and Data Safety before
submitting.*

---

## 8. Art pipeline

- **Visual direction.** Restraint over decoration: an obsidian base, the iOS
  dark-mode system colours with one electric-blue accent, frosted glass
  panels, continuous (squircle) corners and Inter (Text and Display cuts).
  Colour carries meaning only: stats, rings, warnings. The anime soul lives
  in Yori, the kanji stat tiles, the story scenes and the impact-frame
  celebrations, not in the chrome. "Built for men" here means no pink, no
  cute UI and nothing that talks down; the design shouldn't push anyone away.
- **Glass and battery.** The backdrop blur uses Haze (RenderEffect on
  Android 12+, half-resolution input). Older phones get a denser solid tint.
  The sky behind the glass is deliberately still: an animated sky would make
  every panel re-blur every frame, which costs battery. That's the wrong
  trade for a screen-time app, and on the CI emulator it caused an ANR.
- **Now.** Everything is drawn with Compose Canvas: the night skyline, fog,
  Yori's 5 stages × 7 moods, the icons and the kanji tiles. This keeps the APK small
  and the IP clean, but it is **placeholder quality** next to commissioned
  anime art.
- **Next.**
  1. A style sheet: line weight, a palette (already in `Theme.kt`:
     graphite, electric blue, cyan, indigo, with gold for the final form) and Yori turnarounds.
  2. Commission an illustrator for Yori's 5 stages and 6 mentor portraits.
     Get a written licence for commercial app use.
  3. If you use AI image tools for concept work, two cautions. Don't prompt
     with a living artist's name or a franchise's style. Purely AI-generated
     images may not be copyrightable in some jurisdictions (for example, US
     Copyright Office guidance), so a competitor could reuse your hero art.
     Treat AI output as concept art and have a human finish the final assets.
  4. Animate with Lottie or Compose animation. Keep motion short (under 1 s)
     so the app stays quick to leave.

---

## 9. Monetization (if you publish)

- **No ads, ever.** An ad SDK in a screen-time app is self-defeating and
  wrecks the Data Safety story.
- **Option A:** a one-time unlock (about $5–8) for extra paths, story chapters
  and cosmetic Yori variants, with the full core free.
- **Option B:** a cheap subscription for the guild backend and Health Connect
  insights, if those ship.
- Never sell Ki. Paying to unlock Hollow time inverts the whole product.

---

## 10. Publishing checklist

1. **Make an upload key** (once, and keep it safe; losing it is painful):
   ```bash
   keytool -genkeypair -v -keystore choicky.jks -alias choicky \
     -keyalg RSA -keysize 4096 -validity 10000
   base64 -w0 choicky.jks > choicky.jks.b64   # macOS: base64 -i choicky.jks
   ```
2. **Add four GitHub repository secrets** (Settings → Secrets and variables →
   Actions):
   - `CHOICKY_KEYSTORE_B64` (the contents of `choicky.jks.b64`)
   - `CHOICKY_KEYSTORE_PASSWORD`
   - `CHOICKY_KEY_ALIAS` (`choicky`)
   - `CHOICKY_KEY_PASSWORD`
3. Push. CI uploads a **signed** `app-release.apk` (to sideload or share) and
   `app-release.aab` (for Play) in the `choicky-apk` artifact.
4. **Play Console:**
   - Create the app and enrol in Play App Signing.
   - Upload the AAB to Internal testing first.
   - Complete Data Safety, the foreground-service declaration, content rating
     and target audience.
   - New personal developer accounts must run a closed test with a minimum
     number of testers for a minimum period before production; check the
     current numbers in Play Console.
5. Bump `versionCode` in `app/build.gradle.kts` for every upload.
