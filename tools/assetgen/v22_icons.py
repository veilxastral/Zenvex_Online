#!/usr/bin/env python3
"""V22: eşya simgeleri tek kaliteye getirilir (yeni çizim yok; eldeki simgeler işlenir).

Sorun: 113 simgenin yarısı 20-40 piksel, öbür yarısı 128-192 piksel. Küçükler çantada 3-5 kat büyüdüğü için bulanık
görünüyordu; ateşli silahların simgeleri yatay ve dış çizgisizdi, kutunun üçte birini dolduruyordu.

  1. Küçük simgeler kenar bilen büyütmeyle 3-4 kat (72 piksellikler 2 kat) büyütülür, dış çizgi yeniden keskinleşir.
  2. Ateşli silahlar çapraz çevrilir, bütün silahlara öbür simgelerdeki koyu dış çizgi ve ışık verilir.
  3. Tek tek düzeltmeler: Barut Kesesi'nin bozuk yazısı, Titan Parçası'nın sarı kenarı, Akrep Zehri'nin görünmeyen
     sıvısı, Askerî Devre Kartı'nın kare kesimi, Lanetli Taş Tokmak'ın ruh alevi.

Bir kez çalıştırılır (depo kökünden): python3 tools/assetgen/v22_icons.py [önizleme.png]
Aynı simgeyi iki kez işlememek için 100 pikselden büyük ve silah olmayan simgelere dokunmaz.
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from atlas_patch import Atlas  # noqa: E402

GUNS = {"w_glock": 28, "w_uzi": 24, "w_ak47": 38, "w_sniper": 40, "w_rpg": 40}
MELEE = ["w_knife", "w_katana", "w_bat", "w_handaxe", "w_hatchet", "w_effigy"]
LINE = (18, 15, 22)


def resize(im, size, f=Image.BICUBIC):
    """saydamlıkla çarpılmış boyutlandırma: kenara koyu/açık leke bulaşmaz"""
    a = np.asarray(im.convert("RGBA"), np.float32) / 255
    a = np.dstack([a[..., :3] * a[..., 3:], a[..., 3]])
    o = np.stack([np.asarray(Image.fromarray(a[..., c], "F").resize(size, f)) for c in range(4)], -1)
    al = np.clip(o[..., 3:], 0, 1)
    rgb = np.clip(o[..., :3] / np.maximum(al, 1e-4), 0, 1)
    return Image.fromarray((np.dstack([rgb, al]) * 255 + 0.5).astype("uint8"), "RGBA")


def scale2x(im, t=60):
    """kenar bilen ikiye katlama (EPX, renk eşiğiyle): çapraz basamaklar yumuşar, düz yüzey değişmez"""
    e = np.asarray(im).astype(int)
    h, w, _ = e.shape
    p = np.pad(e, ((1, 1), (1, 1), (0, 0)), "edge")
    b, d, f, g = p[:-2, 1:-1], p[1:-1, :-2], p[1:-1, 2:], p[2:, 1:-1]

    def eq(x, y):
        return np.abs(x - y).sum(-1) <= t
    c = ~eq(b, g) & ~eq(d, f)

    def mix(cond, x, y):
        return np.where((cond & c)[..., None], (x + y) // 2, e)
    out = np.zeros((h * 2, w * 2, 4), int)
    out[0::2, 0::2], out[0::2, 1::2] = mix(eq(d, b), d, b), mix(eq(b, f), b, f)
    out[1::2, 0::2], out[1::2, 1::2] = mix(eq(d, g), d, g), mix(eq(g, f), g, f)
    return Image.fromarray(out.clip(0, 255).astype("uint8"), "RGBA")


def sharpen(im, r=1.6, amount=90):
    rgb = im.convert("RGB").filter(ImageFilter.UnsharpMask(r, amount, 2))
    return Image.merge("RGBA", [*rgb.split(), im.getchannel("A")])


def grow(im, k):
    """küçük piksel simge → k kat, dış çizgisi keskin"""
    o = resize(scale2x(im), (im.width * k, im.height * k))
    al = np.clip((np.asarray(o.getchannel("A"), np.float32) / 255 - 0.32) / 0.36, 0, 1)
    o.putalpha(Image.fromarray((al * al * (3 - 2 * al) * 255).astype("uint8")))
    return sharpen(o)


def outline(im, px=2, color=LINE):
    pad = Image.new("RGBA", (im.width + 2 * px + 2, im.height + 2 * px + 2))
    pad.alpha_composite(im, (px + 1, px + 1))
    a = pad.getchannel("A")
    m = a.filter(ImageFilter.MaxFilter(2 * px + 1)).filter(ImageFilter.GaussianBlur(0.6))
    out = Image.new("RGBA", pad.size, (*color, 0))
    out.putalpha(m)
    out.alpha_composite(pad)
    return out.crop(out.getbbox())


def fit(im, box):
    s = box / max(im.size)
    return resize(im, (max(1, round(im.width * s)), max(1, round(im.height * s))), Image.LANCZOS if s < 1 else Image.BICUBIC)


def tone(im, gain=1.0, sat=1.0, gamma=1.0):
    a = np.asarray(im, np.float32) / 255
    rgb = np.clip(a[..., :3], 0, 1) ** gamma * gain
    g = rgb.mean(-1, keepdims=True)
    rgb = np.clip(g + (rgb - g) * sat, 0, 1)
    return Image.fromarray((np.dstack([rgb, a[..., 3]]) * 255).astype("uint8"), "RGBA")


def weapon(im, deg=0):
    """3B modelden çıkan silah simgesi: çapraz, daha aydınlık, koyu dış çizgili"""
    if deg:
        big = resize(im, (im.width * 2, im.height * 2))
        im = big.rotate(deg, Image.BICUBIC, expand=True)
        im = im.crop(im.getbbox())
    im = fit(im, 176)
    im = sharpen(tone(im, 1.08, 1.12, 0.78), 1.2, 70)
    return outline(im, 3)


def fix_pouch(im):
    """bozuk "GUH" yazısı: harf pikselleri yanlarındaki kumaş renginin yumuşak geçişiyle doldurulur"""
    a = np.asarray(im).astype(np.float32).copy()
    h, w, _ = a.shape
    y0, y1, x0, x1 = 20, 30, 6, 23
    # iki yandaki sağlam kumaş sütunlarından satır satır geçiş
    for y in range(y0, y1):
        l, r = a[y, x0 - 2:x0, :3].mean(0), a[y, x1:x1 + 2, :3].mean(0)
        mid = a[y0 - 2, x0 + 4:x1 - 4, :3].mean(0) * (1 - 0.012 * (y - y0))
        for x in range(x0, x1):
            t = (x - x0) / (x1 - x0 - 1)
            side = l * (1 - t) + r * t
            k = math.sin(t * math.pi) ** 0.6
            a[y, x, :3] = side * (1 - k) + mid * k + ((x * 7 + y * 5) % 4 - 1.5) * 2.5
    return Image.fromarray(a.clip(0, 255).astype("uint8"), "RGBA")


def fix_titan(im):
    """sarı yeşil perde kenarı ve çevresindeki tek pikseller atılır, koyu dış çizgi çekilir"""
    a = np.asarray(im).copy()
    r, g, b, al = (a[..., i].astype(int) for i in range(4))
    for _ in range(3):
        solid = al > 128
        p = np.pad(solid, 1)
        edge = solid & ~(p[:-2, 1:-1] & p[2:, 1:-1] & p[1:-1, :-2] & p[1:-1, 2:])
        yellow = (g > 60) & (g > b + 30) & (g > r * 0.45)
        al = np.where(edge & yellow, 0, al)
    # yalnız ortadaki ana parça kalır (kopuk halka ve tek pikseller gider)
    solid = al > 128
    keep = np.zeros_like(solid)
    todo = [(solid.shape[0] // 2, solid.shape[1] // 2)]
    while todo:
        y, x = todo.pop()
        if 0 <= y < solid.shape[0] and 0 <= x < solid.shape[1] and solid[y, x] and not keep[y, x]:
            keep[y, x] = True
            todo += [(y + 1, x), (y - 1, x), (y, x + 1), (y, x - 1)]
    p = np.pad(keep, 1)
    edge = keep & ~(p[:-2, 1:-1] & p[2:, 1:-1] & p[1:-1, :-2] & p[1:-1, 2:])
    a[edge] = (26, 14, 16, 255)
    a[..., 3] = np.where(keep, 255, 0)
    out = Image.fromarray(a, "RGBA")
    return out.crop(out.getbbox())


def fix_venom(im):
    """şişedeki zehir okunmuyordu: boş cam asit yeşili-kehribar sıvıyla dolar, akrep silueti koyu kalır"""
    a = np.asarray(im).astype(np.float32).copy()
    h, w, _ = a.shape
    lum = a[..., :3].mean(-1)
    y0 = int(h * 0.45)
    for y in range(y0, h - 3):
        t = (y - y0) / (h - y0)
        liquid = np.array([196 - 70 * t, 220 - 86 * t, 44 + 6 * t])
        for x in range(2, w - 2):
            glass = a[y, x, 3] > 128 and lum[y, x] > 120
            scorpion = a[y, x, 3] > 200 and lum[y, x] < 26 and 3 < x < w - 4
            if not glass and not scorpion:
                a[y, x] = (*(liquid if y > y0 else (232, 246, 130)), 255)
    return Image.fromarray(a.clip(0, 255).astype("uint8"), "RGBA")


def fix_board(im):
    """kare kesilmiş devre kartı → öbür malzemeler gibi eğik duran kart: köşesi kırık, kalınlığı ve dış çizgisi var"""
    b = tone(grow(im.filter(ImageFilter.GaussianBlur(0.45)), 4), 1.45, 1.3, 0.85)
    s = b.width
    m = Image.new("L", b.size, 0)
    d = ImageDraw.Draw(m)
    c = s // 9
    d.polygon([(4, 4), (s - c * 2, 4), (s - 4, c * 2), (s - 4, s - 4), (c, s - 4), (4, s - c)], fill=255)
    b.putalpha(ImageChops.multiply(b.getchannel("A"), m))
    # eşölçülü eğme: yarım çevir, dikey bas
    r = b.rotate(-45, Image.BICUBIC, expand=True)
    top = resize(r, (r.width, int(r.height * 0.62)))
    top = top.crop(top.getbbox())
    th = 9
    out = Image.new("RGBA", (top.width, top.height + th))
    side = Image.new("RGBA", top.size, (34, 78, 48, 255))
    side.putalpha(top.getchannel("A"))
    for i in range(th, 0, -1):
        out.alpha_composite(side, (0, i))
    out.alpha_composite(top)
    return outline(fit(sharpen(out), 120), 3)


def fix_effigy(im):
    """Lanetli Taş Tokmak: taş başın çevresinde ruh alevi (vuruşta saçtığı alevle aynı renk) ve oyuklarda ışık"""
    base = weapon(im)
    pad = 16
    w, h = base.width + 2 * pad, base.height + 2 * pad
    lay = Image.new("RGBA", (w, h))
    lay.alpha_composite(base, (pad, pad))
    a = lay.getchannel("A")
    ys, xs = np.mgrid[0:h, 0:w]
    # baş sağ üstte: ağırlık oraya
    head = np.clip(1.25 - np.hypot(xs - w * 0.64, ys - h * 0.26) / (w * 0.42), 0, 1)
    glow = np.asarray(a.filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(7)), np.float32) / 255
    g = Image.new("RGBA", (w, h))
    ga = (glow * head * 235).clip(0, 255).astype("uint8")
    g = Image.merge("RGBA", [Image.new("L", (w, h), v) for v in (96, 232, 196)] + [Image.fromarray(ga)])
    # yukarı uzanan alev dilleri
    d = ImageDraw.Draw(g)
    for (x, y, r, l) in ((0.50, 0.14, 7, 30), (0.66, 0.08, 9, 36), (0.82, 0.18, 7, 28), (0.40, 0.26, 5, 20)):
        cx, cy = w * x, h * y + 10
        for i in range(l):
            t = i / l
            rr = r * (1 - t) ** 0.8
            px = cx + math.sin(t * 5 + x * 9) * 3
            d.ellipse([px - rr, cy - i - rr, px + rr, cy - i + rr], fill=(150 + int(80 * t), 255, 224, int(200 * (1 - t * 0.6))))
    g = g.filter(ImageFilter.GaussianBlur(1.1))
    g.alpha_composite(lay)
    n = np.asarray(g).astype(np.float32).copy()
    lum = n[..., :3].mean(-1)
    crack = (np.asarray(a) > 200) & (head > 0.45) & (lum < 74) & (lum > 24)
    for i, c in enumerate((70, 220, 180)):
        n[..., i] = np.where(crack, n[..., i] * 0.45 + c * 0.55, n[..., i])
    g = Image.fromarray(n.clip(0, 255).astype("uint8"), "RGBA")
    return g.crop(g.getbbox())


def main():
    at = Atlas()
    add, before = [], {}
    for key, im, ax, ay, k in at.group_items("items"):
        if not key.startswith("i/"):
            continue
        i = key[2:]
        before[i] = im
        side = max(im.size)
        units = side * k                      # dünyadaki boy (çekirdek birimi): değişmez
        fx, fy = ax / im.width, ay / im.height
        if i in GUNS:
            new = weapon(im, GUNS[i])
        elif i == "w_effigy":
            new = fix_effigy(im)
        elif i in MELEE:
            new = weapon(im)
        elif i == "circuit_board":
            new = fix_board(im)
        elif side <= 80:
            fixed = {"powder_pouch": fix_pouch, "titan_shard": fix_titan, "scorpion_venom": fix_venom}.get(i, lambda q: q)(im)
            n = 2 if side > 48 else 3 if side > 32 else 4
            new = grow(fixed, n)
        else:
            continue
        add.append((key, new, new.width * fx, new.height * fy, units / max(new.size)))
    print(len(add), "simge işlendi")
    if len(sys.argv) > 1:
        cell, cols = 150, 14
        names = [t[0][2:] for t in add]
        rows = (len(names) + cols // 2 - 1) // (cols // 2)
        sheet = Image.new("RGBA", (cols * cell, rows * (cell + 12)), (52, 50, 60, 255))
        d = ImageDraw.Draw(sheet)
        for n, (key, new, *_r) in enumerate(add):
            x, y = n % (cols // 2) * 2 * cell, n // (cols // 2) * (cell + 12)
            for j, im in enumerate((before[key[2:]], new)):
                s = 132 / max(im.size)
                q = im.resize((max(1, int(im.width * s)), max(1, int(im.height * s))), Image.BICUBIC)
                sheet.alpha_composite(q, (x + j * cell + (cell - q.width) // 2, y + (cell - q.height) // 2))
            d.text((x + 4, y + cell - 2), key[2:], fill=(230, 230, 230))
        sheet.convert("RGB").save(sys.argv[1])
        return
    at.patch("items", add=add)
    at.save()


if __name__ == "__main__":
    main()
