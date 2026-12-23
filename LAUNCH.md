# Launching Choicky

Written 23 December 2026, for version 0.6.0. Updated the same day for
version 0.7.0: Chores, push, and opening in Delhi and Mumbai.

## The short version

**Choicky isn't ready for a public launch. It's ready for a closed test as soon as
you've done the first four things in section 1.** They're not code: a signing key,
two sets of server settings and a name.

"Every aspect perfect" isn't a bar anything can clear, and chasing it would keep you
from the one thing you can't know from here: whether people in one city turn up to
plans. So this plan swaps it for gates. Each stage has numbers that say go, wait or
stop, decided before you see the results, and the admin console's first page counts them.

The strongest case against launching soon is density, not quality. In a simulated
city of 300 people, everyone who fits you both ways is about 73 people, a few
evenings of swiping ([docs/matchmaking.md](docs/matchmaking.md)). No algorithm fixes
that. Plans first, in one part of town, hosted by someone who's there, does.

**Delhi and Mumbai, both first: what that costs.** I'd argued for one city. Two halves
the people in each, and you can only be in one of them. It can still work if you don't
launch in *cities*:

- **Open one side of each.** Two random areas of Delhi NCR are 15 km apart, and 17 km in
  Mumbai; only 3 pairs in 10 are within 10 km. Inside **South Delhi** (20 areas) it's
  5 km, and from **Bandra to Andheri** (9 areas) it's 4. Host, recruit and find clubs
  there until each is busy. The rest of each city can join, and will find it quieter.
- **Name a host in the city you're not in** before you invite anyone there. Without one,
  that city is a map with no lights on it. This is the thing most likely to sink the plan.
- **Judge them apart.** The console's launch gates now have a tab for each. If one passes
  and the other doesn't after eight weeks, put everything into the one that does.
- **Don't open Delhi outdoors.** From November to mid-February the air is often bad enough
  that officials suspend outdoor sport. The app suggests indoor plans there until then.
  Mumbai's January is its best month outside.

---

## 1. What only you can do

In this order. The first four block the closed test.

| # | What | Why it blocks | How |
|---|---|---|---|
| 1 | **Paste the signing key again** | Every release so far is signed with a throwaway key, so no install can ever be updated: people must uninstall and lose their place. The `CHOICKY_KEYSTORE_B64` secret holds 51 characters; the real one is about 5,700, so something else was pasted. | Copy the whole contents of `choicky.p12.b64` into the secret (README, *Signing*), run the workflow on `main`, and check the release notes say "permanent key". Keep two copies of the keystore, one offline. |
| 2 | **Switch on the admin console** and look at it every day | Reports now wait for a person. If nobody opens the console, nobody is moderated, and you've promised 24 hours. | Set `ADMIN_TOKEN` on Railway, if you haven't. I can't see your settings from here. |
| 3 | **Get a domain, then email** | Without email a forgotten password locks someone out for good, and anyone can sign up as anyone. The domain comes first because the server's address is built into every copy of the app and every shared link. | Buy the domain, point it at Railway, set `CHOICKY_API_URL` in GitHub. Verify it at Resend, then set `RESEND_API_KEY` and `MAIL_FROM` on Railway. |
| 4 | **Name a Grievance Officer**, and who runs Choicky | India's IT Rules ask for a named person, and the DPDP Act for an identifiable Data Fiduciary. The pages say "the Choicky team" and give a personal Gmail address. | Send me the name and address to use, or edit `grievances.html`, `privacy.html` and `child-safety.html`. |
| 5 | **Create a Firebase project**, for push | A fifteen-minute wait is over before a fifteen-minute check notices it. Chores works without this, badly | About 15 minutes: see *Push notifications* in the README. Four values go in GitHub, one key in Railway. |
| 6 | **Find a host for the other city** | You're in one of Delhi and Mumbai. Two plans a week in each is the seed of everything else | Someone sociable you trust, in South Delhi or Bandra to Andheri. The map's ideas give them a month of plans to start from. |
| 7 | Turn on database backups, and restore one | One bad day deletes everyone. An untested backup is a guess. | Railway → Postgres → Backups. |
| 8 | Read `child-safety.html` as a promise | It says you report child abuse material to the police and to NCMEC. Google Play asks you to certify that. Don't publish it if you won't do it. | Read it; tell me what to change. |
| 9 | Have a lawyer read the privacy policy and terms | Religion, gender and who someone wants to meet are in there. The main DPDP duties apply from about May 2027. | Before section 4's stage 3. |
| 10 | Choose a licence, or make the repository private | It's public with no licence: anyone can read it, nobody may use it, and the moderation thresholds are in it. | GitHub settings. The app downloads its updates from this repository's releases, so if you make it private, tell me first: the updater has to move. |

