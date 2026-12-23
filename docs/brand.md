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
for it: the end of the film, the animated mark at the end of the home page,
and the app's opening animation and welcome screen (drawn in Compose by
`Mark.kt`, to the same recipe). Don't
use it small (under about 120px wide the glow turns to mud) or on light
backgrounds (a glow needs the dark).

## Chores: the day side

Everything in Choicky is dark glass lit by a lamp, because plans are evenings. Chores happen
in the daytime, so they're the same brand with the light changed: **paper, in daylight.**

| Part | What it is | Why |
|---|---|---|
| **The slip** | A paper token in the brand's cream, with a perforated stub | What a bank or a repair counter hands you while you wait |
| **The dial** | An hour, with the chore's minutes drawn where they really fall | 15 minutes is a quarter turn, and a 5:30 start begins at the bottom. The shape is information: it can be read across a list, and it runs down while the chore is on |
| **The gap** | A ring with a quarter lifted out, and a blue quarter coming to fill it | Your spare fifteen minutes, and someone else's. It's the logo's idea, told with time |
| **The stamp** | "You're in", in stamp ink, a little crooked | A yes should land. It's the one thing in the app that hits |
| **The colour** | Stamp ink `#245A8D` on paper; the same blue as light, `#A9CBE3`, on the dark | The app's only cool colour, so it's never mistaken for an error or a warning |

**Motion.** Slips feed out from above like tokens, a touch crooked, then straight. The dial
sweeps to its time. The room turns to daylight as you enter the tab. The introduction plays
once: your hour, a quarter going spare, someone else's quarter crossing over and clicking in.
It's under six seconds, a tap skips it, the *i* in Chores plays it again, and with
animations off in the phone's settings it opens on its last frame.

**The city map** belongs to both. It's the dark room seen from above: water a shade cooler, train
lines as faint wire, each neighbourhood a point of light. Lamplight means plans, daylight blue
means chores, a sand ring means it's yours, and a warm haze means people. It never shows a
person. It's drawn by `ui/components/CityMap.kt`, and always carries its credit to
OpenStreetMap where it can be read.

**Rules.** Paper is only for chores: a plan is never on paper, and a slip is never glass. Blue
is only for chores. Don't draw a dial that doesn't tell the right time.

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
| `web/pages/glowmark.html` | The site's animated glow (inlined by `web/pages/make.py`) |
| `app/src/main/res/drawable/ic_launcher_*.xml`, `ic_stat_choicky.xml` | The app icon, its themed (one-colour) layer, and the notification icon |

## Colour

The mark's light is soft peach and cream, from the brand's browns: hot `#FFF4E8`,
gold `#F7DCC0`, peach `#EBC7A3`, tan `#D2AC87`, sand `#B8987A`, dusk `#8C7360`.
The rest of the brand is the room it lights: `#171615` `#38312B` `#655447`
`#9A8068` `#CDB69A` `#F1E6D5`, with sand as the interface's accent.

## Using it

- Keep clear space around it of at least half a ring's radius.
- Next to the name, the rings are about as tall as the cap height plus a third,
  and the name is set in Inter Display Bold.
- Don't recolour it, outline it, separate the rings, swap which one is lit, or
  put the glow on a light background.
- On light backgrounds, use the one-colour ink version.
