#!/usr/bin/env python3
"""Emülatör(ler)de deneme oyuncusunu çalıştırır (Deneme.kt), ekran görüntülerini, kareleri ve sorunları toplar.

  python3 tools/deneme/emulator.py <apk> <çıktı klasörü> <senaryo: tek|ikili|yalniz> [dil] [dakika]

Arka uç (arka_uc.py calis) ve oyun sunucusu önceden çalışıyor olmalı. `ikili` 5554 ve 5556 numaralı iki emülatör ister.
`yalniz` çevrimdışı sürümdür: arka uç yok, uçak kipinde oynanır; sonunda uygulama öldürülür, yeniden açılıp kaydın sürdüğüne bakılır.
"""
import os, re, subprocess, sys, threading, time
from pathlib import Path

APK, OUT, SEN = sys.argv[1], Path(sys.argv[2]), sys.argv[3]
DIL = sys.argv[4] if len(sys.argv) > 4 else "tr"
DK = sys.argv[5] if len(sys.argv) > 5 else ("4" if SEN == "ikili" else "12")
PKT = "com.zenvex.online"
OUT.mkdir(parents=True, exist_ok=True)
rapor = open(OUT / "rapor.txt", "w", buffering=1)
kilit = threading.Lock()


def yaz(s):
    with kilit:
        rapor.write(s + "\n")
        print(s, flush=True)


def adb(cihaz, *a, t=60, ikili=False):
    try:
        r = subprocess.run(["adb", "-s", cihaz, *a], capture_output=True, timeout=t)
        return r.stdout if ikili else r.stdout.decode(errors="replace")
    except subprocess.TimeoutExpired:
        return b"" if ikili else ""


def baslat(cihaz, rol):
    return adb(cihaz, "shell", "am", "start", "-W", "-n", f"{PKT}/.MainActivity", "--es", "deneme", rol, "--es", "lang", DIL, "--es", "dakika", DK,
               "--es", "tohum", "7" if rol != "b" else "11")


def istek(cihaz, ne):
    yaz(f"[{cihaz}] istek: {ne}")
    p = ne.split()
    if p[0] == "ag_kapat":
        adb(cihaz, "shell", "svc", "wifi", "disable"); adb(cihaz, "shell", "svc", "data", "disable")
    elif p[0] == "ag_ac":
        adb(cihaz, "shell", "svc", "wifi", "enable"); adb(cihaz, "shell", "svc", "data", "enable")
    elif p[0] == "arka":
        adb(cihaz, "shell", "input", "keyevent", "KEYCODE_HOME"); time.sleep(float(p[1]))
        adb(cihaz, "shell", "am", "start", "-n", f"{PKT}/.MainActivity")


def izle(cihaz, rol, sure):
    # "yanıt vermiyor", çökme ve deneme satırları
    p = subprocess.Popen(["adb", "-s", cihaz, "logcat", "-v", "time", "-b", "main,system,crash,events"], stdout=subprocess.PIPE)
    son = time.time() + sure
    sayac = threading.Timer(sure, p.kill); sayac.daemon = True; sayac.start()  # süre dolmadan bittiyse beklemesin
    bitti = False
    ham = open(OUT / f"logcat_{rol}.txt", "w")
    for b in p.stdout:
        s = b.decode(errors="replace").rstrip()
        if "ZXDEMO" in s and "ready " in s:
            n = re.sub(r"[^\w.-]+", "_", s.split("ready ", 1)[1].strip())
            def cek(n=n):
                png = adb(cihaz, "exec-out", "screencap", "-p", ikili=True)
                if len(png) > 1000:
                    (OUT / f"{n}.png").write_bytes(png)
            threading.Thread(target=cek).start()
        elif "ZXDENEME" in s:
            m = s.split("):", 1)[-1].strip()
            if m.startswith("ISTEK "):
                threading.Thread(target=istek, args=(cihaz, m[6:])).start()
            else:
                yaz(f"[{s[6:14]} {rol}] {m}")
            if m == "bitti":
                bitti = True
                break
        elif re.search(r"am_anr|am_crash|FATAL|Fatal signal|panicked|am_kill|lowmemorykiller|OutOfMemory|am_proc_died|kare hatas", s) and ("zenvex" in s or "AndroidRuntime" in s or "libc" in s or "DEBUG" in s):
            yaz(f"[{s[6:14]} {rol}] COKME {s[:400]}")
        if re.search(r"zenvex|ZX|AndroidRuntime|DEBUG  |libc    ", s):
            ham.write(s + "\n")
        if time.time() > son:
            break
    p.kill()
    if not bitti:
        yaz(f"[{rol}] SORUN senaryo {sure} sn'de bitmedi")
        png = adb(cihaz, "exec-out", "screencap", "-p", ikili=True)
        (OUT / f"{rol}_takildi.png").write_bytes(png)
        yaz(adb(cihaz, "shell", "dumpsys", "activity", "activities")[:0] + adb(cihaz, "shell", "ps", "-A", "-o", "PID,RSS,NAME")[-600:])
    yaz(f"== bellek {rol}\n" + "\n".join(adb(cihaz, "shell", "dumpsys", "meminfo", PKT).splitlines()[:50]))


cihazlar = [("emulator-5554", SEN)] if SEN != "ikili" else [("emulator-5554", "a"), ("emulator-5556", "b")]
for c, _ in cihazlar:
    adb(c, "wait-for-device", t=300)
    for k in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        adb(c, "shell", "settings", "put", "global", k, "0")
    adb(c, "shell", "settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
    adb(c, "shell", "settings", "put", "global", "hide_error_dialogs", "1")
    yaz(f"{c}: " + adb(c, "install", "-r", "-g", APK, t=300).strip()[-60:])
    if SEN == "yalniz":
        istek(c, "ag_kapat")
        yaz("ağ: " + adb(c, "shell", "ping", "-c", "1", "-W", "2", "8.8.8.8").strip()[-90:])
time.sleep(15)
for c, _ in cihazlar:
    # yavaş emülatörde ana ekran uygulaması donup kutusunu oyunun üstünde bırakıyordu
    adb(c, "shell", "am", "force-stop", "com.google.android.apps.nexuslauncher")
    adb(c, "shell", "am", "broadcast", "-a", "android.intent.action.CLOSE_SYSTEM_DIALOGS")
sure = int(DK) * 60 + 1500
isler = []
for c, r in cihazlar:
    adb(c, "logcat", "-b", "all", "-c")
    t = threading.Thread(target=izle, args=(c, r, sure)); t.start(); isler.append(t)
    time.sleep(1)
    yaz(baslat(c, r).strip().replace("\n", " · "))
for t in isler:
    t.join()
if SEN == "yalniz":
    c = cihazlar[0][0]
    adb(c, "shell", "am", "force-stop", PKT); time.sleep(3)
    adb(c, "logcat", "-b", "all", "-c")  # ilk turun satırları yeniden okunup görüntülerin üstüne yazılmasın
    t = threading.Thread(target=izle, args=(c, "devam", 240)); t.start(); time.sleep(1)
    yaz(baslat(c, "devam").strip().replace("\n", " · "))
    t.join()
