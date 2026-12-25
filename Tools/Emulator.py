#!/usr/bin/env python3
"""Oyunu emülatörde oynatır, ekran görüntülerini ve sorunları toplar (GitHub Actions'ta çalışır).

  python3 Tools/Emulator.py play <apk> <single|pair|offline> [dil] [dakika]   deneme oyuncusu baştan sona oynar
  python3 Tools/Emulator.py release <apk> [abi]        telefona inen APK'nın kendisi uçak kipinde açılıp oynanır
  python3 Tools/Emulator.py screens <apk> [dil]        bütün ekranlar sırayla açılır (hazır yanıtlarla, sunucusuz)
  python3 Tools/Emulator.py publish <klasör> <dal>     görüntüleri ayrı bir dala koyar (telefondan bakılabilsin)

API ortam değişkeni verilirse emülatörü de kurar ve açar: API=24 CPU=x86 IMAGE=google_apis MEMORY=2048

Çıktı: Results klasörü; özet Results/Report.txt içinde. SORUN, COKME ve HATA satırları düzeltilecek şeylerdir.
"""
import os, re, struct, subprocess, sys, tempfile, threading, time
from pathlib import Path

PKT = "com.zenvex.online"
ACT = f"{PKT}/.MainActivity"
OUT = Path("Results")
kilit = threading.Lock()
# avdmanager ile emulator aynı klasöre baksın
os.environ.setdefault("ANDROID_AVD_HOME", str(Path.home() / ".android/avd"))
os.environ["PATH"] += os.pathsep + os.path.join(os.environ.get("ANDROID_HOME", ""), "platform-tools")
hata = []


def yaz(s):
    if "SORUN" in s or "COKME" in s:
        hata.append(s[:300])
    with kilit:
        OUT.mkdir(parents=True, exist_ok=True)
        with open(OUT / "Report.txt", "a") as f:
            f.write(s + "\n")
        print(s, flush=True)


def adb(*a, c="emulator-5554", t=90, ikili=False):
    try:
        r = subprocess.run(["adb", "-s", c, *a], capture_output=True, timeout=t)
        return r.stdout if ikili else (r.stdout + (r.stderr if a[0] == "install" else b"")).decode(errors="replace")
    except subprocess.TimeoutExpired:
        return b"" if ikili else ""


def sh(*a, **k):
    return adb("shell", *a, **k)


def gunluk(*adlar):
    """Android 7 günlük adlarını virgülle birleşik kabul etmiyor"""
    return [x for a in adlar for x in ("-b", a)]


def dosya_adi(s):
    """görüntü adı: "yalniz_lobi" → "Yalniz_Lobi" """
    return "_".join(w[:1].upper() + w[1:] for w in re.sub(r"[^\w.-]+", "_", s.strip()).split("_") if w)


def cek(ad, c="emulator-5554"):
    b = adb("exec-out", "screencap", "-p", c=c, ikili=True)
    if len(b) > 1000:
        OUT.mkdir(parents=True, exist_ok=True)
        (OUT / f"{dosya_adi(ad)}.png").write_bytes(b)
    return len(b)


def hazirla(apk, c="emulator-5554", abi=""):
    """uyarı kutuları ve sistem canlandırmaları kapalı, APK kurulu"""
    adb("wait-for-device", c=c, t=300)
    for k in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale", "anr_show_background"):
        sh("settings", "put", "global", k, "0", c=c)
    sh("settings", "put", "secure", "immersive_mode_confirmations", "confirmed", c=c)
    sh("settings", "put", "global", "hide_error_dialogs", "1", c=c)
    for _ in range(4):   # açılıştan hemen sonra paket hizmeti bir kez daha başlayabiliyor
        if "package:" in sh("pm", "path", "android", c=c):
            r = adb("install", "-r", "-g", *(["--abi", abi] if abi else []), str(apk), c=c, t=400).strip()
            if "Success" in r:
                break
            yaz("kurulum yeniden denenecek: " + r[-160:])
        else:
            r = "paket hizmeti hazır değil"
        time.sleep(20)
    yaz(f"{c} Android {sh('getprop', 'ro.build.version.release', c=c).strip()} (API {sh('getprop', 'ro.build.version.sdk', c=c).strip()}) "
        f"işlemci {sh('getprop', 'ro.product.cpu.abilist', c=c).strip()}")
    yaz("kurulum: " + r[-300:])
    if "Success" not in r:
        hata.append("kurulmadı: " + r[-200:])
        return False
    yaz("oyunun işlemci türü: " + (re.search(r"primaryCpuAbi=(\S+)", sh("dumpsys", "package", PKT, c=c)) or ["", "?"])[1])
    return True


