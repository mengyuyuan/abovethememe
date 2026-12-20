"""Bake short, mono Dragon Spine foley sounds from filtered noise."""
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.signal import butter, sosfilt

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/abovethememe/sounds"
RATE = 44100


def bake(name, variant, duration):
    rng = np.random.default_rng(3216 + variant)
    t = np.arange(round(duration * RATE)) / RATE
    mix = np.zeros_like(t)

    def noise(low, high):
        data = sosfilt(butter(3, (low, high), btype="bandpass", fs=RATE, output="sos"),
                       rng.normal(size=len(t)))
        return data / np.std(data)

    def burst(amp, low, high, start, rise, fall):
        age = np.maximum(t - start, 0)
        mix[:] += amp * noise(low, high) * (1 - np.exp(-age / rise)) * np.exp(-age / fall)

    # Dry knuckle contact followed by a lower, delayed pressure release.
    burst(1.38, 51, 152, 0, .003, .057)
    burst(.67, 280, 1400, 0, .001, .029)
    burst(.29, 2400, 9400, 0, .0007, .015)
    for delay in (.009, .024, .052):
        burst(.43, 595, 2690, delay, .00035, .009)
    burst(.55, 159, 1140, .064, .069, .093)
    burst(1.19, 38, 101, .151, .011, .098)
    burst(.38, 620, 3200, .153, .003, .062)
    if variant:
        for delay in (.081, .098, .122, .142):
            burst(.44, 1200, 7400, delay, .0006, .016)
        # Uneven throat flutter underneath the jaw snap or the returning draft.
        end = .67 if variant == 1 else 1.03
        envelope = np.interp(t, [0, .092, .195, .32, end], [0, 0, .94, .73, 0])
        breath = .71 + .26 * np.tanh(noise(13, 34)) + .17 * np.tanh(noise(43, 95))
        mix += envelope * breath * (.54 * noise(64, 180) + .21 * noise(320, 680))
    if variant == 2:
        mix += np.interp(t, [0, .36, .71, .76, 1.02], [0, 0, .26, .09, 0]) * noise(380, 2700)
        burst(.59, 42, 124, .727, .008, .09)
        burst(.29, 900, 4430, .738, .002, .043)
    mix = np.tanh(mix * .65) * .82 * np.clip((duration - t) / .045, 0, 1)
    sf.write(ROOT / (name + ".ogg"), mix, RATE, format="OGG", subtype="VORBIS")


def carriage():
    """Tension travelling down a trace, a breath of air, a separate bronze landing."""
    rng = np.random.default_rng(87134)
    t = np.arange(round(1.64 * RATE)) / RATE

    def band(lo, hi):
        b = sosfilt(butter(3, (lo, hi), fs=RATE, btype="bandpass", output="sos"), rng.normal(size=t.size))
        return b / np.std(b)

    def swell(*values):
        return np.interp(t, values[::2], values[1::2], left=0, right=0)

    def save(name, data, length):
        data = np.tanh(.66 * data) * .86 * np.clip((length-t)/.038, 0, 1)
        sf.write(ROOT / (name+".ogg"), data[:round(RATE*length)], RATE, format="OGG", subtype="VORBIS")

    def clatter(start, count):
        x = np.zeros_like(t)
        for j in range(count):
            q = start + .037 * j + rng.uniform(.0, .013)
            decay = np.maximum(0, t-q)
            x += (band(1860, 6000)*.21 + band(492, 930)*.36) * (t>q) * np.exp(-decay/.017)
        return x

    breath = .71 + .28 * np.tanh(band(12, 31)) + .12 * np.tanh(band(43, 85))
    wind = swell(0, 0, .26, .43, .42, .18, .86, .13, 1.56, 0) * band(390, 1860)
    growl = swell(.16, 0, .34, 1, .46, .79, .62, .86, 1.42, 0) * breath
    impact = swell(.28, 0, .314, 1.31, .45, .29, 1.1, 0) * band(38, 99)
    save("dragon_haul", wind + impact + clatter(.064, 11)
         + growl * (.87*band(63, 156) + .34*band(252, 490)), 1.64)
    slam = swell(0, 0, .008, 1.4, .09, .59, .33, .11, .54, 0) * band(35, 114)
    grit = swell(0, 0, .003, .84, .042, .21, .18, 0) * band(225, 1350)
    save("dragon_land", slam + grit + clatter(.016, 5), .57)


if __name__ == "__main__":
    carriage()
    bake("inch", 0, .57)
    bake("inch_fang", 1, .74)
    bake("inch_recall", 2, 1.07)
