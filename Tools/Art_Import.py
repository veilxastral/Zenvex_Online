#!/usr/bin/env python3
"""Yeni çizimi oyuna yerleştirir. Adlar ve boylar Documents/Art_List.md içinde yazar.

  python3 Tools/Art_Import.py interface <resim> <Ad>              Interface/<Ad>: düğme, simge, çerçeve, arka plan
  python3 Tools/Art_Import.py sprite    <resim> <anahtar> [ölçek] oyun içi görsel (atlas), örn. props/tree_0
  python3 Tools/Art_Import.py ground    <resim> <Bölge> <sıra>    bölge zemini: 0 ana, 1 ikinci, 2 yol, 3 boşluk
  python3 Tools/Art_Import.py sheet     <resim> <Sayfa>           Art_Sheets.json'daki sayfayı böler, her çizimi yerine koyar
  python3 Tools/Art_Import.py views     <resim> <Sayfa> <klasör>  dört görünüşlü sayfayı böler: Front, Right, Back, Top (aynı boy, aynı ayak)
  python3 Tools/Art_Import.py turns     <klasör>                  dönmüş dört çaprazla birlikte 8 yönü dizer, boyunu ve rengini eşitler, ölçer
  python3 Tools/Art_Import.py moves     <resim> <Sayfa> <klasör>  dört ayaklının üç yönde dört karesini böler: Right_0 … Back_3 (aynı ölçek, aynı ayak)
  python3 Tools/Art_Import.py scene     <resim> <Sahne> <Katman>  açılışın tam ekran resmi ya da macenta zeminli katmanı: Opening/<Sahne>_<Katman>
  python3 Tools/Art_Import.py document                            Art_Sheets.json'dan Documents/Art_List.md yazar
  python3 Tools/Art_Import.py drop      <anahtar>…                kullanılmayan görselleri atlastan çıkarır
  python3 Tools/Art_Import.py list      [parça]                   atlastaki anahtarlar ve boyları

Resmin kendisi çizilmez, yalnız kırpılır, boyutlanır ve doğru dosyaya konur. Önce resmin gerçek piksel ızgarası ölçülür ve çizim o
piksellere indirilir; sonra simgeler ortak bir boya, harita nesneleri dünyadaki piksel sıklığına getirilir. Gereken: python3, Pillow, numpy.
"""
import json
import sys
from pathlib import Path

import numpy as np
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
    """Atlas sayfaları. Değişen grup baştan dizilir: sayfalarda delik kalmaz, kullanılmayan görsel pakette taşınmaz."""

    def __init__(self):
        self.dir = ASSETS / "Atlas"
        self.m = json.loads((self.dir / "Manifest.json").read_text())
        self.fresh = {}

    def group(self, key):
        page = self.m["sprites"][key][0]
        return next(g for g, ids in self.m["groups"].items() if page in ids)

    def set(self, key, im, k, group="props", foot=None, side=None):
        old = self.m["sprites"].get(key)
        ax, ay = (old[5] / old[3], old[6] / old[4]) if old else (0.5, 1.0)
        self.fresh[key] = (im, side or ax, foot or ay, k, self.group(key) if old else group)

    def drop(self, key):
        self.fresh[key] = None

    def save(self):
        s, groups = self.m["sprites"], self.m["groups"]
        touched = {v[4] for v in self.fresh.values() if v} | {self.group(k) for k in self.fresh if k in s}
        pages = {}
        for g in sorted(touched):
            all_ = {}
            for key in [k for k in s if s[k][0] in groups.get(g, ())]:
                v = s[key]
                if key not in self.fresh:
                    if v[0] not in pages:
                        pages[v[0]] = Image.open(self.dir / self.m["pages"][v[0]]).convert("RGBA")
                    all_[key] = (pages[v[0]].crop((v[1], v[2], v[1] + v[3], v[2] + v[4])), v[5] / v[3], v[6] / v[4], v[7] if len(v) > 7 else 1)
                del s[key]
            all_.update({k: v[:4] for k, v in self.fresh.items() if v and v[4] == g})
            if all_:
                self.lay(g, all_)
            else:
                groups.pop(g, None)
        used = sorted({v[0] for v in s.values()})
        # boşalan sayfaların numarası kalmasın
        place = {old: new for new, old in enumerate(used)}
        files = [(self.dir / self.m["pages"][i]).read_bytes() for i in used]
        kinds = [Path(self.m["pages"][i]).suffix for i in used]
        for f in [*self.dir.glob("Page_*"), *self.dir.glob("New_*")]:
            f.unlink()
        self.m["pages"] = [f"Page_{i:02d}{kinds[i]}" for i in range(len(used))]
        for name, data in zip(self.m["pages"], files):
            (self.dir / name).write_bytes(data)
        for v in s.values():
            v[0] = place[v[0]]
        self.m["groups"] = {g: [place[i] for i in ids if i in place] for g, ids in groups.items()}
        self.m["groups"] = {g: ids for g, ids in self.m["groups"].items() if ids}
        (self.dir / "Manifest.json").write_text(json.dumps(self.m, separators=(",", ":")))

    def lay(self, group, items):
        """Raflara dizer: boyu büyük olan önce"""
        shelves, count = [], 1
        for key, (im, *_) in sorted(items.items(), key=lambda v: (-v[1][0].height, v[0])):
            w, h = im.width + PAD, im.height + PAD
            shelf = next((r for r in shelves if r[3] + w <= PAGE and h <= r[2]), None)
            if shelf is None:
                low = max((r[1] + r[2] for r in shelves if r[0] == count - 1), default=0)
                if low + h > PAGE:
                    count, low = count + 1, 0
                shelf = [count - 1, low, h, 0]
                shelves.append(shelf)
            items[key] += (shelf[0], shelf[3], shelf[1])
            shelf[3] += w
        first = len(self.m["pages"])
        for page in range(count):
            here = {k: v for k, v in items.items() if v[4] == page}
            size = (max(v[5] + v[0].width for v in here.values()), max(v[6] + v[0].height for v in here.values()))
            im = Image.new("RGBA", size)
            for key, (one, ax, ay, k, _, x, y) in here.items():
                im.paste(one, (x, y))
                self.m["sprites"][key] = [first + page, x, y, one.width, one.height, round(one.width * ax, 1), round(one.height * ay, 1)] + ([round(k, 5)] if k != 1 else [])
            self.m["pages"].append(f"New_{first + page}.webp")
            im.save(self.dir / self.m["pages"][-1], lossless=True, quality=100, method=6)
        self.m["groups"][group] = list(range(first, first + count))