def baslaticiyi_kapat(c="emulator-5554"):
    # yavaş emülatörde ana ekran uygulaması donup "yanıt vermiyor" kutusunu oyunun üstünde bırakıyor
    for p in ("com.google.android.apps.nexuslauncher", "com.android.launcher3"):
        sh("am", "force-stop", p, c=c)
    sh("am", "broadcast", "-a", "android.intent.action.CLOSE_SYSTEM_DIALOGS", c=c)


def emulator_ac(ad="first", port=5554):
    """istenen Android sürümünün görüntüsünü indirir, sanal telefonu kurar ve açılmasını bekler"""
    ev, env = Path(os.environ["ANDROID_HOME"]), os.environ
    api, cpu, image = env["API"], env.get("CPU", "x86_64"), env.get("IMAGE", "google_apis")
    paket, sdk = f"system-images;android-{api};{image};{cpu}", str(ev / "cmdline-tools/latest/bin/sdkmanager")
    if ad == "first":
        subprocess.run("""echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules >/dev/null
            sudo udevadm control --reload-rules; sudo udevadm trigger --name-match=kvm""", shell=True)
        for _ in range(3):   # indirme arada yarım kalabiliyor
            if subprocess.run([sdk, "emulator", "platform-tools", paket], input=b"y\n" * 20, stdout=subprocess.DEVNULL).returncode == 0:
                break
    Path(env["ANDROID_AVD_HOME"]).mkdir(parents=True, exist_ok=True)
    subprocess.run([str(ev / "cmdline-tools/latest/bin/avdmanager"), "create", "avd", "--force", "-n", ad, "--package", paket, "--device", "pixel_6"],
                   input=b"no\n", check=True)
    p = subprocess.Popen([str(ev / "emulator/emulator"), "-avd", ad, "-port", str(port), "-no-window", "-gpu", "swiftshader_indirect", "-no-snapshot",
                      "-noaudio", "-no-boot-anim", "-memory", env.get("MEMORY", "4096")], stdout=open(f"/tmp/{ad}.log", "w"), stderr=subprocess.STDOUT)
    c = f"emulator-{port}"
    for _ in range(200):
        if p.poll() is not None:
            break
        if sh("getprop", "sys.boot_completed", c=c).strip() == "1":
            time.sleep(10)
            sh("input", "keyevent", "82", c=c)
            return
        time.sleep(3)
    print(open(f"/tmp/{ad}.log").read()[-3000:])
    sys.exit(f"emülatör açılmadı: {paket}")


def ag(acik, c="emulator-5554"):
    for n in ("wifi", "data"):
        sh("svc", n, "enable" if acik else "disable", c=c)


# ------------------------------------------------------------------ görüntüleri dala koy
def publish(klasor, dal):
    src = Path(klasor)
    if not src.is_dir():
        print("görüntü yok:", src)
        return
    env, git = os.environ, ["git", "-c", "user.name=zenvex-ci", "-c", "user.email=zenvex-ci@users.noreply.github.com"]
    with tempfile.TemporaryDirectory() as d:
        L = sorted(p for p in src.rglob("*") if p.is_file() and (p.suffix == ".png" or p.name == "Report.txt"))
        for p in L:
            q = Path(d) / p.relative_to(src)
            q.parent.mkdir(parents=True, exist_ok=True)
            q.write_bytes(p.read_bytes())
        (Path(d) / "Readme.md").write_text(f"# {dal}\n\nDerleme: {env.get('GITHUB_SHA', '')}\n\n" +
                                           "\n".join(f"- [{p.relative_to(src)}](<{p.relative_to(src)}>)" for p in L if p.suffix == ".png") + "\n")
        for k in (["init", "-q", "-b", dal], ["add", "-A"], ["commit", "-qm", f"Ekran görüntüleri ({env.get('GITHUB_SHA', '')[:7]})"]):
            subprocess.run(git + k, cwd=d, check=True)
        url = f"https://x-access-token:{env['GITHUB_TOKEN']}@github.com/{env['GITHUB_REPOSITORY']}.git"
        r = subprocess.run(git + ["push", "-q", "--force", url, dal], cwd=d, capture_output=True)
        if r.returncode:
            sys.exit(f"{dal} dalına konamadı")


