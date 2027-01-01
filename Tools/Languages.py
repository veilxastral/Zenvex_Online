#!/usr/bin/env python3
"""Oyunun metinlerini toplar ve çevirileri dil dosyalarına ekler.

  python3 Tools/Languages.py                          Tools/Language_Catalog.json yenilenir, dil başına eksikler yazılır
  python3 Tools/Languages.py add <dil> <dosya> [...]  satırları "<sıra> <çeviri>" olan dosya eklenir (sıra: katalogdaki yer,
                                                      satır sonu "\\n"); {0} gibi yer tutucuları eksik olan satır reddedilir

Kaynak dil Türkçe; anahtar metnin kendisidir. Değişken içeren metinler şablona çevrilir:
  Kotlin  "Seviye $lv Gerekli"      → "Seviye {0} Gerekli"
  Rust    format!("{n}× {} satıldı") → "{0}× {1} satıldı"
  SQL     raise exception 'Yetersiz altın (% gerekli)' → "Yetersiz altın ({0} gerekli)"
Uygulama çalışırken ekrana gelen metin önce birebir, olmazsa şablonlarla eşleştirilir (Device.kt, I18n).
"""
import glob
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "Android/Main/Assets/Languages")
CATALOG = os.path.join(ROOT, "Tools/Language_Catalog.json")
LANGS = {"en": "English", "es": "Spanish", "pt": "Portuguese", "ru": "Russian", "de": "German", "fr": "French", "it": "Italian", "id": "Indonesian", "ar": "Arabic"}
TR = "çğıöşüâîûÇĞİÖŞÜÂÎÛ"


# çevrilmeyenler: dil adları (her dil kendi adıyla görünür), protokol başlıkları, iç adlar
SKIP = {
    "%.1f ms", "ekran kartı açılamadı", "uygun çizim düzeni yok", "çizim bağlamı kurulamadı", "çizim yüzeyi açılamadı",
    "Öğretici kapatıldı", "ilk kare çizilemedi", "yüzey kapatılamadı", "Çizim sayfası açılamadı: {0}",
    "Zenvex Online {0} ({1}) · Android {2} ({3}) · {4} {5} · {6}", "low memory", "native crash", "not responding", "resource limit", "stopped by the system", "could not start", "{0}\n{1} · {2} ({3}/{4}) · {5} MB, {6} MB\n{7}\n{8}{9}",
    "Türkçe", "English", "Español", "Português (Brasil)", "Русский", "Deutsch", "Français", "Italiano",
    "Bahasa Indonesia", "العربية", "Authorization", "Bearer {0}", "%.2f Mr", "Zenvex Online", "Zenvex",
    "Material", "Consumable", "Ammo", "Weapon", "Helmet", "Jacket", "Boots", "Bag", "Cloak", "Ring", "Necklace",
    "Pants", "Chest", "Currency", "Tool",
    # sahne çizelgesinin komutları ve sınama yazıları
    "%.2f kg", "ateş", "ağaç", "göl", "kişi", "söz", "yürü", "ışık", "eksik sözcük", "arayüzün yüzeyi yeniden açılıyor", "çizim yüzeyi bağlanamadı", "çizimi olmayan nesne: {0}", "sahne adı yok", "sözün süresi yok", "zaman geri gidiyor", "başlık", "başlık boş", "kapı", "çocuk", "Gölü", "Şelale", "Eaquel Studios", "Presents",
    # açılışın katman adları
    "Camp", "Dawn", "Far", "Fire", "Gate", "Hero", "Hills", "Mid", "Near", "Sky", "Cells", "Cordon", "Green", "Hospital", "Map", "Walkers", "haberin iki satırı olmalı",
}


def translatable(s: str) -> bool:
    if s.strip() in SKIP:
        return False
    # sahne kimlikleri: tek sözcük, küçük harf
    if re.fullmatch(r"[a-zçğıöşü_{}0-9]+", s) and (s.endswith(("_giriş", "_bitiş", "_affı")) or s in ("uyanış", "fısıltı", "arşiv", "arınma", "iyileştir")):
        return False
    # hile/test komutları ve biçim kalıpları (oyuncuya gösterilmez)
    if re.match(r"^(spawn|item|tp|vehicle|points|level|gold|gem|dog|shot failed)\b", s.strip()) or s.strip() in ("dd.MM HH:mm", "dd.MM.yyyy HH:mm") or s.startswith("bot {0},"):
        return False
    if s.startswith(("Scenes.txt", "bilinmeyen ", "sayı değil", "HTTP/1.1", "\"liga\"")) or "zenvex_server" in s or "API_KEY" in s:
        return False
    core = re.sub(r"\{\d+\}", "", s).strip()
    letters = re.findall(r"[A-Za-zÇĞİÖŞÜçğıöşü]", core)
    if len(letters) < 2:
        return False
    if any(c in TR for c in core):
        return True
    if re.fullmatch(r"[a-z0-9_./:\-#%]+", core):  # kimlik, yol, anahtar
        return False
    if re.search(r"https?://|\.png|\.webp|\.json|zx_|^[a-z]+_[a-z_]+$", core):
        return False
    if " " in core and re.search(r"[A-Za-z]{2}", core):
        return True
    return bool(re.fullmatch(r"[A-ZÇĞİÖŞÜ][a-zçğıöşü]{2,}[.!?]?", core))