def sprite(src, key, scale=None):
    im = Image.open(src).convert("RGBA")
    im = im.crop(im.getbbox())
    a = Atlas()
    old = a.m["sprites"].get(key)
    # ölçek verilmezse oyundaki boyu eskisiyle aynı kalır
    k = float(scale) if scale else (old[4] * (old[7] if len(old) > 7 else 1) / im.height if old else 1.0)
    a.set(key, im, k)
    a.save()
    print(f"{key}: {im.size}, ölçek {k:.3f}", "yenilendi" if old else "eklendi")


def ground(src, area, index):
    p = ASSETS / "Ground" / f"{area}.webp"
    strip = Image.open(p).convert("RGB")
    n = strip.width
    strip.paste(Image.open(src).convert("RGB").resize((n, n), Image.LANCZOS), (0, int(index) * n))
    strip.save(p, quality=96, method=6)
    print(f"Ground/{area}.webp: {index}. doku yenilendi")


ROOT = ASSETS.parent.parent.parent
STYLE = (
    "Style: match the art style of the attached reference image, same pixel size, same colors, same outline, same light, but do not copy its objects. 32-bit era pixel art, "
    "every drawing on one shared pixel grid, hard square pixels, no blur, no smooth gradients, no painterly texture, no 3D render. "
    "One-pixel warm near-black outline, 4 to 5 shades per color, cool shadows and warm highlights, muted earthy palette, clear silhouette, "
    "light from the top-left, dark post-apocalyptic survival mood."
)
BACK = {"magenta": ("#FF00FF", (255, 0, 255)), "green": ("#00FF00", (0, 255, 0))}


def table():
    return json.loads((ROOT / "Tools/Art_Sheets.json").read_text())


REAL = "realistic adult proportions, about seven and a half heads tall, believable anatomy, a readable human face where it is not covered"
BUILD = {
    "person": REAL,
    "giant": "realistic heavy proportions, about seven heads tall, a real person inside real armor plates",
    "hulk": "heavy powerful proportions, about six and a half heads tall, believable weight and muscles, built from real materials",
    "undead": REAL + ", real human anatomy under the infection, sad and disturbing, never funny, no blood fountains, no exposed organs",
    "child": "realistic proportions of a real child of that age",
    "vehicle": "realistic proportions of a real vehicle, every part has a purpose",
}


