# Choicky Social: hobbies that get you off the phone

This is the plan for turning Choicky into a social app where people meet
through hobbies. The brief was "a mix of Hinge and District". I read that as
two mechanics:

- **From Hinge:** profiles built from answers rather than a feed, liking a
  *specific part* of someone's profile, and a daily cap on how many people
  you see.
- **From District** (Zomato's going-out app): what's on in your city this
  week, by category, each with a time and a place.

Choicky's version: **hobby profiles plus hobby plans.** You meet people by
doing the thing together, and the profile is how you find them.

PLAN.md still governs the screen-time game. This document covers the social
layer and how it fits inside that game without breaking it.

---

## 0. Pressure-testing the pivot

**The core contradiction.** Choicky's Gate stands between you and Instagram.
If Choicky then builds Instagram, the product argues with itself, and every
user notices. So the social layer gets the same rule the game has:

> **Success is measured in plans attended, not minutes in the app.**

That rule decides what gets built. Choicky becomes a social *app*, not
*social media*: there is no feed, no posts, no followers and no public like
counts. Every list is finite: today's picks, this week's plans, your chats.

**Counter-arguments considered:**

| Objection | Holds? | Response in the design |
|---|---|---|
| *A social app inside a screen-time app is self-defeating* | **For social media, yes. For a meet-up app, no.** Feeds and follower counts are the variable-reward machinery the Gate exists to resist. | No feed, no follower counts, no infinite scroll. People shows **6 picks a day**; Plans shows **this week, in your city**. The only open-ended screen is a chat with someone you matched. Hinge's own positioning is that success means leaving the app, and Choicky can actually measure it. |
| *Hinge-style 1:1 matching dies without density* | **Yes, and it is the biggest risk.** Matching splits a city by intent, gender, preference and age. With 300 users in a city the pool for any one person is near zero, and an empty People tab kills retention. | **Plans first.** A plan works with one host and three joiners, so a city with 40 active people can run a dozen plans a week. People you met at a plan rank first in your picks ("Met at Saturday bouldering"). 1:1 discovery is the second layer, not the front door. |
| *A male-skewed audience breaks any dating mechanic* | **Yes.** In dating apps that skew male, women's inboxes flood, they leave, and the pool collapses. The earlier "male-targeted" brief works for a solo screen-time game; it works against a two-sided social app. | Keep the restrained visual design (it is already gender-neutral: no pink, no pastel, no hyper-masculine tropes). **Don't market Choicky as male-targeted.** Plans in groups are lower-stakes than 1:1 dates. Likes are capped at 8 a day, so nobody can spray likes, and nobody gets a flooded inbox. |
| *Meeting strangers is a safety problem* | **Yes. It is not optional.** | 18+ only, enforced on the server from date of birth. Phone-verified accounts. A plan shows its *area* publicly and its exact *venue* only to people who joined. Blocking hides both people from each other everywhere. A report also blocks. In-app account deletion removes everything. Photo verification and a moderation queue come before any public launch (§5). |
| *Dating and friendship are different products* | **Partly.** They need different safety and different matching, but people's real intent is often "both" or "not sure". | One field, **Here for: Friends · Dating · Both**, set on the profile. Matching respects it on both sides: a Friends profile never appears to someone browsing for Dating. Gender and "interested in" are asked only if Dating or Both is chosen. |
| *Uploading data breaks the privacy promise* | **Yes. Choicky used to have no internet permission at all.** | Usage data never leaves the phone: screen time, Hollow apps, Gate visits and focus history stay in the local file. The server holds only what you type into your social profile, plus plans, likes and messages. The Data Safety form and README must say this honestly (§6). |
| *Social reach will become the thing people pay for* | **Yes. Most dating apps sell visibility and likes.** | Choicky never sells visibility. Extra picks can be bought with **Ki**, which is earned only by staying off the screen. So the currency of social reach is time away from the phone. Revenue comes from hosts instead (§7). |

**What would change the plan:** if the median time on the social screens
goes above 20 minutes a day, *or* Hollow minutes climb back toward baseline
after people join the social layer, then the social layer is feeding the
habit Choicky exists to break. Cut People to weekly picks before adding
anything else.

---

## 1. The social loop

```
 pick 3–8 hobbies ─→ PLANS this week in your city ─→ join one (or host)
                                                       │
         ┌──────────────── go, do the hobby, phone away ┘
         ▼
 check in at the plan ─→ +Bond XP, Train ring          (roadmap)
         │
         ▼
 PEOPLE: today's 6 picks, people you met ranked first
         │  like one hobby or one answer, with a line of comment
         ▼
 they like back ─→ MATCH ─→ CHATS ─→ "want to come to Thursday's run?"
         │
         └─────────────────────────→ next plan
```

The loop leaves the app at its two most important points: going to the
plan, and meeting the person you matched.

---

## 2. The sectors

### Sector 10: Profile 顔 (hobby identity)

- **Fields.** First name, age (from date of birth), city, *Here for*, 3–8
  hobbies, and up to 3 answers to original prompts. Gender and "interested
  in" only for Dating or Both. Shown from Choicky itself: rank and completed
  Skill Paths.
- **Why answers, not a bio.** A prompt gives the other person something to
  respond to. A bio gives them something to judge.
- **Hobby taxonomy.** 48 hobbies grouped under Choicky's six stats (Focus,
  Intellect, Vitality, Spirit, Craft, Bond), shared in code between app and
  server (`core/…/social/Catalog.kt`).
