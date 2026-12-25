"""Lobi ile oyun arasında tekrar tekrar gidip gelir; kapanırsa izi yazar."""
import re, sys, time
sys.path.insert(0, "Tools")
import Emulator as E
apk = sys.argv[1]
E.emulator_ac()
import pathlib
if not E.hazirla(pathlib.Path(apk)): sys.exit("kurulmadı")
sh, yaz = E.sh, E.yaz
W, H = 2400, 1080
dok = lambda x, y: sh("input", "tap", str(int(W * x)), str(int(H * y)))
pid = lambda: sh("pidof", E.PKT).strip() or (re.search(rf"\n\S+\s+(\d+).*{E.PKT}\s", "\n" + sh("ps") + "\n") or ["", ""])[1]
def renk(x, y):
    import struct
    try:
        b = E.adb("exec-out", "screencap", ikili=True); w, h = struct.unpack("<II", b[:8])
        k = len(b) - w * h * 4 + (int(h * y) * w + int(w * x)) * 4
        return tuple(b[k:k + 3])
    except Exception:
        return (0, 0, 0)
lobi = lambda: (lambda r, g, b: g > 95 and g > r + 15 and g > b + 40)(*renk(.93, .66))
oyun = lambda: (lambda r, g, b: r > 150 and g < 120 and b < 120)(*renk(.12, .069))
def bekle(f, ad, n=60, bas=None):
    for _ in range(n):
        if f(): return True
        if bas: dok(*bas)
        time.sleep(1.5)
    yaz(f"GELMEDİ {ad}"); E.cek("no_" + ad); return False
E.baslaticiyi_kapat(); E.adb("logcat", "-b", "all", "-c")
sh("am", "start", "-W", "-n", E.ACT); time.sleep(50)
for _ in range(5):
    dok(.42, .6); time.sleep(4); sh("input", "text", "Deneme"); time.sleep(3); sh("input", "keyevent", "66"); time.sleep(8)
    if lobi(): break
bekle(lobi, "lobi"); dok(.85, .632); time.sleep(15); bekle(oyun, "oyun", bas=(.5, .81)); time.sleep(5)
k0 = 0
for k in range(int(sys.argv[2])):
    yaz(f'tur {k} {time.strftime("%H:%M:%S")}'); p = pid()
    dok(.81, .083); time.sleep(2.5)
    if k == 0: E.cek("menu")
    dok(.502, .756); time.sleep(1)
    bekle(lobi, f"lobi_{k}", 25); a = pid()
    if a != p: k0 += 1; yaz(f"KAPANDI lobiye dönüşte {k}: {p} -> {a or 'yok'}"); sh("am", "start", "-W", "-n", E.ACT); time.sleep(12); bekle(lobi, "lobi_yeni")
    p = pid(); dok(.85, .632); time.sleep(2)
    bekle(oyun, f"oyun_{k}", 25); time.sleep(3); a = pid()
    if a != p: k0 += 1; yaz(f"KAPANDI oyuna girişte {k}: {p} -> {a or 'yok'}"); sh("am", "start", "-W", "-n", E.ACT); time.sleep(12); bekle(lobi, "lobi_yeni"); dok(.85, .632); bekle(oyun, "oyun_yeni"); time.sleep(3)
g = E.adb("logcat", "-d", "-v", "time", *E.gunluk("main", "system", "crash"), t=120).splitlines()
for i, s in enumerate(g):
    if "Fatal signal" in s or "FATAL EXCEPTION" in s: yaz("HATA " + s[:200])
for s in g:
    if "zapat" in s or "kapatılamadı" in s or "zenvex  " in s: yaz("NOT " + s[:200])
n = 0
for s in g:
    if "/DEBUG" in s and (" pc " in s or "signal " in s or "name:" in s) and n < 60: yaz(s[18:200]); n += 1
yaz(f"SONUÇ: {k0} kapanma")
sys.exit(1 if k0 else 0)