# ------------------------------------------------------------------ deneme oyuncusu (Test_Player.kt)
def play(apk, sen, dil="tr", dk=""):
    dk = dk or ("4" if sen == "pair" else "12")
    if sen == "pair":
        emulator_ac("second", 5556)
    cihazlar = [("emulator-5554", {"single": "tek", "offline": "yalniz"}[sen])] if sen != "pair" else [("emulator-5554", "a"), ("emulator-5556", "b")]

    def baslat(c, rol):
        yaz(sh("am", "start", "-W", "-n", ACT, "--es", "deneme", rol, "--es", "lang", dil, "--es", "dakika", dk,
               "--es", "tohum", "7" if rol != "b" else "11", c=c).strip().replace("\n", " · "))

    def istek(c, ne):
        yaz(f"[{c}] istek: {ne}")
        p = ne.split()
        if p[0] in ("ag_kapat", "ag_ac"):
            ag(p[0] == "ag_ac", c)
        elif p[0] == "arka":
            sh("input", "keyevent", "KEYCODE_HOME", c=c); time.sleep(float(p[1]))
            sh("am", "start", "-n", ACT, c=c)

    def izle(c, rol, sure):
        p = subprocess.Popen(["adb", "-s", c, "logcat", "-v", "time", *gunluk("main", "system", "crash", "events")], stdout=subprocess.PIPE)
        sayac = threading.Timer(sure, p.kill); sayac.daemon = True; sayac.start()
        bitti = False
        for b in p.stdout:
            s = b.decode(errors="replace").rstrip()
            if "ZXDEMO" in s and "ready " in s:
                threading.Thread(target=cek, args=(s.split("ready ", 1)[1], c)).start()
            elif "ZXDENEME" in s:
                m = s.split("):", 1)[-1].strip()
                if m.startswith("ISTEK "):
                    threading.Thread(target=istek, args=(c, m[6:])).start()
                else:
                    yaz(f"[{s[6:14]} {rol}] {m}")
                if m == "bitti":
                    bitti = True
                    break
            elif re.search(r"am_anr|am_crash|FATAL|Fatal signal|panicked|am_kill|lowmemorykiller|OutOfMemory|am_proc_died|kare hatas", s) \
                    and re.search("zenvex|AndroidRuntime|libc|DEBUG", s):
                yaz(f"[{s[6:14]} {rol}] COKME {s[:400]}")
        p.kill()
        if not bitti:
            yaz(f"[{rol}] SORUN senaryo {sure} sn'de bitmedi")
            cek(f"{rol}_takildi", c)
        yaz(f"== bellek {rol}\n" + "\n".join(sh("dumpsys", "meminfo", PKT, c=c).splitlines()[:50]))

    for c, _ in cihazlar:
        if not hazirla(apk, c):
            return
        if sen == "offline":
            istek(c, "ag_kapat")
    time.sleep(15)
    isler = []
    for c, rol in cihazlar:
        baslaticiyi_kapat(c)
        adb("logcat", "-b", "all", "-c", c=c)
        t = threading.Thread(target=izle, args=(c, rol, int(dk) * 60 + 1500)); t.start(); isler.append(t)
        time.sleep(1)
        baslat(c, rol)
    for t in isler:
        t.join()
    if sen == "offline":
        # uygulama öldürülüp yeniden açılır: kayıt sürmeli
        c = cihazlar[0][0]
        sh("am", "force-stop", PKT, c=c); time.sleep(3)
        adb("logcat", "-b", "all", "-c", c=c)
        t = threading.Thread(target=izle, args=(c, "devam", 240)); t.start(); time.sleep(1)
        baslat(c, "devam")
        t.join()


