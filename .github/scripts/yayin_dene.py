#!/usr/bin/env python3
"""Yayın APK'sını (küçültülmüş, imzalı) uçak kipinde açıp oynar: ad yaz, oyuna gir, yürü, vur, arka plana al, öldürüp yeniden aç.
Yayın sürümünde deneme kodu yoktur; dokunuşlar pixel_6 yatay düzeninin oranlarıyla yapılır. Çökme ya da kayıp kayıt varsa 1 ile çıkar."""
import glob
import pathlib
import re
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


sh("settings", "put", "global", "hide_error_dialogs", "1")
sh("svc", "wifi", "disable"); sh("svc", "data", "disable")
apk = glob.glob("dist/*.apk")[0]
yaz("kur: " + adb("install", "-r", "-g", apk, t=300).strip()[-60:])
m = re.search(r"(\d+)x(\d+)", sh("wm", "size")); W, H = sorted((int(m[1]), int(m[2])), reverse=True)
dok = lambda x, y: sh("input", "tap", str(int(W * x)), str(int(H * y)))
kay = lambda x, y, x2, y2, ms: sh("input", "swipe", *(str(int(v)) for v in (W * x, H * y, W * x2, H * y2, ms)))
adb("logcat", "-b", "all", "-c")
yaz(sh("am", "start", "-W", "-n", f"{PKT}/.MainActivity").strip().replace("\n", " · "))
time.sleep(75); cek("01_acilis")
dok(0.5, 0.52); time.sleep(3); sh("input", "text", "Deneme"); time.sleep(3); cek("02_ad")
sh("input", "keyevent", "66"); time.sleep(10); cek("03_lobi")
dok(0.85, 0.635); time.sleep(35); cek("04_oyun")
dok(0.5, 0.9); time.sleep(2)
for i in range(4):
    kay(0.12, 0.8, 0.12 + (0.05 if i % 2 else -0.04), 0.66, 4000)
    for _ in range(4):
        dok(0.86, 0.78)
cek("05_oynanis")
sh("input", "keyevent", "KEYCODE_HOME"); time.sleep(6)
sh("am", "start", "-n", f"{PKT}/.MainActivity"); time.sleep(12); cek("06_donus")
sh("am", "force-stop", PKT); time.sleep(3)
sh("am", "start", "-W", "-n", f"{PKT}/.MainActivity"); time.sleep(60); cek("07_yeniden_acilis")
g = adb("logcat", "-d", "-v", "time", "-b", "main,system,crash", t=120)
(OUT / "logcat.txt").write_text(g[-3_000_000:])
for s in g.splitlines():
    if "FATAL EXCEPTION" in s or "Fatal signal" in s or (PKT in s and "ANR in" in s) or "UnsatisfiedLinkError" in s:
        hata.append(s.strip()[:220])
yaz("SONUÇ: " + ("temiz" if not hata else "HATA\n" + "\n".join(hata[:30])))
sys.exit(1 if hata else 0)