---

## 2. The algorithm: more fun, without becoming what it warns about

The full design, with every number, is in [docs/matchmaking.md](docs/matchmaking.md).

**The tension.** The quick way to make a swipe app more fun is to make swiping more
compulsive: hold back likes, add streaks, space out matches. Choicky has a feature
that warns you when apps do that to you. So the rule is: *the fun has to be in the
meeting, or lead to it.*

**What was wrong.** All the ranking went into Discover. Plans, the thing the app is
measured by, had none: a list sorted by date, and an empty page if nobody hosted.

| Now built | What it's betting on | Drop it if |
|---|---|---|
| **Sparks.** "I'm in" for a hobby nobody hosts; at three, everyone in is told | People want to come far more often than they dare to host | Under half of full sparks become a plan within a week. Then suggest a time and place before adding anything |
| **Picks.** Up to three plans lifted out, with a true reason | "Someone you've met is going" gets people out of the house | Under half of the joins made while plans were picked go to a pick. Passing doesn't prove picking caused it, since picks are the plans that suit people anyway; that takes a proper comparison, with more people |
| **A dealt deck.** No runs of one hobby; every fifth card is someone different | Variety is worth a little accuracy. Measured on made-up cities: repeats fall from about 3 in 10 cards to 0.5, for 3 to 5% off the average score | Likes per card fall |
| **One true line on a card** | It's a first message already written | Nobody opens with it |
| **Passes lapse after 45 days; no likes spent on someone who just passed on you** | A small city can't afford for ever | People complain of seeing the same faces |
| **Passport.** A stamp for each hobby you were seen at | Pride in having gone, with no streak to lose | Nobody looks at it by week four |

All the weights are set by hand, with no data behind them yet.

**Next, once there's data:** suggest when and where a full spark could meet, from
where its people live and when past plans filled. Then learn the weights from
matches that led to a second plan, never from likes.

---

## 3. What was wrong with the app

From the emulator's screenshots and the code. What the server and the app's client do is
covered by tests; the screens were walked through and looked at on an emulator. What only a
real phone or a person can judge is in section 6.

### Broken promises (the serious ones)

| Found | Now |
|---|---|
| "They won't be able to join again", said the app when a host removed someone. They could, and saw the venue again. | Fixed |
| "Hidden from each other everywhere, including plans", said the block. Both stayed on the plan. | Fixed: each comes off the other's plans. On someone else's plan, whoever blocked is warned and can leave free |
| The published app was the debug build: a computer could read its private files, and any other app could point it at a fake server to collect passwords. | Fixed: CI refuses to publish it |
| Reports went into a table nobody could act on. The only tool, deleting the account, freed the address to sign up again, and reporting someone deleted the conversation that proved it. | Fixed: a queue, suspensions, and the conversation if the reporter sends it |
| "Your birthday can't be changed." The server allowed it. | Fixed |
| A message that failed to send was lost: the box was cleared first. | Fixed: it stays, with *Try again* |

### The interface

| Found | Now |
|---|---|
| A new person's first screen was a list of three more things to do. | Opens on Plans, which works from the first minute |
| Small grey text, safety advice included, was 2.5 to 2.8:1 against its background. The minimum is 4.5. | Fixed everywhere, at the palette |
| Plans said "Nothing open yet" while it was still loading. | Fixed |
| Chats had no dates or times, and the keyboard covered the last message. | Fixed |
| The guest list was names only. You couldn't see who you were about to meet. | Faces that open a profile |
| *Leave plan* acted at once, with no warning that leaving late counts against you. | Asks, and says what it costs |
| Hosting offered nine start times, some already past, and lost everything if you turned the phone. | Any quarter hour, a suggested title, and it survives |
| Passing someone by accident was for ever. | Can be taken back |
| Forgetting your password was for ever. | A code by email (needs section 1, item 3) |
| A screen reader couldn't tell which choice was selected, or use the deck. | Fixed in code. **Not yet tried with TalkBack by a person who uses it** |
| Tapping the screen-time nudge with the app closed opened the wrong tab. | Fixed |

### Still weak

