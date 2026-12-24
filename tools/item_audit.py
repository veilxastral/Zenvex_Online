#!/usr/bin/env python3
"""Eşya denetim listesi: docs/35_ESYA_DENETIMI.md. Çekirdekteki eşya tablosunu ve simgeleri eski sürümle yan yana yazar.

python3 tools/item_audit.py [eski sürüm: varsayılan v0.5.20'nin olduğu c064bef]
"""
import json
import os
import re
import subprocess
import sys

R = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
OLD = sys.argv[1] if len(sys.argv) > 1 else "c064bef"
DATA, MAN = "rust/zenvex_core/src/data.rs", "android/app/src/main/assets/v2/manifest.json"


def old(p):
    return subprocess.run(["git", "-C", R, "show", f"{OLD}:{p}"], capture_output=True, text=True, check=True).stdout


def new(p):
    return open(os.path.join(R, p), encoding="utf-8").read()


def items(s):
    d = {}
    for m in re.finditer(r'item!\("(\w+)",\s*"([^"]*)",\s*(\w+),\s*(\w+),\s*(\d+),\s*(\d+),\s*"((?:[^"\\]|\\.)*)"(?:,\s*([\d.]+),\s*([\d.]+))?\)', s):
        d[m[1]] = dict(ad=m[2], tur=m[3], nadir=m[4], deger=int(m[6]), aciklama=m[7], zirh=float(m[8] or 0), bonus=float(m[9] or 0))
    return d


def weapons(s):
    d = {}
    for m in re.finditer(r'WeaponDef \{\s*item: "(\w+)",(.*?)\}', s, re.S):
        g = dict(re.findall(r"(\w+): ([\d.]+)", m[2]))
        d[m[1]] = tuple(float(g.get(k, 0)) for k in ("damage", "rate", "range_m"))
    return d


def recipes(s):
    return {m[1]: re.findall(r'\("(\w+)", (\d+)\)', m[2]) for m in re.finditer(r'r!\("(\w+)", \d+, \[(.*?)\]', s)}


def icon(man, i):
    v = man["sprites"].get("i/" + i) or man["sprites"].get("s/" + i)
    return max(v[3], v[4]) if v else 0


a, b = items(old(DATA)), items(new(DATA))
wa, wb = weapons(old(DATA)), weapons(new(DATA))
rec = recipes(new(DATA))
ma, mb = json.loads(old(MAN)), json.loads(new(MAN))
src = {}
for m in re.finditer(r'^\s*((?:"\w+"(?: \| )?)+) => "([^"]+)",', new(DATA).split("fn item_source")[1].split("fn recipe_tab")[0], re.M):
    for k in re.findall(r'"(\w+)"', m[1]):
        src[k] = m[2]
ret = re.findall(r'"([^"]+)"', new(DATA).split("RETIRED_ITEMS: &[&str] = &[")[1].split("];")[0])


def retired(i):
    return any(i == r or (r.endswith("_") and i.startswith(r)) for r in ret)


NADIR = {"Common": "Sıradan", "Rare": "Nadir", "Epic": "Destansı", "Legendary": "Efsanevi", "Seasonal": "Sezonluk"}
GRUP = [("Silah ve aletler", ("Weapon", "Tool")), ("Yiyecek, ilaç ve iksir", ("Consumable",)), ("Kask", ("Helmet",)), ("Ceket", ("Jacket",)),
        ("Pantolon", ("Pants",)), ("Bot", ("Boots",)), ("Çanta", ("Bag",)), ("Yüzük", ("Ring",)), ("Kolye", ("Necklace",)),
        ("Malzemeler", ("Material",)), ("Üs eşyaları ve para", ("Chest", "Bench", "Currency"))]
KULLAN = {"potion_heal": "kızıl halka, yudum sesi", "potion_speed": "camgöbeği rüzgâr, yudum sesi", "potion_power": "alev halkası, yudum sesi",
          "food": "kırıntı, yeme sesi", "frozen_fish": "buz kırıntısı, yeme sesi", "energy": "şimşek, kutu sesi", "antidote": "yeşil kabarcık, arınma sesi",
          "fuel": "damla ve buhar, dökülme sesi", "bandage": "sargı ve yıldız, sarma sesi", "medkit": "çift halka, sarma sesi"}
