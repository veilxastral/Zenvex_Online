#!/usr/bin/env python3
"""V22: tarza uymayan dünya nesneleri oyunun kendi çizimlerinden yeniden kurulur (yeni çizim yok).

  barrel (düz kırmızı silindir) → paslı varil · lamp (silik direk) → eğik sokak lambası · stall (oyuncak tezgâh) → branda
  altında mallar · wall_z (gri çubuk) → wall_x'in tuğla ve moloz dokusundan derinlemesine duvar · beş çiçek ve iki mantar
  (6-10 piksellik lekeler) → zambak, lavanta ve mantar çizimlerinin küçükleri · sandık eşyaları → dünyadaki sandıklar ·
  d_home_6 fenerinin düz sarı dairesi → yumuşak ışık · fence_wood ve cactus'un kopuk pikselleri.

Bir kez çalıştırılır (depo kökünden): python3 tools/assetgen/v22_world.py [önizleme.png]
"""
import colorsys
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from atlas_patch import Atlas  # noqa: E402
from v22_icons import grow, outline, resize  # noqa: E402


def parts(im, least=1):
    """bağlı parçalar: [(alan, kutu, maske)] büyükten küçüğe"""
    a = np.asarray(im.getchannel("A")) > 60
    seen = np.zeros_like(a)
    out = []
    for y0, x0 in zip(*np.nonzero(a)):
        if seen[y0, x0]:
            continue
        todo, pts = [(y0, x0)], []
        seen[y0, x0] = True
        while todo:
            y, x = todo.pop()
            pts.append((y, x))
            for dy in (-1, 0, 1):
                for dx in (-1, 0, 1):
                    v, u = y + dy, x + dx
                    if 0 <= v < a.shape[0] and 0 <= u < a.shape[1] and a[v, u] and not seen[v, u]:
                        seen[v, u] = True
                        todo.append((v, u))
        if len(pts) >= least:
            p = np.array(pts)
            m = np.zeros_like(a)
            m[p[:, 0], p[:, 1]] = True
            out.append((len(pts), (p[:, 1].min(), p[:, 0].min(), p[:, 1].max() + 1, p[:, 0].max() + 1), m))
    return sorted(out, key=lambda t: -t[0])


def keep(im, share=0.03):
    """ana parçanın %3'ünden küçük kopuk parçalar silinir"""
    ps = parts(im)
    m = np.zeros(np.asarray(im).shape[:2], bool)
    for n, _b, k in ps:
        if n >= ps[0][0] * share:
            m |= k
    a = np.asarray(im).copy()
    a[..., 3] = np.where(m, a[..., 3], 0)
    return Image.fromarray(a, "RGBA")


def petals(im, hue, sat, val=1.0):
    """yalnız açık renkli taç yapraklar boyanır; sap ve yaprak yeşil kalır"""
    a = np.asarray(im).astype(np.float32) / 255
    o = a.copy()
    for y, x in zip(*np.nonzero(a[..., 3] > 0.05)):
        r, g, b = a[y, x, :3]
        h, s, v = colorsys.rgb_to_hsv(r, g, b)
        if not (0.17 < h < 0.45 and s > 0.18) and v > 0.42:
            o[y, x, :3] = colorsys.hsv_to_rgb(hue, min(1, sat * (1.25 - 0.45 * v)), min(1, v * val))
    return Image.fromarray((o * 255).astype("uint8"), "RGBA")


