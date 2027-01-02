"""Synthesises every sound of the mod from nothing: no samples, no recordings.

Run:  python gen_audio.py                  all sounds
      python gen_audio.py boss.ghost       only those whose name starts so
Needs numpy, and an ffmpeg with libvorbis: on the PATH, or named by the FFMPEG environment variable.

Output: Vorbis, 44.1 kHz, mono (the ambient loops are stereo), peaking at -1 dB after encoding. The same script gives
the same sound every time. MARKS says where a sound's blow falls; the Java side starts it that long before the hit, so
do not move one without the other."""
import os
import shutil
import subprocess
import sys
import zlib
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np

from gen_sounds import SOUNDS, files, loop

SR = 44100
OUT = Path(__file__).parent / "src/main/resources/assets/immortalpath/sounds"
PEAK = 10 ** (-1 / 20)
TAU = 2 * np.pi

# seconds from the start of the file to its blow: game ticks / 20
MARKS = {
    "boss.thunder.palm": 0, "boss.thunder.pillar": 0.06, "boss.thunder.phase2": 2.2, "boss.thunder.guard_clang": 0,
    "boss.tiger.combo_hit": 0.03, "boss.tiger.stomp": 0, "boss.tiger.ultimate": 1.6,
    "boss.ghost.phase2_snap": 1.8, "boss.ghost.ambush_pierce": 0.4, "boss.ghost.ultimate": 1.2,
    "boss.suruhtra.cleave": 0.8, "boss.suruhtra.slam": 0.9, "boss.suruhtra.phase2": 1.2,
    "boss.suruhtra.ultimate": 0.2, "combat.parry_success": 0, "combat.posture_break": 0,
    "tribulation.final_bolt": 0, "void.tribulation_burst": 0, "void.surtr_slam": 0, "void.barrier_shatter": 0,
    "void.instant_crush": 0.5, "ship.ward_crack": 0, "ship.ward_shatter": 0,
    "boss.nirvana.clear_skies_snap": 0, "boss.nirvana.heaven_extinction": 2.5, "boss.nirvana.ice_seal_freeze": 0,
}


# ---- the workbench ----

def T(seconds):
    return np.arange(int(seconds * SR)) / SR


def noise(rng, seconds):
    return rng.standard_normal(int(seconds * SR))


def band(x, low, high, slope=2):
    """Smooth band-pass by FFT. It wraps round, which is what makes the loops seamless."""
    f = np.fft.rfftfreq(len(x), 1 / SR)
    gain = np.ones_like(f)
    if low:
        gain *= 1 / np.sqrt(1 + (low / np.maximum(f, 1e-3)) ** (2 * slope))
    if high:
        gain *= 1 / np.sqrt(1 + (f / high) ** (2 * slope))
    return np.fft.irfft(np.fft.rfft(x) * gain, len(x))


def level(x):
    """To a peak of one, so layers can be mixed by number."""
    peak = np.abs(x).max()
    return x / peak if peak > 0 else x


def decay(t, seconds):
    """Falls 60 dB in this long."""
    return np.exp(-6.9 * t / seconds)


def attack(t, seconds):
    return np.clip(t / seconds, 0, 1) ** 1.5


def curve(t, *points):
    """An envelope through (time, value) points."""
    return np.interp(t, [p[0] for p in points], [p[1] for p in points])


def tone(freq):
    """A sine whose frequency is an array, one value a sample."""
    return np.sin(TAU * np.cumsum(freq) / SR)


def saw(freq, top=9000):
    phase, out = np.cumsum(freq) / SR, 0
    for k in range(1, 40):
        if k * np.min(freq) > top:
            break
        out = out + np.sin(TAU * k * phase) / k * (k * freq < top)
    return out


def drive(x, amount):
    return np.tanh(x * amount) / np.tanh(amount)


def sweep(x, centre, width=0.6, bands=28):
    """Noise through a band that moves: `centre` in Hz, one value a sample; width in octaves."""
    edges = np.geomspace(50, 15000, bands)
    log = np.log2(np.maximum(centre, 30))
    step = np.log2(edges[1] / edges[0])
    spectrum, f, out = np.fft.rfft(x), np.fft.rfftfreq(len(x), 1 / SR), np.zeros(len(x))
    lf = np.log2(np.maximum(f, 1))
    for edge in edges:
        part = np.fft.irfft(spectrum * np.exp(-((lf - np.log2(edge)) / step) ** 2), len(x))
        out += part * np.exp(-((log - np.log2(edge)) / width) ** 2)
    return out


def modes(t, base, partials):
    """Struck metal, glass, stone: (ratio, loudness, seconds to die away)."""
    return sum(loud * np.sin(TAU * base * ratio * t + ratio) * decay(t, long) for ratio, loud, long in partials)