# Sunucunun (SQL) parçalı kurduğu metinler (posta, klan kaydı, ünvanlar) ve süzgeçten kaçan kısa etiketler; {n} değişken parçadır
SERVER_TEXTS = r"""
Hoş geldin!
Zenvex Online'a hoş geldin. Başlangıç hediyen ekte.
Sistem
Destek
Mağaza
Yönetici
Tamirci Viktor
Klan Ligi
Haftalık Klan Ödülü · #{0}
Klanın geçen hafta {0}. oldu! En çok katkı verenlerden birisin. Elmaslar hesabına bağlıdır.
Klan Daveti
{0} seni klanına davet etti. Klan ekranındaki Davetler bölümünden katılabilirsin.
Klan Deposundan
{0} gönderdi
{0} Hazır!
Aracın hazır. Anahtarı çantana al, kullanınca aracın yanına gelir. Bozulursa bana getir, onarırım.
Klan Seviye {0}: {1}
Klanın {0}. seviyeye ulaştı! Ödülün hesabına bağlıdır, takas edilemez. Üye sınırı: {1}.
{0} — Günlük Ödül
{0} günlük ödül
Destek Talebin #{0} ({1})
{0}: {1}. Sıra!
{0}: İlk 10
{0}: İlk 100
{0} etkinliğini {1}. sırada bitirdin ({2} puan). Ödülün: {3} (30 gün), {4} elmas ve 30 gün takabileceğin "{5}" unvanı. Tebrikler!
{0} etkinliğini {1}. sırada bitirdin. Ödülün: 300 elmas, 5 titan parçası, 5 güç iksiri, 10 ilk yardım.
{0} etkinliğini {1}. sırada bitirdin. Ödülün: 100 elmas ve 5 ilk yardım.
{0} klanı kurdu
{0} klana katıldı
{0} klandan ayrıldı
{0}, {1} adlı üyeyi klandan attı
{0}, {1} adlı üyeyi {2} yaptı
{0} depoya {1} altın yatırdı
{0} depoya {1}× {2} bıraktı
{0}, {1} adlı üyeye depodan {2}× {3} gönderdi
{0}, {1} adlı üyenin susturmasını kaldırdı
{0}, {1} adlı üyeyi {2} susturdu
5 dakika
1 saat
6 saat
24 saat
{0} Kralı
{0} Şampiyonu
{0} Savaşçısı
{0} Devlet Üssü {1}'ü ele geçirdi
Devlet Üssü {0} kaybedildi: {1} aldı
Klan {0}. seviyeye ulaştı ({1})
{0} Hasar güçlendirmesini {1}. seviyeye çıkardı
{0} Tecrübe güçlendirmesini {1}. seviyeye çıkardı
{0} Hız güçlendirmesini {1}. seviyeye çıkardı
Haftalık klan ligi: {0}. sıra! Ödüller en aktif 10 üyeye gönderildi
Klan görevi bitti: 1000 zombi. Ödül: 5.000 Klan XP
Klan görevi bitti: 50.000 XP. Depoya 2.000 altın geldi
Klan görevi bitti: 10 aktif üye. Depoya 5 Can İksiri geldi
Üye
Kıdemli Üye
Yardımcı Lider
Lider
Kamp Ateşi
Barınak
Karakol
Sığınak
Kale
Hisar
Lejyon
Hanedan
Efsane
# Kısa etiketler (süzgeç kimlik sanıp atlıyor)
Adet: {0}
Al
ANAHTAR
Anahtar:
Bekle…
Bitimine: {0}
Can: {0}
Durum:
Hepsi: {0}
KARAKTERLER
Kalan: {0}
NPC'ler
Neden: {0}
OYNA
Sahibi: {0}
Sv {0}
TAKAS
Yenilenmeye: {0}
{0} Av
{0} teklifi
Bu metnin bağlayıcı dili Türkçedir.
# ekranda birleşen parçalar, mağaza ürünleri, sıralama unvanları
Çantada {0}
{0} oyuncu
g
Sunucu #{0} => {1}
Seviye Şampiyonu
Seviye Ustası
İlk 10
Aylık Kart
Haftalık Kart
Avuç Dolusu Elmas
Elmas Kesesi
Elmas Kasası
Elmas Hazinesi
Ejder Hazinesi
Başlangıç Paketi
Gelişim Paketi
Savaş Paketi
"""


