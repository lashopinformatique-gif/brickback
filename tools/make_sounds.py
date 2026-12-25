"""Synthesises every built-in sound of the app (no external recording).

Usage: make_sounds.py app/src/main/res/raw   (needs numpy, scipy and ffmpeg)
"""
import sys, subprocess, os
import numpy as np
from scipy.io import wavfile

SR = 44100
rng = np.random.default_rng(1225)


def band(x, lo, hi):
    """Circular band-pass filter (FFT): keeps loops seamless."""
    X = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / SR)
    edge = lambda c, w: 1 / (1 + np.exp(-(f - c) / w))
    mask = edge(lo, max(lo * 0.08, 5)) * (1 - edge(hi, hi * 0.08))
    return np.fft.irfft(X * mask, len(x))


def noise(n):
    return rng.standard_normal(n)


def burst_env(n, at, attack, tau, wrap=False):
    """Envelope of one hit: short attack, then exponential decay."""
    t = np.arange(n) / SR
    d = t - at
    if wrap:
        d = np.mod(d, n / SR)
    e = np.where(d >= 0, np.minimum(d / attack, 1) * np.exp(-np.maximum(d - attack, 0) / tau), 0)
    return e


def chuffs(n, times, amps, tau=0.07, wrap=False):
    env = np.zeros(n)
    thump = np.zeros(n)
    for at, a in zip(times, amps):
        env += a * burst_env(n, at, 0.012, tau, wrap)
        thump += a * burst_env(n, at, 0.006, tau * 0.5, wrap)
    body = band(noise(n) * env, 350, 2600)
    air = band(noise(n) * env, 2600, 7000) * 0.35
    low = band(noise(n) * thump, 50, 180) * 2.2
    return body + air + low


def norm(x, peak=0.89):
    return x * (peak / np.max(np.abs(x)))


def reverb(x, mix=0.18, length=0.7):
    n = int(length * SR)
    ir = noise(n) * np.exp(-np.arange(n) / SR / (length / 5))
    ir = band(ir, 200, 5000)
    wet = np.convolve(x, ir)[: len(x) + n]
    wet *= np.max(np.abs(x)) / np.max(np.abs(wet))
    out = np.zeros(len(wet))
    out[: len(x)] = x
    return out + mix * wet


def fade(x, a=0.01, r=0.05):
    na, nr = int(a * SR), int(r * SR)
    x = x.copy()
    x[:na] *= np.linspace(0, 1, na)
    x[-nr:] *= np.linspace(1, 0, nr)
    return x


# ---- Steam train rolling (seamless loop) ----
def make_train():
    period = 0.30
    n = int(32 * period * SR)
    times = [i * period for i in range(32)]
    amps = [1.0, 0.62, 0.8, 0.62] * 8
    x = chuffs(n, times, amps, tau=0.065, wrap=True)
    # clickety-clack of the rails
    clack = np.zeros(n)
    for at in [k * 2.4 + a for k in range(4) for a in (0.02, 0.11, 1.22, 1.31)]:
        clack += burst_env(n, at, 0.002, 0.012, True)
    x += band(noise(n) * clack, 900, 4200) * 0.9
    # steady rumble
    x += band(noise(n), 40, 130) * 0.16
    return norm(x, 0.8)


# ---- Steam whistle ----
def toot(dur):
    n = int(dur * SR)
    t = np.arange(n) / SR
    env = np.minimum(t / 0.05, 1) * np.minimum((dur - t) / 0.16, 1)
    env = np.clip(env, 0, 1)
    # pitch rises at the start and falls at the end, like steam pressure
    bend = 1 - 0.07 * np.exp(-t / 0.05) - 0.05 * np.clip((t - (dur - 0.2)) / 0.2, 0, 1)
    vib = 1 + 0.003 * np.sin(2 * np.pi * 5.5 * t)
    x = np.zeros(n)
    for f0, a in ((370.0, 1.0), (466.2, 0.9), (554.4, 0.8), (622.3, 0.6)):
        ph = 2 * np.pi * np.cumsum(f0 * bend * vib * (1 + rng.uniform(-0.004, 0.004))) / SR
        x += a * (np.sin(ph) + 0.45 * np.sin(2 * ph + 1) + 0.22 * np.sin(3 * ph + 2) + 0.1 * np.sin(4 * ph))
    breath = band(noise(n), 1500, 7000)
    x = x / np.max(np.abs(x)) + 0.22 * breath / np.max(np.abs(breath))
    return x * env


def make_whistle():
    gap = np.zeros(int(0.14 * SR))
    x = np.concatenate([toot(0.38), gap, toot(1.25)])
    return norm(reverb(x, 0.2))


# ---- Departure: guard's whistle, bell, then the engine gets going ----
def pea_whistle(dur):
    n = int(dur * SR)
    t = np.arange(n) / SR
    trill = np.sin(2 * np.pi * 28 * t)
    ph = 2 * np.pi * np.cumsum(2850 + 140 * trill) / SR
    env = np.clip(np.minimum(t / 0.02, 1) * np.minimum((dur - t) / 0.05, 1), 0, 1)
    x = np.sin(ph) * (0.75 + 0.25 * trill) + 0.12 * band(noise(n), 2000, 6000)
    return x * env


def bell(dur=0.9):
    n = int(dur * SR)
    t = np.arange(n) / SR
    x = np.zeros(n)
    for ratio, a, tau in ((1, 1, 0.45), (2.0, 0.5, 0.3), (2.76, 0.6, 0.25), (5.4, 0.3, 0.12), (8.9, 0.15, 0.06)):
        x += a * np.sin(2 * np.pi * 830 * ratio * t) * np.exp(-t / tau)
    return x * np.minimum(t / 0.002, 1)