def turnaround(subject, kind):
    """Dört görünüş: ön, sağ ve arka oyunun kendi kamerasından çizilir, üst görünüş derinliği verir. Çaprazlar bunlardan kodla çıkar."""
    car = kind == "vehicle"
    pose = "wheels straight" if car else "calm neutral stance, feet a little apart, both arms hanging slightly away from the body so that background is visible between arms, body and legs, nothing covers the legs, exactly the same pose in all four views"
    base = "wheels" if car else "feet"
    side = "its right side toward the viewer" if car else "the right shoulder toward the viewer"
    skin = "scratched painted metal, rubber, dusty glass, rust" if car else "worn cloth with folds, skin, bark, stone, scratched metal and creased leather, each clearly different"
    return (f"One square picture, a model turnaround sheet with exactly four views of one and the same subject in 2 rows and 2 columns, equal cells, one view centered in "
            f"each cell, wide empty gaps, nothing touches, nothing is cut off. The subject: {subject}. Body: {BUILD[kind]}. Materials look real: {skin}, "
            f"not a toy, not a doll, not chibi. Pose: {pose}. Top left cell: front view, facing the viewer. Top right cell: exact right "
            f"side view, turned 90 degrees, facing the right edge of the picture, {side}. Bottom left cell: exact back view, facing away. Bottom right cell: top view, seen "
            f"straight down from directly above, its front pointing to the bottom edge of the picture. The first three views share one camera: slightly from above at a "
            f"three-quarter angle, no perspective, no tilt to the left or right. All four views have the same scale: identical height and {base} on the same line in the first "
            f"three, identical width in the front, back and top views. Every item, strap, color and scar stays on the same side of the body in every view.")


GAIT = {
    "beast": "Column 1: standing calm. Column 2: running, all four legs gathered under the body. Column 3: running at full stretch, front legs far forward and back legs far back. Column 4: landing from the leap, front legs down, mouth open",
    "crawler": "Column 1: standing calm. Column 2: walking step with every second leg lifted. Column 3: walking step with the other legs lifted. Column 4: attacking, claws or weapons raised toward the direction it faces",
}


def moves(subject, kind):
    """Dört ayaklılar ve çok bacaklılar: üç yönde dört kare. Aradaki kareleri ve çaprazları kod üretir."""
    return (f"One picture, an animation sheet of one and the same subject with exactly 12 drawings in 3 rows and 4 columns, equal cells, one drawing centered in each cell, "
            f"wide empty gaps, nothing touches, nothing is cut off. The subject: {subject}. Realistic anatomy and proportions, real materials, not a toy, not cute. "
            f"Row 1: exact right side view, facing the right edge of the picture. Row 2: front view, facing the viewer. Row 3: back view, facing away. {GAIT[kind]}. "
            f"One camera for all: slightly from above at a three-quarter angle, no tilt. The same scale, the same colors and the same marks in all 12 drawings, feet on the same line in each row.")


SCENE = (
    "Wide horizontal 16:9 picture that fills the whole canvas, seen from eye level, with a clear foreground, middle and far background. Style: highly detailed cinematic pixel art "
    "for a game intro, colors and light close to the attached reference image, small crisp square pixels on one shared grid, rich real light and deep shadows, "
    "believable adult anatomy and faces, no 3D render, no photo, no cartoon. No text, no letters, no numbers, no logo, no watermark, no frame."
)


def prompt(s):
    r, c, cells = s["rows"], s["columns"], s["cells"]
    if s["view"] == "scene":
        return f"One single picture: {cells[0][2]}. {SCENE}"
    if s["view"] == "ground":
        items = "; ".join(f"{i}) {x[2]}" for i, x in enumerate(cells, 1))
        return (f"One picture with exactly 4 square ground textures in 2 rows and 2 columns, each texture fills its whole square, a thin flat solid #FF00FF magenta gap between the squares. "
                f"In reading order: {items}. Every texture is seen straight down from directly above, completely flat, evenly lit without shadows or light spots, no single big object that "
                f"would repeat, quiet and low contrast so that characters stand out on it, usable as a seamless tile. {STYLE.replace('light from the top-left, ', '')} No text, no watermark.")
    if s["view"].startswith("turnaround: "):
        head = turnaround(cells[0][2], s["view"][12:])
    elif s["view"].startswith("moves: "):
        head = moves(cells[0][2], s["view"][7:])
    elif len(cells) == 1:
        head = f"One picture with one drawing: {cells[0][2]}. View: {s['view']}."
    else:
        shape = f"{r} row{'s' * (r > 1)} and {c} column{'s' * (c > 1)}"
        items = "; ".join(f"{i}) {x[2]}" for i, x in enumerate(cells, 1))
        head = (f"One picture with exactly {len(cells)} separate drawings in {shape}, equal cells, one drawing centered in each cell, wide empty gaps, "
                f"nothing touches. In reading order: {items}. View of every drawing: {s['view']}.")
    if "panoramic" in s["view"]:
        return f"{head} {STYLE} No text, no letters, no numbers, no watermark. A flat solid #FF00FF magenta gap between the three pictures."
    return (f"{head} {STYLE} No text, no letters, no numbers, no watermark, no lines between cells, no ground, no cast shadow. "
            f"Background: flat solid {BACK[s['back']][0]} {s['back']} everywhere.")


