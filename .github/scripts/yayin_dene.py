#!/usr/bin/env python3
"""Yayın APK'sını (küçültülmüş, imzalı) uçak kipinde açıp oynar: ad yaz, oyuna gir, yürü, vur, arka plana al, öldürüp yeniden aç.
Yayın sürümünde deneme kodu yoktur; dokunuşlar pixel_6 yatay düzeninin oranlarıyla yapılır. Çökme ya da kayıp kayıt varsa 1 ile çıkar."""
import glob
import pathlib
import re
import struct
import subprocess
import sys
import time

PKT = "com.zenvex.online"
OUT = pathlib.Path("artifacts"); OUT.mkdir(exist_ok=True)
rapor, hata = [], []


def yaz(s):
    rapor.append(s); print(s, flush=True)
    (OUT / "rapor.txt").write_text("\n".join(rapor) + "\n")


def adb(*a, t=90, ikili=False):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, timeout=t).stdout
    except subprocess.TimeoutExpired:
        r = b""
    return r if ikili else r.decode(errors="replace")


def sh(*a, **k): return adb("shell", *a, **k)


def cek(ad):
    b = adb("exec-out", "screencap", "-p", ikili=True)
    if len(b) > 1000:
        (OUT / f"yayin_{ad}.png").write_bytes(b)
    canli = sh("pidof", PKT).strip()
    yaz(f"[{ad}] süreç {canli or 'YOK'} · görüntü {len(b) // 1024} KB")
    if not canli:
        hata.append(f"{ad}: oyun kapandı")


def renk(x, y):
    """ekranın o oranındaki piksel (r, g, b)"""
    b = adb("exec-out", "screencap", ikili=True)
    w, h = struct.unpack("<II", b[:8])
    bas = len(b) - w * h * 4   # Android sürümüne göre 12 ya da 16 baytlık başlık
    i = bas + (int(h * y) * w + int(w * x)) * 4
    return tuple(b[i:i + 3])


def bekle(ad, x, y, uygun, sure=90, bas=None):
    """Beklenen ekran gelene kadar bekler; gelmezse deneme kalır (yalnız çökmemiş olmak yetmez)"""
    son = time.time() + sure
    while True:
        p = renk(x, y)
        if uygun(*p):
            yaz(f"[{ad}] geldi, renk {p}"); return True
        if time.time() > son:
            yaz(f"[{ad}] GELMEDİ, renk {p}"); hata.append(f"{ad} gelmedi"); return False
        if bas: dok(*bas)  # ağır emülatörde kart geç gelir: gelene kadar aynı yere basılır
        time.sleep(3)


YESIL = lambda r, g, b: g > 95 and g > r + 15 and g > b + 40   # aydınlık OYNA düğmesi (pencere açıkken karanlık)
KIRMIZI = lambda r, g, b: r > 150 and g < 120 and b < 120       # oyundaki can çubuğu
sh("settings", "put", "global", "hide_error_dialogs", "1")
sh("settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
sh("svc", "wifi", "disable"); sh("svc", "data", "disable")
apk = glob.glob("dist/*.apk")[0]
yaz("kur: " + adb("install", "-r", "-g", apk, t=300).strip()[-60:])
m = re.search(r"(\d+)x(\d+)", sh("wm", "size")); W, H = sorted((int(m[1]), int(m[2])), reverse=True)
dok = lambda x, y: sh("input", "tap", str(int(W * x)), str(int(H * y)))
kay = lambda x, y, x2, y2, ms: sh("input", "swipe", *(str(int(v)) for v in (W * x, H * y, W * x2, H * y2, ms)))
adb("logcat", "-b", "all", "-c")
yaz(sh("am", "start", "-W", "-n", f"{PKT}/.MainActivity").strip().replace("\n", " · "))
time.sleep(60); cek("01_acilis")
for _ in range(4):
    # yavaş emülatörde sistemin kendi "Pixel Launcher isn't responding" kutusu dokunuşları yutar: başlatıcıyı kapatıp yeniden denenir
    if "Application Not Responding" in sh("dumpsys", "window", "windows"):
        sh("am", "force-stop", "com.google.android.apps.nexuslauncher"); time.sleep(3)
    dok(0.42, 0.6); time.sleep(4); sh("input", "text", "Deneme"); time.sleep(3)
    sh("input", "keyevent", "66"); time.sleep(6)
    if YESIL(*renk(0.93, 0.66)): break
cek("02_ad")
bekle("lobi", 0.93, 0.66, YESIL); cek("03_lobi")
dok(0.85, 0.632)
time.sleep(15); cek("04_oyun")
# ilk girişteki "Kontroller" kartı: Anladım
bekle("oyun", 0.12, 0.069, KIRMIZI, bas=(0.5, 0.81)); time.sleep(4)
dok(0.5, 0.9); time.sleep(2)
for i in range(6):
    kay(0.12, 0.8, 0.12 + (0.05 if i % 2 else -0.04), 0.66, 4000)
    for _ in range(4):
        dok(0.86, 0.78)
cek("05_oynanis")
sh("input", "keyevent", "KEYCODE_HOME"); time.sleep(6)
sh("am", "start", "-n", f"{PKT}/.MainActivity"); bekle("dönüş", 0.12, 0.069, KIRMIZI); cek("06_donus")
sh("am", "force-stop", PKT); time.sleep(3)
sh("am", "start", "-W", "-n", f"{PKT}/.MainActivity"); time.sleep(20)
bekle("yeniden açılış: ad sorulmaz, lobi gelir", 0.93, 0.66, YESIL); cek("07_yeniden_acilis")
dok(0.85, 0.632); bekle("yeniden oyun", 0.12, 0.069, KIRMIZI); time.sleep(5); cek("08_yeniden_oyun")
g = adb("logcat", "-d", "-v", "time", "-b", "main,system,crash", t=120)
(OUT / "logcat.txt").write_text(g[-3_000_000:])
for s in g.splitlines():
    if "FATAL EXCEPTION" in s or "Fatal signal" in s or (PKT in s and "ANR in" in s) or "UnsatisfiedLinkError" in s:
        hata.append(s.strip()[:220])
yaz("SONUÇ: " + ("temiz" if not hata else "HATA\n" + "\n".join(hata[:30])))
sys.exit(1 if hata else 0)