def pluck(rng, freq, seconds, bright=0.6, damp=0.996):
    """Karplus-Strong string, a whole period at a time."""
    period, total = max(2, int(round(SR / freq))), int(seconds * SR)
    now = rng.uniform(-1, 1, period)
    soft = np.convolve(np.r_[now, now], np.ones(5) / 5, "same")[:period]
    now = now * bright + soft * (1 - bright)
    out = []
    for _ in range(total // period + 1):
        out.append(now)
        now = damp * 0.5 * (now + np.roll(now, 1))
    return np.concatenate(out)[:total]


def pipa(rng, freq, seconds, hard=1.0):
    """A silk string with the nail's click on it."""
    x = pluck(rng, freq, seconds, 0.75) + 0.35 * pluck(rng, freq * 1.003, seconds, 0.4)
    t = T(seconds)[:len(x)]
    click = band(rng.standard_normal(len(x)), 2200, 7000) * decay(t, 0.03)
    body = band(x, 180, 5200, 1) + 0.5 * band(x, 380, 700)
    return level(body) + 0.35 * hard * level(click)


def boom(seconds, start, end, drop, warmth=2.5):
    """Sub-bass that falls in pitch, driven so that small speakers still find it."""
    t = T(seconds)
    x = drive(tone(end + (start - end) * np.exp(-t / drop)) * decay(t, seconds) * attack(t, 0.002), warmth)
    # half weight: at full it takes all the room, and what small speakers can play is lost
    return 0.5 * (x + 0.5 * level(band(x, 130, 600)) * decay(t, seconds * 0.6))


def crack(rng, seconds=0.5, count=26):
    """A lightning snap: a tearing cluster of hard clicks, then hiss."""
    t = T(seconds)
    x = np.zeros(len(t))
    at = np.cumsum(rng.exponential(0.006, count))
    for i, when in enumerate(at):
        k = int(when * SR)
        if k < len(x):
            x[k:k + 60] += rng.choice([-1, 1]) * (0.9 ** i) * np.hanning(60)[:len(x[k:k + 60])]
    x[:80] += 1.4 * np.hanning(80)
    hiss = band(rng.standard_normal(len(t)), 1800, 13000) * decay(t, seconds * 0.7)
    return level(drive(level(band(x, 300, 14000, 1)), 5) * decay(t, seconds * 1.6) + 0.55 * drive(level(hiss), 2.5))


def crackle(rng, seconds, rate, low=900, high=9000):
    """Sparks or embers: scattered short clicks."""
    x = np.zeros(int(seconds * SR))
    for k in rng.integers(0, len(x) - 200, max(1, int(rate * seconds))):
        n = rng.integers(20, 160)
        x[k:k + n] += rng.uniform(0.15, 1) ** 2 * rng.standard_normal(n) * np.exp(-np.arange(n) / (n / 4))
    return level(band(x, low, high, 1))


def rumble(rng, seconds, high=110, wild=5):
    """Thunder or earth: low noise that heaves."""
    x = band(noise(rng, seconds), 28, high)
    heave = np.abs(band(noise(rng, seconds), 0.3, wild))
    return level(drive(level(x) * (0.35 + level(heave)), 2.2))


def grit(rng, seconds, rough=38, low=260, high=3800):
    """Stone or iron dragged over stone: noise caught and let go."""
    x = band(noise(rng, seconds), low, high, 1)
    grab = np.maximum(0, band(noise(rng, seconds), 4, rough)) ** 1.4
    ring = sum(level(band(noise(rng, seconds), f, f * 1.03, 4)) for f in (430, 910, 1630, 2480))
    return level(level(x) * level(grab) + 0.25 * ring * level(grab))


def rubble(rng, seconds, count, low=120, high=1500):
    """Broken rock landing, thinning out."""
    x = np.zeros(int(seconds * SR))
    for when in np.sort(rng.beta(1, 2.6, count)) * seconds * 0.85:
        k, n = int(when * SR), int(rng.uniform(0.02, 0.09) * SR)
        t = np.arange(n) / SR
        f = rng.uniform(low, high)
        hit = (np.sin(TAU * f * t) + 0.8 * rng.standard_normal(n)) * np.exp(-t * rng.uniform(50, 120))
        x[k:k + n] += (hit * rng.uniform(0.2, 1) * (1 - when / seconds))[:len(x[k:k + n])]
    return level(band(x, 80, 5000, 1))


def fire(rng, seconds, shape, dark=900):
    """A roar of flame; shape is its loudness over time."""
    x = band(noise(rng, seconds), 70, dark, 1) + 0.35 * band(noise(rng, seconds), 900, 5000, 1)
    flutter = 0.6 + 0.4 * level(band(noise(rng, seconds), 3, 24))
    return level(drive(level(x) * flutter * shape, 1.8)) + 0.18 * crackle(rng, seconds, 60) * shape


def voice(rng, freq, formants, breath=0.4, rasp=0.3):
    """A throat: a rough buzz through resonances. freq is an array."""
    n = len(freq)
    jitter = 1 + 0.02 * level(band(rng.standard_normal(n), 10, 60))
    buzz = saw(freq * jitter)
    grain = 1 - rasp + rasp * level(band(rng.standard_normal(n), 20, 70))
    source = level(buzz) * grain + breath * level(band(rng.standard_normal(n), 200, 6000, 1))
    return level(sum(loud * level(band(source, f * 0.82, f * 1.2, 3)) for f, loud in formants))


def bell(t, base, long, bright=1.0):
    """A bronze temple bell: hum, prime, minor third, fifth, octave and the beating of a true casting."""
    return modes(t, base, [
        (0.5, 0.8, long), (0.502, 0.5, long * 0.95), (1, 1, long * 0.7), (1.004, 0.6, long * 0.7), (1.19, 0.7, long * 0.55),
        (1.5, 0.4, long * 0.4), (2, 0.7 * bright, long * 0.35), (2.51, 0.35 * bright, long * 0.22),
        (3.01, 0.3 * bright, long * 0.17), (4.17, 0.25 * bright, long * 0.11), (5.43, 0.2 * bright, long * 0.07)])


def gong(rng, t, base, long):
    """Wide and unruly: many near partials, the high ones blooming late."""
    out = 0
    for i in range(34):
        ratio = 1 + i * 0.41 + rng.uniform(-0.12, 0.12)
        swell = 1 - np.exp(-t / (0.004 + 0.012 * i))
        out = out + swell * np.sin(TAU * base * ratio * t + rng.uniform(0, 6)) * decay(t, long / (1 + i * 0.16)) / (1 + i * 0.22)
    return level(out)


GLASS = [(1, 1, 1.0), (2.76, 0.6, 0.7), (5.4, 0.35, 0.4), (8.93, 0.18, 0.22)]


def chime(t, base, long):
    return modes(t, base, [(r, a, long * d) for r, a, d in GLASS if base * r < 17000])


def room(rng, x, seconds, wet, dark=4500, gap=0.012, tail=None):
    """Convolves with a decaying noise room; the result is `tail` seconds longer."""
    extra = int((seconds if tail is None else tail) * SR)
    t = T(seconds)
    hall = band(rng.standard_normal(len(t)), 90, dark, 1) * decay(t, seconds)
    hall = np.r_[np.zeros(int(gap * SR)), hall]
    size = len(x) + len(hall)
    back = np.fft.irfft(np.fft.rfft(x, size) * np.fft.rfft(hall, size), size)
    out = np.zeros(len(x) + extra)
    out[:len(x)] = x
    n = min(len(out), size)
    out[:n] += wet * np.abs(x).max() * level(back)[:n]
    return out


def echoes(x, *taps):
    """Repeats off far walls: (delay in seconds, loudness, how dull)."""
    out = np.r_[x, np.zeros(int(max(d for d, _, _ in taps) * SR))]
    for delay, loud, dull in taps:
        k = int(delay * SR)
        out[k:k + len(x)] += loud * band(x, 40, dull)
    return out


def mix(seconds, *layers):
    """Lays (start in seconds, loudness, sound) over each other."""
    out = np.zeros(int(seconds * SR))
    for start, loud, x in layers:
        k = int(start * SR)
        x = x[:max(0, len(out) - k)]
        out[k:k + len(x)] += loud * x
    return out


def wrap(length, *layers):
    """The same for a loop: what runs off the end comes back in at the start."""
    out = np.zeros(int(length * SR))
    for start, loud, x in layers:
        np.add.at(out, (np.arange(len(x)) + int(start * SR)) % len(out), loud * x)
    return out


def around(rng, x, seconds, wet):
    """A hall for a loop, wrapping round."""
    t = T(seconds)
    hall = np.zeros(len(x))
    hall[:len(t)] = band(rng.standard_normal(len(t)), 150, 4200, 1) * decay(t, seconds)
    back = np.fft.irfft(np.fft.rfft(x) * np.fft.rfft(hall), len(x))
    return x + wet * np.abs(x).max() * level(back)


# ---- Thunder Lord Kang ----

def thunder_ambient(rng):
    long, sides = 26, []
    rolls = [(rng.uniform(2, 24), rng.uniform(0.5, 1), rng.uniform(4, 7)) for _ in range(5)]
    bells = [(rng.uniform(0, 26), rng.choice([523, 587, 698, 784]), rng.uniform(0.25, 0.8)) for _ in range(9)]
    for side in (0, 1):
        x = 0.16 * level(band(noise(rng, long), 40, 260))
        layers = []
        for when, loud, length in rolls:
            t = T(length)
            layers.append((when, 0.75 * loud, rumble(rng, length, 95, 3) * attack(t, 1.1) * decay(t, length * 1.1) * 3))
        for when, note, loud in bells:
            layers.append((when + side * 0.011, 0.075 * loud * (1 - 0.35 * abs(side - (note > 600))),
                           bell(T(5), note, 4.5, 0.5)))
        sides.append(around(rng, x + wrap(long, *layers), 3, 0.3))
    return np.stack(sides)


def thunder_telegraph(rng):
    t = T(0.68)
    rise = 180 * (1250 / 180) ** (t / 0.6)
    hum = level(saw(rise) + saw(rise * 1.007) + 0.6 * saw(rise * 1.503))
    metal = tone(rise * 3.02) * (0.5 + 0.5 * np.sin(TAU * np.cumsum(20 + 60 * t) / SR))
    tight = np.zeros(len(t))
    when = 0.0
    while when < 0.62:   # sparks that come closer and closer together
        k = int(when * SR)
        n = min(500, len(t) - k)
        tight[k:k + n] += rng.standard_normal(n) * np.exp(-np.arange(n) / 90) * (0.3 + when)
        when += max(0.008, 0.07 * (1 - when / 0.64)) * rng.uniform(0.7, 1.3)
    shape = curve(t, (0, 0.05), (0.1, 0.25), (0.58, 1), (0.61, 0.9), (0.68, 0))
    return (0.55 * hum + 0.3 * metal + 0.8 * level(band(tight, 1500, 12000, 1))) * shape


def thunder_palm(rng):
    whip = sweep(noise(rng, 0.22), np.geomspace(1800, 9000, int(0.22 * SR)), 0.5) * attack(T(0.22), 0.01) * decay(T(0.22), 0.25)
    x = mix(1.5, (0, 1, boom(1.3, 150, 38, 0.06)), (0, 0.75, crack(rng, 0.45)), (0.05, 0.3, level(whip)),
            (0.02, 0.4, rumble(rng, 1.4, 150) * decay(T(1.4), 1.3)))
    return room(rng, x, 1.1, 0.14)


def thunder_pillar(rng):
    tap = gong(rng, T(1.1), 98, 1.4) * attack(T(1.1), 0.004)
    x = mix(1.7, (0, 0.42, tap), (0.06, 1, crack(rng, 0.6, 34)), (0.06, 0.65, boom(0.7, 120, 45, 0.04)),
            (0.1, 0.35, rumble(rng, 1.5, 220, 9) * decay(T(1.5), 1.4)))
    return room(rng, x, 1.0, 0.12, tail=0.4)


def thunder_phase2(rng):
    toll = bell(T(5), 131, 6, 0.9)
    strike = band(noise(rng, 0.06), 200, 2500) * decay(T(0.06), 0.05)
    t = T(1.7)
    storm = sweep(noise(rng, 1.7), np.geomspace(160, 1500, len(t)), 0.9) * (t / 1.7) ** 2.2
    growl = rumble(rng, 1.7, 130) * (t / 1.7) ** 1.6
    x = mix(5.4, (0, 0.62, level(toll)), (0, 0.25, level(strike)), (0.5, 0.5, level(storm)), (0.5, 0.45, growl),
            (2.2, 1.15, crack(rng, 0.9, 44)), (2.2, 1.1, boom(1.8, 130, 34, 0.09)),
            (2.25, 0.7, rumble(rng, 3.1, 170) * decay(T(3.1), 3.2)))
    return room(rng, x, 2.2, 0.16, tail=0.6)


def thunder_guard(rng):
    t = T(2.4)
    clang = bell(t, 392, 2.4, 1.8) + 0.5 * modes(t, 1210, [(1, 1, 0.9), (1.47, 0.7, 0.6), (2.09, 0.5, 0.4), (2.9, 0.4, 0.25)])
    hit = band(noise(rng, 0.03), 900, 9000) * decay(T(0.03), 0.02)
    static = crackle(rng, 0.8, 150, 2500, 13000) * decay(T(0.8), 0.9)
    x = mix(2.4, (0, 1, level(clang)), (0, 0.6, level(hit)), (0.03, 0.45, static), (0, 0.45, boom(0.3, 180, 70, 0.03)))
    return room(rng, x, 1.4, 0.1, tail=0.3)


# ---- Lan Zhen, the Azure Tiger ----

def flute(rng, notes):
    """A breathy bamboo flute: (note in Hz, seconds)."""
    out = []
    for note, seconds in notes:
        t = T(seconds)
        bend = note * (1 + 0.006 * np.sin(TAU * 4.8 * t) * np.clip(t / 0.5, 0, 1) - 0.03 * np.exp(-t / 0.05))
        x = tone(bend) + 0.22 * tone(bend * 2) + 0.07 * tone(bend * 3)
        air = level(band(rng.standard_normal(len(t)), note * 0.9, note * 3)) * 0.16
        out.append((x + air) * curve(t, (0, 0), (0.12, 1), (seconds * 0.6, 0.75), (seconds, 0)))
    return np.concatenate(out)


def tiger_ambient(rng):
    long, sides = 28, []
    D, E, G, A, B = 587.3, 659.3, 784, 880, 987.8
    chimes = [(rng.uniform(0, long), rng.choice([D, E, G, A, B]) * 2, rng.uniform(0.3, 1)) for _ in range(12)]
    phrase = flute(np.random.default_rng(5), [(A, 1.5), (G, 0.7), (E, 2.2)])
    answer = flute(np.random.default_rng(6), [(D, 0.9), (E, 0.7), (A, 2.4)])
    for side in (0, 1):
        water = level(band(noise(rng, long), 220, 2600, 1)) * 0.2 + level(band(noise(rng, long), 60, 260)) * 0.14 \
            + level(band(noise(rng, long), 3000, 9000, 1)) * 0.05
        water *= 1 + 0.2 * level(band(noise(rng, long), 0.05, 0.5))
        layers = [(4, 0.13, phrase), (17.5, 0.12, answer)]
        layers += [(when + side * 0.013, 0.05 * loud, chime(T(3.5), note, 3)) for when, note, loud in chimes]
        sides.append(water + around(rng, wrap(long, *layers), 3.2, 0.5))
    return np.stack(sides)


def tiger_combo(rng):
    n = int(0.09 * SR)
    snap = band(rng.standard_normal(n), 1400, 9500, 1) * curve(T(0.09), (0, 0), (0.018, 0.5), (0.028, 1), (0.05, 0.25), (0.09, 0))
    meat = band(noise(rng, 0.25), 90, 900, 1) * decay(T(0.25), 0.14)
    knock = modes(T(0.3), 165, [(1, 1, 0.22), (1.7, 0.6, 0.14), (2.6, 0.4, 0.09)])
    x = mix(0.65, (0, 0.6, level(snap)), (0.03, 1.1, boom(0.45, 170, 52, 0.035, 3)), (0.03, 0.65, level(meat)),
            (0.03, 0.4, level(knock)))
    return room(rng, x, 0.5, 0.08, tail=0.15)


def tiger_roar(rng):
    t = T(1.7)
    pitch = curve(t, (0, 95), (0.18, 172), (0.55, 150), (1.7, 62)) * (1 + 0.05 * np.sin(TAU * 27 * t))
    throat = voice(rng, pitch, [(480, 1), (950, 0.7), (1900, 0.35), (3100, 0.2)], 0.7, 0.55)
    under = voice(rng, pitch / 2, [(210, 1), (420, 0.6)], 0.2, 0.5)
    wind = sweep(noise(rng, 1.7), curve(t, (0, 400), (0.3, 1500), (1.7, 350)), 0.9)
    shape = curve(t, (0, 0), (0.05, 0.8), (0.2, 1), (0.8, 0.7), (1.7, 0))
    x = drive((level(throat) + 0.7 * under + 0.6 * level(wind)) * shape, 1.8)
    return room(rng, x, 1.6, 0.18, tail=0.6)


def tiger_stomp(rng):
    slab = band(noise(rng, 0.35), 150, 3200, 1) * decay(T(0.35), 0.25)
    hit = mix(1.0, (0, 1.1, boom(0.9, 110, 32, 0.07, 3)), (0, 0.8, level(slab)), (0.01, 0.4, grit(rng, 0.5, 60) * decay(T(0.5), 0.5)))
    x = mix(2.6, (0, 1, echoes(hit, (0.34, 0.24, 700), (0.71, 0.13, 420))), (0.1, 0.5, rubble(rng, 2.3, 46)))
    return room(rng, x, 1.4, 0.1, tail=0.4)


def heart(rng):
    """One beat of a heart heard from inside: lub, dub."""
    return mix(0.6, (0, 2, boom(0.22, 82, 44, 0.03, 2)), (0.21, 1.4, boom(0.2, 95, 52, 0.02, 2)))


def tiger_phase2(rng):
    t = T(0.25)
    gone = sweep(noise(rng, 0.25), np.geomspace(3500, 200, len(t)), 0.7) * (1 - t / 0.25) ** 1.5
    layers = [(0, 0.35, level(gone))]
    for i, note in enumerate([1175, 1480, 1760, 2349, 2960]):   # silver light, one star at a time
        layers.append((1.2 + i * 0.11, 0.34 - i * 0.03, chime(T(3), note, 3.2)))
    for i, when in enumerate((1.75, 2.35, 2.9)):
        layers.append((when, 0.7 + 0.2 * i, heart(rng)))
    x = mix(4.6, *layers)
    return room(rng, x, 2.6, 0.22, 7000, tail=0.6)


def tiger_ultimate(rng):
    low, high = bell(T(3), 294, 3.4), bell(T(3), 441, 3)
    t = T(1.6)
    gale = sweep(noise(rng, 1.6), curve(t, (0, 300), (0.6, 700), (1.0, 550), (1.6, 3200)), 0.55) * (0.1 + (t / 1.6) ** 2)
    howl = tone(curve(t, (0, 260), (0.8, 420), (1.6, 980))) * (t / 1.6) ** 2
    sky = sweep(noise(rng, 1.8), np.geomspace(9000, 700, int(1.8 * SR)), 0.9) * decay(T(1.8), 1.9)
    x = mix(4.2, (0, 0.42, level(low)), (0.12, 0.36, level(high)), (0, 0.6, level(gale)), (0, 0.14, howl),
            (1.6, 1.2, crack(rng, 0.8, 40)), (1.6, 1.1, boom(1.6, 170, 36, 0.09)), (1.6, 0.55, level(sky)),
            (1.6, 0.28, chime(T(2.4), 1760, 2.6)))
    return room(rng, x, 2.4, 0.15, 7000, tail=0.5)


# ---- the White Bone Ghost Devil ----
# her pipa: A minor pentatonic with the flat second that makes it uneasy
PIPA = [220, 233.1, 293.7, 329.6, 440, 466.2, 587.3, 659.3, 880]


def ghost_ambient(rng):
    long, sides = 30, []
    plucks = [(1.5, 293.7, 1), (4.2, 233.1, 0.7), (4.75, 220, 0.9), (11, 440, 0.8), (14.6, 329.6, 0.7), (15.1, 233.1, 1),
              (21.5, 220, 1), (22.6, 466.2, 0.5), (26, 293.7, 0.7)]
    strings = [(when, loud, pipa(rng, note, 3.2, 0.5) * decay(T(3.2), 4)) for when, note, loud in plucks]
    base = T(long) / long * TAU   # everything slow turns a whole number of times, so the loop closes
    for side in (0, 1):
        gusts = 0.55 + 0.45 * np.sin(base * 3 + side) * np.sin(base * 5 + 1)
        place = 520 * 2 ** (0.7 * np.sin(base * 4 + side * 0.6) + 0.3 * np.sin(base * 7))
        wind = sweep(noise(rng, long), place, 0.28) * gusts
        whisper = level(band(noise(rng, long), 2500, 6500)) * np.maximum(0, np.sin(base * 6 + side * 2)) ** 3
        low = level(band(noise(rng, long), 45, 170))
        notes = wrap(long, *[(when + side * 0.009, 0.3 * loud, x) for when, loud, x in strings])
        sides.append(0.34 * level(wind) + 0.06 * whisper + 0.13 * low + around(rng, notes, 4, 0.7))
    return np.stack(sides)


def ghost_drain(rng):
    layers = [(i * 0.028, 0.5, pipa(rng, note, 2.4) * decay(T(2.4), 3)) for i, note in enumerate((220, 329.6, 466.2, 659.3))]
    t = T(1.5)
    whistle = tone(curve(t, (0, 1900), (0.5, 1150), (1.5, 2300)) * (1 + 0.012 * np.sin(TAU * 6.3 * t)))
    pull = sweep(noise(rng, 1.5), curve(t, (0, 2600), (0.6, 900), (1.5, 3400)), 0.35)
    shape = curve(t, (0, 0), (0.35, 0.6), (1.3, 1), (1.42, 0.3), (1.5, 0))   # sucked in, then cut off
    x = mix(2.5, *layers, (0.15, 0.2, whistle * shape), (0.15, 0.42, level(pull) * shape))
    return room(rng, x, 1.8, 0.25, tail=0.3)


def bones(rng, seconds, count):
    x = np.zeros(int(seconds * SR))
    for when in np.sort(rng.beta(1.2, 1.8, count)) * seconds * 0.85:
        t = T(0.09)
        f = rng.uniform(650, 1900)
        k = int(when * SR)
        hit = modes(t, f, [(1, 1, 0.07), (2.3, 0.6, 0.04), (3.9, 0.35, 0.025)]) * rng.uniform(0.3, 1)
        x[k:k + len(t)] += hit[:len(x[k:k + len(t)])]
    return level(x)


def ghost_summon(rng):
    layers, when = [], 0.0
    run = [n * o for o in (1, 2) for n in PIPA[:7]] + [1174.7, 1318.5, 1760]
    for i, note in enumerate(sorted(run)):   # quicker and harder as it climbs
        layers.append((when, 0.4 + 0.03 * i, pipa(rng, note, 0.9) * decay(T(0.9), 1)))
        when += 0.16 * 0.93 ** i
    hollow = [(1.75 + i * 0.09, 0.3, modes(T(1.6), f, [(1, 1, 1.3), (2.7, 0.4, 0.5), (4.1, 0.2, 0.3)]))
              for i, f in enumerate((233, 196, 147))]
    x = mix(3.4, *layers, (1.6, 0.75, bones(rng, 1.3, 40)), *hollow)
    return room(rng, x, 2.2, 0.25, tail=0.4)


def ghost_snap(rng):
    layers = []
    for when, note in ((0, 440), (0.1, 330), (0.22, 247), (0.38, 165)):
        t = T(0.7)
        whip = tone(note * (1 + 1.4 * np.exp(-t / 0.05))) * decay(t, 0.35)   # the string lets go and flails
        lash = band(noise(rng, 0.05), 2000, 12000, 1) * decay(T(0.05), 0.04)
        layers += [(when, 0.95, level(lash)), (when, 0.55, level(whip)), (when, 0.5, pluck(rng, note, 0.7, 1, 0.985)),
                   (when, 0.4, boom(0.15, 200, 90, 0.02))]
    t = T(3.0)
    roar = fire(rng, 3.0, curve(t, (0, 0), (0.7, 0.15), (1.18, 0.6), (1.22, 1), (1.7, 0.8), (3, 0)))
    x = mix(4.2, *layers, (0.6, 1.0, roar), (1.8, 1.1, boom(1.0, 120, 40, 0.08)),
            (1.8, 0.4, level(sweep(noise(rng, 0.8), np.geomspace(4000, 500, int(0.8 * SR)), 0.8) * decay(T(0.8), 0.8))))
    return room(rng, x, 1.8, 0.14, tail=0.3)


def ghost_dash(rng):
    t = T(0.34)
    slice_ = sweep(noise(rng, 0.34), curve(t, (0, 900), (0.09, 7500), (0.34, 700)), 0.45) * curve(t, (0, 0), (0.09, 1), (0.34, 0))
    sonic = np.zeros(int(0.12 * SR))
    sonic[:220] = np.linspace(1, -1, 220)   # the N-wave of something passing too fast
    arc = fire(rng, 0.8, decay(T(0.8), 1.1) * attack(T(0.8), 0.05), 1400)
    x = mix(1.0, (0, 0.8, level(slice_)), (0.08, 0.8, band(sonic, 40, 6000, 1)), (0.08, 0.6, boom(0.4, 160, 55, 0.04)),
            (0.1, 0.42, level(arc)), (0.12, 0.3, crackle(rng, 0.8, 90) * decay(T(0.8), 1)))
    return room(rng, x, 0.8, 0.1, tail=0.2)


def ghost_ambush(rng):
    t = T(2.4)
    ring = modes(t, 1480, [(1, 1, 2.2), (1.003, 0.7, 2.1), (2.32, 0.6, 1.2), (3.87, 0.4, 0.7), (5.6, 0.25, 0.4)])
    slide = sweep(noise(rng, 0.12), np.geomspace(1200, 9000, int(0.12 * SR)), 0.5) * attack(T(0.12), 0.01) * decay(T(0.12), 0.12)
    thud = band(noise(rng, 0.14), 120, 1100, 1) * decay(T(0.14), 0.1)
    x = mix(2.8, (0, 1.2, boom(1.1, 95, 30, 0.09, 3)), (0, 0.7, level(slide)), (0, 0.6, level(thud)), (0.07, 0.42, level(ring)))
    x = room(rng, x, 2.0, 0.16, 7000, tail=0.3)
    return np.r_[np.zeros(int(0.4 * SR)), x]


def choir(rng, seconds, chord, bend=1.0):
    t = T(seconds)
    out = 0
    for note in chord:
        for cents in (-14, 0, 11):
            f = note * 2 ** (cents / 1200) * (1 + 0.006 * np.sin(TAU * rng.uniform(4, 6) * t + rng.uniform(0, 6)))
            out = out + voice(rng, f * np.linspace(1, bend, len(t)), [(340, 1), (720, 0.5), (2300, 0.12)], 0.35, 0.15)
    return level(out)


def ghost_ultimate(rng):
    t = T(1.25)
    singing = choir(rng, 1.25, (73.4, 110, 116.5, 146.8), 1.06) * curve(t, (0, 0), (0.3, 0.35), (1.17, 1), (1.2, 0), (1.25, 0))
    wind = sweep(noise(rng, 1.25), np.geomspace(250, 2600, len(t)), 0.6) * (t / 1.25) ** 2 * (t < 1.2)
    tear = grit(rng, 0.9, 90, 500, 7000) * decay(T(0.9), 0.9)
    cut = sweep(noise(rng, 0.7), np.geomspace(8000, 400, int(0.7 * SR)), 0.7) * decay(T(0.7), 0.6)
    x = mix(4.0, (0, 0.75, singing), (0, 0.4, level(wind)), (1.2, 1.3, boom(2.0, 130, 30, 0.12, 3)), (1.2, 0.75, tear),
            (1.2, 0.8, level(cut)), (1.25, 0.5, rumble(rng, 2.6, 130) * decay(T(2.6), 2.6)))
    return room(rng, x, 2.4, 0.18, tail=0.5)


# ---- Suruhtra ----

def suruhtra_cleave(rng):
    t = T(0.8)
    drag = grit(rng, 0.8, 34, 180, 4200) * curve(t, (0, 0.2), (0.15, 0.6), (0.6, 0.75), (0.76, 0.9), (0.8, 0))
    iron = level(band(noise(rng, 0.8), 1050, 1120, 5) + band(noise(rng, 0.8), 1730, 1820, 5)) * (t / 0.8)
    breath = fire(rng, 1.4, curve(T(1.4), (0, 0), (0.12, 0.35), (0.22, 1), (0.6, 0.6), (1.4, 0)))
    x = mix(2.3, (0, 0.55, drag), (0, 0.12, iron), (0.6, 0.85, breath), (0.8, 1.2, boom(1.2, 105, 34, 0.09, 3)),
            (0.8, 0.45, level(band(noise(rng, 0.2), 200, 4000, 1) * decay(T(0.2), 0.18))))
    return room(rng, x, 1.4, 0.14, tail=0.4)


def suruhtra_slam(rng):
    t = T(0.92)
    rise = rumble(rng, 0.92, 150, 8) * (0.1 + (t / 0.92) ** 1.8)
    moan = level(saw(curve(t, (0, 38), (0.92, 74)), 500)) * (t / 0.92) ** 2
    hiss = band(noise(rng, 2.2), 2600, 11000, 1) * curve(T(2.2), (0, 0.2), (0.2, 1), (2.2, 0)) ** 1.4
    x = mix(3.4, (0, 0.6, rise), (0, 0.25, moan), (0.9, 1.35, boom(1.8, 100, 27, 0.13, 3)),
            (0.9, 0.7, level(band(noise(rng, 0.4), 120, 2600, 1) * decay(T(0.4), 0.3))), (0.95, 0.4, rubble(rng, 1.8, 40)),
            (1.0, 0.22, level(hiss)), (1.0, 0.35, crackle(rng, 2.0, 45, 300, 5000) * decay(T(2.0), 2.6)))
    return room(rng, x, 1.8, 0.13, tail=0.4)


def suruhtra_wall(rng):
    t = T(1.3)
    stone = grit(rng, 1.3, 22, 110, 2200) * curve(t, (0, 0.7), (0.1, 1), (0.6, 0.8), (1.3, 0))
    glassy = level(band(noise(rng, 1.3), 2900, 3050, 5)) * level(np.maximum(0, band(noise(rng, 1.3), 5, 30))) * decay(t, 1.5)
    flare = fire(rng, 1.7, curve(T(1.7), (0, 0), (0.05, 0.4), (0.16, 1), (0.6, 0.5), (1.7, 0)))
    x = mix(2.3, (0, 0.9, stone), (0, 0.16, glassy), (0, 0.6, boom(0.6, 90, 40, 0.08)), (0.4, 0.95, flare))
    return room(rng, x, 1.2, 0.12, tail=0.3)


def suruhtra_phase2(rng):
    t = T(2.6)
    pitch = curve(t, (0, 49), (0.25, 61), (1.2, 65), (2.6, 55)) * (1 + 0.004 * np.sin(TAU * 5 * t))
    horn = drive(voice(rng, pitch, [(130, 1), (260, 0.9), (520, 0.5), (900, 0.25)], 0.15, 0.3)
                 + 0.7 * voice(rng, pitch * 1.498, [(200, 1), (400, 0.6)], 0.1, 0.2), 2)
    horn = horn * curve(t, (0, 0), (0.2, 0.8), (1.0, 0.9), (1.18, 0.5), (1.9, 0.4), (2.6, 0))
    burst = fire(rng, 3.0, curve(T(3), (0, 1), (1.2, 0.75), (3, 0)), 900)
    tear = band(noise(rng, 0.6), 150, 5000, 1) * decay(T(0.6), 0.5)
    x = mix(4.6, (0, 0.8, horn), (0, 0.35, rumble(rng, 2.0, 120) * curve(T(2), (0, 0.2), (1.2, 1), (2, 0))), (1.2, 1.0, burst),
            (1.2, 2.0, boom(2.0, 95, 28, 0.14, 3)), (1.2, 1.0, level(tear)), (1.25, 0.35, rubble(rng, 2.4, 50)))
    return room(rng, x, 2.4, 0.16, tail=0.5)


def suruhtra_ultimate(rng):
    t = T(0.2)
    fall = tone(np.geomspace(900, 40, len(t))) * (1 - t / 0.2) ** 0.8
    air = sweep(noise(rng, 0.2), np.geomspace(5000, 90, len(t)), 0.5) * (1 - t / 0.2)
    blast = band(noise(rng, 1.4), 80, 6000, 1) * decay(T(1.4), 1.1)
    molten = fire(rng, 4.0, curve(T(4), (0, 0.8), (0.3, 1), (1.5, 0.6), (4, 0)), 650)
    x = mix(5.6, (0, 0.25, fall), (0, 0.18, level(air)), (0.2, 1.5, boom(3.2, 120, 24, 0.2, 3.5)), (0.2, 1.0, level(blast)),
            (0.2, 0.5, crack(rng, 0.7, 30)), (0.25, 0.7, molten), (0.5, 0.3, rubble(rng, 3.2, 70)),
            (0.75, 0.5, boom(1.6, 70, 26, 0.2)))
    return room(rng, x, 3.0, 0.16, tail=0.6)


# ---- shared ----

def parry(rng):
    t = T(1.5)
    base = 1318.5 * rng.uniform(0.985, 1.015)
    steel = modes(t, base * 1.5, [(1, 0.8, 0.7), (1.51, 0.6, 0.45), (2.27, 0.5, 0.28), (3.4, 0.35, 0.16)])
    jade = modes(t, base, [(1, 1, 1.5), (1.002, 0.5, 1.4), (2.01, 0.5, 0.9), (3.02, 0.25, 0.5)])
    hit = band(noise(rng, 0.02), 2500, 14000, 1) * decay(T(0.02), 0.012)
    x = mix(1.5, (0, 0.8, level(jade)), (0, 0.7, level(steel)), (0, 0.9, level(hit)), (0, 0.45, boom(0.16, 260, 110, 0.02)))
    return room(rng, x, 0.9, 0.08, 9000, tail=0.2)


def posture(rng):
    crash = gong(rng, T(3.4), 82, 4)
    shards = np.zeros(int(1.3 * SR))
    for when in np.sort(rng.beta(1, 3.5, 44)) * 1.1:
        k, n = int(when * SR), int(0.18 * SR)
        hit = chime(T(0.18), rng.uniform(2200, 6800), rng.uniform(0.08, 0.3)) * rng.uniform(0.2, 1) * (1.2 - when)
        shards[k:k + n] += hit[:len(shards[k:k + n])]
    snap = band(noise(rng, 0.09), 1800, 13000, 1) * decay(T(0.09), 0.07)
    x = mix(3.4, (0, 0.85, crash), (0, 1.0, level(snap)), (0.01, 0.6, level(shards)), (0, 0.95, boom(0.9, 130, 40, 0.06, 3)))
    return room(rng, echoes(x, (0.42, 0.18, 1200)), 1.8, 0.12, tail=0.2)


def void_step(rng):
    t = T(0.36)
    silk = sweep(noise(rng, 0.36), curve(t, (0, 700), (0.1, 3600 * rng.uniform(0.9, 1.1)), (0.36, 900)), 0.55)
    silk = level(silk) * curve(t, (0, 0), (0.07, 1), (0.16, 0.6), (0.36, 0))
    x = mix(0.5, (0, 0.8, silk), (0.02, 0.4, boom(0.2, 110, 58, 0.03, 1.5)))
    return room(rng, x, 0.4, 0.08, 7000, tail=0.1)


def intent(rng):
    x = mix(0.8, (0, 0.8, chime(T(0.8), 2637, 0.9)), (0.045, 0.7, chime(T(0.7), 3951, 0.7)),
            (0, 0.25, level(band(noise(rng, 0.012), 4000, 15000, 1))))
    return room(rng, x, 0.5, 0.06, 11000, tail=0.1)


def heart_demon(rng):
    back = gong(rng, T(0.8), 92, 1.0)[::-1] * attack(T(0.8), 0.7)
    wobble = 1 + 0.35 * np.sin(TAU * np.cumsum(9 + 22 * T(0.8)) / SR)
    beat = band(heart(rng), 30, 240)
    x = mix(2.4, (0, 0.75, drive(back * wobble, 2.4)), (0.8, 0.5, band(noise(rng, 0.05), 100, 900) * decay(T(0.05), 0.04)),
            (0.8, 1.15, level(beat)), (1.5, 0.9, level(beat)), (0.75, 0.22, choir(rng, 1.5, (69.3, 98), 0.9) * decay(T(1.5), 1.6)))
    return room(rng, x, 1.8, 0.2, 1600, tail=0.4)


def charge(rng):
    """Ends on the strike: ImmortalSounds plays it faster for a shorter warning."""
    t = T(1.84)
    rise = 140 * (1900 / 140) ** ((t / 1.8) ** 1.2)
    whine = level(tone(rise * 2) + 0.7 * tone(rise * 2.017) + 0.4 * saw(rise))
    beat = 0.65 + 0.35 * np.sin(TAU * np.cumsum(6 + 30 * (t / 1.8) ** 2) / SR)
    sparks = crackle(rng, 1.84, 130, 2500, 13000) * (t / 1.84) ** 1.5
    air = level(sweep(noise(rng, 1.84), rise * 1.5, 0.5))
    shape = curve(t, (0, 0.04), (0.6, 0.25), (1.78, 1), (1.84, 0))
    return (0.6 * whine * beat + 0.3 * air) * shape + 0.6 * sparks * curve(t, (0, 1), (1.78, 1), (1.84, 0))


def final_bolt(rng):
    tear = sweep(noise(rng, 1.2), np.geomspace(11000, 500, int(1.2 * SR)), 1.0) * decay(T(1.2), 1.1)
    hit = mix(2.4, (0, 1.3, crack(rng, 1.0, 60)), (0, 1.4, boom(2.4, 140, 24, 0.13, 3.5)), (0, 0.7, level(tear)))
    tail = rumble(rng, 5.6, 140, 3) * curve(T(5.6), (0, 0.4), (0.3, 1), (1.6, 0.55), (2.4, 0.7), (5.6, 0)) ** 1.3
    x = mix(6.2, (0, 1, echoes(hit, (0.62, 0.22, 900), (1.35, 0.14, 500), (2.3, 0.09, 300))), (0.15, 0.75, tail))
    return room(rng, x, 3.4, 0.15, 3500, tail=0.3)


def breakthrough(rng):
    """Climbs while the qi gathers and opens at 1.5 s, where ProgressionClient's burst is."""
    layers = []
    for i, note in enumerate((146.8, 220, 293.7, 370, 440, 587.3, 740)):   # D major, climbing as jade is struck
        when, long = i * 0.22, 4.6
        t = T(long)
        jade = modes(t, note, [(1, 1, 4), (1.003, 0.6, 3.8), (2, 0.5, 2.6), (3.01, 0.22, 1.5), (4.2, 0.1, 0.7)])
        gold = level(band(saw(note * np.ones(len(t)), 5000), 80, 1800, 1)) * curve(t, (0, 0), (0.7, 1), (4.6, 0)) ** 2
        layers += [(when, 0.42, level(jade)), (when, 0.13, gold)]
    layers += [(1.5 + i * 0.07, 0.09, chime(T(2.5), n, 2.4)) for i, n in enumerate((1174.7, 1480, 1760, 2349))]
    layers.append((1.5, 0.45, boom(1.6, 98, 73.4, 0.1, 1.4)))
    return room(rng, mix(5.5, *layers), 3.2, 0.3, 6000, tail=0.4)


# ---- the crossing ----

def spatial_storm(rng):
    """Wind with edges on it: a long intake, then sheets of glassy air going by at 1.7 s."""
    t = T(3.6)
    wind = sweep(noise(rng, 3.6), curve(t, (0, 260), (1.6, 1500), (1.9, 4200), (3.6, 300)), 0.7)
    wind = level(wind) * curve(t, (0, 0), (1.5, 0.55), (1.75, 1), (2.6, 0.5), (3.6, 0))
    layers = [(0, 1, wind), (1.7, 0.9, boom(1.2, 90, 34, 0.1, 3))]
    for i in range(14):
        when = 1.55 + i * 0.075 + rng.uniform(0, 0.03)
        layers.append((when, rng.uniform(0.1, 0.24), chime(T(0.7), rng.uniform(900, 3600), 0.5)))
        layers.append((when, 0.22, band(noise(rng, 0.12), 2500, 11000, 1) * decay(T(0.12), 0.1)))
    return room(rng, mix(3.8, *layers), 2.2, 0.2, tail=0.4)


def creature_shriek(rng):
    """A cry played on a wet finger and a broken reed, bending the wrong way."""
    long = rng.uniform(0.7, 1.0)
    t = T(long)
    pitch = curve(t, (0, 520), (0.12, 1350), (0.4, 820), (long, 1700)) * (1 + 0.09 * np.sin(TAU * rng.uniform(31, 47) * t))
    reed = voice(rng, pitch, [(1400, 1), (2700, 0.8), (4600, 0.4)], 0.9, 0.7)
    glass = tone(pitch * 2.41) * 0.4 + tone(pitch * 0.253) * 0.8
    wet = grit(rng, long, 90, 300, 2200)
    x = (level(reed) + 0.5 * level(glass) + 0.5 * wet) * curve(t, (0, 0), (0.04, 1), (long * 0.6, 0.6), (long, 0))
    return room(rng, x, 1.8, 0.35, 5200, tail=0.6)


def tribulation_burst(rng):
    snap = crack(rng, 0.6, 34)
    glass = sum(chime(T(1.0), f, 0.8) * w for f, w in ((1174.7, 0.5), (1760, 0.4), (2637, 0.3)))
    wet = level(band(noise(rng, 0.3), 200, 1800, 1)) * decay(T(0.3), 0.2)
    x = mix(1.6, (0, 1, snap), (0, 1.3, boom(0.9, 150, 42, 0.05, 3)), (0.01, 0.3, glass), (0.03, 0.5, wet))
    return room(rng, echoes(x, (0.23, 0.2, 1500)), 1.6, 0.16, tail=0.4)


def abyss_warning(rng):
    """Two notes too low to be one, and a chest the size of a country letting out air."""
    t = T(5.2)
    pitch = curve(t, (0, 38), (1.8, 44), (3.0, 41), (5.2, 31))
    song = voice(rng, pitch, [(90, 1), (176, 0.9), (330, 0.5), (610, 0.2)], 0.25, 0.4)
    beat = tone(pitch * 1.52) * 0.6 + tone(pitch * 3.07 * (1 + 0.01 * np.sin(TAU * 0.7 * t))) * 0.35
    breath = sweep(noise(rng, 5.2), curve(t, (0, 130), (2.2, 420), (5.2, 110)), 0.8)
    x = (drive(level(song) + level(beat), 2) + 0.35 * level(breath)) * curve(t, (0, 0), (0.9, 0.8), (2.4, 1), (5.2, 0))
    return room(rng, x, 4.0, 0.35, 1400, tail=0.8)


def surtr_rip(rng):
    t = T(2.4)
    tear = sweep(noise(rng, 2.4), curve(t, (0, 5200), (0.5, 1500), (1.4, 420), (2.4, 160)), 0.9)
    tear = level(tear) * np.maximum(0.15, level(np.abs(band(noise(rng, 2.4), 8, 46)))) * curve(t, (0, 0.5), (0.3, 1), (2.4, 0))
    x = mix(4.6, (0, 0.8, crack(rng, 0.9, 44)), (0, 1.3, level(tear)), (0.35, 1.9, boom(2.6, 110, 25, 0.2, 3.4)),
            (0.4, 0.8, fire(rng, 3.8, curve(T(3.8), (0, 0.6), (0.6, 1), (3.8, 0)), 800)), (0.7, 0.45, rubble(rng, 3.2, 70)))
    return room(rng, echoes(x, (0.7, 0.25, 500), (1.5, 0.15, 300)), 3.2, 0.2, 3500, tail=0.5)


def surtr_roar(rng):
    """Not a beast: a furnace that has learned to be angry. Four words' worth of breath, then the bellows."""
    t = T(4.4)
    pitch = curve(t, (0, 40), (0.25, 66), (0.9, 58), (1.0, 72), (1.9, 61), (2.05, 78), (3.1, 52), (4.4, 30))
    pitch = pitch * (1 + 0.035 * np.sin(TAU * 19 * t))
    speech = curve(t, (0, 0), (0.1, 1), (0.82, 0.9), (0.95, 0.15), (1.05, 1), (1.8, 0.85), (1.95, 0.2), (2.1, 1), (3.0, 0.9), (4.4, 0))
    throat = voice(rng, pitch, [(230, 1), (470, 1), (820, 0.7), (1500, 0.35), (2600, 0.2)], 0.6, 0.7)
    deep = voice(rng, pitch / 2, [(95, 1), (190, 0.8)], 0.2, 0.5)
    roar = drive((level(throat) + 0.9 * level(deep)) * speech, 3)
    blaze = fire(rng, 4.6, curve(T(4.6), (0, 0.4), (0.4, 0.9), (2.4, 1), (4.6, 0)), 1100)
    x = mix(5.0, (0, 1, roar), (0, 0.55, blaze), (0, 1.0, boom(1.8, 90, 28, 0.16, 3)), (0, 0.35, rumble(rng, 4.6, 90) * curve(T(4.6), (0, 1), (4.6, 0))))
    return room(rng, echoes(x, (0.45, 0.3, 900), (1.1, 0.2, 500)), 3.6, 0.28, 3000, tail=0.6)


def surtr_slam(rng):
    wood = sum(modes(T(0.5), f, [(1, 1, 0.25), (2.3, 0.5, 0.15)]) for f in (92, 141, 233))
    splinter = crackle(rng, 0.7, 140, 500, 6000) * decay(T(0.7), 0.6)
    x = mix(2.8, (0, 1.8, boom(1.8, 125, 27, 0.11, 3.4)), (0, 0.7, level(wood)), (0.01, 0.55, splinter),
            (0, 0.8, level(band(noise(rng, 0.7), 100, 3500, 1)) * decay(T(0.7), 0.5)),
            (0.05, 0.65, fire(rng, 2.4, curve(T(2.4), (0, 1), (0.8, 0.5), (2.4, 0)), 900)))
    return room(rng, x, 1.8, 0.14, tail=0.4)


def shards(rng, seconds, count, low=1100, high=6200):
    """Glass going everywhere, thinning out."""
    return mix(seconds, *[(when, rng.uniform(0.1, 0.5) * (1 - when / seconds), chime(T(0.8), rng.uniform(low, high), rng.uniform(0.2, 0.8)))
                          for when in rng.beta(1, 3, count) * (seconds - 0.8)])


def barrier_shatter(rng):
    t = T(3.6)
    choirs = choir(rng, 3.6, (293.7, 440, 587.3, 880)) * curve(t, (0, 0), (0.25, 1), (3.6, 0))
    x = mix(4.4, (0, 1, crack(rng, 0.8, 50)), (0, 1.9, boom(2.2, 130, 30, 0.14, 3)), (0.02, 1.1, level(shards(rng, 3.4, 90))),
            (0.1, 0.45, level(choirs)), (0, 0.5, gong(rng, T(3.6), 146.8, 3.2)))
    return room(rng, x, 3.4, 0.28, 7000, tail=0.6)


def instant_crush(rng):
    """Air leaving, half a second of it, then everything arriving at once."""
    t = T(0.5)
    out = sweep(noise(rng, 0.5), np.geomspace(300, 6000, len(t)), 0.6) * (t / 0.5) ** 2
    bone = mix(0.6, *[(rng.uniform(0, 0.22), rng.uniform(0.4, 1), crackle(rng, 0.09, 260, 300, 3800)) for _ in range(9)])
    x = mix(1.9, (0, 0.6, level(out)), (0.5, 2.0, boom(1.2, 160, 24, 0.06, 4)), (0.5, 0.9, bone), (0.5, 0.6, level(shards(rng, 1.2, 40))),
            (0.5, 0.7, level(band(noise(rng, 0.25), 200, 5000, 1)) * decay(T(0.25), 0.15)))
    return room(rng, x, 0.8, 0.08, 2000, tail=0.2)


def wood_groan(rng):
    """Old timber under more weight than it was cut for."""
    long = rng.uniform(1.8, 2.6)
    t = T(long)
    rate = curve(t, (0, 14), (long * 0.4, rng.uniform(34, 52)), (long * 0.7, 25), (long, 11))
    phase = np.cumsum(rate) / SR
    catch = np.maximum(0, np.sin(TAU * phase)) ** 14   # the grain sticks and slips
    body = sum(level(band(catch * rng.standard_normal(len(t)), f, f * 1.12, 3)) * w for f, w in ((170, 1), (310, 0.8), (540, 0.55), (930, 0.3)))
    hum = tone(rate * 3.1) * 0.25
    x = (level(body) + hum) * curve(t, (0, 0), (0.25, 0.8), (long * 0.6, 1), (long, 0))
    return room(rng, x, 1.6, 0.22, 2200, tail=0.4)


def ward_crack(rng):
    x = mix(1.6, (0, 0.8, crack(rng, 0.35, 20)), (0, 0.8, level(chime(T(1.4), rng.uniform(720, 900), 1.2))),
            (0.07, 0.5, level(shards(rng, 1.4, 14, 1800, 5000))), (0, 0.5, boom(0.5, 170, 70, 0.05, 2)))
    return room(rng, x, 1.8, 0.24, 7000, tail=0.4)


def ward_shatter(rng):
    t = T(1.8)
    fall = tone(np.geomspace(1500, 90, len(t))) * decay(t, 1.6) * 0.5
    x = mix(3.4, (0, 0.9, crack(rng, 0.6, 40)), (0, 1.5, boom(1.7, 140, 34, 0.12, 3)), (0, 1.1, level(shards(rng, 2.9, 80))),
            (0.05, 0.3, fall), (0.2, 0.4, grit(rng, 1.6, 40) * decay(T(1.6), 1.5)))
    return room(rng, x, 2.6, 0.22, 6500, tail=0.5)


def seals_break(rng):
    """Nine gold rings giving way, not quite together, over a held note that sours."""
    t = T(4.6)
    held = choir(rng, 4.6, (220, 277.2, 329.6)) * curve(t, (0, 0.8), (1.2, 1), (4.6, 0)) * (1 + 0.3 * np.sin(TAU * curve(t, (0, 3), (4.6, 13)) * t))
    layers = [(0, 0.55, level(held)), (0.1, 1.5, boom(2.4, 90, 27, 0.2, 3))]
    for i in range(9):
        when = 0.1 + 1.5 * (i / 9) ** 1.4
        layers.append((when, 0.6, gong(rng, T(2.2), 196 * 1.122 ** i, 1.6)))
        layers.append((when, 0.5, crack(rng, 0.3, 16)))
    layers.append((0.2, 0.6, level(shards(rng, 3.4, 60))))
    return room(rng, mix(5.0, *layers), 3.6, 0.28, 6500, tail=0.6)


def wind_howl(rng):
    """Three great walls of air going by: a low roar, and a throat of stone it whistles through."""
    long = 9.6
    t = T(long)
    pass_by = sum(np.exp(-((t - at) / 0.9) ** 2) for at in (3.4, 5.4, 7.4))
    roar = sweep(noise(rng, long), 180 + 700 * pass_by + 60 * np.sin(TAU * 0.4 * t), 0.9)
    pitch = 310 + 250 * pass_by * (1 + 0.05 * np.sin(TAU * 5.3 * t))
    howl = tone(pitch) + 0.5 * tone(pitch * 1.503) + 0.3 * level(band(noise(rng, long), 700, 1500))
    x = (level(roar) * (0.35 + 0.9 * pass_by) + 0.3 * level(howl) * (0.2 + pass_by)) * curve(t, (0, 0), (1.2, 0.7), (7.8, 1), (long, 0))
    low = rumble(rng, long, 85) * (0.2 + 0.8 * pass_by) * curve(t, (0, 0), (1, 1), (long, 0))
    return room(rng, mix(long, (0, 1, level(x)), (0, 0.6, level(low))), 3.0, 0.25, 4200, tail=0.5)


def rain_swords(rng):
    """Six volleys of thin steel, and between them the hiss of what is still falling."""
    long = 8.4
    t = T(long)
    hiss = band(noise(rng, long), 2600, 11000, 1) * curve(t, (0, 0), (1.4, 0.5), (7.6, 0.5), (long, 0))
    layers = [(0, 0.3, level(hiss)), (0, 0.35, rumble(rng, long, 90) * curve(t, (0, 1), (2, 0.4), (long, 0)))]
    for v in range(6):
        at = 1.4 + v * 1.3
        fall = np.geomspace(5200, 1500, int(0.4 * SR))
        layers.append((at - 0.4, 0.4, level(sweep(noise(rng, 0.4), fall, 0.5)) * np.linspace(0, 1, len(fall)) ** 2))
        for _ in range(26):
            layers.append((at + rng.exponential(0.05), rng.uniform(0.1, 0.4), chime(T(0.5), rng.uniform(1900, 5200), rng.uniform(0.15, 0.45))))
        layers.append((at, 0.6, crackle(rng, 0.4, 260, 1200, 9000) * decay(T(0.4), 0.35)))
        layers.append((at, 0.6, boom(0.6, 130, 50, 0.05, 2)))
    return room(rng, mix(long, *layers), 1.8, 0.2, 8000, tail=0.4)


def arsenal_slaughter(rng):
    """A thousand blades drawn at once out of a well, and the voices of those who held them."""
    long = 8.0
    t = T(long)
    draw = grit(rng, 1.8, 70, 1400, 8000) * curve(T(1.8), (0, 0), (1.4, 1), (1.8, 0.2))
    pitch = curve(t, (0, 52), (2, 61), (5, 57), (long, 40)) * (1 + 0.02 * np.sin(TAU * 7 * t))
    dead = voice(rng, pitch, [(210, 1), (620, 0.8), (1150, 0.5), (2300, 0.2)], 0.8, 0.8) * curve(t, (0, 0), (1.5, 1), (long, 0))
    whirl = sweep(noise(rng, long), 420 + 260 * np.sin(TAU * 1.1 * t), 0.5) * curve(t, (0, 0), (1.6, 1), (long, 0))
    layers = [(0, 0.5, level(draw)), (0, 0.75, drive(level(dead), 2)), (0, 0.4, level(whirl)), (1.9, 1.1, boom(1.6, 100, 30, 0.12, 3))]
    for i in range(20):
        at = 2.0 + i * 0.27 + rng.uniform(0, 0.08)
        layers.append((at, 0.4, level(sweep(noise(rng, 0.25), np.geomspace(5200, 700, int(0.25 * SR)), 0.6)) * decay(T(0.25), 0.25)))
        layers.append((at + 0.12, 0.3, modes(T(0.4), rng.uniform(500, 1300), [(1, 1, 0.3), (2.76, 0.6, 0.2), (5.4, 0.3, 0.1)])))
    return room(rng, mix(long, *layers), 2.4, 0.22, 5200, tail=0.5)


def dark_moon_hum(rng):
    """A bell the size of a mountain, bowed and not struck; everything else leans toward it."""
    long = 12.0
    t = T(long)
    swell = curve(t, (0, 0), (2.4, 0.8), (6, 1), (11, 0.7), (long, 0))
    base = 41.2
    bow = sum(np.sin(TAU * base * r * t + np.sin(TAU * w * t)) * a for r, w, a in
              ((1, 0.11, 1), (1.498, 0.17, 0.7), (2.01, 0.23, 0.6), (3.03, 0.31, 0.4), (4.76, 0.13, 0.25), (6.9, 0.19, 0.12)))
    pull = sweep(noise(rng, long), 300 + 200 * np.sin(TAU * 0.25 * t - 1.5), 0.6)
    glass = choir(rng, long, (554.4, 830.6, 1108.7)) * (0.5 + 0.5 * np.sin(TAU * 0.33 * t))
    x = (drive(level(bow), 1.8) + 0.3 * level(pull) + 0.12 * level(glass)) * swell
    return room(rng, x, 4.4, 0.35, 3000, tail=0.6)


def clear_skies_snap(rng):
    """One clean stroke, and after it an emptiness that rings."""
    t = T(3.8)
    ring = sum(np.sin(TAU * f * t) * decay(t, d) * a for f, d, a in ((1318.5, 3.6, 0.5), (1975.5, 2.8, 0.35), (2637, 2, 0.25), (659.3, 3.8, 0.4)))
    x = mix(4.0, (0, 1.2, crack(rng, 0.4, 14)), (0, 1.2, boom(1.4, 170, 36, 0.07, 3)), (0.01, 0.6, level(ring)),
            (0.02, 0.4, level(sweep(noise(rng, 2.2), np.geomspace(9000, 400, int(2.2 * SR)), 0.7)) * decay(T(2.2), 2.0)))
    return room(rng, x, 3.2, 0.2, 9000, tail=0.5)


def ice_seal_freeze(rng):
    """The weight of the world setting at once, and frost still racing outward from it."""
    t = T(1.6)
    race = np.sort(rng.beta(1, 2, 130)) * 1.8
    layers = [(w, rng.uniform(0.1, 0.4), crackle(rng, 0.06, 300, 1800, 11000)) for w in race]
    layers += [(0, 0.35, tone(np.geomspace(240, 2600, len(t))) * curve(t, (0, 0), (1.3, 0.8), (1.6, 0))),
               (0, 0.9, crack(rng, 0.7, 40)), (0, 1.6, boom(2.2, 95, 28, 0.16, 3)), (0.05, 0.8, level(shards(rng, 2.8, 70, 1600, 7000))),
               (0.9, 0.5, grit(rng, 1.8, 26, 500, 4200) * decay(T(1.8), 1.7))]
    return room(rng, mix(4.0, *layers), 3.4, 0.26, 9000, tail=0.6)


def heaven_extinction(rng):
    """Two and a half seconds of heaven being drawn to a point. A held breath. Then the end of the matter."""
    lead = 2.5
    t = T(lead)
    rise = tone(np.geomspace(55, 1700, len(t))) * 0.4 + 0.6 * level(sweep(noise(rng, lead), np.geomspace(200, 7000, len(t)), 0.7))
    rise = level(rise) * (t / lead) ** 1.6 * np.clip((lead - 0.09 - t) / 0.05, 0, 1)
    layers = [(0, 0.7, rise)] + [(i * 0.26 + rng.uniform(0, 0.08), 0.2 + 0.05 * i, crack(rng, 0.35, 18)) for i in range(9)]
    roar = fire(rng, 4.0, curve(T(4.0), (0, 1), (1.4, 0.9), (4.0, 0)), 1500)
    organ = sum(saw(np.full(int(3.6 * SR), f), 3000) for f in (49, 73.4, 98, 146.8)) * curve(T(3.6), (0, 1), (1.6, 0.8), (3.6, 0))
    layers += [(lead, 1.5, crack(rng, 0.9, 60)), (lead, 2.6, boom(3.6, 130, 22, 0.25, 4)), (lead, 1.3, level(roar)), (lead, 0.7, level(organ)),
               (lead + 0.1, 0.6, rubble(rng, 3.8, 120)), (lead + 0.8, 1.0, boom(2.6, 80, 24, 0.3, 3))]
    return room(rng, mix(7.4, *layers), 3.8, 0.24, 5000, tail=0.6)


def domain(rng):
    t = T(1.85)
    low = np.sin(TAU*(40*t+2.2*(1-np.exp(-17*t)))) * attack(t,.016) * decay(t,.68)
    beat = level(band(heart(rng),32,160))
    return mix(2.25,(0,1,low),(.01,.8,beat),(.54,.65,beat))


def hunt(rng):
    t = T(.68)
    pitch = rng.uniform(59,88)
    chest = band(noise(rng,.68),65,800) * (.62+.38*np.sin(TAU*t*24))
    return drive((level(chest)+.65*np.sin(TAU*pitch*(t-.38*t*t)))*attack(t,.09)*decay(t,.48),2)


def crystal(rng):
    t = T(2.6)
    return (chime(t,582,1.8)+.45*chime(t,585,1.4))*attack(t,.3)


def solar_gate(rng):
    t=T(2.6)
    return gong(rng,t,141,1.2)+.22*chime(t,721,1.9)


def solar_blow(rng):
    t=T(1.4)
    ring=gong(rng,t,rng.uniform(76,88),.68)
    return ring+.45*level(band(noise(rng,1.4),240,6000))*decay(t,.09)


def solar_wind(rng):
    t=T(1.02)
    return level(band(noise(rng,1.02),105,2500))*attack(t,.55)*decay(t,.77)


def solar_law(rng):
    t=T(3.2)
    return gong(rng,t,62,2.4)+level(band(noise(rng,3.2),64,460))*attack(t,.66)*decay(t,1.6)


MAKERS = {
    "solar.gate": solar_gate, "solar.hammer": solar_blow, "solar.wind": solar_wind, "solar.law": solar_law,
    "star.hunt": hunt, "star.domain": domain, "star.crystal": crystal,
    "boss.nirvana.seals_break": seals_break, "boss.nirvana.wind_howl": wind_howl, "boss.nirvana.rain_swords": rain_swords,
    "boss.nirvana.arsenal_slaughter": arsenal_slaughter, "boss.nirvana.dark_moon_hum": dark_moon_hum,
    "boss.nirvana.clear_skies_snap": clear_skies_snap, "boss.nirvana.ice_seal_freeze": ice_seal_freeze,
    "boss.nirvana.heaven_extinction": heaven_extinction,
    "boss.thunder.ambient": thunder_ambient, "boss.thunder.telegraph": thunder_telegraph,
    "boss.thunder.palm": thunder_palm, "boss.thunder.pillar": thunder_pillar, "boss.thunder.phase2": thunder_phase2,
    "boss.thunder.guard_clang": thunder_guard,
    "boss.tiger.ambient": tiger_ambient, "boss.tiger.combo_hit": tiger_combo, "boss.tiger.roar": tiger_roar,
    "boss.tiger.stomp": tiger_stomp, "boss.tiger.phase2": tiger_phase2, "boss.tiger.ultimate": tiger_ultimate,
    "boss.ghost.ambient": ghost_ambient, "boss.ghost.pipa_drain": ghost_drain, "boss.ghost.summon": ghost_summon,
    "boss.ghost.phase2_snap": ghost_snap, "boss.ghost.sword_dash": ghost_dash,
    "boss.ghost.ambush_pierce": ghost_ambush, "boss.ghost.ultimate": ghost_ultimate,
    "boss.suruhtra.cleave": suruhtra_cleave, "boss.suruhtra.slam": suruhtra_slam,
    "boss.suruhtra.magma_wall": suruhtra_wall, "boss.suruhtra.phase2": suruhtra_phase2,
    "boss.suruhtra.ultimate": suruhtra_ultimate,
    "combat.parry_success": parry, "combat.posture_break": posture, "combat.void_step": void_step,
    "combat.intent_flash": intent, "boss.heart_demon.spawn": heart_demon,
    "tribulation.thunder_charge": charge, "tribulation.final_bolt": final_bolt,
    "progression.breakthrough": breakthrough,
    "void.spatial_storm": spatial_storm, "void.creature_shriek": creature_shriek,
    "void.tribulation_burst": tribulation_burst, "void.abyss_warning": abyss_warning, "void.surtr_rip": surtr_rip,
    "void.surtr_roar": surtr_roar, "void.surtr_slam": surtr_slam, "void.barrier_shatter": barrier_shatter,
    "void.instant_crush": instant_crush, "ship.wood_groan": wood_groan, "ship.ward_crack": ward_crack,
    "ship.ward_shatter": ward_shatter,
}
assert MAKERS.keys() == SOUNDS.keys(), MAKERS.keys() ^ SOUNDS.keys()


# ---- out ----

def ffmpeg():
    found = os.environ.get("FFMPEG") or shutil.which("ffmpeg")
    if not found:
        sys.exit("gen_audio.py: no ffmpeg on the PATH; set FFMPEG to one built with libvorbis")
    return found


def run(args, data):
    done = subprocess.run([ffmpeg(), "-hide_banner", "-loglevel", "error", *args], input=data, capture_output=True)
    if done.returncode:
        raise RuntimeError(done.stderr.decode(errors="replace"))
    return done.stdout


def decode(path):
    """What a listener gets back from the file: one row a channel."""
    channels = 2 if Path(path).stem == "ambient" else 1
    raw = run(["-i", str(path), "-f", "f32le", "-"], None)
    return np.frombuffer(raw, "<f4").reshape(-1, channels).T.astype(float)


def finish(x, looped):
    x = np.atleast_2d(x)
    if not looped:
        x = band(np.r_[x[0], np.zeros(SR // 4)], 24, 17000)[:x.shape[1]][None]   # nothing below hearing to eat the headroom
        fade = int(min(0.3, 0.02 * x.shape[1] / SR + 0.015 * max(0, x.shape[1] / SR - 2) * 4) * SR)
        x[:, -fade:] *= np.linspace(1, 0, fade) ** 2
        x[:, :32] *= np.linspace(0, 1, 32)
        # a gentle limiter: rounds the very tops, so that a blow is heavy and not only spiky
        x = drive(x / np.abs(x).max(), 1.5)
    return x / np.abs(x).max()


def write(path, x):
    """Encodes, then listens to the result: Vorbis moves the peaks, so the level is set by what comes back."""
    path.parent.mkdir(parents=True, exist_ok=True)
    channels = len(x)

    def encode(gain):
        run(["-y", "-f", "f32le", "-ar", str(SR), "-ac", str(channels), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis",
             "-q:a", "3" if channels == 2 else "5", "-fflags", "+bitexact", "-flags:a", "+bitexact", str(path)],
            (x * gain).T.astype("<f4").tobytes())
        return np.abs(decode(path)).max()

    gain, tried = PEAK, []
    for step in range(8):
        peak = encode(gain)
        off = 20 * np.log10(peak / PEAK)
        tried.append((abs(off), gain))
        if abs(off) < 0.1:
            return peak
        gain *= (PEAK / peak) ** (1 if step < 3 else 0.4)
    return encode(min(tried)[1])   # noise can refuse to settle: the nearest will do


def make(job):
    name, index, file = job
    rng = np.random.default_rng(zlib.crc32(f"{name}{index}".encode()))
    x = finish(MAKERS[name](rng), loop(name))
    peak = write(OUT / f"{file}.ogg", x)
    return f"{file:34} {x.shape[1] / SR:5.2f}s  peak {20 * np.log10(peak):5.2f} dB"


if __name__ == "__main__":
    wanted = tuple(sys.argv[1:]) or ("",)
    jobs = [(name, i, file) for name in SOUNDS if name.startswith(wanted) for i, file in enumerate(files(name))]
    with ProcessPoolExecutor(6) as pool:
        for line in pool.map(make, jobs):
            print(line)
