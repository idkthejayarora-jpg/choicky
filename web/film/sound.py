"""
The film's soundtrack: every effect and the music bed are synthesised here,
cued to the same timeline as film.html, so there are no samples to license
and the sound re-renders with the picture.

    python3 web/film/sound.py out.wav

Needs numpy and scipy. render.js runs it and muxes the result into the MP4s.
"""
import sys

import numpy as np
from scipy import signal
from scipy.io import wavfile

SR = 48_000
DUR = 35.0
N = int(SR * DUR)
rng = np.random.default_rng(20261207)

dry = np.zeros((N, 2))    # effects, straight
send = np.zeros((N, 2))   # effects into the room
music = np.zeros((N, 2))  # pad, bass and drums; ducked by the kick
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


def pop(f, d=0.22):
    """A bubble: the pitch springs up into the note, then rings briefly."""
    t = tt(d)
    fr = f * (0.5 + 0.5 * (1 - np.exp(-t / 0.011)))
    ph = 2 * np.pi * np.cumsum(fr) / SR
    s = np.sin(ph) * np.exp(-t / 0.055) * (1 - np.exp(-t / 0.0015))
    s += 0.22 * np.sin(2 * ph) * np.exp(-t / 0.03)
    return norm(s)


def boom(d=2.0, f0=110, f1=36, tail=0.55):
    """A hit: a falling sub for big speakers, and a saturated body at 100 to 400 Hz
    so the hit still lands on a phone, which plays nothing below about 200 Hz."""
    t = tt(d)
    fr = f1 + (f0 - f1) * np.exp(-t / 0.07)
    s = np.sin(2 * np.pi * np.cumsum(fr) / SR) * np.exp(-t / tail)
    thump = filt(rng.standard_normal(len(t)), "lowpass", 160) * np.exp(-t / 0.07)
    sub = np.tanh(1.6 * norm(s + 0.5 * norm(thump)))
    bf = 2.2 * f0 * (0.55 + 0.45 * np.exp(-t / 0.05))
    body = np.tanh(3.0 * np.sin(2 * np.pi * np.cumsum(bf) / SR)) * np.exp(-t / 0.16)
    body = filt(body, "lowpass", 2400)
    return norm(0.55 * norm(sub) + 0.45 * norm(body))


def snap(d=0.25):
    """The crack on top of a hit."""
    t = tt(d)
    n = filt(rng.standard_normal(len(t)), "bandpass", [900, 6000]) * np.exp(-t / 0.035)
    return norm(n)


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


def riser(d, f0=250, f1=7000):
    y = whoosh(d, f0, f1, peak=0.985, bw=0.55, rise=2.6, fall=0.4)
    t = tt(d)
    fr = 160 * (900 / 160) ** (t / d)
    tone = np.sin(2 * np.pi * np.cumsum(fr) / SR) * (t / d) ** 3
    return norm(y + 0.25 * stereo(tone))


def zip_(d=0.14, f0=1300, f1=2800):
    t = tt(d)
    fr = f0 * (f1 / f0) ** (t / d)
    return norm(np.sin(2 * np.pi * np.cumsum(fr) / SR) * np.sin(np.pi * t / d) ** 2)


def kick(t0, g=0.9):
    t = tt(0.45)
    fr = 48 + 110 * np.exp(-t / 0.028)
    s = np.sin(2 * np.pi * np.cumsum(fr) / SR) * np.exp(-t / 0.13)
    # Driven hard so its overtones (the "knock" at 150 to 400 Hz) carry on small speakers
    s = np.tanh(2.4 * s) * 0.8
    s += 0.3 * filt(rng.standard_normal(len(t)), "bandpass", [2500, 7000]) * np.exp(-t / 0.0025)
    place(music, s, t0, g)
    kicks.append(t0)


def hat(t0, g=0.12, open_=False):
    t = tt(0.25 if open_ else 0.06)
    s = filt(rng.standard_normal(len(t)), "highpass", 7500) * np.exp(-t / (0.09 if open_ else 0.014))
    place(music, s, t0, g, pan=0.25)


def clap(t0, g=0.32):
    t = tt(0.3)
    burst = sum(np.exp(-np.maximum(t - o, 0) / 0.006) * (t >= o) for o in (0, 0.011, 0.023))
    s = filt(rng.standard_normal(len(t)), "bandpass", [900, 3500]) * (burst + 0.6 * np.exp(-t / 0.07))
    place(music, norm(s), t0, g)
    place(send, norm(s), t0, g * 0.6)