# ------------------------------------------------------------------ yayın APK'sı
def release(apk, abi=""):
    """Yayın sürümünde deneme kodu yoktur; dokunuşlar yatay ekranın oranlarıyla yapılır, ekranın geldiği renkten anlaşılır."""
    ag(False)
    if not hazirla(apk, abi=abi):
        return
    m = re.search(r"(\d+)x(\d+)", sh("wm", "size")); W, H = sorted((int(m[1]), int(m[2])), reverse=True)

    def dok(x, y): sh("input", "tap", str(int(W * x)), str(int(H * y)))

    def renk(x, y):
        b = adb("exec-out", "screencap", ikili=True)
        w, h = struct.unpack("<II", b[:8])
        i = len(b) - w * h * 4 + (int(h * y) * w + int(w * x)) * 4   # başlık Android sürümüne göre 12 ya da 16 bayt
        return tuple(b[i:i + 3])

    def bekle(ad, x, y, uygun, sure=150, bas=None):
        son = time.time() + sure
        while True:
            try:
                p = renk(x, y)
            except (struct.error, IndexError):
                p = (0, 0, 0)
            if len(p) == 3 and uygun(*p):
                yaz(f"[{ad}] geldi, renk {p}"); return True
            if time.time() > son:
                yaz(f"[{ad}] GELMEDİ, renk {p}"); hata.append(f"{ad} gelmedi"); return False
            if bas:
                dok(*bas)   # ağır emülatörde kart geç gelir: gelene kadar aynı yere basılır
            time.sleep(3)

    surecler = set()

    def an(ad):
        n = cek("release_" + ad)
        pid = sh("pidof", PKT).strip() or (re.search(rf"\n\S+\s+(\d+).*{PKT}\s", "\n" + sh("ps") + "\n") or ["", ""])[1]
        surecler.update(pid.split())
        yaz(f"[{ad}] süreç {pid or 'YOK'} · görüntü {n // 1024} KB")
        if not pid:
            hata.append(f"{ad}: oyun kapandı")

    yesil = lambda r, g, b: g > 95 and g > r + 15 and g > b + 40      # aydınlık OYNA düğmesi (pencere açıkken karanlık)
    kirmizi = lambda r, g, b: r > 150 and g < 120 and b < 120          # oyundaki can çubuğu
    baslaticiyi_kapat()
    adb("logcat", "-b", "all", "-c")
    yaz(sh("am", "start", "-W", "-n", ACT).strip().replace("\n", " · "))
    time.sleep(60); an("01_open")
    for _ in range(5):
        if "Application Not Responding" in sh("dumpsys", "window", "windows"):
            baslaticiyi_kapat(); time.sleep(3)
        dok(0.42, 0.6); time.sleep(4); sh("input", "text", "Deneme"); time.sleep(3)
        sh("input", "keyevent", "66"); time.sleep(8)
        if yesil(*renk(0.93, 0.66)):
            break
    bekle("lobi", 0.93, 0.66, yesil); an("02_lobby")
    dok(0.85, 0.632)
    time.sleep(15); an("03_controls")
    bekle("oyun", 0.12, 0.069, kirmizi, bas=(0.5, 0.81)); time.sleep(4)
    for i in range(6):
        sh("input", "swipe", *(str(int(v)) for v in (W * 0.12, H * 0.8, W * (0.17 if i % 2 else 0.08), H * 0.66, 4000)))
        for _ in range(4):
            dok(0.86, 0.78)
    an("04_play")
    sh("input", "keyevent", "KEYCODE_HOME"); time.sleep(6)
    sh("am", "start", "-n", ACT); bekle("dönüş", 0.12, 0.069, kirmizi); an("05_return")
    sh("am", "force-stop", PKT); time.sleep(3)
    sh("am", "start", "-W", "-n", ACT); time.sleep(20)
    bekle("yeniden açılış: ad sorulmaz, lobi gelir", 0.93, 0.66, yesil); an("06_reopen")
    dok(0.85, 0.632); bekle("yeniden oyun", 0.12, 0.069, kirmizi); time.sleep(5); an("07_play_again")
    # lobi ile oyun arasında gidiş geliş: çizim yüzeyi her seferinde silinip yeniden açılır, kapanma en çok burada olur
    surec = lambda: sh("pidof", PKT).strip() or (re.search(rf"\n\S+\s+(\d+).*{PKT}\s", "\n" + sh("ps") + "\n") or ["", ""])[1]
    ilk = surec()
    for k in range(5):
        dok(0.81, 0.083); time.sleep(2.5); dok(0.502, 0.756); time.sleep(1)
        bekle(f"lobiye dönüş {k + 1}", 0.93, 0.66, yesil, 60)
        dok(0.85, 0.632); time.sleep(2)
        bekle(f"oyuna giriş {k + 1}", 0.12, 0.069, kirmizi, 60); time.sleep(2)
        if surec() != ilk:
            hata.append(f"lobi-oyun gidiş gelişinde kapandı: {k + 1}"); break
    an("08_after_trips")
    kayit = adb("logcat", "-d", "-v", "time", *gunluk("main", "system", "crash"), t=120)
    if len(kayit) < 2000:
        hata.append("sistem günlüğü okunamadı")   # boş günlük "temiz" sayılmasın
    # yalnız oyunun kendi süreçleri: emülatördeki başka uygulamaların hataları karışmasın
    bizim = set(re.findall(rf"Start proc (\d+):{PKT}", kayit)) | surecler
    satirlar = [x for x in kayit.splitlines() if (m := re.search(r"\(\s*(\d+)\):", x)) and (m[1] in bizim or PKT in x or "/DEBUG" in x)]
    for i, s in enumerate(satirlar):
        if "FATAL EXCEPTION" in s or "Fatal signal" in s or "ANR in" in s or "UnsatisfiedLinkError" in s:
            hata.append(s.strip()[:260])
            yaz("çökme:\n" + "\n".join(x[:240] for x in satirlar[i:i + 60]))


