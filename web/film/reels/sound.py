"""
A reel's sound. His voice comes from the clips (cut as in edit.json, cleaned, levelled); everything else is
synthesised here, so there's nothing to license: a 120 bpm bed that ducks under him, and an effect for each
thing that moves, from the cue list the picture itself hands over (render.js --cues).

    python3 sound.py chores|app cues.json CLIPS_DIR out.wav       CLIPS_DIR holds a.mp4, b.mp4, c.mp4
Needs numpy, scipy and ffmpeg.
"""
import json, os, subprocess, sys
import numpy as np
from scipy import signal
from scipy.io import wavfile

reel, cues_f, clips, out = sys.argv[1:5]
SR, DUR, BPM = 48000, 30.0, 120
N, BEAT = int(SR * DUR), 60 / BPM
here = os.path.dirname(os.path.abspath(__file__)); Q = json.load(open(cues_f)); edit = json.load(open(f"{here}/edit.json"))[reel]
rng = np.random.default_rng(7); tt = lambda d: np.arange(int(d * SR)) / SR; hz = lambda m: 440 * 2 ** ((m - 69) / 12)
sos = lambda k, f, o=2: signal.butter(o, f, k, fs=SR, output="sos"); filt = lambda x, k, f, o=2: signal.sosfilt(sos(k, f, o), x, axis=0)
bus = {k: np.zeros((N, 2)) for k in ("drum", "music", "fx", "send")}
def put(b, x, t, g=1.0, pan=0.0, send=0.0):
    if x.ndim == 1: a = (pan + 1) * np.pi / 4; x = np.stack([x * np.cos(a), x * np.sin(a)], 1) * 1.2
    i = int(t * SR); x = x[max(0, -i):]; i = max(0, i); n = min(len(x), N - i)
    if n > 0: bus[b][i:i + n] += x[:n] * g; bus["send"][i:i + n] += x[:n] * g * send
norm = lambda x: x / (np.max(np.abs(x)) + 1e-9)

# ---------------------------------------------------------------- his voice
voice = np.zeros(N)
def cut(c, a, b):
    af = "highpass=f=85,afftdn=nr=11:nf=-32:tn=1,equalizer=f=240:t=q:w=1:g=-2,equalizer=f=3600:t=q:w=1.1:g=2.5,acompressor=threshold=-20dB:ratio=3:attack=6:release=120:makeup=2"
    r = subprocess.run(["ffmpeg", "-v", "error", "-ss", str(max(0, a - 1)), "-t", str(b - a + 1.2), "-i", f"{clips}/{c}.mp4", "-ac", "1", "-ar", str(SR), "-af", af, "-f", "f32le", "-"], capture_output=True, check=True).stdout
    x = np.frombuffer(r, np.float32)[int(min(1, a) * SR):][:int((b - a) * SR)].astype(float); return x
for c, a, b, t in edit:
    x = cut(c, a, b); act = np.abs(x) > .05 * np.max(np.abs(x)); x *= .135 / np.sqrt(np.mean(x[act] ** 2)); f = int(.014 * SR); x[:f] *= np.linspace(0, 1, f) ** 2; x[-f * 2:] *= np.linspace(1, 0, f * 2) ** 1.5
    i = int(t * SR); voice[i:i + len(x)] += x[:N - i]
voice = np.tanh(voice * 1.25) / 1.25
env = np.sqrt(signal.sosfiltfilt(sos("lowpass", 7), voice ** 2).clip(0)); duck = 1 - .74 * np.clip(env / .06, 0, 1); duck = signal.sosfiltfilt(sos("lowpass", 6), duck)

# ---------------------------------------------------------------- the kit
def kick():
    t = tt(.34); return np.tanh(1.9 * np.sin(2 * np.pi * (47 * t + 118 / 32 * (1 - np.exp(-32 * t)))) * np.exp(-t * 9.5)) * .9 + .25 * filt(rng.standard_normal(len(t)), "highpass", 3000) * np.exp(-t * 380)
def clap():
    t = tt(.26); n = filt(rng.standard_normal(len(t)), "bandpass", [900, 5200]); e = sum(np.where(t >= d, np.exp(-(t - d) * 190), 0) for d in (0, .011, .021)) + .55 * np.where(t >= .028, np.exp(-(t - .028) * 21), 0); return norm(n * e)