def pad(t0, notes, d, g=0.16, att=0.9, rel=1.2):
    t = tt(d)
    out = np.zeros((len(t), 2))
    for m in notes:
        f = midi(m)
        for cents, p in ((-7, -0.7), (0, 0.0), (7, 0.7)):
            ff = f * 2 ** (cents / 1200)
            v = sum((1 / h ** 1.8) * np.sin(2 * np.pi * ff * h * t + rng.uniform(0, 6)) for h in range(1, 7))
            out += stereo(v, p)
    env = np.minimum(1, t / att) * np.clip((d - t) / rel, 0, 1)
    out *= (env * (1 + 0.04 * np.sin(2 * np.pi * 0.25 * t)))[:, None]
    place(music, norm(out), t0, g)


def bass(t0, m, d, g=0.34):
    t = tt(d)
    f = midi(m)
    env = (1 - np.exp(-t / 0.004)) * np.exp(-t / (d * 0.55))
    s = np.sin(2 * np.pi * f * t) + 0.35 * np.sin(4 * np.pi * f * t) * np.exp(-t / 0.08)
    # Saturation adds the upper harmonics that let a phone speaker imply the note
    s = np.tanh(2.0 * s) + 0.3 * np.sin(4 * np.pi * f * t) * np.exp(-t / 0.12)
    s = filt(s, "lowpass", 1400)
    place(music, s * env, t0, g)


# ---------------------------------------------------------------- cues
def fx(x, t, g, pan=0.0, room=0.35):
    place(dry, x, t, g, pan)
    place(send, x, t, g * room, pan)


# 1. The counter: a quiet drone, minutes rolling over, a rise and a hit
t = tt(3.6)
shape = np.minimum(1, t / 1.0) * np.clip((3.6 - t) / 0.5, 0, 1)
# A low hum with overtones, its filter opening as the minutes pile up
hum = sum(np.sin(2 * np.pi * midi(50) * h * t * (1 + 0.0015 * (h % 3 - 1))) / h for h in range(1, 12))
hum = signal.sosfilt(sos("lowpass", 900), hum) * (0.6 + 0.4 * (t / 3.6)) * shape
place(dry, stereo(norm(hum), 0.0), 0.0, 0.07)
place(dry, np.sin(2 * np.pi * midi(38) * t) * shape, 0.0, 0.05)
air = filt(rng.standard_normal(len(t)), "bandpass", [300, 1800]) * np.minimum(1, t / 1.2) * np.clip((3.6 - t) / 0.4, 0, 1)
place(dry, norm(air), 0.0, 0.035)
last, prev = -1.0, 0
for ms in range(350, 2500):
    s = ms / 1000
    m = round(72 * (1 - 2 ** (-10 * min(1, (s - 0.35) / 2.1))))
    if m != prev and s - last >= 0.022:
        fx(click(3200 + 6 * m, 0.04), s, 0.26 + 0.1 * (m / 72), rng.uniform(-0.2, 0.2), room=0.2)
        last, prev = s, m
fx(riser(1.15), 2.15, 0.42)
fx(boom(1.6, 95, 40, 0.35), 3.3, 0.55, room=0.5)
fx(snap(), 3.3, 0.18)

# 2. The nudge
fx(whoosh(0.95, 180, 2600, peak=0.45), 3.0, 0.5)
fx(bell(midi(88), 1.4), 4.18, 0.34, 0.1, room=0.6)          # E6
fx(bell(midi(95), 1.6), 4.28, 0.30, -0.1, room=0.6)         # B6
fx(whoosh(0.95, 110, 900, peak=0.55, bw=1.1), 4.6, 0.5)
fx(boom(1.2, 70, 36, 0.45), 5.45, 0.22, room=0.4)
fx(click(), 6.15, 0.42, room=0.25)
fx(whoosh(0.32, 1400, 5200, peak=0.3), 6.28, 0.3)
fx(pop(midi(74), 0.3), 6.48, 0.3, room=0.5)
fx(whoosh(0.75, 1000, 150, peak=0.45), 6.3, 0.45)