- **Honest labels.** Rank and paths come from the app on your phone and the
  server cannot verify them, so they are shown as "from Choicky", not as
  verified.
- **Photos: not in this build.** Photos need storage and moderation, so they
  wait until a photo pipeline exists (§5). Until then a profile is hobbies
  and answers, which suits a hobby-first pitch, but expect lower trust and
  fewer likes.
- **Status:** ✅ built (server + app), photos pending.

### Sector 11: Plans 集 (the District side)

- **A plan** has a hobby, a title, a start time, a public area ("Indiranagar"),
  a venue shown only to people who joined ("Boulder Box, 2nd floor"), a
  capacity of 2–20 and a note. The host joins automatically.
- **Browse.** Upcoming plans in your city, soonest first, filterable by the
  six stat categories. Each card shows the date, hobby, area, host and spots
  left.
- **Join and leave.** Joins are capacity-checked under a row lock, so the
  last spot can't be taken twice. Hosts can cancel a plan or remove someone.
- **Check-in** (roadmap) gives +Bond XP and fills the Train ring. It is
  confirmed by the host, not by GPS, so it needs no location permission.
- **Status:** ✅ built; check-in on the roadmap.

### Sector 12: People 人 (the Hinge side)

- **Daily picks: 6.** They stay the same all day and are ranked by
  - shared hobbies (×3 each)
  - having been on the same plan (+4)
  - recent activity (+1)

  Excluded: yourself, blocked people (either direction), anyone you
  passed, liked or matched, and anyone whose *Here for* or preferences
  don't fit yours.
- **Like a part, not a person.** A like points at one hobby or one answer,
  with an optional comment of up to 140 characters. That makes the opening
  line specific ("You climb at Boulder Box too?") and makes mass-liking
  pointless.
- **Likes per day: 8.** You can only like someone who was one of your picks,
  who liked you first, or who was on a plan with you. That stops scraping
  and cold spam.
- **Likes you.** Incoming likes are shown with what they liked and their
  comment. Like back to match, or pass.
- **Status:** ✅ built.

### Sector 13: Chats 話

- One thread per match, text only, up to 1,000 characters a message.
- **Deliberately missing:** read receipts, typing indicators and "online
  now". Each of these turns a conversation into something to check, so the
  pull of compulsive checking wins over conversation quality.
- Unmatching deletes the thread for both people.
- **Status:** ✅ built (polling). Push notifications are on the roadmap and
  will arrive as **one digest a day**, not a buzz per like.

### Sector 14: Safety 守

| Measure | Status |
|---|---|
| 18+ enforced server-side from date of birth | ✅ |
| Phone-verified sign-in (one account per number) | ✅ (dev codes; real SMS needs a provider, §4) |
| Exact venue visible only to people who joined | ✅ |
| Block: hides both people everywhere, ends any match | ✅ |
| Report (always also blocks) | ✅ stored; review tooling is roadmap |
| Account deletion in the app, deleting everything | ✅ |
| Photo verification (selfie match) | Roadmap, required before photos |
| Moderation queue and auto-hide after repeated reports | Roadmap, required before public launch |
| Plan safety copy: public places, tell a friend | ✅ shown when hosting |

### Sector 15: Self-limits 節 (the app gates itself)

- Server-enforced caps: 6 picks and 8 likes a day.
- Roadmap: social browsing (People and Plans, not chats) counts against its
  own 20-minute daily budget, shown as a ring. Choicky gates itself the same
  way it gates Instagram. That is the credibility move no competitor can
  copy without hurting its own metrics.

---

## 3. How the social layer feeds the game

| Social action | Game effect | Status |
|---|---|---|
| Attend a plan (host confirms) | +Bond XP, counts toward the Train ring | Roadmap |
| Host a plan that happens | +Bond XP and a hosting title track | Roadmap |
| Extra picks | Bought with Ki (earned off-screen), never with money | Roadmap |
| Rank and completed paths | Shown on your profile as "from Choicky" | ✅ |
| Matches and likes | **No XP, ever.** Paying XP for likes would reward time in the app | Rule |