def document():
    """Astral'ın kopyalayacağı liste: istemler tablodan üretilir, stil satırı hepsinde aynı kalır. Gelen sayfalar yalnız adıyla durur."""
    data = table()
    parts = data["parts"]
    numbers, n = {}, 0
    for part in parts:
        for s in part["sheets"]:
            n += 1
            numbers[s["name"]] = n
    left = [p for p in parts if not p.get("done")]
    sheets = [s for p in left for s in p["sheets"]]
    span = lambda p: f"{numbers[p['sheets'][0]['name']]}-{numbers[p['sheets'][-1]['name']]}"
    out = [data["intro"].format(sheets=len(sheets), cells=sum(len(s["cells"]) for s in sheets)), "", "## Çizim sırası", ""]
    out += [f"{i}. **{p['title']}:** {span(p)} ({len(p['sheets'])} resim)" for i, p in enumerate(left, 1)]
    for part in left:
        out += ["", f"## {part['title']}", "", part["about"]]
        for s in part["sheets"]:
            names = ", ".join(x[1] for x in s["cells"]) if len(s["cells"]) > 1 else ""
            out += ["", f"### {numbers[s['name']]}. {s['title']} (`{s['name']}`)", ""] + ([names, ""] if names else []) + ["```", prompt(s), "```"]
        if part.get("after"):
            out += ["", part["after"]]
    out += ["", data["after"], ""]
    out += [f"- **{p['title']}:** {span(p)}" for p in parts if p.get("done")]
    (ROOT / "Documents/Art_List.md").write_text("\n".join(out) + "\n")
    print(f"Documents/Art_List.md: {len(sheets)} istem")


def grid(a):
    """Resmin gerçek piksel sayısı: çizim büyütülerek geldiği için renk sıçramalarının adımı ölçülür."""
    n, best = a.shape[0], (0, 512)
    lines = []
    for axis in (0, 1):
        jump = np.minimum(np.abs(np.diff(a, axis=axis)).sum(2), 120).mean(axis=1 - axis)
        lines.append(jump - np.convolve(jump, np.ones(31) / 31, "same"))
    at = np.arange(n - 1)
    power = {size: sum(abs((line * np.exp(-2j * np.pi * at * size / n)).sum()) for line in lines) for size in range(120, 601)}
    best = max(power, key=power.get)
    return best if power[best] > 12 * np.median(list(power.values())) else 512


def native(im):
    """Çizimi kendi piksellerine indirir: her pikselin ortasındaki dokuz noktanın ortancası, sıkıştırma lekesi kalmaz."""
    a = np.asarray(im.convert("RGB")).astype(np.float32)
    size = grid(a)
    step = a.shape[0] / size
    middle = (np.arange(size) + 0.5) * step
    at = [np.clip((middle + d * step).astype(int), 0, a.shape[0] - 1) for d in (-0.18, 0, 0.18)]
    return np.median(np.stack([a[y][:, x] for y in at for x in at]), 0)


def reach(free):
    """Kenardan başlayıp boş piksellerden geçerek ulaşılan yerler"""
    seen = np.zeros_like(free)
    seen[[0, -1]], seen[:, [0, -1]] = free[[0, -1]], free[:, [0, -1]]
    while True:
        more = seen.copy()
        more[1:] |= seen[:-1]; more[:-1] |= seen[1:]; more[:, 1:] |= seen[:, :-1]; more[:, :-1] |= seen[:, 1:]
        more &= free
        if (more == seen).all():
            return seen
        seen = more


