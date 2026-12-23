# How Choicky matches people

This is the whole algorithm: who can see whom, the order they appear in, which
plans are put in front of you, how a plan starts when nobody is hosting, and the
hidden credit score. Every number here comes from four files, so if you change a
weight, change it there and update this page:

- `core/src/main/kotlin/com/choicky/core/social/Discovery.kt`: visibility, the ranking score and how the deck is dealt.
- `core/src/main/kotlin/com/choicky/core/social/PlanPicks.kt`: plan picks and sparks.
- `core/src/main/kotlin/com/choicky/core/social/Chores.kt`: which chores come first, and what happens when someone doesn't turn up.
- `core/src/main/kotlin/com/choicky/core/social/Credit.kt`: the credit score, attendance verification and every credit weight.

The server (`server/.../SocialStore.kt`, `PlanStore.kt`, `SparkStore.kt`,
`ChoreStore.kt`, `Ledger.kt`) only feeds these functions data. `core/src/test/.../SocialTest.kt`
`PicksTest.kt` and `ChoresTest.kt`, and `server/src/test/.../ServerTest.kt`, `FunTest.kt`,
`ChoreTest.kt` and `SafetyTest.kt` pin the behaviour described here.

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
6. **Plans are ranked too, lightly.** The list stays in date order; up to three
   are lifted above it, each with a true reason.
7. **Three people make a group.** When nobody is hosting a hobby people here
   share, they say "I'm in", and at three the group exists before the plan does.
8. **Chores run on the same signals, weighed for minutes.** Near first, then soon,
   then something in common. And they feed the rest: someone you've met over a chore
   comes up early in Discover, and two people who'd both do it again match.

## What "more fun" means here

The easy way to make a swipe app more fun is to make swiping more rewarding:
hold back the likes, space out the matches, add a streak. That works, and it's
what Choicky's screen-time nudge exists to warn people about. So the rule for
anything added here is: **the fun has to be in the meeting, or lead to it.**

| Added | Why it's fun | What it isn't |
|---|---|---|
| Sparks | You find out other people want the thing you want, and watch the group fill | A counter to check: it tells you when something happens |
| Picks with a reason | "Someone you've met is going" is a reason to go | A feed: three at most, and only when the list is long |
| A dealt deck | Six climbers in a row is accurate and dull | A slot machine: the order is fixed by the rules below, and people who liked you still come first |
| The line on a card | "You're two of 4 people here into pottery" is a first message already | A score. It's never a match percentage, because we can't know one |
| The passport | A stamp for each hobby you turned up for | Points or a streak. It only grows, only you see it, and missing a week costs nothing |

**What would change this:** if sparks reach three and don't become plans within
a week more than half the time, the missing thing isn't interest, it's a host.
Then the next step is suggesting a time and a place, not more sparks.

## Step 1: who can see whom (hard rules)

`Discovery.mutual(a, b)`. Both of these must hold, and the check is symmetric:
if you can see someone, they can see you.

| Rule | Detail |
|---|---|
| Same city | One city's pool at a time. |
| Intents fit | Someone looking only for friends never sees someone looking only to date, and the other way round. "Open" (still figuring it out) fits both. |
| Gender | Their gender is in your "show me", and yours is in theirs. |
| Age | Each is inside the other's age range. |
| Distance | If either set a maximum distance, the pair must be within it. Measured from where the phone was, else the first area someone says they're around, else their city's centre. |
| Looking for | If you filtered by what people want, theirs must be in your list (and the other way round). |
| Religion | Same, if either filtered by religion. |
| Not blocked | A block in either direction hides two people from each other everywhere. |
| Complete profile | At least 4 photos, 3 hobbies and 3 prompt answers, and what they're looking for. |
| Not suspended or held | Someone a moderator suspended is gone everywhere. Someone held (see *Reports*) isn't shown to anyone new. |

Then the deck removes:

- anyone you've liked, matched with or unmatched;
- anyone you've passed in the last **45 days**. After that they can come round
  again: in a city with 300 people, passing for ever empties the deck for good.
  An unmatch never lapses;
- anyone who passed **you** in the last 45 days. A like for them would go
  nowhere, and you only have 30 a day. Nothing tells you they passed: they just
  aren't there, like anyone who doesn't fit.

