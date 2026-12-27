#!/usr/bin/env python3
"""Yeni çizimi oyuna yerleştirir. Adlar ve boylar Documents/Art_List.md içinde yazar.

  python3 Tools/Art_Import.py interface <resim> <Ad>              Interface/<Ad>: düğme, simge, çerçeve, arka plan
  python3 Tools/Art_Import.py sprite    <resim> <anahtar> [ölçek] oyun içi görsel (atlas), örn. props/tree_0
  python3 Tools/Art_Import.py ground    <resim> <Bölge> <sıra>    bölge zemini: 0 ana, 1 ikinci, 2 yol, 3 boşluk
  python3 Tools/Art_Import.py sheet     <resim> <Sayfa>           Art_Sheets.json'daki sayfayı böler, her çizimi yerine koyar
  python3 Tools/Art_Import.py document                            Art_Sheets.json'dan Documents/Art_List.md yazar
  python3 Tools/Art_Import.py list      [parça]                   atlastaki anahtarlar ve boyları

Resmin kendisi çizilmez, yalnız kırpılır, boyutlanır ve doğru dosyaya konur. Sayfadan gelen her çizim aynı piksel boyuna,
aynı renk sayısına ve aynı kenar çizgisine indirilir; oyunda yan yana duranlar böylece birbirine uyar. Gereken: python3, Pillow.
"""
import json
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageFilter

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


ROOT = ASSETS.parent.parent.parent
OUTLINE = (26, 21, 18)
STYLE = (
    "Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, "
    "every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. "
    "One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, "
    "light from the top-left, dark post-apocalyptic survival mood."
)
BACK = {"magenta": ("#FF00FF", (255, 0, 255)), "green": ("#00FF00", (0, 255, 0))}


def table():
    return json.loads((ROOT / "Tools/Art_Sheets.json").read_text())


def prompt(s):
    r, c, cells = s["rows"], s["columns"], s["cells"]
    if len(cells) == 1:
        head = f"One picture with one drawing: {cells[0][2]}. View: {s['view']}."
    else:
        shape = f"{r} row{'s' * (r > 1)} and {c} column{'s' * (c > 1)}"
        items = "; ".join(f"{i}) {x[2]}" for i, x in enumerate(cells, 1))
        head = (f"One picture with exactly {len(cells)} separate drawings in {shape}, equal cells, one drawing centered in each cell, wide empty gaps, "
                f"nothing touches. In reading order: {items}. View of every drawing: {s['view']}.")
    return (f"{head} {STYLE} No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. "
            f"Background: flat solid {BACK[s['back']][0]} {s['back']} everywhere.")


def document():
    """Astral'ın kopyalayacağı liste: istemler tablodan üretilir, stil satırı hepsinde aynı kalır."""
    data = table()
    sheets = [s for part in data["parts"] for s in part["sheets"]]
    out = [data["intro"].format(sheets=len(sheets), cells=sum(len(s["cells"]) for s in sheets)), "", "## Sıra", ""]
    n = 1
    for i, part in enumerate(data["parts"], 1):
        out.append(f"{i}. **{part['title']}:** {n}-{n + len(part['sheets']) - 1}")
        n += len(part["sheets"])
    n = 0
    for part in data["parts"]:
        out += ["", f"## {part['title']}", "", part["about"]]
        for s in part["sheets"]:
            n += 1
            names = ", ".join(x[1] for x in s["cells"]) if len(s["cells"]) > 1 else ""
            out += ["", f"### {n}. {s['title']} (`{s['name']}`)", ""] + ([names, ""] if names else []) + ["```", prompt(s), "```"]
    out += ["", data["after"].replace("STYLE", STYLE)]
    (ROOT / "Documents/Art_List.md").write_text("\n".join(out) + "\n")
    print(f"Documents/Art_List.md: {len(sheets)} istem")


def cut(im, back):
    """Düz zemini saydam yapar; kenara bulaşan zemin rengini de temizler."""
    im = im.convert("RGB")
    far = ImageChops.difference(im, Image.new("RGB", im.size, back))
    r, g, b = far.split()
    mask = ImageChops.lighter(ImageChops.lighter(r, g), b).point(lambda v: 255 if v > 96 else 0)
    mask = mask.filter(ImageFilter.MinFilter(3))
    im.putalpha(mask)
    return im


def pixels(im, height, colors=40):
    """Çizimi oyunun piksel ızgarasına indirir: boy, renk sayısı ve bir piksellik koyu kenar hep aynıdır."""
    w = max(1, round(im.width * height / im.height))
    a = im.getchannel("A").resize((w, height), Image.BOX).point(lambda v: 255 if v >= 128 else 0)
    rgb = im.convert("RGBA").resize((w, height), Image.BOX).convert("RGB").quantize(colors, dither=Image.Dither.NONE).convert("RGB")
    size = (w + 2, height + 2)
    full = Image.new("L", size)
    full.paste(a, (1, 1))
    out = Image.new("RGBA", size)
    out.paste(OUTLINE + (255,), (0, 0), full.filter(ImageFilter.MaxFilter(3)))
    out.paste(rgb, (1, 1), a)
    return out


def sheet(src, name):
    s = next(x for part in table()["parts"] for x in part["sheets"] if x["name"] == name)
    im = cut(Image.open(src), BACK[s["back"]][1])
    w, h = im.width / s["columns"], im.height / s["rows"]
    atlas = Atlas()
    for i, (key, title, _) in enumerate(s["cells"]):
        x, y = i % s["columns"], i // s["columns"]
        one = im.crop((round(x * w), round(y * h), round((x + 1) * w), round((y + 1) * h)))
        box = one.getbbox()
        if not box:
            print(f"BOŞ: {i + 1}. {title} ({key})")
            continue
        one = one.crop(box)
        kind, rest = key.split("/", 1)
        if kind == "ui":
            old = next(iter((ASSETS / "Interface").glob(f"{rest}.*")), None)
            pixels(one, 62 if one.height >= one.width else max(8, round(62 * one.height / one.width))).save(ASSETS / "Interface" / f"{rest}.png")
            if old and old.suffix != ".png":
                old.unlink()
        elif kind in ("s", "i"):
            old = atlas.m["sprites"].get(key)
            tall = old[4] * (old[7] if len(old) > 7 else 1) if old else one.height
            # harita nesnesi dünyayla aynı piksel boyunda (ölçek 1), eşya simgesi 64'lük ızgarada
            put = pixels(one, max(8, round(tall)) if kind == "s" else 62)
            atlas.put(key, put, 1 if kind == "s" else tall / put.height)
        else:
            out = ROOT / "Package/New_Art"
            out.mkdir(parents=True, exist_ok=True)
            one.save(out / f"{rest}.png")
        print(f"{key}: {title} yerine kondu")


def list_(part=""):
    for k, v in sorted(Atlas().m["sprites"].items()):
        if part in k:
            print(f"{k}  {v[3]}x{v[4]}")


if __name__ == "__main__":
    jobs = {"interface": interface, "sprite": sprite, "ground": ground, "sheet": sheet, "document": document, "list": list_}
    if len(sys.argv) < 2 or sys.argv[1] not in jobs:
        sys.exit(__doc__)
    jobs[sys.argv[1]](*sys.argv[2:])
