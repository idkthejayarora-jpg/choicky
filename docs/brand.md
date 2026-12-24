# The Choicky mark

Two rings. The right one is lit, brightest on its right, where the light comes
from. The left one is its shadow: the same ring, cast by the light, dimmer. Where
they overlap, the light comes through.

It is what Choicky is for. You go somewhere, and you're no longer on your own:
the second ring is there because the first one stepped into the light.

Every version is drawn by one script, from one set of numbers:

```
node brand/make.js
```

Don't edit the SVGs or the Android drawables it writes; change the script and
run it again. The geometry is two rings of radius 25 whose centres are 26 apart,
in a 120 x 80 field. The in-app drawing (`ui/components/Mark.kt`) uses the same
numbers.

## Two versions

**The logo** is flat: the lit ring in a gradient from tan to pale cream,
the shadow ring in a single sand, and the overlap tinted. Use it wherever the
mark is small or has to be read quickly: the app icon, the favicon, the site's
header and footer, notifications, and anywhere in the app's screens.

**The glow** is the same mark lit: the lit ring is sharp and blooms on its
bright side; the shadow ring is drawn plainly where it stands alone, and goes
soft, out of focus, where it passes inside the lit ring and merges into its
light; the overlap fills with light. It belongs where there's room and time
for it: the end of the film,
and the app's opening and welcome screen (drawn in Compose by
`Mark.kt`, to the same recipe). Don't
use it small (under about 120px wide the glow turns to mud) or on light
backgrounds (a glow needs the dark).

## The app and the site

Plain on purpose. The logo is the one thing that glows; the app around it is a dark room with
the light on what you can do.

| Part | Rule |
|---|---|
| **Surfaces** | Flat, in three even shades. No glass, blur, glow, outline or fade from one colour to another. Lists sit on the page; only what you type in, pick up or open gets a surface |
| **Type** | Instrument Sans for everything. Size and weight do the work. The serif is kept for the name, Choicky, on the welcome screen |
| **Colour** | Peach `#EBC7A3` for what you can do and what's yours. Everything else is cream on near-black |
| **Headings** | Only where a screen has two lists that would be confused. A list that explains itself has no name, and a form's rows carry their own. Never small spaced-out capitals |
| **Choosing** | A time is set on a clock, a day on a calendar, a number with minus and plus. One of a few is a row that opens. Chips are only for many small things: hobbies, parts of town |
| **Words** | One line of explanation at most, and only if someone would go wrong without it |
| **Motion** | Says what just happened, once, and stops. Nothing loops, and nothing fades up just because it's there. See below |

Four moments are allowed to be seen, and none of them makes anyone wait: the opening (under a
second), a match, a yes stamped on a chore, and the introduction to Chores.

**What moves, and what it says:**

| | |
|---|---|
| The map lights up from where you are, outwards | This is your city, and here's what's on in it. The first time only |
| The clock's hand comes round to the time, and the hours swell as it goes by | It's a clock, and it turns. The first time only |
| Chores' slips feed out like tokens from a machine | They're slips, one for each. The first time only |
| The line over the tabs slides; a tab comes in from the side it's on | Where you went |
| A new screen slides over, solid, and leaves the way it came | It's on top of the last one |
| The heart grows as you pull a card towards it, and sends out a ring | Your like left |
| The place lights up when you're let in, and so does the person you said yes to | This is what you were waiting for |
| "You're in" is stamped on the slip | A yes |
| Two photos meet, a ring is drawn round each, and light comes through where they overlap | A match, told with the logo |

Things you touch answer in under a fifth of a second. Nobody waits for any of it: the words and
buttons are there from the start. With animations off in the phone's settings, it's simply done.

**For anyone drawing here:** whatever moves is read while drawing (`graphicsLayer { }`,
`drawBehind { }`), never while composing. The kit is `ui/components/Kit.kt`; the clock and the
calendar are `TimeDial.kt`; the clock's sums are `ClockFace` in `core`, with tests.