What's left is ranked (step 2) and dealt (step 3), 20 at a time. Passes are
unlimited, and the last one can be taken back for 10 minutes.

## Step 2: the score

For a viewer *V* and a candidate *C*:

```
affinity = Σ rarity(h) for each hobby h you share
         + 0.5 × hobby categories you share (Mind, Learning, Active, Calm…)
         + 1.0 × prompt mentions (max 2)

score = affinity × credit_multiplier(V, C)
      + 6    if C already liked V
      + tie  (7 met at a plan, 5 met over a chore, 3 were on the same past plan, 2 going to the same plan)
      + 1.5  if C was active in the last 24 hours, 0.75 in the last week
      + 1.5 × (1 − km / reach)   (reach = V's max distance, or 25 km; never below 0)
      + 1.5  if C joined in the last 7 days
```

The last term is for newcomers: nobody has seen them, so without a hand they'd
start at the bottom and stay there. It's less than one shared hobby is worth.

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
| Chore | +5 | Both say the other turned up for a chore. Fifteen minutes is less than an evening, and more than a plan nobody vouched for. |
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

## Step 3: dealing the deck

`Discovery.deal`. Ranking is right about each person and says nothing about the
twenty together. Two adjustments, which only reorder people who already fit:

1. **No runs.** A card costs 1.5 for each of the last three cards with the same
   *lead* (the rarest hobby they share with you). At most 4.5, which is less than
   the 6 for someone who already liked you, so they still come first.
2. **Every fifth card is someone different:** the best-ranked person whose lead
   hasn't come up yet in this deck.

What that costs and buys, from running the real code over made-up cities (random
people, a few common hobbies and a long tail; first ten cards, 60 viewers each):

| People in the city | Fit you both ways | Same lead twice in a row | Different leads in ten cards | Average score |
|---|---|---|---|---|
| 100 | 20 | 2.9 → 0.6 | 4.4 → 5.1 | −2.5% |
| 300 | 73 | 3.2 → 0.5 | 3.5 → 5.1 | −3.6% |
| 1,000 | 229 | 3.2 → 0.5 | 3.2 → 5.1 | −4.2% |
| 5,000 | 1,294 | 4.5 → 0.9 | 2.6 → 4.8 | −5.1% |

The second column is the other lesson: with 300 people in a city, everyone who
fits you is a few evenings of swiping. That's why passes lapse, and why Plans,
not Discover, has to carry a young city.

Each card may carry one line, the first of these that's true:

| Line | When |
|---|---|
| "You're two of 4 people here into pottery" | Your rarest shared hobby is rare: at most 5% of the pool (or 4 people), in a pool of 20 or more |
| "Wrote about chess, one of yours" | Their prompts name a hobby of yours |
| "4 hobbies in common" | Four or more |
| "New here this week" | They joined in the last 7 days |

It never says that someone liked you.

## Step 4: which plans you're shown

`PlanPicks`. All open plans are listed by date. With four or more you could
join, up to three that score at least 3 are lifted above the list, a different
hobby each where possible, never a full one.

```
fit = 4 if the hobby is yours, or 1.5 if it's the same kind (Mind, Active, Craft…)
    + 3   for each person going you've been at a plan with (max 2)
    + 2.5 for each going you've matched with (max 2)
    + 1    if it's at two people (one more makes a group)
    + 0.75 if one or two places are left on a plan that's already a group
    + 0.75 if it's the host's first plan
    + lean(host's credit)                      (−1 … 1)
    + max(0, 1.5 − 0.25 × |days away − 2|)
    + 1.5 × (1 − km / 10), from 1.5 down to −1.5   (0 if either end isn't known)
```

The last line arrived with Delhi and Mumbai. Two random areas of Delhi NCR are 15 km apart,
and 17 km in Mumbai, so without it a plan in Noida was as good as one next door. It's worth
less than sharing the hobby: people cross a city for what they love, just not for anything.

Knowing someone there weighs most because it's what gets people out of the
house. First-time hosts get a hand because a host nobody joins doesn't host
twice, and hosts are the scarce side.

**Privacy.** Who is going is only shown to people who join. So the reason says
"Someone you've met is going" and never who; a server test checks no name leaks.

### Ideas, when there's little on