# 3. "Put the feed down." / "Find your people."
fx(whoosh(0.9, 700, 120, peak=0.45), 7.4, 0.45, -0.3, 0.3)
fx(boom(2.4, 120, 34, 0.7), 7.45, 0.75, room=0.7)
fx(snap(), 7.45, 0.22, room=0.6)
for i in range(4):
    fx(click(4200 - 300 * i, 0.03), 7.45 + i * 0.09, 0.07, (i - 1.5) * 0.3, room=0.3)
fx(whoosh(0.5, 300, 3200, peak=0.95, rise=3), 8.1, 0.35)
pad(8.5, [50, 54, 57, 61, 64], 2.0, g=0.22, att=0.5, rel=0.6)
fx(bell(midi(74), 2.4, 0.8), 8.6, 0.32, room=0.8)          # D5
fx(shimmer(1.5), 8.45, 0.10, room=0.6)
fx(riser(0.6, 400, 8000), 9.6, 0.4)
fx(whoosh(0.6, 200, 1400, peak=0.5), 9.7, 0.3)

# 4. Plans: the beat comes in
BEAT = 0.6
CHORDS = [([50, 54, 57, 61, 64], 38), ([47, 50, 54, 57, 61], 35), ([43, 47, 50, 54, 57], 31), ([45, 50, 52, 55, 59], 33)]
bar_t = 10.2
bar = 0
while bar_t < 31.4:
    notes, root = CHORDS[bar % 4]
    pad(bar_t, [n + 12 for n in notes], 2.4 + 0.5, g=0.13, att=0.25, rel=0.45)
    for off, octv, d in ((0, 0, 0.34), (0.45, 0, 0.16), (0.9, 12, 0.2), (1.2, 0, 0.3), (1.65, 7, 0.16), (2.1, 12, 0.22)):
        if bar_t + off < 31.4:
            bass(bar_t + off, root + octv, d, g=0.26)
    for b in range(4):
        tb = bar_t + b * BEAT
        if tb < 31.25:
            kick(tb, 0.5 if b in (0, 2) else 0.36)
            hat(tb + BEAT / 2, 0.11)
            if bar_t >= 15.0 and b in (1, 3):
                clap(tb, 0.26)
            if bar_t >= 19.8:
                hat(tb + BEAT / 4, 0.04)
                hat(tb + 3 * BEAT / 4, 0.04)
    bar_t += 2.4
    bar += 1
hat(15.0, 0.2, open_=True)
hat(19.8, 0.16, open_=True)

for i, (n, p) in enumerate(zip([74, 76, 78, 81, 83, 86], [-0.5, 0.5, -0.5, 0.5, -0.5, 0.5])):
    fx(pop(midi(n)), 10.22 + i * 0.12, 0.26, p, room=0.45)
fx(click(), 11.62, 0.4, room=0.25)
fx(whoosh(0.45, 900, 4200, peak=0.45), 11.8, 0.32, 0.7, -0.7)
fx(whoosh(0.55, 1800, 6500, peak=0.4, bw=0.7), 12.0, 0.22, -0.9, 0.9)
fx(whoosh(0.85, 140, 1100, peak=0.5), 11.5, 0.42)
fx(click(), 13.55, 0.42, room=0.25)
for i, n in enumerate([81, 86, 90]):                       # A5 D6 F#6
    fx(bell(midi(n), 1.3), 13.86 + i * 0.065, 0.24, (i - 1) * 0.35, room=0.6)
fx(whoosh(0.65, 900, 300, peak=0.45), 13.75, 0.25)

# 5. "Then go." and the people arriving
fx(whoosh(0.5, 300, 2600, peak=0.85, rise=2.5), 14.7, 0.42)
fx(boom(1.8, 120, 36, 0.5), 15.05, 0.62, room=0.6)
fx(snap(), 15.05, 0.25, room=0.6)
fx(pop(midi(69), 0.3), 15.75, 0.24, room=0.5)
for i, n in enumerate([67, 71, 74, 78, 81]):               # G4 B4 D5 F#5 A5
    ang = -np.pi / 2 + i * 2 * np.pi / 5
    p = float(np.cos(ang)) * 0.8
    fx(whoosh(0.45, 2500, 600, peak=0.7, bw=0.8), 15.72 + i * 0.13, 0.2, p * 1.2, p)
    fx(pop(midi(n)), 16.22 + i * 0.13, 0.22, p, room=0.5)