# ---------------------------------------------------------------- Kotlin
def kotlin_strings(src: str):
    """Kotlin dizgelerini şablonlarıyla döndürür (iç içe ${ "…" } ifadeleri dahil)."""
    out = []
    i, n = 0, len(src)
    while i < n:
        c = src[i]
        if src.startswith("//", i):
            j = src.find("\n", i)
            i = n if j < 0 else j
            continue
        if src.startswith("/*", i):
            j = src.find("*/", i + 2)
            i = n if j < 0 else j + 2
            continue
        if src.startswith('"""', i):
            j = src.find('"""', i + 3)
            i = n if j < 0 else j + 3
            continue
        if c == "'":
            # karakter sabiti
            j = i + 1
            while j < n and src[j] != "'":
                j += 2 if src[j] == "\\" else 1
            i = j + 1
            continue
        if c == '"':
            text, k, i = [], 0, i + 1
            while i < n and src[i] != '"':
                ch = src[i]
                if ch == "\\":
                    nxt = src[i + 1]
                    text.append({"n": "\n", "t": "\t", '"': '"', "\\": "\\", "$": "$", "'": "'"}.get(nxt, nxt))
                    i += 2
                    continue
                if ch == "$" and i + 1 < n and src[i + 1] == "{":
                    depth, j = 1, i + 2
                    while j < n and depth:
                        if src[j] == "{":
                            depth += 1
                        elif src[j] == "}":
                            depth -= 1
                        elif src[j] == '"':
                            # iç dizge
                            j += 1
                            while j < n and src[j] != '"':
                                j += 2 if src[j] == "\\" else 1
                        j += 1
                    text.append("{%d}" % k)
                    k += 1
                    i = j
                    continue
                if ch == "$" and i + 1 < n and (src[i + 1].isalpha() or src[i + 1] == "_"):
                    j = i + 1
                    while j < n and (src[j].isalnum() or src[j] == "_"):
                        j += 1
                    text.append("{%d}" % k)
                    k += 1
                    i = j
                    continue
                text.append(ch)
                i += 1
            i += 1
            out.append("".join(text))
            continue
        i += 1
    return out


# ---------------------------------------------------------------- Rust
def rust_strings(src: str):
    src = re.sub(r"^( *)#\[cfg\(test\)\]\n(?:\1[^\n]*\n|\n)*?\1\}\n", "", src, flags=re.M)  # sınama modülleri oyuncuya görünmez
    src = re.sub(r'(?<!\w)r#".*?"#', "", src, flags=re.S)  # ham dizgeler (SQL, JSON)
    out = []
    for m in re.finditer(r'(?<![A-Za-z0-9_])(r#)?"((?:[^"\\]|\\.)*)"', src):
        if m.group(1):
            continue
        s = m.group(2)
        s = s.replace("\\n", "\n").replace('\\"', '"').replace("\\\\", "\\")
        k = [0]

        def ph(mm):
            if mm.group(0) in ("{{", "}}"):
                return mm.group(0)[0]
            r = "{%d}" % k[0]
            k[0] += 1
            return r

        s = re.sub(r"\{\{|\}\}|\{[^{}]*\}", ph, s)
        out.append(s)
    # satır sonu yorumları içindeki dizgeler de toplanabilir; çevirisi zararsız
    return out


# ---------------------------------------------------------------- SQL (sunucu hata metinleri)
def sql_strings(src: str):
    out = []
    for m in re.finditer(r"raise exception\s+'((?:[^']|'')*)'", src, re.I):
        s = m.group(1).replace("''", "'")
        if s.startswith("HILE|"):
            s = s[5:]
        k = [0]

        def ph(mm):
            r = "{%d}" % k[0]
            k[0] += 1
            return r

        out.append(re.sub(r"%", ph, s))
    # posta metinleri: "-- i18n: Yeni Etkinlik: {0}" satırları (sunucu metni parçalı kurar)
    out += [m.group(1).strip() for m in re.finditer(r"^-- i18n: (.+)$", src, re.M)]
    return out


def path(lang):
    return os.path.join(OUT, LANGS[lang] + ".json")


def load(lang):
    return json.load(open(path(lang), encoding="utf-8")) if os.path.exists(path(lang)) else {}