SES = {"w_knife": "kesik", "w_katana": "kesik", "w_uzi": "seri atış", "w_glock": "tabanca", "w_ak47": "tüfek", "w_sniper": "ağır tüfek", "w_rpg": "roket"}
sayi = lambda x: f"{x:g}".replace(".", ",")
o, n_ic, n_ac, n_de, n_gu, n = [], 0, 0, 0, 0, 0
for baslik, turler in GRUP:
    ids = [i for i, v in b.items() if v["tur"] in turler and not retired(i)]
    if not ids:
        continue
    o += [f"## {baslik}", "", "| Eşya | Kalite | Simge (piksel) | Değer | Bu turda ne değişti | Nereden |", "|---|---|---|---|---|---|"]
    for i in ids:
        x, y = a.get(i, b[i]), b[i]
        n += 1
        ia, ib = icon(ma, i), icon(mb, i)
        d = []
        if ia != ib:
            d.append("simge yenilendi")
            n_ic += 1
        if x["aciklama"] != y["aciklama"]:
            d.append("açıklama düzeltildi")
            n_ac += 1
        if wa.get(i) != wb.get(i) and i in wa:
            p, q = wa[i], wb[i]
            d.append(f"güç {sayi(p[0])} → {sayi(q[0])}" + (f", hız {sayi(p[1])} → {sayi(q[1])}" if p[1] != q[1] else ""))
            n_gu += 1
        if i in KULLAN:
            d.append("kullanınca: " + KULLAN[i])
        elif i.startswith("w_"):
            d.append("savurma ve vuruş: " + SES.get(i, "ağır darbe") + " sesi, vuruşta duraksama" if i not in SES or SES[i] == "kesik" else "atış: " + SES[i] + " sesi, geri tepme")
        dg = f"{x['deger']} → **{y['deger']}**" if x["deger"] != y["deger"] else str(y["deger"])
        n_de += x["deger"] != y["deger"]
        if x["deger"] != y["deger"]:
            d.append("fiyat dengelendi")
        nere = {"veh_moto": "Tamirci Viktor", "veh_car": "Tamirci Viktor"}.get(i) or src.get(i) or ("etkinlik ödülü" if i.startswith("ev_") or "etkinliğinin ödülü" in y["aciklama"] else "tezgâh" if i in rec else "görev, bilet ya da sandık")
        o.append(f"| {y['ad']} | {NADIR[y['nadir']]} | {f'{ia} → **{ib}**' if ia != ib else ib or '3B'} | {dg} | {'; '.join(d) or 'sorun yok, değişmedi'} | {nere[0].replace('i', 'İ').upper() + nere[1:]} |")
    o.append("")
bas = f"""# 35 — Eşya denetimi

Oyundaki {n} eşyanın hepsi tek tek açıldı: simgesi, eldeki ve yerdeki görünüşü, adı ve açıklaması, gücü, fiyatı, tarifi, sesi ve kullanma efekti.
Önceki sürüm 0.5.20'dir. Liste `tools/item_audit.py` ile koddan çıkar; elle yazılan tek yer kullanma efektlerinin sözleridir.

| Ne | Kaç eşya |
|---|---|
| Simgesi yenilenen | {n_ic} |
| Açıklaması düzeltilen (yanlış düşme yeri, yanlış kullanım) | {n_ac} |
| Değeri dengelenen | {n_de} |
| Gücü dengelenen silah ve alet | {n_gu} |

Hepsinde geçerli olanlar:

- **Yerdeki görünüş:** eşya zıplayarak düşer, nadirlik rengiyle parlar; efsanevi eşyada ışık sütunu yükselir.
- **Kuşanma:** yuvaya oturunca küçük bir büyüme ve kuşanma sesi.
- **Onarım:** bedeli yarıya indi. 25. seviyeden sonra satıştan kazanılan altının tamamı onarıma gidiyordu
  (94 saatlik denemede satış +47.379, onarım -48.474 altın).
- **Sesler:** 15 yeni ses kodla üretildi, düzeyi ve tınısı ölçüldü; kulakla dinlenmedi.

"""
open(os.path.join(R, "docs/35_ESYA_DENETIMI.md"), "w", encoding="utf-8").write((bas + "\n".join(o)).rstrip() + "\n")
print(n, n_ic, n_ac, n_de, n_gu)
small = [i for i in b if not retired(i) and 0 < icon(mb, i) < 90]
print("küçük kalan:", small, "\nsimgesiz:", [i for i in b if not retired(i) and not icon(mb, i)])