---

## 4. Architecture

```
Android app ── HTTPS/JSON ──► Ktor server (Railway) ──► Postgres (Railway)
   │                              │
   │ screen-time data stays here  └─ also serves the download page
   └─ local JSON file
```

- **Server:** Kotlin + Ktor in `server/`, Postgres via JDBC. It compiles the
  same `core` sources as the app, so request and response types, the hobby
  taxonomy and the limits are shared. A client/server mismatch then fails
  at compile time, not on a user's phone.
- **One Railway service** serves both the API and the landing page. Without
  `DATABASE_URL` it runs as landing-page-only and the API answers 503, so
  deploying before you add Postgres breaks nothing.
- **Auth:** phone number plus a 6-digit code.
  - Codes are hashed and expire after 10 minutes.
  - 5 attempts per code, 30 seconds between sends, 5 sends an hour.
  - Sessions use random 256-bit tokens, stored only as hashes.

**The SMS reality in India.** Sending OTP texts to Indian numbers requires
DLT registration (TRAI): a registered sender ID and an approved message
template, done through the provider. Registration can take days to weeks.
The options:

1. An Indian SMS provider that handles DLT for you. The usual route, but it
   costs money for every text.
2. Firebase phone auth. It handles delivery, but adds a Google project and
   SDK.
3. Google sign-in. Free and no SMS, but one person can make many accounts.

This build ships **dev mode** (the code is shown in the app, for testing
with friends), a **review login** for Play reviewers, and a Twilio sender.
Picking the production provider is a business decision and is still open.

---

## 5. Built vs roadmap

| Area | In this build | Before public launch | Later |
|---|---|---|---|
| Profiles | Hobbies, answers, intent, 18+ | Photos + selfie verification | Age-range preference, distance |
| Plans | Host, browse, join/leave, cancel, remove | Host-confirmed check-in → XP | Recurring plans; venue/club pages |
| People | 6 picks/day, part-likes, likes-you, 8 likes/day | Ki-bought extra picks | "Met at" plan recaps |
| Chats | Polling threads, unmatch | Daily digest notifications | Plan group chats |
| Safety | Block, report, deletion, venue privacy | Moderation queue, auto-hide on reports | Trusted-contact share for plans |
| Self-limits | Daily caps | 20-min social ring | Weekly-picks mode |
| Auth | Dev codes, review login, Twilio | DLT-registered provider | — |

---

## 6. Policy and privacy (read before publishing)

- **User-generated content.** Google Play requires apps with user content
  to have:
  - terms that ban objectionable content
  - in-app reporting and blocking
  - moderation that actually acts on reports

  The first two exist. The third must exist before launch.
- **Dating features** must be 18+ and rated for mature audiences. Expect
  more review scrutiny than the screen-time app alone got.
- **Account deletion.** Play requires both in-app deletion and a web link to
  request deletion. Both are built: *You → Hold to delete* in the app, and
  `/delete.html` on the server, which signs in with an SMS code and deletes
  immediately. Use `https://<your-domain>/delete.html` as the Play Console's
  deletion URL.
- **Data Safety form** changes from "collects nothing" to:
  - phone number, name, date of birth, city
  - gender (optional)
  - messages
  - plans

  All of it is used for app functionality only and never sold. Usage data
  still never leaves the device. The privacy policy must say this.
- **India's DPDP Act 2023.** It requires:
  - a consent notice
  - use of data only for its stated purpose
  - deletion on request
  - a grievance contact

  Being 18+ only avoids the verifiable parental consent requirement for
  children's data. Have a lawyer read the privacy policy before launch.
  This section is a checklist, not legal advice.

---

## 7. Launch and money

- **One city, or one campus.** Density beats reach. Start where you live:
  host two plans a week yourself for the first month, so Plans is never
  empty.
- **Seed through clubs.** Run clubs, climbing gyms, pottery studios, quiz
  nights and book clubs already gather people. Give them free plan hosting.
  They bring members, and members bring friends.
- **Money comes from hosts, not attention.** Later on, clubs and venues pay
  for promoted plans in a clearly labelled section, ticketing, and recurring
  schedules. Users never pay to be seen or to send likes.

## 8. Success metrics

| Metric | Target | Why |
|---|---|---|
| Plans attended per active user per month | ≥ 2 | The north star: real-world meetings |
| Median social-screen minutes per day | < 15 | Guardrail: the social layer must not become the habit |
| Hollow minutes vs baseline, social users | Still ≥ 25% down | Guardrail: the social layer must not erode the core |
| Matches that lead to meeting (self-reported) | ≥ 30% | Matching quality |
| Women's share of new profiles, per city | ≥ 40% | Pool health; below this, pause dating promotion |
| Reports per 1,000 plans | Falling | Safety |
