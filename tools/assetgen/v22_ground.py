#!/usr/bin/env python3
"""V22: zemin dokularındaki tekrar azaltılır (yeni çizim yok; dokunun kendi parçaları yeniden dizilir).

Dokular 512 piksel ama içinde aynı 256'lık desen dört kez duruyordu; ekranda leke ve çatlaklar ızgara gibi sıralanıyordu.
Her doku kendi parçalarından, dikiş yeri en az belli olacak yoldan kesilerek (image quilting) 512'lik tek desene çevrilir;
dört kenarı birbirine uyar. Bir kez çalıştırılır: python3 tools/assetgen/v22_ground.py <çıktı klasörü> [ad ...]
"""
import os
import sys

import numpy as np
from PIL import Image

G = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../android/app/src/main/assets/v2/ground")
N = 512
# ad: (adım, bindirme, düzleştirme 0-1)
SET = {
    "g_bswamp_alt": (128, 48, 0.55), "g_bswamp_main": (128, 48, 0.2), "g_burnt_alt": (64, 28, 0.2), "g_burnt_main": (64, 28, 0.0),
    "g_burnt_path": (128, 48, 0.3), "g_city_main": (64, 28, 0.2), "g_city_path": (64, 28, 0.0), "g_desert_alt": (64, 26, 0.0),
    "g_desert_main": (128, 48, 0.0), "g_forest_alt": (128, 48, 0.2), "g_forest_main": (64, 28, 0.2), "g_forest_path": (64, 32, 0.85),
    "g_front_alt": (128, 48, 0.2), "g_front_main": (128, 48, 0.0), "g_harbor_alt": (128, 56, 0.2),
}

# fayans çizgisi olan doku: parçalar yalnız çizgilerin arasından alınır
CELLS = {"g_desert_alt": ((4, 121), (133, 250))}


def blur(a, s):
    """dört yandan sarmalı bulanıklık"""
    fy, fx = np.fft.fftfreq(a.shape[0])[:, None], np.fft.fftfreq(a.shape[1])[None]
    k = np.exp(-2 * (np.pi * s) ** 2 * (fx ** 2 + fy ** 2))
    return np.stack([np.fft.ifft2(np.fft.fft2(a[..., c]) * k).real for c in range(3)], -1)


def paint_off(a):
    """asfalttaki beyaz çizgi: her yer yol gibi duruyordu; yerine dokunun çizgisiz yerinden asfalt gelir"""
    m = a.mean(-1) > 120
    m = blur(np.repeat(m[..., None].astype(float), 3, 2), 2.5)[..., 0] > 0.10
    o = a.copy()
    for dx, dy in ((58, 40), (-62, 90), (40, 150), (96, 30), (-100, 60), (20, 100)):
        s, sm = np.roll(a, (dy, dx), (0, 1)), np.roll(m, (dy, dx), (0, 1))
        use = m & ~sm
        o[use] = s[use]
        m = m & ~use
    return o


def cut(e):
    """en ucuz dikey dikiş: satır başına sütun"""
    c = e.copy()
    for y in range(1, len(c)):
        p = np.pad(c[y - 1], 1, constant_values=1e18)
        c[y] += np.minimum(np.minimum(p[:-2], p[1:-1]), p[2:])
    x = int(c[-1].argmin())
    path = [x]
    for y in range(len(c) - 2, -1, -1):
        lo = max(0, x - 1)
        x = lo + int(c[y, lo:x + 2].argmin())
        path.append(x)
    return path[::-1]


def quilt(src, step, ov, seed, cells=()):
    rng = np.random.default_rng(seed)
    P, B, n = src.shape[0], step + ov, N // step
    out, known, off = np.zeros((N, N, 3)), np.zeros((N, N), bool), {}
    wrap = np.pad(src, ((0, B), (0, B), (0, 0)), "wrap")
    for r in range(n):
        for q in range(n):
            iy, ix = np.arange(r * step, r * step + B) % N, np.arange(q * step, q * step + B) % N
            old, kn = out[np.ix_(iy, ix)], known[np.ix_(iy, ix)]
            cand = []
            for _ in range(9000 if cells else 700):
                y, x = (int(v) * 2 for v in rng.integers(0, P // 2, 2))
                near = bool(cells) and not (any(c0 <= y and y + B <= c1 for c0, c1 in cells) and any(c0 <= x and x + B <= c1 for c0, c1 in cells))
                for (dr, dq) in ((0, 1), (1, 0), (1, 1), (1, -1), (0, 2), (2, 0), (0, -1), (-1, 0), (-1, -1), (-1, 1)):
                    o = off.get(((r - dr) % n, (q - dq) % n))
                    if o is None:
                        continue
                    ny, nx = (o[0] + dr * step) % P, (o[1] + dq * step) % P   # komşunun doğal devamı: eski desen geri gelir
                    d = max(min(abs(ny - y), P - abs(ny - y)), min(abs(nx - x), P - abs(nx - x)))
                    same = max(min(abs(o[0] - y), P - abs(o[0] - y)), min(abs(o[1] - x), P - abs(o[1] - x)))
                    if d < (8 if cells else 20) or same < (8 if cells else 28):
                        near = True
                        break
                if near:
                    continue
                b = wrap[y:y + B, x:x + B]
                cand.append((float(((b - old) ** 2).sum(-1)[kn].mean()) if kn.any() else rng.random(), y, x))
            cand.sort()
            _, y, x = cand[int(rng.integers(0, min(4, len(cand))))]
            off[(r, q)] = (y, x)
            b = wrap[y:y + B, x:x + B]
            e = ((b - old) ** 2).sum(-1)
            use = np.ones((B, B), bool)
            if kn[ov:step, :ov].all():
                for i, c in enumerate(cut(e[:, :ov])):
                    use[i, :c] = False
            if kn[:ov, ov:step].all():
                for i, c in enumerate(cut(e[:ov].T)):
                    use[:c, i] = False
            if kn[ov:step, step:].all():
                for i, c in enumerate(cut(e[:, step:])):
                    use[i, step + c:] = False
            if kn[step:, ov:step].all():
                for i, c in enumerate(cut(e[step:].T)):
                    use[step + c:, i] = False
            use |= ~kn
            out[np.ix_(iy, ix)] = np.where(use[..., None], b, old)
            known[np.ix_(iy, ix)] = True
    return out


def make(name):
    a = np.asarray(Image.open(os.path.join(G, name + ".webp")).convert("RGB"), float)
    step, ov, flat = SET[name]
    s = a[:256, :256] if np.abs(a[:256, :256] - a[256:, 256:]).mean() < 6 else a
    if name == "g_city_main":
        s = paint_off(s)
    if name == "g_bswamp_alt":   # dokunun içinde kalmış ince ızgara çizgisi
        s = s.copy()
        for i in (126, 254):
            s[i], s[i + 1] = s[i - 1], s[(i + 2) % 256]
            s[:, i], s[:, i + 1] = s[:, i - 1], s[:, (i + 2) % 256]
    if flat:
        low = blur(s, 26)
        s = s * (1 - flat + flat * low.mean((0, 1)) / np.maximum(low, 1))
    return np.clip(quilt(s, step, ov, sum(map(ord, name)), CELLS.get(name, ())), 0, 255).astype("uint8")


if __name__ == "__main__":
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    for k in sys.argv[2:] or SET:
        Image.fromarray(make(k)).save(os.path.join(out, k + ".webp"), lossless=False, quality=92, method=6)
        print(k)