def wall_z(wall):
    """wall_x'in ortasından alınan dilim arkadan öne dizilir: yukarıdan görülen duvarın derinliği"""
    w, h = 62, wall.height
    x0 = [96, 210, 150, 260, 120, 190, 235]
    step = 27
    out = Image.new("RGBA", (w + 12, h + step * (len(x0) - 1)))
    for i, x in enumerate(x0):
        s = wall.crop((x, 0, x + w, h))
        a = np.asarray(s).astype(np.float32).copy()
        # yan kenarlar düz kesik görünmesin: tuğla gibi girintili, sağ yüz gölgede
        for y in range(h):
            l = 2 + (y // 13 * 7 + i * 5) % 6
            r = 2 + (y // 11 * 5 + i * 3) % 7
            a[y, :l, 3] = 0
            a[y, w - r:, 3] = 0
            a[y, w - r - 9:w - r, :3] *= 0.62
        if i < len(x0) - 1:
            a[..., :3] *= 0.94
        s = Image.fromarray(a.clip(0, 255).astype("uint8"), "RGBA")
        out.alpha_composite(s, (6, i * step))
    return out.crop(out.getbbox())


def lantern(im):
    """düz sarı daire → ortadan kenara sönen ışık; fenerin kendisi yerinde kalır"""
    a = np.asarray(im).astype(np.float32).copy()
    r, g, b, al = (a[..., i] for i in range(4))
    disk = (al > 100) & (r > 150) & (g > 120) & (b < 90) & (abs(r - g) < 70)
    ys, xs = np.nonzero(disk)
    cy, cx = np.median(ys), np.median(xs)
    rad = max(np.ptp(xs), np.ptp(ys)) / 2 + 1
    yy, xx = np.mgrid[0:a.shape[0], 0:a.shape[1]]
    d = np.hypot(yy - cy, xx - cx) / rad
    a[..., 3] = np.where(disk & (d > 0.42), 150 * np.clip(1 - d, 0, 1) ** 1.3, al)
    a[disk & (d > 0.42), :3] = (255, 206, 96)
    # dairenin yarı saydam kenar pikselleri de gider
    rim = (d > 0.7) & (d < 1.5) & (xx >= 12) & (b < g * 0.6) & (abs(r - g) < 28)
    a[rim & ~disk, 3] = 0
    return Image.fromarray(a.clip(0, 255).astype("uint8"), "RGBA")


def main():
    at = Atlas()
    sp = {}
    for g in ("world", "props", "regions", "items"):
        for key, im, ax, ay, k in at.group_items(g):
            sp[key] = (im, ax, ay, k)
    S = lambda n: sp["s/" + n]  # noqa: E731
    add, items = [], []

    def put(name, im, fx, fy, tall, at_group=add):
        """fx, fy: çapanın görseldeki oranı · tall: dünyadaki boy"""
        at_group.append(("s/" + name, im, im.width * fx, im.height * fy, tall / im.height))

    put("barrel", grow(S("d_desert_3")[0], 2), 0.5, 0.9, 80)
    put("lamp", grow(S("d_city_0")[0], 2), 0.30, 0.95, 236)
    put("stall", grow(S("tent_tarp")[0], 2), 0.5, 0.9, 186)
    wz = wall_z(S("wall_x")[0])
    kx = S("wall_x")[3]
    put("wall_z", wz, 0.5, 0.80, wz.height * kx)
    lily = S("d_bswamp_7")[0]
    lav = S("d_forest_5")[0]
    small = lambda im, h: resize(im, (max(1, round(im.width * h / im.height)), h), Image.LANCZOS)  # noqa: E731
    for name, im, tall in (("flower_daisy", lily, 27), ("flower_poppy", petals(lily, 0.01, 0.95, 1.0), 26), ("flower_corn", petals(lily, 0.61, 0.75, 1.0), 26),
                           ("flower_butter", petals(lily, 0.135, 0.9, 1.05), 25), ("flower_lavender", lav, 25)):
        put(name, small(im, 60), 0.5, 0.92, tall)
    # mantar halkasından tek tek mantarlar
    ring = S("d_forest_0")[0]
    one = [ring.crop(tuple(int(v) for v in b)) for _n, b, _m in parts(ring, 12)[:4]]
    one = [grow(i, 3) for i in one]

    def patch(sel):
        W = Image.new("RGBA", (90, 60))
        for i, x, y, s in sel:
            im = small(one[i % len(one)], s)
            W.alpha_composite(im, (x, y - im.height))
        return W.crop(W.getbbox())
    put("mushrooms0", patch([(0, 0, 50, 34), (1, 26, 58, 42)]), 0.5, 0.9, 19)
    put("mushrooms1", patch([(1, 30, 40, 28), (0, 0, 52, 36), (2, 48, 58, 30)]), 0.5, 0.9, 20)
    for n in ("fence_wood", "cactus"):
        im, ax, ay, k = S(n)
        add.append(("s/" + n, keep(im), ax, ay, k))
    im, ax, ay, k = S("d_home_6")
    add.append(("s/d_home_6", lantern(im), ax, ay, k))
    for item, src, n in (("chest_wood", "chest_wood", 2), ("chest_iron", "chest_iron", 2), ("chest_military", "chest_mil", 1)):
        im = grow(S(src)[0], n) if n > 1 else outline(S(src)[0], 1)
        items.append(("i/" + item, im, im.width / 2, im.height * 0.94, 41.0 / max(im.size)))
    if len(sys.argv) > 1:
        W = Image.new("RGBA", (1800, 640), (92, 110, 66, 255))
        d = ImageDraw.Draw(W)
        x = 10
        y = 10
        for key, im, ax, ay, k in add + items:
            o = sp.get(key)
            for q, kk in ((o[0], o[3]), (im, k)):
                z = 1.33 if im.height * k > 40 else 3
                t = q.resize((max(1, round(q.width * kk * z)), max(1, round(q.height * kk * z))), Image.LANCZOS)
                if x + t.width > 1780:
                    x, y = 10, y + 320
                W.alpha_composite(t, (x, y))
                x += t.width + 8
            d.text((x - 60, y + 290), key[2:], fill="white")
            x += 14
        W.convert("RGB").save(sys.argv[1])
        return
    at.patch("props", add=add)
    at.patch("items", add=items)
    at.save()


if __name__ == "__main__":
    main()