`World.ideasFor`. In Delhi and Mumbai, plans nobody has posted yet are suggested to whoever
might host them. First the season decides what's sensible: nothing strenuous outdoors in
Delhi from November to mid-February, only indoors or made-for-rain in the monsoon, early or
late in the heat. Then:

```
fit = 3 if the hobby is yours, 1 if it's the same kind
    + 2 − km / 6 from where you're around, from 2 down to −1
    + 0.75 if it only happens a few months a year
```

The same love of theatre gets Prithvi in Juhu and Shivaji Mandir in Dadar. Ties change weekly.

## Step 5: sparks, for plans that don't exist yet

`Sparks`. For a hobby of yours that at least three people here share and nobody
is hosting, Plans shows how many people are into it. You can say you're in.

- At **three in**, everyone in is told once. Three because it's the smallest
  group that isn't a date, and the smallest that earns credit.
- When someone posts a plan for that hobby, everyone in is told and can join.
  A women-only plan tells only women. If it's cancelled, whoever was in still is.
- "I'm in" lapses after **14 days**. It means soon, not some day.
- People see **how many** are in, never who. Blocked people don't count for each
  other. Saying you're in and not coming costs nothing: only joining a plan does.

This is the answer to the cold start. With 40 people in a city the chance that
one of them hosts pottery this week is small; the chance that three would come
if it existed is much larger, and now they can find that out.

## Step 6: plans, check-in and verification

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

### Reports

A report blocks at once and then waits for a person to decide it in the admin
console. Until then it costs nobody credit. Meanwhile, the open reports of the
last 30 days are added up, one per reporter:

| Reporter | Weight |
|---|---|
| Matched with them, or was on a plan with them | 1 |
| Only saw their card | ⅓ |
| Says they might be under 18, and dealt with them | 3 |
| Says they might be under 18, and hadn't | 1.5 |

At **3** they're *held*: not shown to anyone new in Discover, and nobody new can
join their plans, until someone decides. They can still use the app. Nobody is
suspended by software.

## Step 7: the credit score

### Events

| Event | Points | Condition | Cap |
|---|---|---|---|
| Attended | +10 × group × novelty × breadth | Verified at a plan | 3 per 7 days |
| Hosted | +12 × group × novelty × breadth | Host, verified, at least 3 verified | 2 per 7 days |
| Plan match | +8 each | Matched with someone you were both verified with at a plan. Once per pair, ever | 2 per 7 days |
| No-show | −15 | On the plan, nobody verified saw you, and at least 2 verified people said who came | none |
| Late leave | −5 | Left within 2 hours of the start. Once per plan | none |
| Late cancel | −10 | Host cancelled within 24 hours of the start while others were going | none |
| Stood up | −8 | Didn't turn up for a chore, from the second different person who says so in 60 days (step 8) | none |
| Reported | −8 | A moderator upheld a report by someone you were matched with or shared a plan with. Once per reporter | none |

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

**Chores never earn credit.** Two people and a coffee is far too cheap a way to farm it.

**Not penalised:** leaving more than 2 hours before the start, cancelling
more than 24 hours ahead or with nobody else going, being removed by a host,
leaving at any time because someone you blocked is going,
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

## Step 8: chores

`Chores`. A chore is fifteen minutes to an hour of company for something you're doing
anyway. It uses the signals Discover and Plans already have, with different weights,
because the question is different: not "who suits me?" but "who's worth a short walk, now?"

```
score = 4 × (1 − km / reach), from 4 down to −2      reach = 1 + minutes / 12  (15 min: 2.25 km, an hour: 6 km)
                                                     1 if nobody said where it is
      + 2 within 3 hours, 1 within 12, 0.5 later
      + 0.5 × Σ rarity(h) for hobbies you share      (max 3)
      + 2 if you've met or matched
      + lean(their credit)                           (−1 … 1)
      + 0.75 if they joined in the last 7 days
```

| Signal | Discover | Plans | Chores |
|---|---|---|---|
| Distance | up to 1.5 | 1.5 to −1.5 | **4 to −2**, by how long it is |
| When | none | up to 1.5, best at 2 days | **up to 2, soonest best** |
| Hobbies in common | **the base of the score** | up to 4 | up to 3 |
| Met before | up to 7 | 3 each, 2 people | 2 |
| Turns up | multiplies shared hobbies ×0.5–1.5 | −1 to 1 | −1 to 1 |

