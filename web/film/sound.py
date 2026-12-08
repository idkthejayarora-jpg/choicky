"""
The film's soundtrack: every sound and the score are synthesised here, cued to
the same timeline as film.html (its CUES), so there are no samples to license
and the sound re-renders with the picture.

The score follows the light: near silence while the room is dark, a chord
that opens with the first bloom, a soft pulse once you're going, a held chord
at "Find your people", and a resolution on the mark. Every light sweep gets a
breath of air that travels left to right with it.

    python3 web/film/sound.py out.wav

Needs numpy and scipy. render.js runs it and muxes the result into the MP4s.
"""
import sys

import numpy as np
from scipy import signal
from scipy.io import wavfile

SR = 48_000
DUR = 34.0
N = int(SR * DUR)
rng = np.random.default_rng(20261207)

dry = np.zeros((N, 2))    # effects, straight
send = np.zeros((N, 2))   # effects into the room
music = np.zeros((N, 2))  # piano, pad, bass and the pulse; ducked by the pulse
kicks = []


# ---------------------------------------------------------------- basics
def tt(d):
    return np.arange(int(d * SR)) / SR


def midi(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def stereo(x, pan=0.0):
    """Equal-power pan; pan may be a number or a per-sample array in -1..1."""
    a = (np.asarray(pan) + 1) * np.pi / 4
    return np.stack([x * np.cos(a), x * np.sin(a)], 1)


def place(bus, x, t, gain=1.0, pan=0.0):
    if x.ndim == 1:
        x = stereo(x, pan)
    # Short fades at both ends, so no sound starts or stops with a click
    x = x.copy()
    a, r = min(len(x), int(0.0006 * SR)), min(len(x), int(0.006 * SR))
    x[:a] *= np.linspace(0, 1, a)[:, None]
    x[len(x) - r:] *= np.linspace(1, 0, r)[:, None]
    i = int(round(t * SR))
    if i < 0:
        x, i = x[-i:], 0
    n = min(len(x), N - i)
    if n > 0:
        bus[i:i + n] += x[:n] * gain


def norm(x, peak=1.0):
    m = np.max(np.abs(x))
    return x * (peak / m) if m > 0 else x


def sos(kind, f, order=2):
    return signal.butter(order, f, kind, fs=SR, output="sos")


def filt(x, kind, f, order=2):
    return signal.sosfilt(sos(kind, f, order), x, axis=0)


# ---------------------------------------------------------------- sounds
def whoosh(d, f0, f1, peak=0.6, bw=0.9, rise=2.0, fall=1.6, pan0=0.0, pan1=0.0):
    """Air moving past: pink noise through a band that sweeps from f0 to f1."""
    n = int(d * SR)
    x = rng.standard_normal(n + 4096)
    f, tf, Z = signal.stft(x, SR, nperseg=1024, noverlap=768)
    u = np.clip(tf / d, 0, 1)
    fc = f0 * (f1 / f0) ** u
    g = np.exp(-0.5 * (np.log2((f[:, None] + 1) / fc[None, :]) / bw) ** 2)
    Z *= g / np.sqrt(np.maximum(f, 30))[:, None]
    _, y = signal.istft(Z, SR, nperseg=1024, noverlap=768)
    y = y[:n]
    u = np.arange(n) / n
    env = np.where(u < peak, (u / peak) ** rise, ((1 - u) / (1 - peak + 1e-9)) ** fall)
    y = norm(y * env)
    return stereo(y, pan0 + (pan1 - pan0) * u)


def bell(f, d=1.6, bright=1.0):
    """Glassy bell: inharmonic partials, each dying away at its own rate. The width is a
    detuned copy added to one side and taken from the other, so the bell sums to mono
    (one phone speaker) without beating."""
    t = tt(d)
    parts = ((1, 1.0, 1.0), (2.0, 0.42, 0.62), (2.76, 0.28 * bright, 0.45), (4.07, 0.15 * bright, 0.3), (5.4, 0.08 * bright, 0.2))
    att = 1 - np.exp(-t / 0.0015)
    L = np.zeros_like(t)
    R = np.zeros_like(t)
    for r, a, k in parts:
        env = a * np.exp(-t / (d * k / 4.6)) * att
        mid = np.sin(2 * np.pi * f * r * t)
        side = 0.35 * np.sin(2 * np.pi * f * r * (1 + 0.0012 * r) * t + 0.3)
        L += env * (mid + side)
        R += env * (mid - side)
    return norm(np.stack([L, R], 1))


def click(f=2600, d=0.07):
    t = tt(d)
    tone = 0.6 * np.sin(2 * np.pi * f * t) * np.exp(-t / 0.007) + 0.3 * np.sin(2 * np.pi * f * 0.5 * t) * np.exp(-t / 0.014)
    tick = filt(rng.standard_normal(len(t)) * np.exp(-t / 0.0012), "highpass", 2500)
    return norm(tone + 0.6 * tick)








def shimmer(d, lo=2400, hi=9500, k=30):
    t = tt(d)
    out = np.zeros((len(t), 2))
    for _ in range(k):
        f = np.exp(rng.uniform(np.log(lo), np.log(hi)))
        start = rng.uniform(0, 0.5)
        local = np.clip((t / d - start) / (1 - start), 0, 1)
        env = np.sin(np.pi * local) ** 2 * (0.6 + 0.4 * np.sin(2 * np.pi * rng.uniform(4, 11) * t + rng.uniform(0, 6)))
        out += stereo(env * np.sin(2 * np.pi * f * t + rng.uniform(0, 6)) / np.sqrt(f / lo), rng.uniform(-0.8, 0.8))
    return norm(out)
















def piano(f, d=3.2, vel=0.6):
    """A felt piano note: slightly stretched partials, two strings a hair apart,
    a soft hammer, and upper partials that die first."""
    t = tt(d)
    L = np.zeros_like(t)
    R = np.zeros_like(t)
    att = 1 - np.exp(-t / 0.0025)
    for h in range(1, 11):
        fh = f * h * np.sqrt(1 + 0.00035 * h * h)
        if fh > 9000:
            break
        a = (1 / h ** 1.25) * np.exp(-(h - 1) * (1.15 - vel) * 0.55)
        tau = d * 0.42 / (1 + 0.38 * (h - 1))
        env = a * (0.6 * np.exp(-t / (tau * 0.22)) + 0.4 * np.exp(-t / tau)) * att
        ph = rng.uniform(0, 6)
        L += env * np.sin(2 * np.pi * fh * (1 - 0.0005) * t + ph)
        R += env * np.sin(2 * np.pi * fh * (1 + 0.0005) * t + ph + 0.4)
    hammer = filt(rng.standard_normal(len(t)), "lowpass", 2200) * np.exp(-t / 0.006) * 0.12
    x = np.stack([L + hammer, R + hammer], 1)
    x = filt(x, "lowpass", 1800 + 3600 * vel)
    x *= np.clip((d - t) / 0.25, 0, 1)[:, None]
    return norm(x) * vel


def mallet(f, d=1.2):
    """A soft wooden mallet: the fundamental and the marimba's fourth-partial ring."""
    t = tt(d)
    s = np.sin(2 * np.pi * f * t) * np.exp(-t / 0.32) + 0.22 * np.sin(2 * np.pi * f * 3.93 * t) * np.exp(-t / 0.06)
    s += 0.05 * np.sin(2 * np.pi * f * 9.2 * t) * np.exp(-t / 0.015)
    return norm(s * (1 - np.exp(-t / 0.0015)))


def air(d, g, t0, lo=450, hi=3200):
    """The sound of a sweep of light: air that swells and travels left to right."""
    fx(whoosh(d + 0.25, lo, hi, peak=0.55, bw=1.3, rise=1.4, fall=1.7, pan0=-0.6, pan1=0.6), t0 - 0.05, g, room=0.5)
    fx(shimmer(d + 0.2, 6000, 12000, 10), t0, g * 0.18, room=0.6)


def bloom(t0, g=1.0, lift=0.6):
    """Light flooding the frame: a breath drawn in, then a warm, soft bloom."""
    fx(whoosh(lift, 220, 5200, peak=0.97, bw=0.9, rise=2.4, fall=0.5), t0 - lift, 0.32 * g, room=0.4)
    t = tt(2.2)
    body = filt(rng.standard_normal(len(t)), "bandpass", [180, 1400]) * np.exp(-t / 0.35) * (1 - np.exp(-t / 0.01))
    sub = np.sin(2 * np.pi * np.cumsum(40 + 30 * np.exp(-t / 0.08)) / SR) * np.exp(-t / 0.7) * (1 - np.exp(-t / 0.006))
    warm = np.sin(2 * np.pi * 98 * t) * np.exp(-t / 0.3) + 0.5 * np.sin(2 * np.pi * 147 * t) * np.exp(-t / 0.25)
    fx(norm(0.5 * norm(body) + 0.6 * sub + 0.25 * warm), t0, 0.42 * g, room=0.7)
    fx(shimmer(2.2, 3000, 11000, 26), t0 - 0.05, 0.08 * g, room=0.8)


def softkick(t0, g=0.4):
    t = tt(0.5)
    s = np.sin(2 * np.pi * np.cumsum(46 + 74 * np.exp(-t / 0.032)) / SR) * np.exp(-t / 0.2)
    s += 0.22 * np.sin(2 * np.pi * 168 * t) * np.exp(-t / 0.035)   # the knock a phone can play
    place(music, s, t0, g)
    kicks.append(t0)


def shaker(t0, g=0.05):
    t = tt(0.12)
    s = filt(rng.standard_normal(len(t)), "bandpass", [4500, 11000]) * (1 - np.exp(-t / 0.008)) * np.exp(-t / 0.045)
    place(music, norm(s), t0, g, pan=0.2)


def softbass(t0, m, d, g=0.2):
    t = tt(d)
    f = midi(m)
    s = np.sin(2 * np.pi * f * t) + 0.3 * np.sin(4 * np.pi * f * t) + 0.12 * np.sin(6 * np.pi * f * t)
    env = (1 - np.exp(-t / 0.02)) * np.clip((d - t) / 0.3, 0, 1) * (0.75 + 0.25 * np.exp(-t / 0.6))
    place(music, filt(s * env, "lowpass", 900), t0, g)


def softpad(t0, notes, d, g=0.12, att=1.2, rel=1.6, bright=2400):
    t = tt(d)
    out = np.zeros((len(t), 2))
    for m in notes:
        f = midi(m)
        for cents, p in ((-6, -0.75), (0, 0.0), (6, 0.75)):
            ff = f * 2 ** (cents / 1200)
            v = sum((1 / h ** 1.9) * np.sin(2 * np.pi * ff * h * t + rng.uniform(0, 6)) for h in range(1, 7))
            out += stereo(v, p)
    env = np.minimum(1, t / att) ** 2 * np.clip((d - t) / rel, 0, 1)
    out *= (env * (1 + 0.05 * np.sin(2 * np.pi * 0.2 * t)))[:, None]
    place(music, filt(norm(out), "lowpass", bright), t0, g)


def fx(x, t, g, pan=0.0, room=0.35):
    place(dry, x, t, g, pan)
    place(send, x, t, g * room, pan)


# ---------------------------------------------------------------- cues
# Times match film.html: the sweeps in GROUPS, FLASHES, TAPS, TICKS, the wipe and the mark.

# 1. Dark: a quiet room, a phone's glow, a feed going by
t = tt(5.0)
shape = np.minimum(1, t / 0.8) * np.clip((5.0 - t) / 0.5, 0, 1)
rumble = filt(rng.standard_normal(len(t)), "lowpass", 180) * shape
place(dry, stereo(norm(rumble), 0.0), 0.0, 0.018)
drone = sum(np.sin(2 * np.pi * midi(38) * h * t * (1 + 0.002 * (h % 3 - 1))) / h ** 1.4 for h in range(1, 8))
place(dry, stereo(norm(filt(drone, "lowpass", 500) * shape)), 0.0, 0.022)
glow = (np.sin(2 * np.pi * midi(81) * t) + np.sin(2 * np.pi * midi(81) * 1.003 * t)) * shape * np.clip(1 - (t - 2.9) / 0.5, 0, 1)
place(send, stereo(norm(glow)), 0.0, 0.012)
for at in (0.25, 1.55, 2.4):
    fx(whoosh(0.32, 1400, 3800, peak=0.3, bw=0.8), at, 0.035, 0.3, room=0.2)
air(0.85, 0.07, 0.55)
air(1.2, 0.11, 0.95)

# The nudge lands, and the light starts to warm
fx(bell(midi(81), 1.8, 0.5), 3.04, 0.11, 0.15, room=0.8)       # A5
fx(bell(midi(88), 2.0, 0.5), 3.16, 0.08, 0.15, room=0.8)       # E6
fx(whoosh(1.4, 120, 900, peak=0.9, bw=1.4, rise=2.0, fall=1.0), 3.4, 0.1, room=0.5)
fx(click(1900, 0.05), 4.2, 0.14, 0.15, room=0.3)

# 2. The first bloom: the light comes on, and the music with it
bloom(4.8, 1.25, lift=0.7)
BAR = 16.7 / 6                      # six bars from the first bloom to the second
BEAT = BAR / 4
CH = {
    "D": (38, [57, 61, 64, 66], [62, 66, 69, 73, 76]),
    "Bm": (35, [57, 61, 62, 66], [59, 62, 66, 69, 73]),
    "G": (43, [54, 57, 59, 62], [55, 59, 62, 66, 69]),
    "A": (45, [57, 62, 64, 69], [57, 62, 64, 69, 71]),
}
PLAN = ["D", "Bm", "G", "A", "D", "Bm", "G", "A"]
ARP = [(0, 0, 0.55), (1.5, 2, 0.4), (2, 1, 0.45), (3, 3, 0.4)]   # (beat, chord tone, velocity)
for i, name in enumerate(PLAN):
    t0 = 4.8 + i * BAR
    bass_m, pad_n, arp = CH[name]
    if t0 > 26.0:
        break
    softpad(t0 - 0.2, pad_n, BAR + 1.4, g=0.11 if i < 6 else 0.14, att=0.9)
    for beat, tone, vel in ARP:
        at = t0 + beat * BEAT
        if 10.5 < at < 15.0:
            vel *= 0.8
        if at < 25.4:
            place(music, piano(midi(arp[tone] + 12), 3.0, vel), at, 0.22)
    if i >= 4:                       # once you're going: bass and a soft pulse
        softbass(t0, bass_m + 12, BAR * 0.98, g=0.17)
    if i in (4, 5):
        for b in range(4):
            softkick(t0 + b * BEAT, 0.32 if b % 2 == 0 else 0.22)
            for e in range(2):
                shaker(t0 + b * BEAT + e * BEAT / 2, 0.045 if e else 0.03)
# A held chord for "Find your people": the melody steps down over it
for j, (n, dt) in enumerate([(78, 0.0), (76, 0.7), (74, 1.4), (73, 2.3)]):
    place(music, piano(midi(n), 3.6, 0.5 - j * 0.05), 21.5 + 0.55 + dt, 0.2)

fx(shimmer(0.9, 6000, 12000, 12), 5.1, 0.045, room=0.5)        # the sheen across the glass
air(0.7, 0.12, 5.4)
air(1.0, 0.2, 5.75)
fx(click(1900, 0.05), 7.3, 0.2, -0.1, room=0.3)
fx(whoosh(0.45, 700, 2600, peak=0.4, pan0=0.4, pan1=-0.4), 7.38, 0.12, room=0.3)
fx(whoosh(1.0, 300, 1200, peak=0.6, bw=1.4), 8.0, 0.07, room=0.4)

# You're in: the button gives off light
fx(click(1900, 0.05), 9.2, 0.22, 0.1, room=0.3)
for i, n in enumerate([86, 90, 93]):                             # D6 F#6 A6
    fx(bell(midi(n), 2.2, 0.45), 9.24 + i * 0.07, 0.1, (i - 1) * 0.3, room=0.9)
air(0.85, 0.2, 9.5)

# 3. Thursday, 7 pm: everything goes soft, lights in the distance
fx(whoosh(1.3, 2400, 260, peak=0.35, bw=1.3), 10.8, 0.12, room=0.5)
for at, n, p in ((11.35, 93, -0.6), (11.8, 90, 0.5), (12.4, 98, -0.2), (13.1, 93, 0.7), (13.7, 86, -0.5)):
    fx(bell(midi(n), 2.4, 0.3), at, 0.05, p, room=1.0)
air(1.15, 0.22, 11.8)
air(0.8, 0.12, 12.85)
fx(whoosh(1.0, 260, 2600, peak=0.75, bw=1.3, rise=1.8), 14.25, 0.13, room=0.5)

# 4. Who came, and the thread
fx(shimmer(0.9, 6000, 12000, 12), 15.0, 0.045, room=0.5)
air(0.7, 0.12, 15.4)
air(1.0, 0.2, 15.75)
for at, n in zip((16.9, 17.3, 17.7), (81, 86, 90)):             # A5 D6 F#6
    fx(click(2400, 0.03), at, 0.1, -0.25, room=0.2)
    fx(mallet(midi(n)), at + 0.005, 0.17, -0.25, room=0.6)
fx(whoosh(0.75, 900, 6000, peak=0.5, bw=1.0, pan0=-0.7, pan1=0.7), 18.45, 0.2, room=0.4)
fx(shimmer(0.7, 5000, 12000, 14), 18.5, 0.06, room=0.6)
air(0.7, 0.12, 19.2)
air(1.0, 0.2, 19.55)
fx(mallet(midi(93), 1.4), 19.56, 0.09, 0.35, room=0.8)          # "Same time?"
fx(mallet(midi(86), 1.4), 20.01, 0.08, -0.35, room=0.8)         # "Neel and Zoya are in"
fx(mallet(midi(90), 1.4), 20.08, 0.07, -0.35, room=0.8)

# 5. The second bloom: Find your people
fx(whoosh(0.6, 900, 300, peak=0.4), 20.95, 0.1, room=0.4)
bloom(21.5, 1.2, lift=0.7)
air(1.6, 0.3, 22.0, 380, 2800)
fx(whoosh(1.0, 1800, 220, peak=0.3, bw=1.4), 25.3, 0.1, room=0.6)

# 6. The lit ring draws itself in light, blooms as it closes, and casts its shadow,
#    which slides out to make the second ring; the overlap fills; the name is lit
t = tt(1.4)
fr = midi(69) * (midi(76) / midi(69)) ** np.clip(t / 1.25, 0, 1)
s = np.sin(2 * np.pi * np.cumsum(fr) / SR) * np.sin(np.pi * np.clip(t / 1.4, 0, 1)) ** 2 * (1 + 0.15 * np.sin(2 * np.pi * 5 * t))
fx(s, 26.35, 0.06, 0.3, room=0.9)
fx(shimmer(1.3, 5000, 11000, 12), 26.35, 0.035, 0.3, room=0.7)
bloom(27.6, 0.7, lift=0.5)
fx(whoosh(1.1, 900, 220, peak=0.35, bw=1.3, pan0=0.5, pan1=-0.5), 27.45, 0.14, room=0.6)   # the shadow, sliding left
for i, n in enumerate([62, 66, 69, 73, 76, 81]):                 # Dmaj9, spread, as the overlap fills
    fx(bell(midi(n), 4.0, 0.55), 28.0 + i * 0.045, 0.09, (i - 2.5) * 0.25, room=1.0)
    place(music, piano(midi(n), 5.5, 0.42), 28.0 + i * 0.045, 0.14)
softpad(27.8, [50, 57, 61, 64, 66], 6.2, g=0.16, att=0.5, rel=3.6)
softbass(28.0, 38 + 12, 5.7, g=0.15)
air(1.0, 0.14, 28.7)


# ---------------------------------------------------------------- mix
# The kick pumps the music: pad and bass dip for a moment on every hit.
duck = np.ones(N)
tn = np.arange(N) / SR
for k in kicks:
    i = int(k * SR)
    j = min(N, i + int(0.5 * SR))
    duck[i:j] -= 0.22 * np.exp(-(tn[i:j] - k) / 0.15)
music *= np.clip(duck, 0.6, 1)[:, None]
# When the picture goes out of focus, so does the music: through a low-pass and back.
soft = np.interp(tn, [10.8, 11.9, 14.25, 15.25, 25.2, 26.1], [0, 0.85, 0.85, 0, 0, 1])
music = music * (1 - soft)[:, None] + filt(music, "lowpass", 650, 4) * soft[:, None] * 1.25


def room(x, rt=2.4):
    n = int(rt * SR)
    t = np.arange(n) / SR
    pre = int(0.014 * SR)
    ir = np.zeros((n + pre, 2))
    for c in range(2):
        noise = rng.standard_normal(n) * np.exp(-6.9 * t / rt)
        ir[pre:, c] = filt(noise, "lowpass", 5200) + 0.4 * filt(noise, "lowpass", 1800) * (t / rt)
    ir /= np.sqrt(np.sum(ir ** 2, axis=0))
    return np.stack([signal.fftconvolve(x[:, c], ir[:, c])[:N] for c in range(2)], 1)


# Low end stays out of the reverb, or the booms turn to mud.
mix = dry + 0.6 * room(filt(send, "highpass", 220), 3.0) + 0.7 * music + 0.2 * room(filt(music, "highpass", 220), 2.6)
mix = filt(mix, "highpass", 32)
# Fade with the picture: in from black, out to black.
fade = np.minimum(1, tn / 0.4) * np.clip((DUR - tn) / 0.9, 0, 1)
mix *= fade[:, None]


def lufs(x):
    """Integrated loudness, ITU-R BS.1770: K-weighting, 400 ms blocks, the two gates."""
    k = signal.lfilter([1.53512485958697, -2.69169618940638, 1.19839281085285], [1.0, -1.69065929318241, 0.73248077421585], x, axis=0)
    k = signal.lfilter([1.0, -2.0, 1.0], [1.0, -1.99004745483398, 0.99007225036621], k, axis=0)
    blk, hop = int(0.4 * SR), int(0.1 * SR)
    z = np.array([np.sum(np.mean(k[i:i + blk] ** 2, axis=0)) for i in range(0, len(k) - blk, hop)])
    z = z[z > 10 ** ((-70 + 0.691) / 10)]
    rel = -0.691 + 10 * np.log10(np.mean(z)) - 10
    z = z[z > 10 ** ((rel + 0.691) / 10)]
    return -0.691 + 10 * np.log10(np.mean(z))


def limit(x, ceiling):
    """Look-ahead peak limiter: gain falls smoothly a few ms before each peak and recovers after."""
    from scipy.ndimage import maximum_filter1d
    peak = maximum_filter1d(np.max(np.abs(x), axis=1), size=int(0.006 * SR))
    need = np.minimum(1, ceiling / np.maximum(peak, 1e-9))
    need = -maximum_filter1d(-need, size=int(0.006 * SR))
    smooth = signal.filtfilt(*signal.butter(1, 60, fs=SR), need)
    return x * np.minimum(need, smooth)[:, None]


# Master to -16 LUFS, a level for the web, with headroom so the AAC encode stays under -1 dBTP.
TARGET, CEIL = -16.0, 10 ** (-2.0 / 20)
for _ in range(3):
    mix = limit(mix * 10 ** ((TARGET - lufs(mix)) / 20), CEIL)
mix = np.clip(mix, -CEIL, CEIL)
wavfile.write(sys.argv[1] if len(sys.argv) > 1 else "film.wav", SR, mix.astype(np.float32))
print("wrote soundtrack", f"{DUR}s", f"{lufs(mix):.1f} LUFS", "peak", f"{20 * np.log10(np.max(np.abs(mix))):.1f} dBFS")
