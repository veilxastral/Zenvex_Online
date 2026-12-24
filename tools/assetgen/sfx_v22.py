#!/usr/bin/env python3
"""V22 sesleri: silah, isabet ve eşya kullanma sesleri kodla sentezlenir (tools/assetgen/sfx.py araçlarıyla).

Eskiden bütün yakın silahlar aynı "swing", bütün isabetler aynı "hit" sesini, Uzi AK-47'nin sesini, bütün iksir ve
yiyecekler "pickup" sesini kullanıyordu. Kullanım: python3 tools/assetgen/sfx_v22.py
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from sfx import SR, bandpass, env, lowpass, noise, norm, save, sweep_sine, t  # noqa: E402


def mix(d, *parts):
    """parts: (başlangıç sn, dalga, seviye)"""
    out = np.zeros(int(SR * d))
    for at, x, g in parts:
        i = int(SR * at)
        n = min(len(x), len(out) - i)
        if n > 0:
            out[i:i + n] += x[:n] * g
    return out


def swell(d, peak=0.45, sharp=2.2):
    """yükselip alçalan zarf (savuruş)"""
    k = np.linspace(0, 1, int(SR * d))
    return np.where(k < peak, (k / peak) ** sharp, ((1 - k) / (1 - peak)) ** (sharp * 0.8))


def ring(freqs, d, curve=5.0):
    """metal çınlaması: uyumsuz kısmi sesler"""
    tt = t(d)
    return sum(np.sin(2 * np.pi * f * tt + i) * np.exp(-tt * curve * (1 + i * 0.35)) / (1 + i * 0.6) for i, f in enumerate(freqs))


def swing_blade():
    d = 0.2
    air = bandpass(noise(d), 900, np.linspace(2600, 5200, int(SR * d))) * swell(d, 0.4, 2.6)
    return mix(d, (0, norm(air), 1.0), (0.05, ring([5200, 6900, 8100], 0.12, 26), 0.10))


def swing_heavy():
    d = 0.32
    n = int(SR * d)
    low = bandpass(noise(d), 160, np.linspace(500, 1500, n)) * swell(d, 0.55, 2.0)
    hum = sweep_sine(85, 135, d) * swell(d, 0.55, 2.0)
    return mix(d, (0, norm(low), 1.0), (0, hum, 0.45))


def hit_blade():
    d = 0.2
    cut = bandpass(noise(0.05), 2200, 7500) * env(int(SR * 0.05), 0.001, curve=2.5)
    wet = bandpass(noise(0.16), 220, 1100) * env(int(SR * 0.16), 0.003, curve=3.0)
    return mix(d, (0, norm(cut), 0.9), (0.012, norm(wet), 0.8), (0.0, sweep_sine(210, 80, 0.12) * env(int(SR * 0.12), 0.002), 0.5))


def hit_heavy():
    d = 0.3
    n = int(SR * 0.22)
    body = sweep_sine(170, 46, 0.22) * env(n, 0.001, curve=2.6)
    crack = bandpass(noise(0.06), 700, 3600) * env(int(SR * 0.06), 0.001, curve=2.0)
    return mix(d, (0, body, 1.0), (0, norm(crack), 0.55), (0.02, lowpass(noise(0.2), 420) * env(int(SR * 0.2), 0.002, curve=3.0), 2.2))


def mine():
    d = 0.3
    tick = bandpass(noise(0.025), 2600, 8000) * env(int(SR * 0.025), 0.0005, curve=2.0)
    grit = [(0.05 + 0.035 * i, bandpass(noise(0.03), 900, 3400) * env(int(SR * 0.03), 0.001, curve=2.4), 0.22 - 0.04 * i) for i in range(4)]
    return mix(d, (0, norm(tick), 0.8), (0, ring([1870, 2950, 4410, 6120], 0.28, 17), 0.42), (0, sweep_sine(300, 120, 0.09) * env(int(SR * 0.09)), 0.55), *grit)


def shot_uzi():
    d = 0.17
    crack = bandpass(noise(0.05), 900, 6800) * env(int(SR * 0.05), 0.0006, curve=2.6)
    body = sweep_sine(330, 95, 0.09) * env(int(SR * 0.09), 0.0008, curve=2.4)
    bolt = ring([3300, 5100], 0.05, 60)
    tail = lowpass(noise(d), 1500) * env(int(SR * d), 0.002, curve=5.0)
    return np.tanh(mix(d, (0, norm(crack), 1.1), (0, body, 0.9), (0.055, bolt, 0.16), (0, tail, 1.2)) * 1.6)


def drink():
    d = 0.62
    parts = []
    for i, (at, f) in enumerate(((0.05, 330), (0.24, 300), (0.42, 270))):
        g = sweep_sine(f, f * 1.75, 0.075) * env(int(SR * 0.075), 0.012, curve=1.6)
        parts += [(at, g, 0.8 - i * 0.12), (at + 0.03, bandpass(noise(0.07), 500, 1800) * env(int(SR * 0.07), 0.01, curve=2.0), 0.5)]
    pop = sweep_sine(520, 900, 0.03) * env(int(SR * 0.03), 0.002, curve=2.0)
    return mix(d, (0, pop, 0.7), *parts)


def eat():
    d = 0.55
    parts = []
    r = np.random.default_rng(4)
    for at in (0.0, 0.18, 0.35):
        for _ in range(9):
            p = at + r.uniform(0, 0.09)
            q = 0.012 + r.uniform(0, 0.012)
            parts.append((p, norm(bandpass(noise(q), 700 + r.uniform(0, 900), 3200 + r.uniform(0, 2500)) * env(int(SR * q), 0.001, curve=2.0)), r.uniform(0.25, 0.7)))
        parts.append((at, lowpass(noise(0.08), 380) * env(int(SR * 0.08), 0.004, curve=2.0), 1.6))
    return mix(d, *parts)


def bandage():
    d = 0.5
    tear = bandpass(noise(0.2), 1200, np.linspace(3000, 6500, int(SR * 0.2))) * (0.55 + 0.45 * np.sign(np.sin(2 * np.pi * 92 * t(0.2)))) * swell(0.2, 0.7, 1.4)
    rub = bandpass(noise(0.22), 500, 2400) * swell(0.22, 0.4, 1.8)
    return mix(d, (0, norm(tear), 0.8), (0.24, norm(rub), 0.5))


def fizz():
    d = 0.6
    click = ring([2600, 4300], 0.04, 70)
    gas = bandpass(noise(0.5), 3200, 9500) * env(int(SR * 0.5), 0.004, curve=2.2)
    return mix(d, (0, click, 0.8), (0.03, norm(gas), 0.6), (0.24, drink()[:int(SR * 0.3)] * np.minimum(1, np.linspace(9, 0, int(SR * 0.3))), 0.5))


def cure():
    d = 0.75
    parts = [(0.07 * i, np.sin(2 * np.pi * f * t(0.4)) * env(int(SR * 0.4), 0.006, curve=3.2), 0.42) for i, f in enumerate((659, 831, 988, 1319))]
    bub = [(0.05 + 0.06 * i, sweep_sine(260 + 60 * i, 560 + 90 * i, 0.04) * env(int(SR * 0.04), 0.004, curve=1.6), 0.35) for i in range(6)]
    return mix(d, *parts, *bub)


def pour():
    d = 0.8
    n = int(SR * d)
    k = np.linspace(0, 1, n)
    flow = bandpass(noise(d), 350, 1500 + 900 * k) * (0.7 + 0.3 * np.sin(2 * np.pi * (9 + 5 * k) * t(d))) * np.minimum(1, k * 14) * np.minimum(1, (1 - k) * 8)
    glug = [(0.08 + 0.13 * i, sweep_sine(170 + 22 * i, 290 + 30 * i, 0.07) * env(int(SR * 0.07), 0.01, curve=1.5), 0.6) for i in range(5)]
    return mix(d, (0, norm(flow), 0.6), *glug)


def equip():
    d = 0.24
    cloth = bandpass(noise(0.14), 900, 4200) * swell(0.14, 0.3, 1.6)
    return mix(d, (0, norm(cloth), 0.55), (0.09, ring([2100, 3400, 4900], 0.12, 34), 0.45), (0.09, sweep_sine(260, 140, 0.05) * env(int(SR * 0.05)), 0.5))


def chainsaw():
    d = 0.34
    tt = t(d)
    f = 74 + 30 * np.sin(np.pi * tt / d)
    ph = 2 * np.pi * np.cumsum(f) / SR
    saw = 2 * ((ph / (2 * np.pi)) % 1.0) - 1
    teeth = bandpass(noise(d), 1500, 6000) * (0.5 + 0.5 * np.sign(np.sin(ph * 4)))
    return np.tanh(mix(d, (0, lowpass(saw, 2600), 0.9), (0, norm(teeth), 0.45)) * 1.5) * np.minimum(1, tt * 60) * np.minimum(1, (d - tt) * 14)


def spirit():
    d = 0.6
    tt = t(d)
    vib = 1 + 0.02 * np.sin(2 * np.pi * 7 * tt)
    ph = 2 * np.pi * np.cumsum(np.geomspace(620, 300, len(tt)) * vib) / SR
    voice = (np.sin(ph) + 0.5 * np.sin(ph * 1.5 + 1) + 0.3 * np.sin(ph * 2.02)) * env(len(tt), 0.03, curve=2.4)
    breath = bandpass(noise(d), 800, 3000) * env(len(tt), 0.05, curve=2.6)
    return mix(d, (0, voice, 0.5), (0, norm(breath), 0.35), (0, sweep_sine(150, 50, 0.18) * env(int(SR * 0.18)), 0.7))


if __name__ == "__main__":
    for f in (swing_blade, swing_heavy, hit_blade, hit_heavy, mine, shot_uzi, drink, eat, bandage, fizz, cure, pour, equip, chainsaw, spirit):
        save(f.__name__, f())