**"Fits you"** is stamped on at most one slip: the best, when there are three or more, it
scores at least 3 and it's within reach. The line on a slip is the first that's true: you've
met, you've matched, hobbies in common, close to you, starts soon, new here.

**What measuring changed.** The first weights gave distance 3 points and no penalty. On
made-up cities (300 people, 24 km across, 6 chores up), a shared common hobby kept winning,
and the slip stamped "Fits you" was 9 km away on average. That's no use for a coffee. With
the weights above:

| Chores up | First slip, by time alone | First slip, ranked | Something is within 2 km | …and it's first | Average distance of a "Fits you" |
|---|---|---|---|---|---|
| 3 | 10.8 km | 8.2 km | 16% | 15% | 2.2 km |
| 6 | 11.4 km | 6.0 km | 31% | 28% | 2.0 km |
| 15 | 10.9 km | 3.3 km | 56% | 44% | 1.9 km |

The middle column is the honest limit: with six chores up in a whole city, two times in
three there's nothing within 2 km to rank first. Only more people fix that.

### The same train

`Commutes`. A line, a direction and a half hour; up to three each, lapsing after 45 days. You
see how many take yours, and any other train with three or more. When the third person joins,
the first two are told, once. Nobody is ranked and nobody is named: from there it's a chore,
with its own asking and its own yes.

### What a chore does for the rest of Choicky

- **To Discover.** Two people who each say the other came have a tie worth +5, just under
  meeting at a plan, and their card says "You met at a café wait".
- **To Matches.** Afterwards each is asked "would you do it again?" If both would, they
  match, with no swipe. If only one would, nobody is told anything.
- **To the reliability score.** It can only cost you (below), never earn.
- **From Discover and Plans.** "People I know", one of the three audiences, means people
  you've matched with or met at a plan or a chore.

### Not turning up

A chore is usually two people, so there's nobody else to check with. One person's "they
didn't come" is written down and costs nothing. It costs 8 from the **second different
person** who says it within 60 days, and only while the one accused hasn't answered: if both
answer and disagree, it counts for nothing. So one spiteful person can't do damage, and
someone who does it to everyone can't hide. Saying you can't make it, however late, is free.

### Who sees one, and who gets in

- Whoever posts it chooses: everyone, women only, or people they know.
- Nobody joins. People ask, and whoever posted it sees their profile and says yes or no.
  Only a yes shows the place and opens the chat. A no looks the same as "full".
- Both need a photo, and a confirmed email where the server can send one.
- Three open requests and two open chores each. 6 am to 10 pm, today or tomorrow, somewhere
  public; places that read like a home or a room are refused.
- Nobody is ever listed as *available*. The board shows chores, never people.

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
| Report-bombing | A person decides every report before it costs anything. Strangers count a third towards a hold, once each, and a hold ends when it's decided | Phone or ID verification, so nine accounts cost nine identities |
| Saying "I'm in" to a spark from many accounts | It gains nothing but a plan nobody joins; blocked people don't count | The same |
| Signing up as a woman to get into women-only plans | Nothing beyond hosts' removal and reports | Verification scoped to women-only plans |
| Posting chores to be bought company, or selling it | No list of available people, approval both ways, "Asked for money" as a report reason, and the terms forbid it | Reading those reports the same day |
| Saying someone stood you up when they didn't | It costs nothing until a second person says so, and nothing if they answer | Contesting it |
| Popularity spiral (high credit means more matches, which means more plan matches, which means more credit) | Plan-match reward capped at 2 a week, once per pair; tanh flattens the top | Fine as is; watch the credit distribution once there's real data |

## What isn't built yet

- Verification (phone, selfie or ID). The biggest gap, for women-only plans especially.
- Learning from outcomes: the weights are hand-set, the new ones included, and
  no data backs them yet. Once there's data, the right target is "matches that
  turn into a conversation and a second plan", not likes. The admin console's
  *Launch gates* already count the newer bets: how many chores get asked about and happen, how many full sparks become a
  plan within a week, and how many joins go to a picked plan.
- Contesting a check-in.