for i in range(5):
    fx(zip_(), 17.1 + i * 0.1, 0.05, (i - 2) * 0.3, room=0.6)
fx(whoosh(0.7, 2400, 280, peak=0.5), 19.0, 0.42)

# 6. Who came
s = 19.9
while s < 21.0:
    rate = 34 - 26 * (s - 19.9) / 1.1
    fx(click(3600, 0.02), s, 0.05, room=0.1)
    s += 1 / rate * rng.uniform(0.85, 1.15)
for i, n in enumerate([86, 90, 93]):                       # D6 F#6 A6
    at = (20.9, 21.35, 21.8)[i]
    fx(click(2900, 0.05), at, 0.28, -0.3, room=0.2)
    fx(bell(midi(n), 1.1), at + 0.01, 0.2, -0.3, room=0.6)

# 7. The people you met come first
fx(whoosh(0.45, 900, 4200, peak=0.45), 23.55, 0.32, 0.7, -0.7)
s = 24.0
while s < 25.2:
    u = (s - 24.0) / 1.2
    rate = 46 * (1 - u) ** 2 + 5
    fx(click(3600, 0.02), s, 0.05, room=0.1)
    s += 1 / rate * rng.uniform(0.85, 1.15)
fx(whoosh(0.6, 150, 1100, peak=0.5), 25.0, 0.4)
fx(shimmer(1.0, 3000, 10000, 22), 25.2, 0.12, room=0.5)
fx(pop(midi(83)), 25.52, 0.26, 0.2, room=0.5)
fx(whoosh(0.45, 900, 4200, peak=0.45), 26.3, 0.32, 0.7, -0.7)

# 8. The circle
fx(whoosh(0.85, 1900, 180, peak=0.47, bw=1.1), 28.1, 0.48, -0.4, 0.4)
fx(shimmer(0.8, 2000, 7000, 16), 28.4, 0.08, room=0.5)
for i in range(5):
    fx(zip_(0.12, 1500, 3000), 28.72 + i * 0.08, 0.045, (i - 2) * 0.35, room=0.6)
for j, n in enumerate([81, 83, 86, 88, 90, 93]):           # A5 B5 D6 E6 F#6 A6
    ang = -np.pi / 2 + (j + 0.5) * 2 * np.pi / 6
    fx(pop(midi(n)), 29.08 + j * 0.1, 0.22, float(np.cos(ang)) * 0.8, room=0.5)
fx(shimmer(1.4), 29.0, 0.11, room=0.6)
fx(bell(midi(62), 2.2, 0.6), 29.05, 0.18, room=0.8)
for i in range(6):
    fx(zip_(0.12, 1700, 3400), 30.0 + i * 0.09, 0.04, (2.5 - i) * 0.3, room=0.6)

# 9. The end card
fx(riser(0.55, 300, 6000), 31.08, 0.32)
fx(boom(3.0, 120, 34, 0.9), 31.62, 0.7, room=0.8)
for i, n in enumerate([62, 66, 69, 73, 76, 81]):           # Dmaj9 spread
    fx(bell(midi(n), 3.0, 0.7), 31.62 + i * 0.03, 0.16, (i - 2.5) * 0.25, room=0.9)
pad(31.55, [50, 54, 57, 61, 64, 69], 3.45, g=0.26, att=0.2, rel=2.4)
fx(shimmer(2.6), 31.6, 0.12, room=0.7)
fx(bell(midi(93), 1.8, 0.6), 32.22, 0.12, 0.2, room=0.8)

# ---------------------------------------------------------------- mix
# The kick pumps the music: pad and bass dip for a moment on every hit.
duck = np.ones(N)
tn = np.arange(N) / SR
for k in kicks:
    i = int(k * SR)
    j = min(N, i + int(0.5 * SR))
    duck[i:j] -= 0.45 * np.exp(-(tn[i:j] - k) / 0.13)
music *= np.clip(duck, 0.4, 1)[:, None]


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
mix = dry + 0.55 * room(filt(send, "highpass", 220)) + 0.62 * music + 0.12 * room(filt(music, "highpass", 220), 1.8)
mix = filt(mix, "highpass", 32)
# Fade with the picture: in from black, out to black.
fade = np.minimum(1, tn / 0.3) * np.clip((DUR - tn) / 0.6, 0, 1)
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
