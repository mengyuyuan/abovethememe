"""Bake the three short, mono Dragon Spine foley sounds from filtered noise."""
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


if __name__ == "__main__":
    bake("inch", 0, .57)
    bake("inch_fang", 1, .74)
    bake("inch_recall", 2, 1.07)