def cut(p, back, glass, weeds=False, spill=False):
    """Düz zemini saydam yapar, kenara karışan zemin rengini ayırır; [glass]: zeminin göründüğü camlar yarı saydam olur; [spill]: içeride kalan lekeler de silinir."""
    r, g, b = p[..., 0], p[..., 1], p[..., 2]
    stain = np.clip((np.minimum(r, b) - g if back == "magenta" else g - np.maximum(r, b)) / 255, 0, 0.95)
    ground = np.array(BACK[back][1], np.float32)
    far = np.abs(p - ground).max(2)
    out = reach(far < 110) | (far < 70)
    near = np.zeros_like(out)
    for dy in (-1, 0, 1):
        for dx in (-1, 0, 1):
            near |= np.roll(out, (dy, dx), (0, 1))
    edge = near & ~out & (stain > 0.12)
    clean = np.clip((p - stain[..., None] * ground) / (1 - stain[..., None]), 0, 255)
    alpha = np.where(out | (edge & (stain > 0.5)), 0.0, 1.0)
    pane = ~out & ~edge & (stain > (0.14 if glass else 0.45))
    stray = ~out & ~edge & (stain > 0.08) & (np.abs(r - b) < 0.45 * np.maximum(r, b)) if spill else np.zeros_like(out)
    alpha[stray & (stain > 0.5)] = 0
    pane &= ~(stray & (stain > 0.5)) | bool(glass)
    p = np.where((edge | pane | stray)[..., None], clean, p)
    if glass:
        p[pane] = p[pane] * 0.55 + np.array([150, 176, 190]) * 0.45
    alpha[pane] = np.maximum(0.35, 1 - stain[pane] * 1.3)
    if weeds:
        # kenardaki ince otların pembeye dönen telleri yeniden ot rengine döner
        pink = (p[..., 0] > p[..., 1] + 14) & (p[..., 2] > p[..., 1] + 4)
        tone = p[pink].mean(1)
        p[pink] = np.stack([tone * 0.95, tone * 1.08, tone * 0.52], 1)
    return Image.fromarray(np.dstack([p, alpha * 255]).round().astype(np.uint8), "RGBA")


def split(im, rows, columns):
    """Sayfayı hücrelere böler; sınır, beklenen yerin yakınındaki en geniş boşluktan geçer."""
    full = np.asarray(im)[..., 3] > 0

    def cuts(used, count):
        size = len(used)
        marks = [0]
        for i in range(1, count):
            middle, span = size * i / count, size / count * 0.42
            best = None
            for at in range(int(middle - span), int(middle + span)):
                score = (used[max(0, at - 2):at + 2].sum(), abs(at - middle))
                best = min(best, (score, at)) if best else (score, at)
            marks.append(best[1])
        return marks + [size]

    lines = cuts(full.sum(1), rows)
    for top, low in zip(lines, lines[1:]):
        sides = cuts(full[top:low].sum(0), columns)
        for left, right in zip(sides, sides[1:]):
            one = im.crop((left, top, right, low))
            yield one.crop(one.getbbox()) if one.getbbox() else None


def trim(im, left):
    """Resmin kenarında yarım kalan sağ tarafı, taşların arasındaki en koyu çizgiyi izleyerek keser."""
    a = np.asarray(im).copy()
    dark = a[..., :3].astype(np.float32).mean(2) + np.where(a[..., 3] > 0, 0, 30)
    part = dark[:, left:]
    # sağdaki kara yüz boşluktur: orada yol ucuz olmasın diye sağa gittikçe pahalanır
    cost = part * part + np.arange(part.shape[1])[None] * 3
    for y in range(1, len(cost)):
        up = np.pad(cost[y - 1], 2, constant_values=1e9)
        cost[y] += np.min([up[2 + d:len(up) - 2 + d] for d in (-2, -1, 0, 1, 2)], 0)
    x = int(cost[-1].argmin())
    for y in range(len(cost) - 1, -1, -1):
        a[y, left + x + 1:] = 0
        if y:
            low, high = max(0, x - 2), min(part.shape[1], x + 3)
            x = low + int(cost[y - 1, low:high].argmin())
    # kesikte kalan karanlık şeritler: her satır ilk aydınlık taşa kadar soyulur, bir piksellik koyu kenar kalır
    lit = [np.flatnonzero((row[:, 3] > 0) & (row[:, :3].mean(1) > 50)) for row in a]
    last = np.array([v[-1] if len(v) else 0 for v in lit])
    for y in range(len(a)):
        a[y, max(int(np.median(last[max(0, y - 6):y + 7])) + 3, left):] = 0
    out = Image.fromarray(a, "RGBA")
    return out.crop(out.getbbox())


def level(im):
    """Çapraz çizilmiş parçayı (çit, kapı) öne bakan düz parçaya çevirir: sütunlar taban çizgisi yatay olana dek kayar."""
    a = np.asarray(im)
    full = a[..., 3] > 0
    foot = np.array([np.flatnonzero(full[:, x])[-1] if full[:, x].any() else -1 for x in range(a.shape[1])])
    at = np.flatnonzero(foot >= 0)
    slope = np.polyfit(at, foot[at], 1)[0]
    out = np.zeros((a.shape[0] * 2, a.shape[1], 4), np.uint8)
    for x in range(a.shape[1]):
        top = round(a.shape[0] / 2 - slope * (x - a.shape[1] / 2))
        out[top:top + a.shape[0], x] = a[:, x]
    out = Image.fromarray(out, "RGBA")
    return out.crop(out.getbbox())


