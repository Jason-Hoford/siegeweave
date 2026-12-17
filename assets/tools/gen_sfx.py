#!/usr/bin/env python3
"""Makes the sound effects in assets/sfx/ out of sine waves and noise. No samples, so nothing to license."""
import math
import os
import random
import struct
import wave

OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'sfx')
RATE = 22050


def tone(seconds, freq, shape='sine', decay=6.0, noise=0.0, attack=0.004, cut=1.0):
    """freq is a number or a function of 0..1 through the sound. cut below 1 muffles the noise."""
    r, phase, low, out = random.Random(1), 0.0, 0.0, []
    n = int(seconds * RATE)
    for i in range(n):
        t = i / n
        phase += (freq(t) if callable(freq) else freq) / RATE
        w = math.sin(phase * 2 * math.pi)
        if shape == 'square':
            w = 0.6 if w > 0 else -0.6
        low += (r.uniform(-1, 1) - low) * cut
        env = min(1, i / RATE / attack) * math.exp(-decay * t) * min(1, (1 - t) * 12)
        out.append((w * (1 - noise) + low * noise) * env)
    return out


def join(*parts):
    """Parts as (start seconds, samples, gain), mixed."""
    n = max(int(s * RATE) + len(p) for s, p, _ in parts)
    out = [0.0] * n
    for s, p, g in parts:
        at = int(s * RATE)
        for i, v in enumerate(p):
            out[at + i] += v * g
    return out


SOUNDS = {
    'shot': tone(0.09, lambda t: 900 - 600 * t, 'square', 7, 0.35),
    'heavy': tone(0.3, lambda t: 260 - 190 * t, decay=6, noise=0.45, cut=0.35),
    'boom': tone(0.55, lambda t: 120 - 80 * t, decay=5, noise=0.7, cut=0.2),
    'build': join((0, tone(0.08, 330, 'square', 5), 0.6), (0.07, tone(0.12, 495, 'square', 5), 0.6)),
    'grab': tone(0.14, lambda t: 420 + 380 * t, decay=3),
    'paid': join((0, tone(0.12, 880, decay=4), 0.7), (0.08, tone(0.25, 1320, decay=5), 0.7)),
    'launch': tone(0.7, lambda t: 140 + 420 * t * t, decay=2, noise=0.35, cut=0.3, attack=0.05),
    'alarm': join(*[(k * 0.24, tone(0.18, 520 if k % 2 else 660, 'square', 2), 0.5) for k in range(4)]),
    'core': tone(0.22, lambda t: 190 - 100 * t, decay=5, noise=0.5, cut=0.4),
    'won': join(*[(k * 0.15, tone(0.5, f, decay=4), 0.5) for k, f in enumerate((523, 659, 784, 1047))]),
    'lost': join(*[(k * 0.2, tone(0.6, f, decay=4), 0.5) for k, f in enumerate((392, 330, 262, 196))]),
}

os.makedirs(OUT, exist_ok=True)
for name, samples in SOUNDS.items():
    peak = max(abs(v) for v in samples) or 1
    with wave.open(os.path.join(OUT, f'{name}.wav'), 'wb') as f:
        f.setnchannels(1)
        f.setsampwidth(2)
        f.setframerate(RATE)
        f.writeframes(b''.join(struct.pack('<h', int(v / peak * 26000)) for v in samples))
print(len(SOUNDS), 'sounds')
