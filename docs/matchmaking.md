# How Choicky matches people

This is the whole algorithm: who can see whom, the order they appear in, how
plans feed into it, and the hidden credit score. Every number here comes from
two files, so if you change a weight, change it there and update this page:

- `core/src/main/kotlin/com/choicky/core/social/Discovery.kt`: visibility and the ranking score.
- `core/src/main/kotlin/com/choicky/core/social/Credit.kt`: the credit score, attendance verification and every credit weight.

The server (`server/.../SocialStore.kt`, `PlanStore.kt`, `Ledger.kt`) only feeds
these functions data. `core/src/test/.../SocialTest.kt` and
`server/src/test/.../ServerTest.kt` pin the behaviour described here.

## The short version

1. **Filters decide who can appear at all.** Both people have to fit each
   other's filters. Nothing below can override that.
2. **Shared interests decide the order.** Rare hobbies you share count for
   much more than common ones.
3. **Plans lift people.** Someone you met at a plan ranks almost as high as
   someone who has already liked you, and a match made with them earns both
   of you credit.
4. **Credit scales shared interests.** People who turn up to plans get their
   shared interests multiplied by up to 1.5; people who don't, by as little as
   0.5. The swing is twice as large when the person viewing has high credit
   too, so reliable people end up matched with reliable people.
5. **Credit can't create compatibility.** It multiplies what two people have
   in common. If they have nothing in common, there's nothing to multiply.

## Step 1: who can see whom (hard rules)

`Discovery.mutual(a, b)`. Both of these must hold, and the check is symmetric:
if you can see someone, they can see you.

| Rule | Detail |
|---|---|
| Same city | One city's pool at a time. |
| Intents fit | Someone looking only for friends never sees someone looking only to date, and the other way round. "Open" (still figuring it out) fits both. |
| Gender | Their gender is in your "show me", and yours is in theirs. |
| Age | Each is inside the other's age range. |
| Distance | If either set a maximum distance, the pair must be within it. A person who hasn't shared a location is placed at their city's centre for this check. |
| Looking for | If you filtered by what people want, theirs must be in your list (and the other way round). |
| Religion | Same, if either filtered by religion. |
| Not blocked | A block in either direction hides two people from each other everywhere. |
| Complete profile | At least 4 photos, 5 hobbies and 3 prompt answers. |

Then the deck removes anyone you've already swiped on or matched with, and
takes the top 20 by score. You get 30 likes a day; passes are unlimited.

## Step 2: the score

For a viewer *V* and a candidate *C*:

```
affinity = Σ rarity(h) for each hobby h you share
         + 0.5 × hobby categories you share (Mind, Learning, Active, Calm…)
         + 1.0 × prompt mentions (max 2)

score = affinity × credit_multiplier(V, C)
      + 6    if C already liked V
      + tie  (7 met at a plan, 3 were on the same past plan, 2 going to the same plan)
      + 1.5  if C was active in the last 24 hours, 0.75 in the last week
      + 1.5 × (1 − km / reach)   (reach = V's max distance, or 25 km; never below 0)
```

Ties are broken by whoever was active most recently.

### Rarity (why pottery beats cafés)

```
rarity(h) = ln((N + 1) / (n_h + 1)) + 1
```

*N* is everyone in the city pool and *n_h* is how many of them list hobby *h*.
This is inverse document frequency. Sharing something many people do says
little; sharing something few people do says a lot. In a pool of 400:

| Hobby | People with it | Rarity |
|---|---|---|
| Pottery | 12 | 4.43 |
| Bouldering | 30 | 3.56 |
| Chess | 60 | 2.88 |
| Books | 90 | 2.48 |
| Running | 150 | 1.98 |
| Café hopping | 200 | 1.69 |

The whole city pool counts towards rarity, including people you've already
swiped, so a hobby doesn't become "rare" just because you've seen everyone who has it.

**Prompt mentions:** one point each time one person's prompt answers name a
hobby the other has ("Bouldering at the old mill on Sundays"), up to 2.

### Plan ties

How two people know each other through plans, strongest first:

| Tie | Points | When |
|---|---|---|
| Met | +7 | Both were verified at the same plan (see check-in below). |
| Joined | +3 | Both were on a plan that has happened, and nobody said who came. |
| Going | +2 | Both are going to the same plan that hasn't started. |

If check-ins show one of you wasn't there, that plan creates no tie. Profiles
show "Met at *plan*" for Met and Joined, and "Also going to *plan*" for Going.
The match screen says "You and *name* met at *plan*" when it applies.

Met (+7) sits just under "already liked you" (+6) plus activity. That is
deliberate: a match that grows out of a plan is the outcome the app exists for.

### The credit multiplier

```
lean(s) = (s − 50) / 50                    (−1 … 1; 0 for a newcomer)
credit_multiplier(V, C) = 1 + 0.25 × lean(C) × (1 + max(0, lean(V)))
```