def hat(o=False): t = tt(.22 if o else .05); return norm(filt(rng.standard_normal(len(t)), "highpass", 7600, 4) * np.exp(-t * (17 if o else 85)))
def rim(): t = tt(.06); return norm((np.sin(2 * np.pi * 1720 * t) + .6 * np.sin(2 * np.pi * 2480 * t)) * np.exp(-t * 95))
def pluck(m, d=.5, br=1.0):
    t = tt(d); f = hz(m); x = sum(np.sin(2 * np.pi * f * k * (1 + .0006 * k) * t) * np.exp(-t * (5 + 3.2 * k / br)) / k ** 1.15 for k in range(1, 8)); return norm(x * (1 - np.exp(-t * 900)))
def saw(f, t, ph=0): return signal.sawtooth(2 * np.pi * f * t + ph)
def pad(ms, d, cut_=1100):
    t = tt(d); L = sum(saw(hz(m) * (1 + e), t, p) for m in ms for e, p in ((.0021, .3), (-.0024, 1.9))); R_ = sum(saw(hz(m) * (1 + e), t, p) for m in ms for e, p in ((.0027, 2.2), (-.0018, .9))); x = filt(np.stack([L, R_], 1), "lowpass", cut_, 3); e = np.minimum(1, t / .12) * np.minimum(1, (d - t) / .2); return x / (np.max(np.abs(x)) + 1e-9) * e[:, None]
def bass(m, d): t = tt(d); x = .8 * np.sin(2 * np.pi * hz(m) * t) + .35 * filt(saw(hz(m), t), "lowpass", 420); return np.tanh(1.5 * x) * np.minimum(1, t / .006) * np.minimum(1, (d - t) / .03)
K, CL, HH, OH, RM = kick(), clap(), hat(), hat(True), rim()

# bars of two seconds: chords, and how much of the band is playing
if reel == "chores":
    CH = [[62, 66, 69, 73], [59, 62, 66, 69], [55, 59, 62, 66], [57, 61, 64, 66]]; ROOT = [38, 35, 31, 33]
    LV = lambda t: 1 if t < 2.95 else 2 if t < 9.0 else 3 if t < 18 else 1.5 if t < 20.5 else 3 if t < 22.5 else 2 if t < 26.3 else 1 if t < 28.2 else 0
    drops, rise_to = [9.0, 20.5, 26.32], [9.0, 26.32]
else:
    CH = [[57, 60, 64, 67], [53, 57, 60, 64], [60, 64, 67, 71], [55, 59, 62, 64]]; ROOT = [33, 29, 36, 31]
    LV = lambda t: 1 if t < 3.9 else 2 if t < 7.0 else 0 if t < 8 else 2 if t < 9.25 else 3 if t < 15.5 else 2 if t < 17.9 else 1.6 if t < 22.3 else 3 if t < 26.1 else 1 if t < 27.8 else 0
    drops, rise_to = [7.1, 9.3, 22.4], [7.1, 9.3]