def double(im):
    """Küçük ızgaradaki çizimi köşeleri koruyarak iki katına çıkarır (Scale2x)"""
    a = np.asarray(im)
    pad = np.pad(a, ((1, 1), (1, 1), (0, 0)), "edge")
    up, low, left, right = pad[:-2, 1:-1], pad[2:, 1:-1], pad[1:-1, :-2], pad[1:-1, 2:]
    same = lambda x, y: (x == y).all(2)[..., None]
    free = ~same(up, low) & ~same(left, right)
    out = np.repeat(np.repeat(a, 2, 0), 2, 1)
    out[::2, ::2] = np.where(free & same(left, up), left, a)
    out[::2, 1::2] = np.where(free & same(up, right), right, a)
    out[1::2, ::2] = np.where(free & same(left, low), left, a)
    out[1::2, 1::2] = np.where(free & same(low, right), right, a)
    return Image.fromarray(out, "RGBA")


def fit(im, long):
    """Uzun kenarı [long] piksele getirir. Yakınsa dokunmaz: gerçek piksel her zaman yeniden örneklenmişten iyidir."""
    size = max(im.size)
    if long * 0.72 <= size <= long * 1.12:
        return im
    while max(im.size) < long * 0.72:
        im = double(im)
    if max(im.size) <= long * 1.12:
        return im
    k = long / max(im.size)
    a = np.asarray(im).astype(np.float32)
    a[..., :3] *= a[..., 3:] / 255
    size = (max(1, round(im.width * k)), max(1, round(im.height * k)))
    small = np.dstack([np.asarray(Image.fromarray(a[..., c]).resize(size, Image.BOX if k > 0.5 else Image.LANCZOS)) for c in range(4)])
    alpha = np.clip(small[..., 3], 1, 255)
    rgb = np.clip(small[..., :3] * 255 / alpha[..., None], 0, 255)
    # kenar yine piksel gibi keskin dursun
    hard = np.where(small[..., 3] < 90, 0, np.where(small[..., 3] > 170, 255, small[..., 3]))
    out = Image.fromarray(np.dstack([rgb, hard]).round().astype(np.uint8), "RGBA")
    return out.crop(out.getbbox())


SMALL = 96  # simge ve eşya çizimlerinin uzun kenarı
DENSE = 1.12  # haritada bir dünya birimine düşen piksel


WAYS = (0, 2, 4)  # dört görünüşlü sayfanın yönleri: ön, sağ, arka (üst görünüş oyuna girmez)