| Candidate credit → | 20 | 44 | 50 | 54 | 75 | 90 | 100 |
|---|---|---|---|---|---|---|---|
| Viewer at 50 (newcomer) | 0.85 | 0.97 | 1.00 | 1.02 | 1.13 | 1.20 | 1.25 |
| Viewer at 75 | 0.78 | 0.96 | 1.00 | 1.03 | 1.19 | 1.30 | 1.38 |
| Viewer at 90 | 0.73 | 0.95 | 1.00 | 1.04 | 1.23 | 1.36 | 1.45 |

Read across a row: the same candidate is worth more to a viewer who turns up
to things. That is the "reward the most attendees with better matches"
mechanism. People who attend most rise in everyone's deck, and they see other
reliable people rise furthest in theirs.

A viewer's low credit doesn't shrink anyone else's multiplier. It only
lowers that viewer's own place in other people's decks.

## Step 3: plans, check-in and verification

### Check-in

From the moment a plan starts until 72 hours later, everyone on it gets a
"Who came?" list of the other members and ticks the people they saw. Sending
it again replaces the earlier answer. Nobody sees who ticked whom.

During that window, leaving the plan, cancelling it, and removing people are
all locked. By then you either went or you didn't, and check-in says which.

### Who counts as verified

`Attendance.settle(members, vouches)`:

1. A member needs ticks from **other** members: 1 in a plan of up to 3
   people, 2 in anything bigger. Ticking yourself never counts.
2. Only ticks from verified members count. The rule is applied repeatedly:
   start by trusting everyone's ticks, work out who is verified, throw away
   ticks from anyone who isn't, and repeat until nothing changes.

So someone who didn't turn up can't tick a friend in, and in a plan of four
or more one friend alone can't vouch a no-show in.

### Settlement

72 hours after the start, a background job (every 10 minutes, safe to run on
several servers) settles the plan exactly once:

- **If nobody ticked anyone,** nothing happens. Silence isn't evidence.
- Otherwise each verified member is recorded as having attended, and the
  credit events below are written.

## Step 4: the credit score

### Events

| Event | Points | Condition | Cap |
|---|---|---|---|
| Attended | +10 × group × novelty × breadth | Verified at a plan | 3 per 7 days |
| Hosted | +12 × group × novelty × breadth | Host, verified, at least 3 verified | 2 per 7 days |
| Plan match | +8 each | Matched with someone you were both verified with at a plan. Once per pair, ever | 2 per 7 days |
| No-show | −15 | On the plan, nobody verified saw you, and at least 2 verified people said who came | none |
| Late leave | −5 | Left within 2 hours of the start. Once per plan | none |
| Late cancel | −10 | Host cancelled within 24 hours of the start while others were going | none |
| Reported | −8 | Reported by someone you were matched with or shared a plan with. Once per reporter | none |

**Group weight:** fewer than 3 verified people gives 0; exactly 3 gives
0.5; 4 gives 0.75; 5 or more gives 1. Two people meeting through a plan is a
date, not a group, and a pair can't farm credit from each other.

**Novelty:** `0.5 + 0.5 × (share of the other verified people you hadn't
been verified with in the last 60 days)`. A group of strangers earns full
credit and the same group again earns half. Regulars still earn, but the
reward goes to meeting new people, which is the app's purpose.

**Breadth:** `distinct people you've been verified with in the last 60 days
(this plan included) / 10`, at most 1. This is the guard against rings. A
closed group of *k* people can never get past (k − 1) / 10 however often it
meets, so a handful of accounts ticking each other stays near the middle.
The honest cost is that a real closed friend group looks exactly like a ring
and plateaus too. Without identity checks the two can't be told apart, and
the credit is meant for meeting new people. Your first plan counts at 0.4
(four new people), and a couple of plans with new faces gets you to full.

**Not penalised:** leaving more than 2 hours before the start, cancelling
more than 24 hours ahead or with nobody else going, being removed by a host,
being reported by a stranger who only saw your card, and changing gender
(women-only plans you were in are left or cancelled quietly).

### From events to a score

```
raw    = Σ points × 0.5^(age in days / 60)        (60-day half-life)
credit = 50 + 50 × tanh(raw / 120)                (0 … 100, newcomers at 50)
```

It's computed fresh every time Discover is built, so decay is always current.

| History | Raw | Credit |
|---|---|---|
| Newcomer | 0 | 50.0 |
| First plan, five people | 4 | 51.7 |
| First plan as host, five people | 8.8 | 53.7 |
| First plan, then matched with someone from it | 12 | 55.0 |
| One plan, three months ago | 1.4 | 50.6 |
| Monthly plans for a year, new faces | 78 | 78.6 |
| Weekly plans for a year, new faces | 127 | 89.2 |
| Weekly plans for a year, the same group of six | 32 | 62.9 |
| Hosting weekly for a year, new faces | 279 | 99.0 |
| One no-show | −15 | 43.8 |
| Two no-shows | −30 | 37.8 |
| One late leave | −5 | 47.9 |
| One late cancel | −10 | 45.8 |
| Reported by one person they met | −8 | 46.7 |
| A year of weekly plans, then one no-show | 112 | 86.6 |
| One no-show, then three weekly plans with new faces | 12 | 53.7 |

