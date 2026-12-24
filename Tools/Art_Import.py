#!/usr/bin/env python3
"""Yeni çizimi oyuna yerleştirir. Adlar ve boylar Documents/Art_List.md içinde yazar.

  python3 Tools/Art_Import.py interface <resim> <Ad>              Interface/<Ad>: düğme, simge, çerçeve, arka plan
  python3 Tools/Art_Import.py sprite    <resim> <anahtar> [ölçek] oyun içi görsel (atlas), örn. props/tree_0
  python3 Tools/Art_Import.py ground    <resim> <Bölge> <sıra>    bölge zemini: 0 ana, 1 ikinci, 2 yol, 3 boşluk
  python3 Tools/Art_Import.py model     <resim> <Ad>              3B modelin dokusu
  python3 Tools/Art_Import.py list      [parça]                   atlastaki anahtarlar ve boyları

Resmin kendisi çizilmez, yalnız kırpılır, boyutlanır ve doğru dosyaya konur. Gereken: python3, Pillow.
"""
import io
import json
import struct
import sys
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "Android/Main/Assets"
PAGE, PAD = 2048, 2


def interface(src, name):
    im = Image.open(src).convert("RGBA")
    old = [p for p in (ASSETS / "Interface").glob(f"{name}.*")]
    if old:
        with Image.open(old[0]) as o:
            size = o.size
        if im.size != size:
            im = im.resize(size, Image.LANCZOS)
        old[0].unlink()
    im.save(ASSETS / "Interface" / f"{name}.webp", quality=95, method=6)
    print(f"Interface/{name}.webp {im.size}", "yenilendi" if old else "eklendi")


class Atlas:
    def __init__(self):
        self.dir = ASSETS / "Atlas"
        self.m = json.loads((self.dir / "Manifest.json").read_text())

    def page(self, i):
        return Image.open(self.dir / self.m["pages"][i]).convert("RGBA")

    def write(self, i, im):
        if self.m["pages"][i]:
            (self.dir / self.m["pages"][i]).unlink(missing_ok=True)
        self.m["pages"][i] = f"Page_{i:02d}.webp"
        im.save(self.dir / self.m["pages"][i], lossless=True, quality=100, method=6)

    def put(self, key, im, k):
        """Yeni görsel eskisinin yerine sığıyorsa oraya, sığmıyorsa aynı grubun sayfasına alttan eklenir."""
        s = self.m["sprites"]
        old = s.get(key)
        i = old[0] if old else self.m["groups"]["items"][-1]
        page = self.page(i)
        if old:
            page.paste((0, 0, 0, 0), (old[1], old[2], old[1] + old[3], old[2] + old[4]))
        if old and im.width <= old[3] and im.height <= old[4]:
            x, y = old[1], old[2]
        else:
            x, y = 0, max((v[2] + v[4] + PAD for n, v in s.items() if v[0] == i and n != key), default=0)
            if y + im.height > PAGE:
                group = next(g for g, ids in self.m["groups"].items() if i in ids)
                i, y = len(self.m["pages"]), 0
                self.m["pages"].append(None)
                self.m["groups"][group].append(i)
                page = Image.new("RGBA", im.size)
            elif y + im.height > page.height or im.width > page.width:
                big = Image.new("RGBA", (max(page.width, im.width), max(page.height, y + im.height)))
                big.paste(page, (0, 0))
                page = big
        page.paste(im, (x, y))
        ax, ay = (old[5] / old[3], old[6] / old[4]) if old else (0.5, 1.0)
        s[key] = [i, x, y, im.width, im.height, round(im.width * ax, 1), round(im.height * ay, 1)] + ([round(k, 5)] if k != 1 else [])
        self.write(i, page)
        (self.dir / "Manifest.json").write_text(json.dumps(self.m, separators=(",", ":")))


def sprite(src, key, scale=None):
    im = Image.open(src).convert("RGBA")
    im = im.crop(im.getbbox())
    a = Atlas()
    old = a.m["sprites"].get(key)
    # ölçek verilmezse oyundaki boyu eskisiyle aynı kalır
    k = float(scale) if scale else (old[4] * (old[7] if len(old) > 7 else 1) / im.height if old else 1.0)
    a.put(key, im, k)
    print(f"{key}: {im.size}, ölçek {k:.3f}", "yenilendi" if old else "eklendi")


def ground(src, area, index):
    p = ASSETS / "Ground" / f"{area}.webp"
    strip = Image.open(p).convert("RGB")
    n = strip.width
    strip.paste(Image.open(src).convert("RGB").resize((n, n), Image.LANCZOS), (0, int(index) * n))
    strip.save(p, quality=96, method=6)
    print(f"Ground/{area}.webp: {index}. doku yenilendi")


def model(src, name):
    p = ASSETS / "Models" / f"{name}.model"
    b = p.read_bytes()
    assert b[:4] == b"ZXM3", "model dosyası değil"
    sizes = struct.unpack("<3I", b[4:16])
    parts, o = [], 16
    for n in sizes:
        parts.append(b[o:o + n]); o += n
    with Image.open(io.BytesIO(parts[1])) as old:
        im = Image.open(src).convert(old.mode).resize(old.size, Image.LANCZOS)
    out = io.BytesIO()
    im.save(out, "WEBP", quality=95, method=6)
    parts[1] = out.getvalue()
    p.write_bytes(b"ZXM3" + struct.pack("<3I", *map(len, parts)) + b"".join(parts))
    print(f"Models/{name}.model: doku yenilendi {im.size}")


def list_(part=""):
    for k, v in sorted(Atlas().m["sprites"].items()):
        if part in k:
            print(f"{k}  {v[3]}x{v[4]}")


if __name__ == "__main__":
    jobs = {"interface": interface, "sprite": sprite, "ground": ground, "model": model, "list": list_}
    if len(sys.argv) < 2 or sys.argv[1] not in jobs:
        sys.exit(__doc__)
    jobs[sys.argv[1]](*sys.argv[2:])
