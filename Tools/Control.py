"""Kontrol: oyun hiç kurulmadan aynı emülatör görüntüsünde kaç yerel çökme olur?"""
import re, sys, time
sys.path.insert(0, "Tools")
import Emulator as E
E.emulator_ac()
E.yaz(f"sayfa boyu {E.sh('getconf', 'PAGE_SIZE').strip()} · {E.sh('getprop', 'ro.build.fingerprint').strip()}")
E.adb("logcat", "-b", "all", "-c")
for k in range(10):
    for a in ("com.android.settings/.Settings", "com.google.android.apps.photos/.home.HomeActivity"):
        E.sh("am", "start", "-W", "-n", a); time.sleep(20)
        E.sh("input", "swipe", "500", "1600", "500", "500", "300"); time.sleep(5)
    E.sh("input", "keyevent", "KEYCODE_HOME"); time.sleep(5)
g = E.adb("logcat", "-d", "-v", "time", *E.gunluk("main", "system", "crash"), t=120)
c = list(dict.fromkeys(x[:230] for x in g.splitlines() if "Fatal signal" in x))
E.yaz(f"KONTROL günlük {len(g)//1024} KB · yerel çökme {len(c)}")
for x in c: E.yaz("KONTROL " + x)