(Simulated with the real caps, novelty, breadth and decay; groups of five or
six verified people.)

Why this shape:

- **Neutral start.** A newcomer isn't behind anyone. Credit only moves on things people do.
- **tanh.** Each extra point counts for less as the score rises, so the top
  can't run away from everyone else, and no number of events goes past 0 or 100.
- **Decay.** Old behaviour fades. A no-show from last spring barely counts,
  and neither does a streak you stopped. Nobody banks points for ever.
- **One no-show costs more than a plan earns.** Enough to matter, not
  enough to sink someone who has been reliable for months (89 → 87).

## Women-only plans

- Only women can host them. A host picks "Who can join: Everyone / Women only".
- Only women can see them. Everyone else gets the same "not found" as for a
  plan that doesn't exist: they aren't listed and can't be opened by id or joined.
- After a change of gender on a profile, women-only plans open up again only
  after 30 days. Someone who stops being listed as a woman leaves the
  women-only plans they joined, and the ones they host are cancelled, with no
  credit penalty.
- Members and the host see the plan as usual. The host can remove anyone
  before the start, and anyone can report.

**What this does not do:** gender is self-declared. The 30-day wait stops
someone flipping it to get into one plan; it does nothing against a new
account created as a woman. Only verification can close that gap, by selfie
or ID, scoped to women-only plans. Until it exists, the app shouldn't
describe women-only plans as verified.

## A worked example

Aditya (credit 78.6: a plan a month with new people) opens Discover in
a pool of 400 in Pune. Three candidates:

| | Meera | Zoya | Sana |
|---|---|---|---|
| Shared hobbies | pottery, bouldering, books = 10.47 | chess, coding, books = 7.97 | running = 1.98 |
| Shared categories | 2 → 1.0 | 1 → 0.5 | 1 → 0.5 |
| Prompt mentions | 2 → 2.0 | 0 | 0 |
| **Affinity** | **13.47** | **8.47** | **2.48** |
| Her credit | 89.2 (turns up weekly) | 50 (new) | 37.8 (two no-shows) |
| × multiplier | 1.308 → 17.62 | 1.000 → 8.47 | 0.904 → 2.24 |
| Liked him already | | +6 | |
| Plan tie | Met at Thursday bouldering, +7 | | |
| Active | today, +1.5 | this week, +0.75 | today, +1.5 |
| Distance (reach 10 km) | 4 km, +0.90 | 9 km, +0.15 | 7 km, +0.45 |
| **Score** | **27.0** | **15.4** | **4.2** |

Without credit and without the plan, Meera would score 15.9, level with
Zoya. Meeting at a plan and turning up are what put her clearly first. If
Aditya and Meera match, each gets +8 credit for a match made through a plan.

## What is hidden and what is public

- **Hidden:** the number itself, for everyone, the person it belongs to
  included. It's never sent by the API (a server test checks that) and only
  used inside ranking.
- **Public, in the app:** "Turning up to plans you join, and saying who came
  afterwards, helps you in Discover. Not turning up counts against you."

Keeping the number hidden but the rules public is deliberate. A visible
number gets gamed and makes people anxious; secret rules that quietly shape
who you meet are a trust problem, and in some places a legal one too
(profiling disclosures). Saying *what* counts without showing the number is
the middle ground. If anyone ever asks why they see fewer people, this page
is the answer.

## How it can be gamed, and what limits it

| Attack | What limits it today | What would close it |
|---|---|---|
| A ring of friends (or fake accounts) running plans and ticking each other | Group weight (3+ needed), weekly caps, half credit for repeat groups, breadth, tanh. Running the maximum three plans a week for a year, a ring of 3 settles near 61, a ring of 5 near 83, a ring of 9 near 94. The prize is at most ×1.2–1.45 on shared interests, and only towards people they share interests with | Phone or ID verification (each ring account then costs a real identity); flagging closed groups that only ever meet each other |
| Ticking a friend who didn't come | Plans of four or more need two ticks, and only from people who were seen themselves | Optional location check-in at the venue |
| A group ganging up to mark someone a no-show | They must leave them unticked while at least 2 verified people check in; the penalty is one event that fades. The person can report | Contesting a no-show; human review of repeated disputes |
| Report-bombing | Only reports from people who matched with or shared a plan with them count, once per reporter, and they fade | A moderation queue that confirms reports before they count |
| Signing up as a woman to get into women-only plans | Nothing beyond hosts' removal and reports | Verification scoped to women-only plans |
| Popularity spiral (high credit means more matches, which means more plan matches, which means more credit) | Plan-match reward capped at 2 a week, once per pair; tanh flattens the top | Fine as is; watch the credit distribution once there's real data |

## What isn't built yet

- Verification (phone, selfie or ID). The biggest gap, for women-only plans especially.
- A moderation queue: reports cost credit without a human confirming them.
- Learning from outcomes: the weights are hand-set. Once there's data, the
  right target is "matches that turn into a conversation and a second plan",
  not likes.
- Contesting a check-in.