kicks = []; step = BEAT / 4; ARP = [0, 2, 1, 3, 2, 0, 3, 1]
for i in range(int(DUR / step)):
    t = i * step; L = LV(t); s = i % 16; b = int(t // 2) % 4; ch = CH[b]; dark = reel == "app" and 17.9 <= t < 22.3
    if L <= 0: continue
    if (L >= 2 and s % 4 == 0) or (L in (1, 1.5, 1.6) and s in (0, 6 if L == 1 else 10)): put("drum", K, t, .60 if L >= 2 else .5); kicks.append(t)
    if L >= 2 and s in (4, 12): put("drum", CL, t, .26, send=.12)
    if L >= 1.5 and s % 4 == 2: put("drum", OH if L >= 3 else HH, t, .10 if L >= 3 else .11, .15)
    if L >= 1 and s % 2 == 1 and rng.random() < (.85 if L >= 3 else .4): put("drum", HH, t + (.012 if s % 4 == 3 else 0), .045 + .03 * rng.random(), -.25)
    if L >= 1 and s in (3, 11, 14) and rng.random() < .7: put("drum", RM, t, .07, .4, .2)
    if s % 2 == 0 and not dark: m = ch[ARP[(i // 2) % 8]] + (12 if (i // 2) % 3 else 24); put("music", pluck(m, .5, .7 if L < 2 else 1.3), t, .115 if L >= 2 else .10, .5 * np.sin(i * 1.7), .35)
    if dark and s % 4 in (0, 3): put("music", pluck(ch[(i // 3) % 3] + 0, .4, .5), t, .13, .3 * np.sin(i), .3)
    if L >= 2 and s in (0, 3, 6, 10, 14) or L in (1, 1.5, 1.6) and s in (0, 10): put("music", bass(ROOT[b] + (12 if s in (6, 14) else 0), step * (2.6 if s else 3)), t, .25 if L >= 2 else .2)
for k in range(15):
    t = k * 2.0; L = LV(t + .1)
    if L > 0: put("music", pad(CH[k % 4], 2.15, {1: 700, 1.5: 900, 1.6: 520, 2: 1100, 3: 2100}.get(L, 900)), t, .085 if L >= 2 else .07, send=.2)

# ---------------------------------------------------------------- what moves
def whoosh(d, f0, f1, pk=.55):
    n = int(d * SR); x = rng.standard_normal((n, 2)); u = np.arange(n) / n; o = np.zeros((n, 2)); B = 14
    for j in range(B): # a band that sweeps
        a, b = int(j * n / B), int((j + 1) * n / B); f = f0 * (f1 / f0) ** (j / (B - 1)); y = filt(x, "bandpass", [f * .6, min(f * 1.7, 20000)]); w = np.clip(1 - np.abs(np.arange(n) - (a + b) / 2) / (n / B), 0, 1)[:, None]; o += y * w
    e = np.where(u < pk, (u / pk) ** 2.2, ((1 - u) / (1 - pk)) ** 1.7); return norm(o * e[:, None])
def boom(d=1.1, f=44): t = tt(d); return np.tanh(2.2 * np.sin(2 * np.pi * (f * t + 90 / 14 * (1 - np.exp(-14 * t)))) * np.exp(-t * 4.2)) + .3 * filt(rng.standard_normal(len(t)), "lowpass", 900) * np.exp(-t * 16)
def pop(m): t = tt(.12); f = hz(m); return norm(np.sin(2 * np.pi * (f * t + f * .9 / 60 * (1 - np.exp(-60 * t)))) * np.exp(-t * 38) * (1 - np.exp(-t * 2500)))
def tap(): t = tt(.07); return norm(np.sin(2 * np.pi * 1900 * t) * np.exp(-t * 120) + .8 * np.sin(2 * np.pi * 620 * t) * np.exp(-t * 70) + .5 * filt(rng.standard_normal(len(t)), "highpass", 3000) * np.exp(-t * 600))
def bell(m, d=1.5): t = tt(d); f = hz(m); return norm(sum(a * np.sin(2 * np.pi * f * r * t) * np.exp(-t * k) for r, a, k in ((1, 1, 3.4), (2, .5, 5), (2.76, .28, 7), (4.07, .16, 10), (5.4, .08, 15))) * (1 - np.exp(-t * 1500)))
def paper(): t = tt(.3); x = filt(rng.standard_normal(len(t)), "bandpass", [1800, 9000]); return norm(x * (np.exp(-((t - .09) / .05) ** 2) + .35 * np.exp(-((t - .19) / .03) ** 2)) * (1 + .7 * np.sign(np.sin(2 * np.pi * 95 * t))))
def coin(): t = tt(.5); return norm(sum(np.sin(2 * np.pi * f * t) * np.exp(-t * k) for f, k in ((2637, 11), (3951, 9), (5274, 20), (7100, 28))) + .8 * np.where(t > .06, np.sin(2 * np.pi * 3951 * t) * np.exp(-(t - .06) * 8), 0))
scale = [74, 78, 81, 85, 86, 90, 93, 97] if reel == "chores" else [72, 76, 79, 83, 84, 88, 91, 95]
for w in Q["whips"]: put("fx", whoosh(.62, 260, 4200, .6), w - .37, .30, send=.12)
for h in Q["hits"]: put("fx", boom(), h, .52, send=.15); put("fx", whoosh(.5, 6500, 700, .04), h, .12, send=.4)
for i, p in enumerate(Q["pops"]): put("fx", pop(scale[i % 8] - 12), p, .17, .5 * (-1) ** i, .25)
for i, f in enumerate(Q["feeds"]): put("fx", paper(), f + .02, .16, .2 * (-1) ** i, .1); put("fx", tap(), f + .24, .10)
for x in Q["taps"]: put("fx", tap(), x, .34, send=.1)
if "stamp" in Q: put("fx", boom(.4, 70), Q["stamp"] + .03, .5); put("fx", paper(), Q["stamp"] + .03, .3); put("fx", CL, Q["stamp"] + .03, .28, send=.3)
for f in Q.get("fit", []): put("fx", bell(scale[2]), f, .16, -.2, .5); put("fx", bell(scale[4]), f + .09, .16, .2, .5)
for c in Q.get("coins", []): put("fx", coin(), c, .15, .35, .25)
for i, r in enumerate(Q.get("rise", [])): put("fx", bell(scale[[0, 2, 4][i]], 1.0), r, .19, 0, .4)
if "vanish" in Q: put("fx", whoosh(.7, 3800, 240, .15), Q["vanish"], .26, send=.4)
if "brk" in Q:
    put("fx", boom(.7, 52), Q["brk"], .4)
    for _ in range(26): put("fx", bell(rng.integers(92, 112), .35), Q["brk"] + rng.random() ** 2 * .45, .035, rng.uniform(-.8, .8), .4)
for d in Q["ding"]: put("fx", bell(scale[4]), d, .2, 0, .5); put("fx", bell(scale[7]), d + .1, .17, .2, .5)
a, b = Q["type"]; [put("fx", tap(), x + rng.uniform(-.01, .01), .09, .1) for x in np.linspace(a, b, 9)]
for r in rise_to: put("fx", filt(whoosh(1.6, 300, 8000, .97), "highpass", 250), r - 1.55, .15)
e = Q["end"]; fin = [CH[0][0] - 12] + CH[0] + [CH[0][2] + 12]; put("music", pad(fin, DUR - e, 2600), e, .22, send=.6); put("music", bass(ROOT[0], 1.6), e, .3); put("fx", boom(1.4, 40), e, .4, send=.2)
for i, m in enumerate([CH[0][0], CH[0][2], CH[0][3], CH[0][1] + 12, CH[0][2] + 12]): put("fx", bell(m + 12, 1.9), e + .05 + i * .13, .15, -.4 + .2 * i, .6)

# ---------------------------------------------------------------- the mix
tl = tt(1.5); ir = rng.standard_normal((len(tl), 2)) * np.exp(-tl * 4.6)[:, None]; ir = filt(filt(ir, "highpass", 350), "lowpass", 6500); ir /= np.sqrt((ir ** 2).sum(0)); wet = np.stack([signal.fftconvolve(bus["send"][:, c], ir[:, c])[:N] for c in (0, 1)], 1)
pump = np.ones(N)
for k in kicks: i = int(k * SR); n = min(int(.24 * SR), N - i); pump[i:i + n] = np.minimum(pump[i:i + n], .45 + .55 * (np.arange(n) / (.24 * SR)) ** .8)
bed = bus["drum"] * (1 - (1 - duck) * .85)[:, None] + bus["music"] * (pump * duck)[:, None] + bus["fx"] * (1 - (1 - duck) * .55)[:, None] + wet * .5 * (1 - (1 - duck) * .6)[:, None]
mix = bed * .78 + (voice + .0)[:, None] * 1.75; f = int(.35 * SR); mix[-f:] *= np.linspace(1, 0, f)[:, None] ** 1.4; mix[:200] *= np.linspace(0, 1, 200)[:, None]
mix = np.tanh(mix * 1.1); raw = out + ".raw.wav"; wavfile.write(raw, SR, (mix / max(1, np.max(np.abs(mix))) * .98).astype(np.float32))
m = subprocess.run(["ffmpeg", "-hide_banner", "-i", raw, "-af", "loudnorm=I=-14:TP=-1.2:LRA=9:print_format=json", "-f", "null", "-"], capture_output=True, text=True).stderr; j = json.loads(m[m.rindex("{"):])
subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", raw, "-af", f"loudnorm=I=-14:TP=-1.2:LRA=9:measured_I={j['input_i']}:measured_TP={j['input_tp']}:measured_LRA={j['input_lra']}:measured_thresh={j['input_thresh']}:offset={j['target_offset']}:linear=true", "-ar", str(SR), out], check=True); os.remove(raw)
v, q = np.sqrt(np.mean(voice[env > .03] ** 2)) * 1.75, np.sqrt(np.mean((bed[env > .03] * .78) ** 2)); print(reel, "in", j["input_i"], "LUFS; voice over bed while he speaks:", round(20 * np.log10(v / q), 1), "dB")
