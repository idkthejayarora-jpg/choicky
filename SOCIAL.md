# Choicky: hobbies that get you off the phone

This is the plan for Choicky, a social app where people meet through
hobbies. The brief was "a mix of Hinge and District". I read that as
two mechanics:

- **From Hinge:** profiles built from answers rather than a feed, liking a
  *specific part* of someone's profile, and a daily cap on how many people
  you see.
- **From District** (Zomato's going-out app): what's on in your city this
  week, by category, each with a time and a place.

Choicky's version: **hobby profiles plus hobby plans.** You meet people by
doing the thing together, and the profile is how you find them.

Choicky started as a gamified screen-time reducer ([PLAN.md](PLAN.md)). That
game has been removed. What is left of it is one optional notification when
social media runs long (§3).

---

## 0. Pressure-testing the pivot

**The core contradiction.** Choicky can nudge you off Instagram. If Choicky
then builds Instagram, the product argues with itself, and every user
notices. So the app gets one rule:

> **Success is measured in plans attended, not minutes in the app.**

That rule decides what gets built. Choicky becomes a social *app*, not
*social media*: there is no feed, no posts, no followers and no public like
counts. Every list is finite: today's picks, this week's plans, your chats.

**Counter-arguments considered:**

| Objection | Holds? | Response in the design |
|---|---|---|
| *A social app that warns you about social media is self-defeating* | **For social media, yes. For a meet-up app, no.** Feeds and follower counts are the variable-reward machinery the nudge warns about. | No feed, no follower counts, no infinite scroll. People shows **6 picks a day**; Plans shows **this week, in your city**. The only open-ended screen is a chat with someone you matched. Hinge's own positioning is that success means leaving the app, and Choicky can actually measure it. |
| *Hinge-style 1:1 matching dies without density* | **Yes, and it is the biggest risk.** Matching splits a city by intent, gender, preference and age. With 300 users in a city the pool for any one person is near zero, and an empty People tab kills retention. | **Plans first.** A plan works with one host and three joiners, so a city with 40 active people can run a dozen plans a week. People you met at a plan rank first in your picks ("Met at Saturday bouldering"). 1:1 discovery is the second layer, not the front door. |
| *A male-skewed audience breaks any dating mechanic* | **Yes.** In dating apps that skew male, women's inboxes flood, they leave, and the pool collapses. The earlier "male-targeted" brief suited the solo screen-time game the app started as; it works against a two-sided social app. | Keep the restrained visual design (it is already gender-neutral: no pink, no pastel, no hyper-masculine tropes). **Don't market Choicky as male-targeted.** Plans in groups are lower-stakes than 1:1 dates. Likes are capped at 8 a day, so nobody can spray likes, and nobody gets a flooded inbox. |
| *Meeting strangers is a safety problem* | **Yes. It is not optional.** | 18+ only, enforced on the server from date of birth. Phone-verified accounts. A plan shows its *area* publicly and its exact *venue* only to people who joined. Blocking hides both people from each other everywhere. A report also blocks. In-app account deletion removes everything. Photo verification and a moderation queue come before any public launch (§5). |
| *Dating and friendship are different products* | **Partly.** They need different safety and different matching, but people's real intent is often "both" or "not sure". | One field, **Here for: Friends · Dating · Both**, set on the profile. Matching respects it on both sides: a Friends profile never appears to someone browsing for Dating. Gender and "interested in" are asked only if Dating or Both is chosen. |
| *Uploading data breaks the privacy promise* | **Yes. Choicky used to have no internet permission at all.** | Usage data never leaves the phone: the nudge reads today's usage on the device and stores only its settings and how many nudges it sent today. The server holds only what you type into your social profile, plus plans, likes and messages. The Data Safety form and README must say this honestly (§6). |
| *Social reach will become the thing people pay for* | **Yes. Most dating apps sell visibility and likes.** | Choicky never sells visibility, picks or likes. Revenue comes from hosts instead (§7). |

**What would change the plan:** if the median time on the social screens
goes above 20 minutes a day, Choicky has become the habit it was meant to
replace. Cut People to weekly picks before adding anything else.

---

## 1. The social loop

```
 pick 3–8 hobbies ─→ PLANS this week in your city ─→ join one (or host)
                                                       │
         ┌──────────────── go, do the hobby, phone away ┘
         ▼
 check in at the plan                                  (roadmap)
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
  in" only for Dating or Both.
- **Why answers, not a bio.** A prompt gives the other person something to
  respond to. A bio gives them something to judge.
- **Hobby taxonomy.** 48 hobbies in six categories (Mind, Learning, Active,
  Calm, Making, Going out), shared in code between app and server
  (`core/…/social/Catalog.kt`). The categories' wire names are the old game
  stats (`focus`, `vitality`, …), kept so older clients keep working.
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
  six categories. Plans is the home tab. Each card shows the date, hobby, area, host and spots
  left.
- **Join and leave.** Joins are capacity-checked under a row lock, so the
  last spot can't be taken twice. Hosts can cancel a plan or remove someone.
- **Check-in** (built, December 2026) isn't confirmed by GPS or by the host
  alone: after the start, every member ticks who they saw. Someone counts as
  there once other verified members tick them (one tick in plans of up to
  three, two in bigger ones), so nobody checks themselves in and a no-show
  can't vouch a friend in. It needs no location permission. It feeds the
  "Met at" ranking in Discover and the hidden credit score.
- **Women-only plans** (built, December 2026): hosted by women, visible and
  joinable only by women. Gender is self-declared, so a 30-day wait after a
  gender change stops flip-flopping, but nothing stops a new account. Treat
  verification (selfie or ID, scoped to women-only plans) as a launch
  requirement for this feature, and never call these plans "verified" until then.
- **Status:** ✅ built, check-in and women-only plans included.
- **The algorithm**, including the credit score, verification and every
  weight, is in [docs/matchmaking.md](docs/matchmaking.md).

### Sector 12: People 人 (the Hinge side)

> **Superseded in December 2026.** At the owner's direction, People became
> **Discover**: photo profiles (4 to 6 photos, 5 to 10 hobbies, 3 prompts),
> a swipe deck ranked by shared hobbies (rarer hobbies weigh more), filters
> that apply both ways (who to meet, age, distance, looking for, religion),
> 30 likes a day and an animated match. The design below is kept because its
> counter-arguments still apply: photos pull attention away from hobbies,
> and swiping invites volume over intent. The deck answers that partly by
> ranking on hobbies and showing them on the card, and partly by the daily
> like cap. Whether that is enough is an open question for the pilot.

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
| Email confirmed before hosting | ✅ once the server can send email (§4) |
| Exact venue visible only to people who joined | ✅ |
| Block: hides both people everywhere, ends any match | ✅ |
| Report (always also blocks): what it's about, and the conversation if the reporter sends it | ✅ decided by a person in the admin console; costs credit only once upheld |
| Hold: three people who dealt with someone reporting them takes them out of Discover until it's decided; a possible minor, one | ✅ |
| Suspend, and keep the address out | ✅ |
| Someone a host removed can't join again; a block takes each off the other's plans | ✅ |
| Published child safety standards (Google Play asks for them) | ✅ `/child-safety.html` |
| Account deletion in the app, deleting everything | ✅ |
| Photo verification (selfie match) | Roadmap, required before photos |
| Moderation queue and auto-hide after repeated reports | ✅ |
| Plan safety copy: public places, tell a friend | ✅ shown when hosting |

### Sector 15: Self-limits 節

- Server-enforced caps: 30 likes a day.
- Roadmap: an option to count Choicky's own browsing (People and Plans, not
  chats) toward the nudge's limit. Choicky would then hold itself to the
  rule it applies to Instagram, which no competitor can copy without hurting
  its own metrics.

### Sector 16: Chores 隙 (the gaps)

隙 is a gap: in a wall, in a day. Plans ask for an evening. Most of a day isn't evenings:
it's fifteen minutes in a café waiting for a repair, a market run, a queue at the bank.
**Company for the small stuff.**

- Post what you're doing anyway, for 15, 30, 45 or 60 minutes, today or tomorrow. People ask
  to come, you see who they are, and only a yes shows the place.
- It has its own tab, in the middle, and its own look: paper and daylight, where the rest is
  glass and lamplight ([docs/brand.md](docs/brand.md)). The first visit plays a short story
  of what it's for.
- It runs on the same signals as everything else, weighed for minutes
  ([docs/matchmaking.md](docs/matchmaking.md), step 8), and feeds them back.

**The case against it.** It's usually one stranger meeting one stranger, at a time and place
known ahead, which is riskier than a group. And "a person on demand" is how paid companionship
is sold, which the terms and Google Play forbid. So: chores are listed, people never are;
approval, a face and a public place are required; and "Asked for money" is a reason to report.

**The case that it can't work yet.** A rough estimate says 300 active people give you someone
free within a kilometre *right now* 8% of the time. Posting a few hours ahead works at that
size; "I'm free now" needs about 3,000. So it isn't built, and when it is it should open city
by city, at 1,000 people active in two weeks.

**Same train.** You say which line, which way and about when; you see how many here take it,
and at three everyone on it is told. Then riding together is a chore like any other: ask, and
the platform is shown on a yes. Never a station, because that's where you live and work. In
Mumbai "train friends" are an institution already; this is a way to get some.

**Next:** "free right now". No shared rides: India has no clear legal route for app
carpooling. **When to stop:** [LAUNCH.md](LAUNCH.md) has the numbers.

### Sector 17: The city 街 (Delhi and Mumbai)

街 is a street, and the part of town around it. "Plans in Mumbai" is no use to someone in
Thane if they're all in Colaba, and a city is more than a list of what's on.

- **The map.** Each city is drawn from open data, in the app: water, train lines, and a point
  of light for each of 111 areas. Lamplight where there are plans, blue where there are chores.
  No map service, so nobody else learns what you looked at.
- **Areas, by whatever people call them.** Type HKV, MKT, BKC, Kala Ghoda or Shivaji Park. Each
  has a line about what it's known for, places to meet, and what's near.
- **Where you're around.** Up to three areas, only for distance. Never shown to anyone.
- **What to do this month.** 65 plans with everything filled in: qawwali at Nizamuddin, a natak
  at Shivaji Mandir, flamingos from Nerul. They know the season: no morning runs in Delhi's
  winter air, no beach football in the monsoon. One tap makes one yours to host.
- **Sign-up opens to two cities.** The rest have a waiting list, because an empty city is worse
  than a closed one.

**Counter-arguments considered.** *It's a guidebook, not a social app.* It would be if it were
for reading; every idea on it ends in "Host this". *It fixes a city in place.* Yes: the places
are in two plain files anyone can edit, and need someone local to keep them true. *Culture
written from outside turns into cliché.* The real risk. A Delhiite and a Mumbaikar should each
read their file before launch.

---

## 3. The screen-time nudge

The game is gone; this is what replaced it.

- **What it does.** You pick a daily limit (30 minutes to 3 hours, default
  1 hour). When the social apps on your phone pass it, Choicky sends one
  notification: "1h 8m on social media today. You've reached your 1h limit:
  Instagram 42m, YouTube 21m. Your next plan: Thursday bouldering, Thu 10
  Dec · 7:00 pm." Then a reminder every 30 minutes, at most 3 a day. Tapping it opens
  Plans.
- **What counts.** A fixed catalogue of 20 social and short-video apps
  (`core/…/Nudge.kt`). The person can untick any of them, such as YouTube
  used for lectures. Messaging apps are not on the list.
- **How it runs.** An inexact alarm about every 15 minutes reads today's
  usage events on the phone. There is no foreground service and no network
  call. The cost of that is latency: a nudge can come up to about 15 minutes
  after the limit.
- **Off by default.** It asks for Usage Access and notifications only when
  turned on, from *You → Screen time*.

**Counter-arguments considered:**

| Objection | Holds? | Response |
|---|---|---|
| *A notification is the weakest intervention there is* | **Yes.** People dismiss notifications on reflex, and Android's Digital Wellbeing already has app timers that block outright. | The nudge doesn't compete with blocking. Its one job is to point at something better to do: it names your next plan, or invites you to find one. If it doesn't reduce use, the metric in §8 says so. |
| *Removing the Gate removes the differentiator* | **Yes.** The full-screen Gate was the original product's distinctive feature. | The differentiator is now the social design: plans first, finite lists, no feed. The Gate also needed overlay permission and a constant foreground service, both of which Play reviews closely. |

---

## 4. Architecture

```
Android app ── HTTPS/JSON ──► Ktor server (Railway) ──► Postgres (Railway)
   │                              │
   │ usage data stays here        └─ also serves the download page
   └─ read on the phone, never sent
```

- **Server:** Kotlin + Ktor in `server/`, Postgres via JDBC. It compiles the
  same `core` sources as the app, so request and response types, the hobby
  taxonomy and the limits are shared. A client/server mismatch then fails
  at compile time, not on a user's phone.
- **One Railway service** serves both the API and the landing page. Without
  `DATABASE_URL` it runs as landing-page-only and the API answers 503, so
  deploying before you add Postgres breaks nothing.
- **Auth:** email and password.
  - Passwords are hashed with PBKDF2-HMAC-SHA256 and a per-account salt;
    the work factor is stored with each hash so it can be raised later.
  - At least 8 characters, not one of the most common passwords, and not
    the email address.
  - Sign-up and sign-in are rate-limited to 20 a minute per IP address.
  - Sessions use random 256-bit tokens, stored only as hashes.

**Email.** With `RESEND_API_KEY` and `MAIL_FROM` set, a forgotten password is
replaced with an emailed code, and hosting a plan asks for a confirmed address.
Without them the server says it can't send email and asks nobody. Email verifies
less than a phone number did: one person can make many accounts. Photo verification (a live selfie matched to the
profile photos) is the usual answer and is on the roadmap.

---

## 5. Built vs roadmap

| Area | In this build | Before public launch | Later |
|---|---|---|---|
| Profiles | Short sign-up (name, birthday, gender, city, 3+ hobbies) straight into the app; Discover set up after (photos, prompts, what you're looking for), and needed on both sides to browse or be seen | Selfie verification | Age-range preference |
| Plans | Host, browse, join/leave, cancel, remove; up to three picked for you with a reason; sparks for plans that don't exist yet; a group chat on each plan; a passport of plans you were seen at; women-only plans; peer check-in; hidden credit; directions, add to calendar, "tell a friend where I'll be"; share links (`/p/{id}`, public side only) that open in the app; reminders the evening before and 2 hours before | Verification for women-only plans | A waitlist when a plan is full; editing a posted plan; recurring plans; venue/club pages |
| Chores | Post, ask, say yes or no; a hidden place; three audiences; ranked by near, soon and in common; a chat; "how was it?" with a match if both would again; a reminder before and "All good?" after | — | Same route; free right now; a partner café's open table |
| Discover | Photo deck ranked by shared hobbies and dealt for variety, one true line on a card, filters both ways, 30 likes/day, taking back a pass, passes that lapse after 45 days, match animation | — | "Met at" plan recaps |
| Chats | Threads, unmatch; openers for a new match; ask a match to a plan from the chat (a card they join from); notifications for new matches, messages, plan and chore changes while the app is closed, by push where a Firebase project is set up and by a check every ~15 minutes otherwise; likes in one note a day at most | The Firebase project | — |
| Safety | Block, report, deletion, venue privacy, moderation queue, holds, suspensions | A named Grievance Officer | — |
| Self-limits | Daily like cap; social-media nudge | Count Choicky's own browsing in the nudge | Weekly-picks mode |
| Auth | Email and password, lockout after repeated wrong passwords, reset and confirmation by email | An email provider's keys on the server | Sign in with Google |

---

## 6. Policy and privacy (read before publishing)

- **User-generated content.** Google Play requires apps with user content
  to have:
  - terms that ban objectionable content
  - in-app reporting and blocking
  - moderation that actually acts on reports

  All three exist. The third only works if someone opens the admin console
  every day: the promise is an acknowledgement in 24 hours.
- **Dating features** must be 18+ and rated for mature audiences. Expect
  more review scrutiny.
- **Account deletion.** Play requires both in-app deletion and a web link to
  request deletion. Both are built: *Profile → Delete account* in the app,
  and `/delete.html` on the server, which signs in with email and password
  and deletes immediately. Use `https://<your-domain>/delete.html` as the Play Console's
  deletion URL.
- **Data Safety form** declares:
  - email address, name, date of birth, gender, city
  - photos
  - religion (optional; sensitive personal data, see below)
  - approximate location (optional, rounded to about 1 km)
  - areas they're usually around, and which train they take (both optional)
  - hobbies, prompt answers and filters, and hobbies you said you're "in" for
  - swipes, matches and messages, plan group chats included
  - plans and chores, and what you say afterwards
  - a device identifier, for push (Firebase Cloud Messaging)

  All of it is used for app functionality only and never sold. Usage data
  is processed on the device only, so it is not "collected" in Play's
  sense. The privacy policy must say this.
- **India's DPDP Act 2023.** It requires:
  - a consent notice
  - use of data only for its stated purpose
  - deletion on request
  - a grievance contact

  Being 18+ only avoids the verifiable parental consent requirement for
  children's data.
- **Religion is sensitive.** It is optional, "Prefer not to say" is the
  same size as every other choice, and filtering by religion hides people
  who didn't answer (the filter screen says so). The consent notice must
  name it explicitly, and a breach would expose it, so it is a reason to
  keep the database small and access to it narrow. Have a lawyer read the privacy policy before launch.
  This section is a checklist, not legal advice.

---

## 7. Launch and money

- **Delhi and Mumbai, one side of each.** Density beats reach, and South Delhi or Bandra to
  Andheri is the size of a small city ([LAUNCH.md](LAUNCH.md)). Where you live:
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
| Nudges per nudge user per week | Falling over the first month | Whether the nudge changes anything. If it stays flat, remove it rather than escalate it |
| Matches that lead to meeting (self-reported) | ≥ 30% | Matching quality |
| Women's share of new profiles, per city | ≥ 40% | Pool health; below this, pause dating promotion |
| Reports per 1,000 plans | Falling | Safety |