# ------------------------------------------------------------------ bütün ekranlar (Demo)
def screens(apk, dil="tr"):
    if not hazirla(apk):
        return
    time.sleep(20)
    baslaticiyi_kapat()
    sh("am", "start", "-W", "-n", ACT); time.sleep(12); cek("lobby")
    sh("am", "force-stop", PKT)
    adb("logcat", "-b", "all", "-c")
    p = subprocess.Popen(["adb", "logcat", "-v", "brief", "-s", "ZXDEMO:I"], stdout=subprocess.PIPE)
    son = threading.Timer(600, p.kill); son.daemon = True; son.start()
    yaz(sh("am", "start", "-W", "-n", ACT, "--ez", "demo", "true", "--es", "lang", dil).strip().replace("\n", " · "))
    n = 0
    for b in p.stdout:
        s = b.decode(errors="replace")
        if "ready " in s:
            cek("screen_" + s.split("ready ", 1)[1]); n += 1
        elif " done" in s:
            break
    p.kill()
    yaz(f"{n} ekran açıldı")
    if n < 24:
        cek("screens_stopped"); hata.append(f"tur eksik: {n} ekran")
    # ilk kurulum açılışı: her seferinde veri silinir, kaçında takıldığı sayılır
    kotu = 0
    for _ in range(5):
        sh("pm", "clear", PKT); adb("logcat", "-b", "all", "-c")
        sh("am", "start", "-W", "-n", ACT); time.sleep(14)
        kotu += bool(re.search(rf"am_(anr|crash).*{PKT}", adb("logcat", "-b", "all", "-d")))
    yaz(f"temiz ilk açılış: 5 denemede {kotu} takılma")


if __name__ == "__main__":
    is_, *a = sys.argv[1:] or [""]
    if is_ not in ("play", "release", "screens", "publish"):
        sys.exit(__doc__)
    if is_ != "publish":
        a[0] = str(next(iter(sorted(Path().glob(a[0]))), a[0]))
        if os.environ.get("API"):
            emulator_ac()
    globals()[is_](*a)
    if is_ != "publish":
        yaz("SONUÇ: " + ("temiz" if not hata else "HATA\n" + "\n".join(dict.fromkeys(hata[:30]))))
    # uzun turun bulguları görüntülerle okunur; yayın APK'sı ve ekran turu eksikse iş kırmızı olur
    sys.exit(1 if hata and is_ != "play" else 0)