def trunk(im):
    """Gövdenin yere değdiği yer (0-1): mevsim değişince ağaç yerinden oynamaz"""
    a = np.asarray(im)[..., 3] > 0
    return float(np.flatnonzero(a[-max(2, len(a) // 14):].any(0)).mean() / a.shape[1])


def sheet(src, name):
    s = next(x for part in table()["parts"] for x in part["sheets"] if x["name"] == name)
    im = cut(native(Image.open(src)), s["back"], s.get("glass", False), s.get("weeds", False), s.get("spill", False))
    if s["view"].startswith("turnaround"):
        key, title, _, tall = s["cells"][0]
        views = list(split(im, 2, 2))[:3]
        atlas = Atlas()
        most = max(v.height for v in views)
        for way, one in zip(WAYS, views):
            put = fit(one, tall * max(one.size) / most * DENSE)
            atlas.set(f"{key}_{way}", put, tall * one.height / most / put.height, s.get("group", "props"), 0.99, trunk(one))
        atlas.save()
        print(f"{key}: {title}, üç yön yerine kondu")
        return
    atlas = Atlas()
    ones = list(split(im, s["rows"], s["columns"]))
    # "even": hücreler aynı ölçekte çizildi, boyları ilk ölçüsü yazılı olandan çıkar
    even = next((c[3] / one.height for c, one in zip(s["cells"], ones) if len(c) > 3), None) if s.get("even") else None
    for (key, title, *rest), one in zip(s["cells"], ones):
        if one is None:
            print(f"BOŞ: {title} ({key})")
            continue
        if key in s.get("mirror", {}):
            one = ones[[c[0] for c in s["cells"]].index(s["mirror"][key])].transpose(Image.FLIP_LEFT_RIGHT)
        if key in s.get("level", ()):
            one = level(one)
        if "trim" in s:
            one = trim(one, s["trim"])
        if key in s.get("glow", {}):
            # zemine karışan ışık halesi kendi rengine döner, yarı saydam kalır
            a = np.asarray(one).copy()
            pink = (a[..., 3] > 0) & (a[..., 0] > a[..., 1]) & (a[..., 2] > a[..., 1] * 0.72) & (a[..., :3].max(2) > 150)
            a[pink] = (*s["glow"][key], 110)
            one = Image.fromarray(a, "RGBA")
        kind, name = key.split("/", 1)
        if kind == "new":
            print(f"{key}: {title} yerini bekliyor")
            continue
        if kind == "ui":
            for old in (ASSETS / "Interface").glob(f"{name}.*"):
                old.unlink()
            fit(one, s.get("size", SMALL)).save(ASSETS / "Interface" / f"{name}.webp", lossless=True, quality=100, method=6)
        else:
            old = atlas.m["sprites"].get(key)
            tall = even * one.height if even else rest[1] if len(rest) > 1 else old[4] * (old[7] if len(old) > 7 else 1) if old else 48 * one.height / max(one.size)
            put = fit(one, max(8, tall * DENSE * max(one.size) / one.height) if kind != "i" else s.get("size", SMALL))
            atlas.set(key, put, tall / put.height, s.get("group", "props"), s.get("anchor"), trunk(one) if s.get("trunk") else None)
        print(f"{key}: {title} yerine kondu")
    atlas.save()


# 8 yön: 0 ön, saat yönünün tersine 45 derecelik adımlar (2 sağa, 4 arka, 6 sola). Çaprazlar ön ve arka görünüşün yarım dönüşüdür.
TURNS = {1: ("Front", 45), 3: ("Back", -45), 5: ("Back", 45), 7: ("Front", -45)}
GREY = (200, 200, 200)


def views(src, name, folder):
    """Ön ve arka, dönüş için 1024'lük gri kareye konur; hepsi aynı boyda, ayakları aynı çizgide durur."""
    s = next(x for part in table()["parts"] for x in part["sheets"] if x["name"] == name)
    folder = Path(folder)
    folder.mkdir(parents=True, exist_ok=True)
    parts = dict(zip(("Front", "Right", "Back", "Top"), split(cut(native(Image.open(src)), s["back"], False), 2, 2)))
    tall = max(parts[k].height for k in ("Front", "Right", "Back"))
    for view, im in parts.items():
        im.save(folder / f"{view}.png")
        if view == "Top":
            continue
        if abs(im.height - tall) > tall * 0.06:
            print(f"UYARI: {view} boyu {im.height}, öbürleri {tall}: görünüşler aynı ölçekte değil")
        k = max(1, min(880 // tall, 880 // im.width))
        square = Image.new("RGB", (1024, 1024), GREY)
        big = im.resize((im.width * k, im.height * k), 0)
        square.paste(big, ((1024 - big.width) // 2, 952 - big.height), big)
        square.save(folder / f"{view}_Square.png")
    for turn, (view, angle) in TURNS.items():
        print(f"yön {turn}: {view}_Square.png kamerası {angle:+d} derece dönsün, sonuç Turn_{turn}.png")


def steps(src, name, folder):
    """Kareler hücresinden değil ortak ölçekten okunur; her satırda ayak çizgisi ve gövdenin ortası sabit kalır, yürürken kaymaz."""
    s = next(x for part in table()["parts"] for x in part["sheets"] if x["name"] == name)
    folder = Path(folder)
    folder.mkdir(parents=True, exist_ok=True)
    im = Image.open(src).convert("RGB")
    if im.width != im.height:
        # ölçü kare resimde yapılır: eksik yan zemin rengiyle dolar
        side = max(im.size)
        square = Image.new("RGB", (side, side), im.getpixel((2, 2)))
        square.paste(im, (0, 0))
        im = square
    page = cut(native(im), s["back"], False)
    cells = list(split(page.crop(page.getbbox()), 3, 4))
    if any(c is None for c in cells):
        sys.exit("On iki çizimin hepsi bulunamadı")
    wide, tall = max(c.width for c in cells) + 8, max(c.height for c in cells) + 8
    for i, im in enumerate(cells):
        a = np.asarray(im)[..., 3] > 0
        body = a[: max(1, im.height * 2 // 3)].sum(0)
        middle = round((body * np.arange(im.width)).sum() / max(1, body.sum()))
        frame = Image.new("RGBA", (wide * 2, tall))
        frame.paste(im, (wide - middle, tall - im.height), im)
        frame.save(folder / f"{('Right', 'Front', 'Back')[i // 4]}_{i % 4}.png")
    print(f"12 kare: {wide}x{tall}")


def scene(src, name, layer):
    """Sinema resmi küçük piksele indirilmez, 2-4K kalır; katmanın macenta zemini saydam olur, kenarına karışan pembe ayrılır."""
    im = Image.open(src).convert("RGB")
    if im.width < 2560:
        print(f"UYARI: en {im.width}, 2560 ya da 3840 beklenir")
    if im.width > 3200:
        im = im.resize((3200, round(im.height * 3200 / im.width)), Image.LANCZOS)
    a = np.asarray(im).astype(np.float32)
    stain = np.clip((np.minimum(a[..., 0], a[..., 2]) - a[..., 1]) / 255, 0, 1)
    free = np.abs(a - np.array(BACK["magenta"][1], np.float32)).max(2) < 60
    if free.mean() > 0.02:
        # yalnız zemine komşu iki piksel yumuşar: resmin kendi moru ve pembesi silinmez
        near = free.copy()
        for _ in range(2):
            near[1:] |= near[:-1].copy(); near[:-1] |= near[1:].copy(); near[:, 1:] |= near[:, :-1].copy(); near[:, :-1] |= near[:, 1:].copy()
        alpha = np.where(free, 0, np.where(near, 1 - stain, 1))
        a = np.where((near & ~free)[..., None], np.clip((a - stain[..., None] * np.array(BACK["magenta"][1])) / np.maximum(1 - stain[..., None], 0.05), 0, 255), a)
        im = Image.fromarray(np.dstack([a, alpha * 255]).round().astype(np.uint8), "RGBA")
    im.save(ASSETS / "Opening" / f"{name}_{layer}.webp", quality=92, method=6)
    print(f"Opening/{name}_{layer}.webp {im.size}")


def lift(im):
    """Dönmüş resmi düz zemininden ayırır: köşeden başlayıp zemine benzeyen her yeri siler."""
    p = np.asarray(im.convert("RGB")).astype(np.float32)
    far = np.abs(p - np.median(p[:24, :24].reshape(-1, 3), 0)).max(2)
    alpha = np.where(reach(far < 26), 0, 255).astype(np.uint8)
    out = Image.fromarray(np.dstack([p.astype(np.uint8), alpha]), "RGBA")
    return out.crop(out.getbbox())


def match(im, tone):
    """Dönüşte kayan rengi aslına çeker: her kanalın ortalaması ve yayılımı eşitlenir."""
    a, b = (np.asarray(x).astype(np.float32) for x in (im, tone))
    p, q = a[a[..., 3] > 0][:, :3], b[b[..., 3] > 0][:, :3]
    a[..., :3] = np.clip((a[..., :3] - p.mean(0)) * np.clip(q.std(0) / (p.std(0) + 1), 0.8, 1.25) + q.mean(0), 0, 255)
    return Image.fromarray(a.round().astype(np.uint8), "RGBA")


def turns(folder):
    folder = Path(folder)
    own = {k: Image.open(folder / f"{k}.png").convert("RGBA") for k in ("Front", "Right", "Back")}
    tall = own["Front"].height
    out = {0: own["Front"], 2: own["Right"], 4: own["Back"], 6: own["Right"].transpose(Image.FLIP_LEFT_RIGHT)}
    # çaprazda beklenen en: ön en ile yan derinliğin 45 derecedeki izi
    wide = (own["Front"].width + own["Right"].width) * 0.7071
    for turn, (view, _) in TURNS.items():
        one = match(lift(Image.open(next(folder.glob(f"Turn_{turn}.*")))), own[view])
        one = one.resize((max(1, round(one.width * tall / one.height)), tall), Image.BOX)
        a = np.asarray(one).copy()
        a[..., 3] = np.where(a[..., 3] > 127, 255, 0)
        out[turn] = Image.fromarray(a, "RGBA")
        k = one.width / wide
        print(f"yön {turn}: en beklenenin %{k * 100:.0f}'i", "" if 0.6 < k < 1.15 else "UYARI: siluet tutmuyor, yeniden döndür")
    cell = max(o.width for o in out.values()) + 8
    board = Image.new("RGBA", (cell * 8, tall + 8))
    for turn, im in sorted(out.items()):
        im.save(folder / f"Way_{turn}.png")
        board.paste(im, (cell * turn + (cell - im.width) // 2, 4 + tall - im.height), im)
    board.save(folder / "Eight.png")


def list_(part=""):
    for k, v in sorted(Atlas().m["sprites"].items()):
        if part in k:
            print(f"{k}  {v[3]}x{v[4]}")


def drop(*keys):
    a = Atlas()
    for k in keys:
        a.drop(k)
    a.save()


if __name__ == "__main__":
    jobs = {"drop": drop, "interface": interface, "sprite": sprite, "ground": ground, "sheet": sheet, "document": document, "views": views, "moves": steps, "scene": scene, "turns": turns, "list": list_}
    if len(sys.argv) < 2 or sys.argv[1] not in jobs:
        sys.exit(__doc__)
    jobs[sys.argv[1]](*sys.argv[2:])
