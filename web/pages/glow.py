"""The warm glow behind the site's glass (and the film's): soft light in the brand's browns on warm
black, as if from a window at the top left, with a little of the logo's amber low on the right.
liquid-glass.js paints it into each glass area and bends it through the glass.

    python3 web/pages/glow.py OUT WIDTH HEIGHT [stage|page]

"stage" (the default) lights from the top left, for the film. "page" sits behind the whole site:
its light is on the right, so the left column, where the words are, stays dark enough to read.

Needs numpy and Pillow.
"""
import sys

import numpy as np
from PIL import Image

out, W, H = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
preset = sys.argv[4] if len(sys.argv) > 4 else "stage"
y, x = np.mgrid[0:H, 0:W].astype(np.float32)
u, v = x / W, y / H
aspect = W / H


def blob(cx, cy, r, sx=1.0, sy=1.0):
    """A soft round light at (cx, cy), in fractions of the frame; r is a fraction of the height."""
    dx, dy = (u - cx) * aspect / sx, (v - cy) / sy
    return np.exp(-(dx * dx + dy * dy) / (r * r))


def rgb(h):
    return np.array([int(h[i:i + 2], 16) for i in (1, 3, 5)], np.float32) / 255


col = np.zeros((H, W, 3), np.float32) + rgb("#0c0b0a")
STAGE = [  # colour, strength, position, size, stretch
    ("#cdb69a", 0.70, (0.12, 0.02), 0.28, (1.4, 0.9)),   # sand: the window light, top left
    ("#f1e6d5", 0.30, (0.06, 0.00), 0.12, (1.2, 0.8)),   # cream: where it's brightest
    ("#9a8068", 0.50, (0.66, 0.40), 0.20, (1.0, 1.3)),   # clay, a pool on the right
    ("#655447", 0.60, (0.22, 0.82), 0.28, (1.5, 1.0)),   # umber, low left
    ("#e8a867", 0.75, (0.96, 0.94), 0.22, (1.0, 1.0)),   # the logo's amber, low right
    ("#38312b", 0.55, (0.88, 0.12), 0.22, (1.0, 1.0)),   # bark, top right
]
PAGE = [  # light on the right, dark where the words are
    ("#cdb69a", 0.55, (0.86, 0.04), 0.30, (1.3, 0.9)),   # sand: the window light, top right
    ("#f1e6d5", 0.22, (0.93, 0.00), 0.11, (1.2, 0.8)),   # cream
    ("#9a8068", 0.42, (0.74, 0.52), 0.22, (1.0, 1.3)),   # clay, a pool on the right
    ("#655447", 0.50, (0.14, 0.90), 0.30, (1.5, 1.0)),   # umber, low left
    ("#d2ac87", 0.45, (0.97, 0.96), 0.20, (1.0, 1.0)),   # the logo's peach, low right
    ("#38312b", 0.45, (0.08, 0.10), 0.24, (1.0, 1.0)),   # bark, top left
]
lights = PAGE if preset == "page" else STAGE
for hexcol, k, (cx, cy), r, (sx, sy) in lights:
    col += rgb(hexcol)[None, None, :] * (k * blob(cx, cy, r, sx, sy))[:, :, None]
col = col / (1 + col * 0.55)                     # soft shoulder: light piles up without clipping
col = np.clip(col, 0, 1) ** 1.08
# A whisper of noise so the gradients don't band on the way through the glass
col += (np.random.default_rng(7).standard_normal((H, W, 1)).astype(np.float32)) * (1.2 / 255)
Image.fromarray((np.clip(col, 0, 1) * 255 + 0.5).astype(np.uint8)).save(out, quality=88, method=6)
print("wrote", out, f"{W}x{H}")