def place(buf, x, at, gain=1.0):
    i = int(at * SR)
    buf[i : i + len(x)] += gain * x[: len(buf) - i]


def make_departure():
    n = int(5.6 * SR)
    x = np.zeros(n)
    place(x, pea_whistle(0.75), 0.0, 0.5)
    b = bell()
    place(x, b / np.max(np.abs(b)), 0.95, 0.55)
    place(x, b / np.max(np.abs(b)), 1.45, 0.55)
    times, at = [], 2.1
    for gap in (0.72, 0.62, 0.52, 0.44, 0.38, 0.33, 0.3):
        times.append(at)
        at += gap
    c = chuffs(n, times, [1.0, 0.9, 0.9, 0.8, 0.8, 0.75, 0.7], tau=0.11)
    x += c / np.max(np.abs(c)) * 0.95
    return norm(fade(x, 0.005, 0.4))


# ---- Stop: slowing down, squealing brakes, steam released ----
def make_stop():
    n = int(4.6 * SR)
    t = np.arange(n) / SR
    x = np.zeros(n)
    times, at = [], 0.0
    for gap in (0.3, 0.36, 0.44, 0.54, 0.66):
        times.append(at)
        at += gap
    c = chuffs(n, times, [0.8, 0.8, 0.85, 0.9, 1.0], tau=0.09)
    x += c / np.max(np.abs(c)) * 0.8
    # brakes
    d = 2.0
    m = int(d * SR)
    tt = np.arange(m) / SR
    f = 2500 - 500 * (tt / d) + 25 * np.sin(2 * np.pi * 9 * tt)
    ph = 2 * np.pi * np.cumsum(f) / SR
    sq = np.sin(ph) + 0.4 * np.sin(1.51 * ph) + 0.25 * np.sin(2 * ph)
    sq += 0.5 * band(noise(m), 1800, 3200) / 0.2 * 0.2
    env = np.clip(np.minimum(tt / 0.3, 1) * np.minimum((d - tt) / 0.35, 1), 0, 1) * (0.8 + 0.2 * np.sin(2 * np.pi * 13 * tt))
    place(x, sq / np.max(np.abs(sq)) * env, 0.35, 0.16)
    # final hiss
    hiss_env = np.where(t >= 2.5, np.minimum((t - 2.5) / 0.04, 1) * np.exp(-np.maximum(t - 2.54, 0) / 0.55), 0)
    h = band(noise(n) * hiss_env, 1800, 9000)
    x += h / np.max(np.abs(h)) * 0.7
    return norm(fade(x, 0.005, 0.3))


# ---- Bell ----
def make_bell():
    b = bell(1.4)
    x = np.zeros(int(2.6 * SR))
    place(x, b, 0.0)
    place(x, b, 0.75)
    return norm(fade(x, 0.001, 0.3))


# ---- Car or truck horn ----
def make_horn():
    dur = 0.9
    n = int(dur * SR)
    t = np.arange(n) / SR
    env = np.clip(np.minimum(t / 0.02, 1) * np.minimum((dur - t) / 0.06, 1), 0, 1)
    x = np.zeros(n)
    for f0 in (349.2, 440.0):
        for k in range(1, 14):
            x += np.sin(2 * np.pi * f0 * k * t + k) / k ** 0.9
    return norm(fade(band(x, 250, 5000) * env, 0.005, 0.05))


# ---- Diesel engine (seamless loop) ----
def make_engine():
    firing = 24  # hits per second
    n = int(4 * SR)
    env = np.zeros(n)
    hits = int(firing * n / SR)
    for i in range(hits):
        env += (0.75 + 0.25 * ((i * 7) % 4) / 3) * burst_env(n, i / firing, 0.003, 0.012, True)
    x = band(noise(n) * env, 60, 420) + 0.3 * band(noise(n) * env, 420, 2200)
    t = np.arange(n) / SR
    x = x / np.max(np.abs(x)) + 0.35 * np.sin(2 * np.pi * firing * 2 * t) + 0.2 * np.sin(2 * np.pi * firing * 4 * t + 1)
    return norm(x, 0.8)


# ---- Two-tone siren (seamless loop: whole number of periods) ----
def make_siren():
    half = SR // 2
    t = np.arange(half) / SR
    ramp = np.clip(np.minimum(t / 0.008, 1) * np.minimum((0.5 - t) / 0.008, 1), 0, 1)
    tone = lambda f: sum(np.sin(2 * np.pi * f * k * t) / k ** 1.3 for k in (1, 2, 3, 5)) * ramp
    return norm(np.concatenate([tone(440.0), tone(586.0)]), 0.7)


out = sys.argv[1]
os.makedirs(out, exist_ok=True)
LOOPS = {"train": make_train, "engine": make_engine, "siren": make_siren}
ONCE = {"whistle": make_whistle, "departure": make_departure, "brakes": make_stop, "bell": make_bell, "horn": make_horn}
for name, make in {**LOOPS, **ONCE}.items():
    x = (make() * 32767).astype(np.int16)
    if name in LOOPS:
        # Loops stay as WAV: compression would add a hole at the seam.
        wavfile.write(f"{out}/snd_{name}.wav", SR, x)
        continue
    wav = f"/tmp/{name}.wav"
    wavfile.write(wav, SR, x)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-c:a", "libvorbis", "-q:a", "5",
                    f"{out}/snd_{name}.ogg"], check=True)