def add(lang, files):
    ph = re.compile(r"\{\d+\}")
    keys, have, bad, added = json.load(open(CATALOG, encoding="utf-8")), load(lang), 0, 0
    for f in files:
        for n, line in enumerate(open(f, encoding="utf-8"), 1):
            idx, _, text = line.rstrip("\n").partition(" ")
            if not idx:
                continue
            k, v = keys[int(idx)], text.replace("\\n", "\n").strip()
            if sorted(ph.findall(k)) != sorted(ph.findall(v)):
                print(f"{f}:{n}: yer tutucu uyuşmuyor: {k!r} → {v!r}")
                bad += 1
                continue
            have[k] = v
            added += 1
    have = {k: have[k] for k in sorted(have) if k in set(keys)}
    json.dump(have, open(path(lang), "w", encoding="utf-8"), ensure_ascii=False, indent=0, sort_keys=True)
    print(f"{lang}: +{added}, hatalı {bad}, toplam {len(have)}/{len(keys)}")
    return 1 if bad else 0


def main():
    found = set()
    for f in glob.glob(os.path.join(ROOT, "Android/Main/Kotlin/*.kt"), recursive=True):
        src = open(f, encoding="utf-8").read()
        src = re.sub(r"object AssetName \{.*?\n\}|val (?:FILES|LANGUAGES) = (?:linkedM|m)apOf\(.*?\n    \)|val (?:PICTURES|SPEAKERS) = .*", "", src, flags=re.S)  # dosya adları, metin değil
        found.update(kotlin_strings(src))
    for f in glob.glob(os.path.join(ROOT, "Rust/Core/*.rs")) + glob.glob(os.path.join(ROOT, "Rust/Server/*.rs")):
        if "Test" in os.path.basename(f):  # deneme botu: oyuncuya görünmez
            continue
        found.update(rust_strings(open(f, encoding="utf-8").read()))
    found.update(sql_strings(open(os.path.join(ROOT, "Database/Schema.sql"), encoding="utf-8").read()))
    for f in glob.glob(os.path.join(ROOT, "Database/Functions/*.ts")):
        found.update(m.group(1) for m in re.finditer(r'error:\s*"([^"]+)"', open(f, encoding="utf-8").read()))
    extra = {x.strip() for x in SERVER_TEXTS.split("\n") if x.strip() and not x.startswith("#")}
    # oyun içi sahnelerin konuşmaları: "saniye söz kişi süre metin" (kişi "-" ya da "?" ise anlatıcıdır)
    for line in open(os.path.join(ROOT, "Rust/Core/Scenes.txt"), encoding="utf-8"):
        head = re.match(r"[\d.]+\s+başlık\s+[\d.]+\s+(.+)", line)
        if head and head[1].strip() != "ZENVEX ONLINE":
            extra.add(head[1].strip())
        said = re.match(r"[\d.]+\s+söz\s+(.+?)\s+[\d.]+\s+(.+)", line)
        if said:
            extra.update(t.strip() for t in said.groups() if len(t.strip()) > 1)
    # ilk açılış bilgilendirmesi ve yasal sayfa başlıkları (sayfaların kendisi yalnız Türkçe)
    legal = json.load(open(os.path.join(ROOT, "Android/Main/Assets/Legal_Texts.json"), encoding="utf-8"))
    for line in legal["notice"]:
        extra.add(re.sub(r"\{\{\w+\}\}", "{0}", line.removeprefix("- ")))
    pages = legal["pages"].values() if isinstance(legal["pages"], dict) else legal["pages"]
    extra.update(p["title"] for p in pages)
    # çalışma anında baştaki/sondaki boşluklar ayrı tutulur; anahtar kırpılmış metindir
    # açılışın konuşmaları ve başlıkları 50 dilde ses paketlerindedir (Assets/Voices)
    with open(os.path.join(ROOT, "Android/Main/Assets/Voices/Turkish.pack"), "rb") as pack:
        words = json.loads(pack.read(int.from_bytes(pack.read(4), "big")))
    spoken = {r["key"] for r in words["lines"]} | {w for w in words["words"] if w.isupper()}
    shots = {"Back", "Cast", "Depth", "Polis", "Road", "Studio", "Miracle", "Hospital", "Change", "General", "Silence", "Camp", "Gate", "Dawn", "çekim", "şimşek", "müzik", "yağmur", "bulanık", "tüp", "eksik sayı", "Ses paketi açılamadı: {0}"}
    keys = sorted(({s.strip() for s in found if translatable(s)} | extra) - spoken - shots - {"", "Sounds"})  # Sounds: klasör adı
    os.makedirs(OUT, exist_ok=True)
    json.dump(keys, open(CATALOG, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
    for lang in LANGS:
        have = load(lang)
        missing = [i for i, k in enumerate(keys) if k not in have]
        print(f"{lang}: {len(have)} çevrili, {len(missing)} eksik")
        for i in missing if lang == "en" else ():
            print(f"  {i} {keys[i]!r}")
    print(f"toplam {len(keys)} metin")


if __name__ == "__main__":
    sys.exit(add(sys.argv[2], sys.argv[3:]) if sys.argv[1:2] == ["add"] else main())