**The site** (`web/`) follows the same table. It shows what the app does by doing it: the home
page opens on the app's map, read from the app's own source by `web/pages/city.py`, and Chores is
its clock, which you can turn. It says only what the app has, and nothing it shows is invented
without saying so.

### The clock

One face, two rings. The outer one is the hours: take the knob and turn it, on past twelve for
the other half of the day, or tap an hour. Hours that have gone, or can't be had, are dim. For a
chore there's an inner ring, the minutes, with the time you mean drawn where it falls; pull its
end to make it longer. Dragging the face anywhere else scrolls the page, so nobody changes a
time by accident.

## Chores: the day side

Plans are evenings. Chores happen in the daytime, so the room turns cool and the light turns
blue, and each chore is **a paper token**, the kind a bank or a repair counter hands you.

| Part | What it is | Why |
|---|---|---|
| **The slip** | Flat paper in the brand's cream, with a stub that tears off | It's the one thing in the app that isn't dark, so a chore is never mistaken for a plan |
| **The dial** | An hour, with the chore's minutes drawn where they really fall | 15 minutes is a quarter turn, and a 5:30 start begins at the bottom. It can be read across a list, it runs down while the chore is on, and it's the inner ring of the clock that set it |
| **The gap** | A ring with a quarter lifted out, and a blue quarter coming to fill it | Your spare fifteen minutes, and someone else's |
| **The stamp** | "You're in", in stamp ink, a little crooked | A yes should land |
| **The colour** | Stamp ink `#245A8D` on paper; the same blue as light, `#A9CBE3`, on the dark | The app's only cool colour, so it's never mistaken for an error or a warning |

The introduction plays once above the words, which are there from the start; the *i* in Chores
plays it again.

**The city map** belongs to both. It's the dark room seen from above: water a shade cooler, train
lines as faint wire, each neighbourhood a point of light. Peach means plans, blue means chores, a
ring means it's yours, and a faint disc means people. It never shows a person. It's drawn by
`ui/components/CityMap.kt`, and always carries its credit to OpenStreetMap where it can be read.

**Rules.** Paper is only for chores: a plan is never on paper. Blue is only for chores. Don't draw
a dial that doesn't tell the right time.

The drawing is in `ui/components/Paper.kt`; the introduction in `ui/screens/ChoresIntro.kt`.

## Files

| File | Use |
|---|---|
| `brand/choicky-mark.svg` | The logo, on dark backgrounds |
| `brand/choicky-mark-white.svg` | One colour, on dark or photos |
| `brand/choicky-mark-ink.svg` | One colour, on light backgrounds |
| `brand/choicky-mark-glow.svg` | The glow, on black only |
| `brand/choicky-icon.svg` | The app icon with its corners rounded |
| `brand/choicky-icon-square.svg` | The app icon, square (stores round it themselves) |
| `brand/png/choicky-icon-512.png` | Google Play's icon |
| `brand/png/*-1024.png` | The above as PNGs, for press and decks |
| `web/site/favicon.svg`, `mark.svg`, `icon-192.png`, `icon-512.png` | The site |
| `app/src/main/res/drawable/ic_launcher_*.xml`, `ic_stat_choicky.xml` | The app icon, its themed (one-colour) layer, and the notification icon |

## Colour

The mark's light is soft peach and cream, from the brand's browns: hot `#FFF4E8`,
gold `#F7DCC0`, peach `#EBC7A3`, tan `#D2AC87`, sand `#B8987A`, dusk `#8C7360`.
The rest of the brand is the room it lights: `#171615` `#38312B` `#655447`
`#9A8068` `#CDB69A` `#F1E6D5`. The accent, in the app and on the site, is the mark's peach.

## Using it

- Keep clear space around it of at least half a ring's radius.
- Next to the name, the rings are about as tall as the cap height plus a third,
  and the name is set in Instrument Serif, as in the header of the site.
- Don't recolour it, outline it, separate the rings, swap which one is lit, or
  put the glow on a light background.
- On light backgrounds, use the one-colour ink version.
