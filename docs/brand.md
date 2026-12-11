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