| What | Why it's still there |
|---|---|
| Notifications can be 15 minutes late, and later on phones that restrict background work (Xiaomi, Oppo, Vivo: common in India). | Push is built and off until you create the Firebase project (section 1, item 5). Those phones may hold back push too: test on one |
| The two cities' descriptions, spots and plan ideas are written by me, from knowledge and open map data. 101 of 111 areas were within a kilometre of where I'd put them before I checked, and the rest were corrected. I couldn't confirm museum closing days or last trains, so the app says to check. | Someone who lives there should read `Delhi.kt` and `Mumbai.kt` and fix what's off. It's plain text |
| Marathi, Hindi and Urdu appear only as words in English sentences. | See *English only* |
| Discover asks for four photos and three prompts before showing anything. | Your decision, and I'd test it: three photos and one prompt would let more people in, at some cost to quality |
| Women-only plans take someone's word for their gender. | Needs verification. Until then don't call them verified, and watch reports from them first |
| No automatic check on photos. | Look at each new person's photos in the console during the pilot. That stops working at about 50 sign-ups a day |
| English only. | Fine for one city; not for India |

---

## 4. Publishing

### What the stores require

| Requirement | State |
|---|---|
| A Play build that doesn't update itself. Play's policy forbids it, and the only build there was did it | **Done.** The `play` flavour; CI fails if the updater gets in |
| Published child safety standards, a contact, and reporting in the app ([policy](https://support.google.com/googleplay/android-developer/answer/14747720)) | Page and reporting **done**; you enter the link and contact in Play Console |
| Minors blocked in Play Console. Required of apps whose core is dating or matchmaking since March 2026 ([deadlines](https://support.google.com/googleplay/android-developer/table/12921780)) | **You:** turn on *Restrict Minor Access* |
| Account deletion, in the app and on the web | **Done:** `/delete.html` |
| Moderation of what people post | **Done**, if someone does it daily |
| A closed test with 12 people for 14 days in a row, if yours is a personal developer account made after November 2023 ([rule](https://support.google.com/googleplay/android-developer/answer/14151465)) | **You.** Opted in for all 14 days, so recruit 20. A company account skips this |
| Android developer verification. From 2027 Google is extending it to every country and every way of installing, your website included ([Google](https://developer.android.com/developer-verification)). Reports say it starts in January; I couldn't find a date for India | **You:** verify in Play Console and register `com.choicky.app`. Without it the website's APK may stop installing on new phones |

**One decision before you upload: the screen-time nudge.** It needs Android's Usage
Access, an odd thing for a social app to ask, and a likely question from a reviewer. I'd
leave it out of the first Play version and keep it on the website's. It isn't why anyone
will install Choicky. Say so and I'll do it.

**Use one signing key for both.** When Play Console offers to manage your key, give it
the one from section 1. Otherwise Google makes its own, and nobody can move between the
website's copy and Play's without uninstalling.

### Stages, and what lets you pass

The console's *Launch gates* shows most of these for the last 30 days, with how many
people or plans each is out of. Under about 20 plans, treat them as anecdotes.

| Stage | When | What | Go on if | Stop if |
|---|---|---|---|---|
| **0. Ready** | By 3 January | Section 1, items 1 to 8. Install the signed release on three real phones, one a Xiaomi or Vivo | An update installs over it; a reset email arrives; a test report is decided | |
| **1. Closed test** | 4 to 24 January | 20 people you know, one city. You host two plans a week. Play's 14 days run alongside | 12 or more still opted in; 4 plans happened; nothing in section 3's first table comes back | Fewer than half who joined a plan came |
| **2. One side of each city** | February and March | 100 to 300 people in South Delhi, and the same from Bandra to Andheri, each through 3 or 4 groups that already meet: a reading group, a run club, a theatre crowd, a quiz night | In each city: 2 plans attended per active person a month; 3 of 10 plans hosted by someone other than you or a club; women at least 40% of new profiles | Women under 30%, or a report about a plan you couldn't answer in 24 hours |
| **3. Open across both** | April, before the DPDP duties start in May | Play production, with the lawyer's changes in | The same numbers hold for four weeks without you hosting | |
| **4. A third city** | Only after that | Whichever has the longest waiting list (the console shows it). Add its id to `OPEN_CITIES` on Railway: no app update needed, and everyone waiting is emailed once | | |

**Chores has its own numbers**, four weeks after it opens to the one city:

| If | Then |
|---|---|
| Under 30% of chores get asked about | Fold it into Plans |
| Under 60% of agreed chores happen | Fix turning up before adding anything |
| Twice as many reports per 100 people met as plans | Limit it to people you know |

**Only Delhi and Mumbai take new people now.** Everyone else can ask to be told, and is
emailed when their city opens (once email is set up). Anyone already in another city stays.

**People to talk to first.** Groups that already do this, in the right parts of town: Lodhi
Reads (Lodhi Garden, Sundays) and Juhu Reads (Kaifi Azmi Park, Saturdays, 5 to 7). They were
running when I looked in December 2026. The app suggests going along to Juhu Reads, so ask
them before launch, and take it out if they'd rather not.

**It says Mumbai, never Bombay,** in every screen and page. The name is a live political
argument: in September 2025 a party threatened to agitate against a comedy show for using
the old one. Typing it still works. Keep it out of the store listing and posters too.

### Play Console answers

**Category:** Dating or Social; either brings the child safety rules. Matching people who
want a relationship is a core feature here, so answer as a dating app wherever it's asked.
**Content rating:** users interact, share photos and approximate location. **Target age:**
18 and over. **Ads:** none.

**Data safety:** everything below is collected for the app to work, encrypted in transit,
deletable, and not sold. Resend, Railway and Google (push) handle some of it for you, as service providers.

| Collected | Optional? |
|---|---|
| Email, name, date of birth, gender, what someone is looking for (sexual orientation can be inferred from it: declare it) | No |
| Photos, prompts, hobbies | Only for Discover (hobbies: no) |
| Religion | Yes |
| Approximate location, to about 1 km; areas you're around; which train you take | Yes |
| Messages, plan and chore chats, likes, plans, chores | No |
| Device identifier (Firebase, for push) | No |
| App usage (the nudge) | Read on the phone and never sent, so not "collected" |

**Short description** (80 characters at most):

> Small plans around the things you love doing, and the people who love them too.

**Full description, opening:**

> Thursday climbing. Sunday chess. A pottery wheel and three strangers.
>
> Choicky is for meeting people by doing something together. Join a small plan near you,
> or say "I'm in" for one that doesn't exist yet: at three people, it does. You see where
> to meet only once you've joined.
>
> Set up Discover and meet people one at a time, starting with who shares your rarest
> hobby. No feed, no follower counts, no streaks. For people 18 and over.

**Screenshots:** your site has a good rule, never to show invented people, so keep it: use
photos of real people who have agreed in writing. Plans first, then a spark, a group chat,
a profile, a match.

---

## 5. Features

**Built in 0.6:** sparks, picks, plan group chats, the passport, taking back a pass, email
codes, reports with a conversation, guest lists with faces.

**Built in 0.7:** Chores; push notifications; Delhi and Mumbai, mapped: 111 areas, 59 places to
meet, 65 seasonal plan ideas, 18 train lines, distances from where you're usually around, and
"Same train".

**Next, in order of what they're worth:**

1. **An open table.** One partner café holds a Choicky table at set hours, and whoever is
   passing sits down. The best answer to "someone readily available" while you're small:
   staffed, public, and it works with 100 people.
2. **A waitlist** when a plan is full, moving up by itself when someone leaves. Late
   leavers cost a group most, and this halves the damage.
3. **Editing a posted plan**, with everyone told. Today a wrong time means cancelling,
   which can count against the host.
4. **A selfie check**, first for women-only plans.
5. **"Same again next week"** after a plan that went well. The cheapest host is the last one.
6. **Weekly plans for clubs**, which is also where the money is (SOCIAL.md §7).

**Not doing, and why:** read receipts and typing dots (a thing to keep checking); streaks,
badges others can see, or a visible reliability score (gamed at once, and unkind);
paying to be seen (it sells the pool to whoever pays); an activity feed.

---

## 6. What hasn't been checked

- **A real phone.** Everything ran on an emulator with animations off. How swiping feels,
  how smoothly it runs on a ₹10,000 phone, and how the battery fares are unknown. 0.8 took out
  the blur and the gradients and turned on optimised builds with that phone in mind.
- **Push on a real phone.** The server's half is tested against a stand-in for Google, the
  app's half only compiles: it needs your Firebase project.
- **The live server.** This work isn't deployed. Merging to `main` deploys it and runs
  the new database changes. They only add, and I rehearsed them on a copy filled by the old
  version, but take a backup first.
- **Real email.** The codes are tested against a stand-in, not against Resend.
- **Real faces.** The design has only been seen with coloured shapes for photos.
- **Who's calling.** Sign-in is limited to 20 tries a minute per address, taken from a
  header Railway is said to set itself but doesn't promise to. A second limit, on everyone
  together, holds whatever the header says.
- **Load.** The matches list makes several queries per match. Fine for hundreds of people;
  look again before thousands.
- **Google's current wording.** I read the policies through search results, not the pages.
  Check each link before you submit.
