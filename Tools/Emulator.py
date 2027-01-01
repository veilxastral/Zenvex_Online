#!/usr/bin/env python3
"""Telefona inen APK'yı emülatörde dışarıdan oynatır, ekran görüntülerini ve sorunları toplar (GitHub Actions).

  python3 Tools/Emulator.py play <apk> [abi]          ilk açılıştan oyuna, arka plan, kapatıp açma, gidiş geliş
  python3 Tools/Emulator.py opening <apk>             ilk açılış baştan sona: stüdyo kartı, yangın gecesi, Kök Kapısı, ad
  python3 Tools/Emulator.py tour <apk>                lobi ve oyun içindeki bütün pencereler, dünyada dövüş
  python3 Tools/Emulator.py maps <apk>                bütün bölgelerin süsleri ve büyük şelale
  python3 Tools/Emulator.py forest <apk>              Başlangıç Ormanı'nın her yeri, köprüden geçiş, harita
  python3 Tools/Emulator.py nature <apk>              emülatörün saatini değiştirip dört mevsimi, geceyi, havayı ve gölü görüntüler
  python3 Tools/Emulator.py guide <apk>               yeni oyuncunun yolu: bandaj üretilir, oyun kapatılıp açılır, rehberin adımları oynanır
  python3 Tools/Emulator.py story <apk>               her patronun ve hikâye sahnesinin olduğu yerde oyuna girer, dövüşür, görüntüler
  python3 Tools/Emulator.py long <apk>                yarım saat aralıksız oynar; bellek büyüyorsa ya da oyun kapanıyorsa durur
  python3 Tools/Emulator.py update <apk>              yayındaki sürümü kurup oynar, üstüne yenisini kurar: kayıt açılmalı
  python3 Tools/Emulator.py publish <klasör> <dal>    görüntüleri ayrı bir dala koyar (telefondan bakılabilsin)

API ortam değişkeni emülatörü de kurar: API=24 CPU=x86 IMAGE=google_apis MEMORY=2048 LOCALE=tr-TR
Çıktı: Results klasörü; özet Results/Report.txt.
"""
import json, math, os, re, struct, subprocess, sys, tempfile, time, urllib.request
import xml.etree.ElementTree as E
from pathlib import Path

PKT = "com.zenvex.online"
ACT = f"{PKT}/.MainActivity"
OUT = Path("Results")
# avdmanager ile emulator aynı klasöre baksın
os.environ.setdefault("ANDROID_AVD_HOME", str(Path.home() / ".android/avd"))
os.environ["PATH"] += os.pathsep + os.path.join(os.environ.get("ANDROID_HOME", ""), "platform-tools")
hata = []


def yaz(s):
    OUT.mkdir(parents=True, exist_ok=True)
    with open(OUT / "Report.txt", "a") as f:
        f.write(s + "\n")
    print(s, flush=True)


def adb(*a, t=90, ikili=False):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, timeout=t)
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


def cek(ad):
    b = adb("exec-out", "screencap", "-p", ikili=True)
    if len(b) > 1000:
        OUT.mkdir(parents=True, exist_ok=True)
        (OUT / f"{dosya_adi(ad)}.png").write_bytes(b)
    return len(b)


def hazirla(apk, abi=""):
    """uyarı kutuları ve sistem canlandırmaları kapalı, APK kurulu"""
    adb("wait-for-device", t=300)
    for k in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale", "anr_show_background"):
        sh("settings", "put", "global", k, "0")
    sh("settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
    sh("settings", "put", "global", "hide_error_dialogs", "1")
    # açılıştan hemen sonra paket hizmeti bir kez daha başlayabiliyor; akışla kurulum eski Android'de bazen hiç dönmüyor
    for yol in ([], ["--no-streaming"], None, ["--no-streaming"], []):
        if yol is None:
            adb("reboot"); time.sleep(20); adb("wait-for-device", t=300); otur(); continue
        if "package:" in sh("pm", "path", "android"):
            r = adb("install", *yol, "-r", "-g", *(["--abi", abi] if abi else []), str(apk), t=150).strip()
            if "Success" in r:
                break
            yaz("kurulum yeniden denenecek: " + (r[-160:] or "yanıt gelmedi"))
        else:
            r = "paket hizmeti hazır değil"
        time.sleep(15)
    yaz(f"Android {sh('getprop', 'ro.build.version.release').strip()} (API {sh('getprop', 'ro.build.version.sdk').strip()}) "
        f"işlemci {sh('getprop', 'ro.product.cpu.abilist').strip()}")
    yaz("kurulum: " + r[-300:])
    if "Success" not in r:
        hata.append("kurulmadı: " + r[-200:])
        return False
    yaz("oyunun işlemci türü: " + (re.search(r"primaryCpuAbi=(\S+)", sh("dumpsys", "package", PKT)) or ["", "?"])[1])
    return True


def baslaticiyi_kapat():
    # yavaş emülatörde ana ekran uygulaması donup "yanıt vermiyor" kutusunu oyunun üstünde bırakıyor
    for p in ("com.google.android.apps.nexuslauncher", "com.android.launcher3"):
        sh("am", "force-stop", p)
    sh("am", "broadcast", "-a", "android.intent.action.CLOSE_SYSTEM_DIALOGS")


def emulator_ac():
    """istenen Android sürümünün görüntüsünü indirir, sanal telefonu kurar ve açılmasını bekler"""
    ev, env = Path(os.environ["ANDROID_HOME"]), os.environ
    api, cpu, image = env["API"], env.get("CPU", "x86_64"), env.get("IMAGE", "google_apis")
    paket, sdk = f"system-images;android-{api};{image};{cpu}", str(ev / "cmdline-tools/latest/bin/sdkmanager")
    subprocess.run("""echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules >/dev/null
        sudo udevadm control --reload-rules; sudo udevadm trigger --name-match=kvm""", shell=True)
    for _ in range(3):   # indirme arada yarım kalabiliyor
        if subprocess.run([sdk, "emulator", "platform-tools", paket], input=b"y\n" * 20, stdout=subprocess.DEVNULL).returncode == 0:
            break
    Path(env["ANDROID_AVD_HOME"]).mkdir(parents=True, exist_ok=True)
    subprocess.run([str(ev / "cmdline-tools/latest/bin/avdmanager"), "create", "avd", "--force", "-n", "phone", "--package", paket, "--device", "pixel_6"],
                   input=b"no\n", check=True)
    p = subprocess.Popen([str(ev / "emulator/emulator"), "-avd", "phone", "-no-window", "-gpu", "swiftshader_indirect", "-no-snapshot",
                      "-noaudio", "-no-boot-anim", "-memory", env.get("MEMORY", "4096"), "-change-locale", env.get("LOCALE", "tr-TR")], stdout=open("/tmp/phone.log", "w"), stderr=subprocess.STDOUT)
    for _ in range(200):
        if p.poll() is not None:
            break
        if sh("getprop", "sys.boot_completed").strip() == "1":
            otur()
            sh("input", "keyevent", "82")
            return
        time.sleep(3)
    print(open("/tmp/phone.log").read()[-3000:])
    sys.exit(f"emülatör açılmadı: {paket}")


def otur():
    """dil değişince Android 10-13 sistem hizmetini bir kez daha başlatıyor: 30 sn aynı kalana kadar beklenir"""
    son, ayni = "", 0
    for _ in range(60):
        time.sleep(5)
        pid = sh("pidof", "system_server").strip() or (re.search(r"\n\S+\s+(\d+).*system_server", sh("ps")) or ["", ""])[1]
        ayni = ayni + 1 if pid and pid == son and sh("getprop", "sys.boot_completed").strip() == "1" else 0
        son = pid
        if ayni >= 6:
            return


def ag(acik):
    for n in ("wifi", "data"):
        sh("svc", n, "enable" if acik else "disable")


# ------------------------------------------------------------------ görüntüleri dala koy
def publish(klasor, dal):
    src = Path(klasor)
    if not src.is_dir():
        print("görüntü yok:", src)
        return
    env, git = os.environ, ["git", "-c", "user.name=zenvex-ci", "-c", "user.email=zenvex-ci@users.noreply.github.com"]
    with tempfile.TemporaryDirectory() as d:
        L = sorted(p for p in src.rglob("*") if p.is_file() and (p.suffix == ".jpg" or p.name == "Report.txt"))
        for p in L:
            q = Path(d) / p.relative_to(src)
            q.parent.mkdir(parents=True, exist_ok=True)
            q.write_bytes(p.read_bytes())
        (Path(d) / "Readme.md").write_text(f"# {dal}\n\nDerleme: {env.get('GITHUB_SHA', '')}\n\n" +
                                           "\n".join(f"- [{p.relative_to(src)}](<{p.relative_to(src)}>)" for p in L if p.suffix == ".jpg") + "\n")
        for k in (["init", "-q", "-b", dal], ["add", "-A"], ["commit", "-qm", f"Ekran görüntüleri ({env.get('GITHUB_SHA', '')[:7]})"]):
            subprocess.run(git + k, cwd=d, check=True)
        url = f"https://x-access-token:{env['GITHUB_TOKEN']}@github.com/{env['GITHUB_REPOSITORY']}.git"
        r = subprocess.run(git + ["push", "-q", "--force", url, dal], cwd=d, capture_output=True)
        if r.returncode:
            sys.exit(f"{dal} dalına konamadı")


# ------------------------------------------------------------------ yayın APK'sı
class Oyun:
    """Oyunda deneme kapısı yoktur: dokunuşlar yatay ekranın oranlarıyla yapılır, ekranın geldiği renkten anlaşılır."""
    OYNA, CAN, TAKLA = (0.95, 0.83), (0.12, 0.087), (0.885, 0.5)

    def __init__(self):
        m = re.search(r"(\d+)x(\d+)", sh("wm", "size"))
        self.W, self.H = sorted((int(m[1]), int(m[2])), reverse=True)
        self.surecler = set()
        self.sahne_goruldu = False

    def dok(self, x, y):
        sh("input", "tap", str(int(self.W * x)), str(int(self.H * y)))

    def bak(self):
        """ekranın o anki hâli: verilen orandaki noktanın rengini söyleyen işlev"""
        b = adb("exec-out", "screencap", ikili=True)
        if len(b) < 16:
            return lambda x, y: (0, 0, 0)
        w, h = struct.unpack("<II", b[:8])
        bas = len(b) - w * h * 4   # başlık Android sürümüne göre 12 ya da 16 bayt

        def nokta(x, y):
            i = bas + (int(h * y) * w + int(w * x)) * 4
            return tuple(b[i:i + 3]) if 0 <= i <= len(b) - 3 else (0, 0, 0)
        return nokta

    def renk(self, x, y): return self.bak()(x, y)

    # aydınlık OYNA düğmesi (pencere açıkken karanlık), oyundaki can çubuğu
    def lobide(self):
        r = self.bak(); L = [r(x, y) for x in (0.70, 0.73, 0.93, 0.95) for y in (0.82, 0.835, 0.85)]
        # 0.8.31 ve öncesinin düz yeşil düğmesi ya da yeni pas çerçeveli düğme
        return any(sum(all(abs(a - b) < 26 for a, b in zip(p, renk)) for p in L) >= 9 for renk in ((114, 142, 65), (93, 97, 65)))
    def oyunda(self): return (lambda r, g, b: r > 150 and g < 120 and b < 120)(*self.renk(*self.CAN))

    def lobiye_don(self):
        """yan menüyü açar, düğmeyi yazısından bulur: menü değişince yeri de değişir"""
        self.dok(0.81, 0.083); time.sleep(3)
        diller = Path("Android/Main/Assets/Languages").glob("*.json")
        ad = ["Lobiye Dön"] + [json.loads(f.read_text(encoding="utf-8")).get("Lobiye Dön", "") for f in diller]
        d = min((d for d in Gezgin(self.W, self.H).dugmeler() if any(a and a in d[0] for a in ad)), key=lambda d: len(d[0]), default=None)
        if d:
            sh("input", "tap", str(d[1]), str(d[2]))
        else:   # Android 7 hiç durmayan ekranın düğme listesini vermez: düğme ortadaki pencerenin en altındadır
            nokta = float(re.findall(r"\d+", sh("wm", "density"))[-1]) / 160
            sh("input", "tap", str(self.W // 2), str(int(self.H / 2 + 65 * nokta)))

    def bekle(self, ad, uygun, sure=150, bas=None):
        son = time.time() + sure
        while not uygun():
            if time.time() > son:
                yaz(f"[{ad}] GELMEDİ"); cek(f"gelmedi_{ad}"[:40]); hata.append(f"{ad} gelmedi"); return False
            if bas:
                # ağır emülatörde kart geç gelir: gelene kadar aynı yere basılır; uzun basış açılış sahnesini de atlar
                x, y = (str(int(v)) for v in (self.W * bas[0], self.H * bas[1]))
                sh("input", "swipe", x, y, x, y, "2600")
            time.sleep(3)
        yaz(f"[{ad}] geldi"); return True

    def surec(self):
        return sh("pidof", PKT).strip() or (re.search(rf"\n\S+\s+(\d+).*{PKT}\s", "\n" + sh("ps") + "\n") or ["", ""])[1]

    def an(self, ad):
        n, pid = cek(ad), self.surec()
        self.surecler.update(pid.split())
        yaz(f"[{ad}] süreç {pid or 'YOK'} · görüntü {n // 1024} KB")
        if not pid:
            hata.append(f"{ad}: oyun kapandı")

    def ac(self):
        for _ in range(3):
            baslaticiyi_kapat()
            yaz(sh("am", "start", "-W", "-n", ACT).strip().replace("\n", " · "))
            time.sleep(15)
            if self.surec():
                return
            yaz("sistem hizmeti yeniden başladı, oyun bir kez daha açılıyor"); otur()

    def agac(self):
        """ekrandaki öğelerin ağacı; okunamazsa boş"""
        for _ in range(3):
            sh("rm", "-f", "/sdcard/ui.xml"); sh("uiautomator", "dump", "/sdcard/ui.xml", t=40)
            x = sh("cat", "/sdcard/ui.xml")
            if "<node" in x: return x
        return ""

    def ad_soruluyor(self):
        """ekran okunamadıysa sorulduğu varsayılır"""
        x = self.agac()
        m = re.search(r'EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
        self.kutu = [(int(m[1]) + int(m[3])) / 2 / self.W, (int(m[2]) + int(m[4])) / 2 / self.H] if m else (0.42, 0.84)
        return "<node" not in x or "EditText" in x

    # sahnede ekranın altı ve üstü kapkara banttır
    def sahnede(self):
        r = self.bak(); return all(r(x, y) == (0, 0, 0) for x in (0.3, 0.5, 0.7) for y in (0.02, 0.98))

    def basili(self, x, y, ms=2600, dx=0.0, dy=0.0):
        sh("input", "swipe", *(str(int(v)) for v in (self.W * x, self.H * y, self.W * (x + dx), self.H * (y + dy), ms)))

    def agir(self, x, y, dolum=1.0):
        """ağır vuruş: parmak yerinde durur, dolunca yukarı itilip bırakılır"""
        for tur, dy, ara in (("DOWN", 0.0, dolum), ("MOVE", -0.09, 0.25), ("UP", -0.09, 0.0)):
            sh("input", "motionevent", tur, str(int(self.W * x)), str(int(self.H * (y + dy)))); time.sleep(ara)

    def ad_ver(self):
        """açılışın sonundaki soru: ad yazılır, bugüne uyanılır"""
        self.an("ad_sorusu")
        def sil(): sh("input", "keyevent", "123", *["67"] * 18); time.sleep(3)
        for tur in range(4):   # klavye geç açılırsa harfler boşa gider: soru kapanana kadar yeniden yazılır
            self.dok(*self.kutu); time.sleep(8 + 6 * tur)
            if tur: sil()
            for _ in range(3):
                sh("input", "text", "Deneme"); time.sleep(6)
                x = self.agac()
                # sahne sürekli kıpırdadığı için ağır emülatörde ağaç okunamayabilir: okunamayan ad silinmez
                if "<node" not in x or 'text="Deneme"' in x: break
                sil()
            if not tur: self.an("ad_yazildi")
            sh("input", "keyevent", "66"); time.sleep(6)
            if self.oyunda() or not self.ad_soruluyor(): break

    def isim(self):
        """ilk açılış: açılış gecesi geçilir, ad verilir, sonra lobiye dönülür"""
        time.sleep(25); son = time.time() + 400
        while time.time() < son:
            if "Application Not Responding" in sh("dumpsys", "window", "windows"):
                baslaticiyi_kapat(); time.sleep(3)
            # sistem hazır değilken yazılan ayar boşa gider: "tam ekran" bilgi kutusu oyunun üstünü kapatmasın
            sh("settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
            self.basili(0.5, 0.45); time.sleep(1); self.dok(0.94, 0.065); time.sleep(4)
            x = self.ad_soruluyor()
            if "Anladım" in (t := self.agac()) or "Got it" in t:
                b = re.search(r'text="(?:Anladım|Got it)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
                if b: self.dok((int(b[1]) + int(b[3])) / 2 / self.W, (int(b[2]) + int(b[4])) / 2 / self.H); time.sleep(2)
            if x:
                break
        else:
            hata.append("ad sorulmadı")
        self.ad_ver(); self.sahne_goruldu = True
        self.bekle("bugüne uyanış", self.oyunda, bas=(0.5, 0.81)); time.sleep(3)
        for _ in range(8):
            if self.oyunda():
                self.lobiye_don()
            # menünün yeri lobide posta kutusudur: lobi gelmeden bir daha dokunulmaz
            for _ in range(8):
                time.sleep(3)
                if self.lobide() or self.oyunda(): break
            if self.lobide(): break
            if not self.oyunda():
                # açılmış pencere geri tuşuyla kapanır; lobide geri tuşu oyundan çıkarır, o zaman yeniden açılır
                sh("uiautomator", "dump", "/sdcard/ui.xml", t=40)
                if "Posta Kutusu" in sh("cat", "/sdcard/ui.xml") or "Mailbox" in sh("cat", "/sdcard/ui.xml"):
                    sh("input", "keyevent", "BACK"); time.sleep(3)
                elif PKT not in sh("dumpsys", "activity", "activities").split("ResumedActivity")[-1][:200]:
                    sh("am", "start", "-n", ACT); time.sleep(8)
        self.bekle("lobi", self.lobide)

    def gir(self):
        self.bekle("lobi", self.lobide); self.dok(0.82, 0.84); time.sleep(15)
        if not self.sahne_goruldu:
            self.sahne_goruldu = True
            for k in range(4):
                self.an(f"sahne_{k + 1}"); time.sleep(6)
        self.bekle("oyun", self.oyunda, bas=(0.5, 0.81)); time.sleep(4)

    def yuru(self, i):
        """sol çubukla yürür, saldırı tuşuna basar"""
        ux, uy = [(0.05, -0.1), (0.07, 0), (0.05, 0.1), (-0.05, 0.1), (-0.07, 0), (-0.05, -0.1)][i % 6]
        x, y = self.W * 0.12, self.H * 0.76
        sh("input", "swipe", *(str(int(v)) for v in (x, y, x + self.W * ux, y + self.H * uy, 4000)))
        for _ in range(4):
            self.dok(0.86, 0.78)

    def kos(self, i):
        """kamptan çıkıp uzağa koşar, sonra olduğu yerde dövüşür"""
        ux, uy = [(-0.115, 0), (-0.08, 0.2), (0, 0.22), (-0.115, 0), (0.25, 0.1), (0.05, -0.6)][i // 2 % 6]
        x, y = self.W * 0.12, self.H * 0.76
        sh("input", "swipe", *(str(int(v)) for v in (x, y, x + self.W * ux, y + self.H * uy, 5000)))
        x, y = self.W * 0.86, self.H * 0.78
        for a, b in ((0.05, 0), (-0.05, 0), (0, -0.09), (0, 0.09)):
            sh("input", "swipe", *(str(int(v)) for v in (x, y, x + self.W * a, y + self.H * b, 700)))

    def birim(self):
        """bir arayüz biriminin pikseli"""
        return int(re.search(r"(\d+)\s*$", sh("wm", "density").strip())[1]) / 160

    def cember_tusu(self, aci):
        """saldırı tuşunun çevresindeki tuşun yeri (derece)"""
        d = self.birim(); r = 62 * d
        a = math.radians(aci); hal = r + 58 * d
        return self.W - r * 1.55 - 24 * d - math.cos(a) * hal, self.H - r * 1.55 * 0.92 - math.sin(a) * hal

    def balik(self, atis=5):
        """Kıyıda olta: atar, şamandıra batınca çeker, yorar, çıkarır; sonra balıkçılık penceresine bakar"""
        d = self.birim(); r = 62 * d
        ax, ay = self.W - r * 1.55 - 24 * d, self.H - r * 1.55 * 0.92
        tus = self.cember_tusu(62)
        bas = lambda x, y, x2, y2, ms: sh("input", "swipe", *(str(int(v)) for v in (x, y, x2, y2, ms)))

        def sari():
            """alttaki yönerge sarıya döndü mü (ısırık ya da kopmak üzere)"""
            nokta = self.bak()
            n = 0
            for i in range(0, int(self.W * 0.28), 2):
                for j in range(int(26 * d), int(58 * d), 2):
                    r_, g, b_ = nokta(0.36 + i / self.W, 1 - j / self.H)
                    n += r_ > 235 and 195 < g < 235 and b_ < 110
            return n > 15

        def bar():
            """gerilim çubuğu açık mı"""
            r_, g, b_ = self.renk(0.5 - min(320 * d / self.W, 0.36) * 0.15, 1 - 66 * d / self.H)
            return g > 130 and g > r_ + 50 and g > b_ + 50

        bas(*tus, *tus, 60); time.sleep(2); self.an("olta_hazır")
        for i in range(atis):
            bas(ax, ay, ax - r * 0.7, ay, 900); time.sleep(1)
            if i == 0:
                self.an("olta_suda")
            for _ in range(60):
                if sari():
                    bas(ax, ay, ax, ay, 80); break
            else:
                continue
            time.sleep(0.3)
            if not bar():
                continue
            self.an("olta_mücadele")
            for k in range(60):
                bas(ax, ay, ax, ay, 520 if k % 3 else 760); time.sleep(0.25)
                if k % 4 == 3 and not bar():
                    break
            self.an("olta_sonuç"); yaz(f"balık: {i + 1}. atışta mücadele {k + 1} çekişte bitti")
            break
        else:
            yaz("balık: hiç ısırık yakalanamadı")
        bas(*tus, *tus, 60); time.sleep(1)

    # yalnız kök yetkisi olan emülatörde: kayıt dosyası dışarıdan ileri alınır, oyuna deneme kapısı konmaz
    DOSYA = f"/data/data/{PKT}/files/save_yerel.json"

    def kaydi_al(self):
        sh("input", "keyevent", "3"); time.sleep(6)   # ana ekrana dönüş kaydı yazdırır
        self.sahip = sh("stat", "-c", "%u:%g", self.DOSYA).strip()
        return json.loads(sh("cat", self.DOSYA))

    def kayitla_ac(self, kayit):
        """kaydı yerine koyar, oyunu baştan açar ve OYNA'ya basar"""
        sh("am", "force-stop", PKT); time.sleep(2)
        Path("/tmp/kayit.json").write_text(json.dumps(kayit, ensure_ascii=False), encoding="utf-8")
        adb("push", "/tmp/kayit.json", self.DOSYA); sh("rm", "-f", self.DOSYA + ".bak"); sh("chown", self.sahip, self.DOSYA)
        self.ac(); self.bekle("lobi", self.lobide); self.dok(0.82, 0.84)

    def odakta(self):
        m = re.search(r"mCurrentFocus=.*", sh("dumpsys", "window")); return bool(m and PKT in m[0])

    def olc(self):
        """kare süresi, bellek ve işlemci: emülatörde ısı ölçülemez, bunlar yalnız yükü gösterir"""
        sh("dumpsys", "gfxinfo", PKT, "reset"); t = time.time()
        def islemci():
            p = sh("cat", f"/proc/{self.surec().split()[0]}/stat").rsplit(")", 1)[-1].split()
            return int(p[11]) + int(p[12])
        try:
            a = islemci()
            for i in range(6): self.yuru(i)
            yaz(f"işlemci: çekirdek başına %{(islemci() - a) / (time.time() - t):.0f}")
        except (IndexError, ValueError):
            yaz("işlemci okunamadı")
        for k in ("Total frames rendered", "50th", "90th", "99th"):
            m = re.search(rf"{k}[^\n]*", sh("dumpsys", "gfxinfo", PKT)); yaz("kare: " + (m[0] if m else k + " yok"))
        yaz("bellek: " + " · ".join(re.findall(r"(?:TOTAL PSS|TOTAL|Native Heap|Dalvik Heap|Graphics|GL mtrack):?\s+\d+", sh("dumpsys", "meminfo", PKT))[:8]))

    def gunluk_bak(self):
        kayit = adb("logcat", "-d", "-v", "time", *gunluk("main", "system", "crash"), t=120)
        if len(kayit) < 2000:
            hata.append("sistem günlüğü okunamadı")   # boş günlük "temiz" sayılmasın
        # yalnız oyunun kendi süreçleri: emülatördeki başka uygulamaların hataları karışmasın
        bizim = set(re.findall(rf"Start proc (\d+):{PKT}", kayit)) | self.surecler
        satirlar = [x for x in kayit.splitlines() if (m := re.search(r"\(\s*(\d+)\):", x)) and (m[1] in bizim or PKT in x or "/DEBUG" in x)]
        for i, s in enumerate(satirlar):
            if "FATAL EXCEPTION" in s or "Fatal signal" in s or "ANR in" in s or "UnsatisfiedLinkError" in s:
                hata.append(s.strip()[:260])
                yaz("çökme:\n" + "\n".join(x[:240] for x in satirlar[i:i + 60]))
        if n := kayit.count("yüzeyi yeniden açılıyor"):
            yaz(f"arayüz yüzeyi {n} kez yeniden açıldı")
        if hata:   # oyunun kendi uyarıları ve hangi iş parçacığının nerede beklediği
            yaz("oyunun günlüğü:\n" + "\n".join(x[:240] for x in satirlar if "/zenvex" in x or "E/libEGL" in x or "E/Adreno" in x)[-6000:])
            adb("root"); time.sleep(3); p = self.surec().split()
            if p:
                sh("kill", "-3", p[0]); time.sleep(4)
                iz = sh("sh", "-c", "'cat $(ls -t /data/anr/* | head -1)'", t=60)
                bloklar = re.findall(r'^"(?:main|zx-|zenvex|region-map|DefaultDispatcher|Thread-)[^\n]* prio.*?(?=^\n|^")', iz, re.S | re.M)
                yaz("iş parçacıkları:\n" + "\n".join("\n".join(b.splitlines()[:1] + [x for x in b.splitlines() if x.lstrip().startswith("at ")][:9]) for b in bloklar[:16]))
        if any("ANR in" in h for h in hata):
            # donmada ana iş parçacığının nerede beklediği (emülatörde kök erişimi var)
            adb("root"); time.sleep(3)
            iz = sh("cat", "/data/anr/*", t=60)
            for blok in re.findall(r'^"main" prio.*?(?=^\n|^")', iz, re.S | re.M)[:2]:
                yaz("ana iş parçacığı:\n" + "\n".join(blok.splitlines()[:40]))


def play(apk, abi=""):
    """uçak kipinde: ilk açılış, oyun, arka plan, kapatıp açma, lobi ile oyun arasında gidiş geliş"""
    ag(False)
    if not hazirla(apk, abi=abi):
        return
    o = Oyun()
    adb("logcat", "-b", "all", "-c")
    o.ac(); o.an("01_open"); o.isim(); o.an("02_lobby"); o.gir()
    for i in range(6):
        o.yuru(i)
    o.an("04_play")
    sh("input", "keyevent", "KEYCODE_HOME"); time.sleep(6)
    sh("am", "start", "-n", ACT); o.bekle("dönüş", o.oyunda, bas=(0.5, 0.56)); o.an("05_return")   # yavaş emülatörde ölmüş olabilir: yeniden doğar
    sh("am", "force-stop", PKT); time.sleep(3)
    o.ac(); o.bekle("yeniden açılış: ad sorulmaz, lobi gelir", o.lobide); o.an("06_reopen")
    o.gir(); o.an("07_play_again")
    # çizim yüzeyi her gidiş gelişte silinip yeniden açılır, kapanma en çok burada olur
    ilk = o.surec()
    for k in range(5):
        o.lobiye_don(); time.sleep(1)
        o.bekle(f"lobiye dönüş {k + 1}", o.lobide, 60)
        o.dok(0.82, 0.84); time.sleep(2)
        o.bekle(f"oyuna giriş {k + 1}", o.oyunda, 60); time.sleep(2)
        if o.surec() != ilk:
            hata.append(f"lobi-oyun gidiş gelişinde kapandı: {k + 1}"); break
    o.an("08_after_trips"); o.olc(); o.gunluk_bak()


def opening(apk):
    """ilk açılış baştan sona, hiçbir sahne geçilmeden ve gerçek dokunuşlarla oynanır"""
    ag(False)
    if not hazirla(apk):
        return
    o = Oyun(); adb("logcat", "-b", "all", "-c"); baslaticiyi_kapat()
    sh("am", "start", "-n", ACT)
    # film bir kez baştan sona akar: her iki saniyede bir kare
    for k in range(75):
        o.an(f"a{k:02d}_acilis")
        if k % 6 == 0: yaz(subprocess.run("ps -o rss,vsz,pcpu,comm -C qemu-system-x86_64-headless,qemu-system-x86_64; free -m | sed -n 2p", shell=True, capture_output=True, text=True).stdout)
        pass; time.sleep(1.2)
        if k > 3 and not o.surec():
            yaz("EMÜLATÖR\n" + subprocess.run("sleep 20; ls -la /tmp/core* ; B=$(find /usr/local/lib/android/sdk/emulator/qemu -name qemu-system-x86_64-headless | head -1); for c in /tmp/core.*; do timeout 600 gdb -batch -ex 'info threads' -ex 'bt 40' -ex 'info registers' -ex 'x/12i $pc-20' -ex 'info sharedlibrary' $B $c 2>&1 | grep -v warning | cut -c1-260 | head -260; done; pgrep -fa qemu | cut -c1-200; free -m; sudo dmesg | tail -15; tail -c 3000 /tmp/phone.log; ls -la /tmp/android-*/ | tail -20", shell=True, capture_output=True, text=True).stdout)
            yaz("ÇÖKME ANI\n" + adb("logcat", "-d", "-v", "time", "-b", "crash", t=60)[-6000:] + "\n----\n" + "\n".join(adb("logcat", "-d", "-v", "time", "-b", "all", t=120).splitlines()[-500:]))
            hata.append("oyun açılış filminde kapandı"); o.gunluk_bak(); return
    yaz("bellek: " + " · ".join(re.findall(r"(?:TOTAL PSS|TOTAL|Native Heap|Dalvik Heap|Graphics|GL mtrack):?\s+\d+", sh("dumpsys", "meminfo", PKT))[:8])); o.gunluk_bak(); return
    # ağır emülatörde oyun yavaşlar: son vuruş hep yürünen yöne bakar ki yuvarlanma geri götürmesin
    sag, i, son = (0.12, 0.76), 0, time.time() + 1500
    while time.time() < son:
        if o.sahnede():
            o.an(f"c{i:02d}_sahne"); time.sleep(1.5); i += 1; continue
        if i % 6 == 5 and o.ad_soruluyor():
            break
        # yol sağa gider, arada bir kenarına uğranır
        o.basili(*sag, 3000, *((0.08, 0.0), (0.08, 0.12), (0.08, 0.0), (0.08, -0.12))[i % 4])
        if i % 2 == 0:
            o.an(f"b{i:02d}_oyun")
        for a in (((-0.05, 0.0), (0.05, 0.0)), ((0.0, -0.09), (0.0, 0.09)), ((-0.05, 0.0), (0.05, 0.0)), ((0.0, 0.09), (0.0, -0.09)))[i % 4]:
            o.basili(0.86, 0.78, 900, *a)
        o.dok(*o.TAKLA)
        o.agir(0.86, 0.78, 2.2)
        i += 1
    else:
        hata.append("açılış gecesi bitmedi")
    o.ad_ver()
    for k in range(9):
        o.an(f"d{k}_uyanis"); time.sleep(3)
    o.bekle("bugün", o.oyunda, bas=(0.5, 0.45)); o.an("e_bugun"); o.gunluk_bak()


def long(apk):
    """yarım saat aralıksız oyun: koşar, dövüşür, pencere açar; bellek ısındıktan sonra büyümemeli"""
    ag(False)
    if not hazirla(apk):
        return
    adb("root"); time.sleep(5); adb("wait-for-device")
    o = Oyun(); o.sahne_goruldu = True
    o.ac(); o.isim(); o.gir(); time.sleep(5)
    k = o.kaydi_al(); k["level"], k["last_pos"] = 50, [200.0 * 64, 270.0 * 64]; donat(k)
    k["story"].update(guide=99, guide_on=False)
    o.kayitla_ac(k); time.sleep(15); o.bekle("oyun", o.oyunda, bas=(0.5, 0.45))
    ilk, son, bellek, tur = o.surec(), time.time() + 30 * 60, [], 0
    while time.time() < son:
        o.kos(tur); o.yuru(tur); tur += 1
        if tur % 3 == 0:   # ölmüşse yeniden doğar; yaşıyorsa boş yere dokunur
            o.dok(0.5, 0.555); time.sleep(1)
        if tur % 5 == 0:   # görevler penceresi ve geri
            o.dok(0.641, 0.083); time.sleep(3); sh("input", "keyevent", "4"); time.sleep(1)
        if tur % 4 == 0:
            m = re.search(r"TOTAL(?: PSS)?:?\s+(\d+)", sh("dumpsys", "meminfo", PKT))
            if m:
                bellek.append(int(m[1]) // 1024)
        if o.surec() != ilk:
            hata.append(f"uzun oyunda kapandı: {tur}. tur"); break
    yaz(f"uzun oyun: {tur} tur, bellek MB: {bellek}")
    n = len(bellek) // 3
    if n >= 3:
        orta, uc = sum(bellek[n:2 * n]) / n, sum(bellek[-n:]) / n
        yaz(f"bellek ortası {orta:.0f} MB, sonu {uc:.0f} MB")
        if uc > orta + 60:
            hata.append(f"bellek büyüyor: {orta:.0f} → {uc:.0f} MB")
    o.an("uzun_son"); o.olc(); o.gunluk_bak()


def guide(apk):
    """Yeni oyuncunun yolu: bandaj gerçekten üretilir, oyun kapatılıp açılır; sonra rehberin ve ana görevlerin adımlarında oyun açılıp oynanır"""
    ag(False)
    if not hazirla(apk):
        return
    adb("root"); time.sleep(5); adb("wait-for-device")
    adb("logcat", "-b", "all", "-c")
    o = Oyun(); o.ac(); o.isim(); o.gir()
    metin = Path("Rust/Core/Story.rs").read_text(encoding="utf-8")
    rehber = re.findall(r'q!\("([^"]+)", N_', metin[metin.index("pub const GUIDE"):metin.index("pub const MAIN")])
    ana = len(re.findall(r'q!\("([^"]+)", N_', metin[metin.index("pub const MAIN"):]))
    k = o.kaydi_al(); g = Gezgin(o.W, o.H)
    k["story"].update(guide=rehber.index("g4"), guide_on=False, guide_n=0)

    def saglam(ad, once):
        o.an(ad); p = o.surec()
        # Android 17 bu iki sayının toplamına sınır koyar
        yaz("bellek " + ad + ": " + " · ".join(re.findall(r"(?:RssAnon|VmSwap):\s+\d+ kB", sh("cat", f"/proc/{p}/status"))))
        if once and p != once:
            hata.append(f"{ad}: oyun kendi kendine kapandı"); o.gunluk_bak(); adb("logcat", "-b", "all", "-c")
        return p

    o.kayitla_ac(k); time.sleep(15); o.bekle("oyun", o.oyunda); p = saglam("bandaj_1_oyun", "")
    for i, ad in enumerate(("Çanta", "Üret", "Bandaj", "Üret")):
        if not g.bas(ad):
            yaz("düğmeler: " + " | ".join(d[0] for d in g.dugmeler())); hata.append(f"bandaj: {ad} bulunamadı")
        time.sleep(3); saglam(f"bandaj_{i + 2}_{ad}", p)
    time.sleep(8); saglam("bandaj_6_sonra", p)
    for i in range(3):
        sh("input", "keyevent", "BACK"); time.sleep(3)
        if o.oyunda(): break
    saglam("bandaj_7_oyunda", p); time.sleep(20); saglam("bandaj_8_bekledi", p)
    sh("input", "keyevent", "3"); time.sleep(6)
    yaz("kayıt: " + sh("cat", o.DOSYA)[:3000])
    sh("am", "force-stop", PKT); time.sleep(2); o.ac(); o.bekle("lobi", o.lobide); p = saglam("bandaj_9_lobi", "")
    o.dok(0.82, 0.84); time.sleep(20); saglam("bandaj_10_yeniden_oyun", p)
    # her adım kayıttan açılır: kabul, sürüyor, bitti
    adim = [("guide", i, ad) for i, ad in enumerate(rehber) if i % 3 == 1] + [("main", i, str(i)) for i in range(0, ana, 12)]
    for tur, i, ad in adim:
        if tur == "main": k["story"].update(guide=99, guide_on=False)
        k["story"].update({tur: i, tur + "_on": True, tur + "_n": 0})
        o.kayitla_ac(k); p = o.surec(); time.sleep(14)
        o.yuru(i); saglam(f"{tur}_{i:02d}_{ad}", p)
    o.gunluk_bak()


def update(apk):
    """yayındaki sürüm kurulup oynanır, sonra yeni APK silmeden üstüne kurulur: ad, altın ve seviye yerinde kalmalı"""
    sayfa = "https://api.github.com/repos/veilxastral/Zenvex_Online/releases/tags/latest"
    # anahtarsız istek, sunucunun ortak adresinde saatlik sınıra takılabiliyor
    anahtar = {"Authorization": f"Bearer {os.environ['GITHUB_TOKEN']}"} if os.environ.get("GITHUB_TOKEN") else {}
    with urllib.request.urlopen(urllib.request.Request(sayfa, headers=anahtar), timeout=60) as r:
        eski = next(a["browser_download_url"] for a in json.load(r)["assets"] if a["name"].startswith("Zenvex_Online_"))
    urllib.request.urlretrieve(eski, "/tmp/Eski.apk"); yaz("yayındaki sürüm: " + eski.rsplit("/", 1)[1])
    ag(False)
    if not hazirla("/tmp/Eski.apk"):
        return
    o = Oyun()
    o.ac(); o.isim(); o.an("eski_lobi"); o.gir()
    for i in range(6):
        o.yuru(i)
    o.an("eski_oyun"); sh("input", "keyevent", "3"); time.sleep(8); sh("am", "force-stop", PKT)
    r = adb("install", "-r", "-g", str(apk), t=150); yaz("üstüne kurulum: " + r.strip()[-120:])
    if "Success" not in r:
        hata.append("yayındaki sürümün üstüne kurulmadı: " + r[-200:]); return
    o.ac(); o.bekle("yeni lobi: ad yeniden sorulmaz", o.lobide); o.an("yeni_lobi")
    o.gir(); o.an("yeni_oyun"); o.gunluk_bak()


# ------------------------------------------------------------------ pencere turu
class Gezgin:
    """Ekrandaki düğmeleri erişilebilirlik ağacından okur, her birine bir kez dokunur, açılanı görüntüler, geri döner."""
    SAKIN = re.compile(r"oyna|play|العب|sil|sıfırla|çık|kapat|satın|oturum|yasal|delete|reset|exit|close|buy|₺|https?:", re.I)

    def __init__(self, W, H):
        self.W, self.H, self.n = W, H, 0

    def dugmeler(self):
        for _ in range(3):
            sh("rm", "-f", "/sdcard/ui.xml"); sh("uiautomator", "dump", "/sdcard/ui.xml", t=40)
            x = sh("cat", "/sdcard/ui.xml")
            if "<node" in x:
                break
        try:
            kok = E.fromstring(x[x.index("<?xml"):])
        except (ValueError, E.ParseError):
            return []
        L = []
        for n in kok.iter("node"):
            if n.get("clickable") != "true" or n.get("package") != PKT:
                continue
            ad = " ".join(filter(None, (m.get("text") or m.get("content-desc") for m in n.iter("node")))).strip()
            x0, y0, x1, y1 = map(int, re.findall(r"\d+", n.get("bounds")))
            if (x1 - x0) * (y1 - y0) < self.W * self.H * 0.8:
                L.append((ad[:40], (x0 + x1) // 2, (y0 + y1) // 2))
        return L

    def bas(self, ad):
        """adında [ad] geçen düğmeye dokunur (pencerenin kendisi de sayılır: en kısa adlı olan düğmedir)"""
        d = min((d for d in self.dugmeler() if ad in d[0]), key=lambda d: len(d[0]), default=None)
        if d:
            sh("input", "tap", str(d[1]), str(d[2])); time.sleep(2)
        return bool(d)

    def tur(self, yer, donus, derin=1):
        """[yer] ekranındaki her düğme; [donus]() ekranı eski hâline getirir"""
        ilk = [d for d in self.dugmeler() if not self.SAKIN.search(d[0])]
        yaz(f"[{yer}] {len(ilk)} düğme: " + " | ".join(d[0] or f"({d[1]},{d[2]})" for d in ilk))
        for ad, x, y in ilk:
            sh("input", "tap", str(x), str(y)); time.sleep(2.5)
            self.n += 1
            cek(f"{yer}_{self.n:02d}_{ad or 'dugme'}")
            if not sh("pidof", PKT).strip():
                hata.append(f"{yer}: '{ad}' oyunu kapattı"); return
            if derin > 1:
                self.tur(f"{yer}_{ad}"[:40], lambda: None, derin - 1)
            donus()


def yerlesim(o, g):
    """Düğme yerleşimi: saldırı ve yürüme çemberi sürüklenir, kaydedilir, oyunda yerinde mi bakılır, sonra sıfırlanır"""
    if not os.environ.get("LOCALE", "tr").startswith("tr"):
        return   # düğmeler Türkçe adlarıyla aranır
    yer = None
    for ad in ("kaydet", "sıfırla"):
        for tur in range(4):   # yavaş emülatörde bir önceki pencere geç kapanır: menü açılana kadar denenir
            if not any("Düğme Yerleşimi" in d[0] for d in g.dugmeler()):
                o.dok(0.81, 0.083); time.sleep(3 + 3 * tur)
            if g.bas("Düğme Yerleşimi"):
                break
        else:
            hata.append("Düğme yerleşimi açılmadı"); o.an(f"menu_yok_{ad}"); return
        for _ in range(24):   # pencere gelmeden sürüklenirse oyun oynanmış olur
            if any("Kaydet" in d[0] for d in g.dugmeler()):
                break
            time.sleep(2)
        else:
            hata.append("Yerleşim penceresi gelmedi"); o.an(f"yerlesim_yok_{ad}"); return
        if ad == "sıfırla":
            g.bas("Sıfırla")
        else:
            o.an("yerlesim_once")
            for x0, y0, x1, y1 in ((0.88, 0.80, 0.80, 0.66), (0.12, 0.80, 0.20, 0.66)):
                sh("input", "swipe", *(str(int(v)) for v in (o.W * x0, o.H * y0, o.W * x1, o.H * y1, 900))); time.sleep(1)
        o.an(f"yerlesim_{ad}")
        for _ in range(8):   # ekran hiç durmadığı için düğme listesi kimi kez boş gelir: yeri bilinen düğmeye doğrudan dokunulur
            liste = [d for d in g.dugmeler() if "Kaydet" in d[0]]
            if liste:
                yer = min(liste, key=lambda d: len(d[0]))
            if yer:
                sh("input", "tap", str(yer[1]), str(yer[2])); time.sleep(3)
            acik = g.dugmeler()
            if acik and not any("Vazgeç" in d[0] for d in acik): break
        else:
            hata.append(f"Yerleşim penceresi kapanmadı ({ad})")
        o.an(f"yerlesim_{ad}_oyun")


def tour(apk):
    """Lobi ve oyun içindeki bütün pencereler tek tek açılır, sonra dünyada yürünür ve dövüşülür."""
    ag(False)
    if not hazirla(apk):
        return
    oyun = Oyun(); g = Gezgin(oyun.W, oyun.H)
    oyun.ac(); oyun.isim()

    def lobiye():
        for _ in range(4):
            if oyun.odakta() and oyun.lobide():
                return
            time.sleep(2)   # yavaş emülatörde pencere ya da lobi geç çizilir: fazladan geri tuşu oyundan çıkarır
            if oyun.lobide():
                return
            if oyun.odakta():
                sh("input", "keyevent", "BACK"); time.sleep(2)
            else:
                sh("am", "start", "-n", ACT); time.sleep(8)
        if not oyun.odakta():
            sh("am", "start", "-n", ACT); time.sleep(8)
        oyun.bekle("lobiye dönüş", oyun.lobide, 150)

    def oyuna():
        sh("input", "keyevent", "BACK"); time.sleep(1.2)
        if not oyun.odakta():
            sh("am", "start", "-n", ACT); time.sleep(4)

    for _ in range(3):   # sahneyi geçen son dokunuş bir pencere açmış olabilir: tur boş lobiden başlar
        if any(re.search(r"oyna|play|العب", d[0], re.I) for d in g.dugmeler()):
            break
        sh("input", "keyevent", "BACK"); time.sleep(3); lobiye()
    g.tur("lobi", lobiye)
    sh("am", "force-stop", PKT); time.sleep(2); oyun.ac(); oyun.gir()
    g.tur("oyun", oyuna)
    sh("am", "force-stop", PKT); time.sleep(2); oyun.ac(); oyun.gir()
    yerlesim(oyun, g)
    for tur in range(12):
        oyun.kos(tur); oyun.an(f"dunya_{tur:02d}")
        if not oyun.oyunda():   # öldüyse yeniden doğar, kalan görüntüler ölüm penceresi olmasın
            oyun.dok(0.5, 0.555); time.sleep(4)
    oyun.olc()
    oyun.gunluk_bak()


# ------------------------------------------------------------------ doğa turu
MEVSIM = ("İlkbahar", "Yaz", "Sonbahar", "Kış")
# Rust/Core/Nature.rs ile aynı takvim: başlangıç ormanının hava olasılıkları ve gündüz uzunluğu
HAVA = ({"açık": 45, "bulut": 15, "yağmur": 30, "sis": 10}, {"açık": 75, "bulut": 13, "fırtına": 12},
        {"açık": 35, "bulut": 25, "yağmur": 18, "sis": 22}, {"açık": 35, "bulut": 20, "kar": 35, "tipi": 10})
GUNDUZ = (1320, 1560, 1320, 1080)


def donat(k):
    """kayıttaki oyuncu, o yere gerçekten gelen biri kadar güçlü olsun: takım, yetenek, kahraman"""
    k["char_cards"] = [226, 60, 30, 1]
    k["tree"] = [*range(28, 43), *range(55, 70)]   # bıçak ve dayanıklılık dallarının ana yolu
    k["eq"].update(weapon="w_katana", helmet="helm_titan", jacket="jacket_titan", pants="pants_titan", boots="boots_titan")


def deep(apk):
    """Derin Kök: ağacın dibinden inilir, odalar dövüşülür, armağan seçilir; çıkınca kahraman ekranına bakılır"""
    ag(False)
    if not hazirla(apk):
        return
    adb("root"); time.sleep(5); adb("wait-for-device")
    o = Oyun(); o.sahne_goruldu = True
    o.ac(); o.isim(); o.gir(); time.sleep(5)
    k = o.kaydi_al()
    k["level"], k["last_pos"] = 40, [161.0 * 64, 246.4 * 64]
    donat(k)
    k["story"].update(guide=99, guide_on=False, main=99, main_on=False, main_v=2)
    k["heroes"] = {"tale": [2, 0, 0, 0], "n": [0, 0, 0, 0], "hunt": [0, 0, 0, 0]}
    o.kayitla_ac(k); time.sleep(15); o.bekle("ağacın dibi", o.oyunda, bas=(0.5, 0.45)); o.an("ağacın_dibi")
    g = Gezgin(o.W, o.H)

    def bas(*adlar, sira=0):
        L = [d for d in g.dugmeler() if any(a in d[0] for a in adlar)]
        if L:
            sh("input", "tap", str(L[min(sira, len(L) - 1)][1]), str(L[min(sira, len(L) - 1)][2])); time.sleep(2.5)
        return bool(L)

    x, y = o.cember_tusu(28)
    sh("input", "tap", str(int(x)), str(int(y))); time.sleep(3); o.an("kapı")
    if not bas("İn"):
        hata.append("Derin Kök penceresi açılmadı"); return
    armagan = 0
    x, y = o.W * 0.86, o.H * 0.78
    for tur in range(26):
        for a, b in ((0.05, 0), (0.04, -0.07), (0.04, 0.07), (-0.05, 0), (0, -0.09), (0.05, 0)):
            sh("input", "swipe", *(str(int(v)) for v in (x, y, x + o.W * a, y + o.H * b, 900)))
        if tur % 2 == 0:
            o.an(f"kat_{tur:02d}")
        ad = [d for d in g.dugmeler()]
        if any("Kata İn" in d[0] or "Dibinde" in d[0] for d in ad):
            o.an("kat_sonu"); break
        # armağan penceresinde yalnız üç seçenek dokunulur durumdadır
        if len(ad) == 3:
            armagan += 1; o.an(f"armağan_{armagan}")
            sh("input", "tap", str(ad[armagan % 3][1]), str(ad[armagan % 3][2])); time.sleep(3); o.an(f"oda_{armagan + 1}")
    yaz(f"Derin Kök: {armagan} armağan seçildi")
    if not armagan:
        hata.append("Derin Kök'te hiçbir oda bitmedi")
    # Titan Baskını: hikâyesi bitmiş oyuncuya açıktır
    o.kayitla_ac(k); time.sleep(15); o.bekle("ağacın dibi", o.oyunda, bas=(0.5, 0.45))
    tus = o.cember_tusu(28)
    sh("input", "tap", *(str(int(v)) for v in tus)); time.sleep(3)
    if bas("Baskına Git"):
        o.an("baskın_armağan")
        ad = g.dugmeler()
        if len(ad) == 3:
            sh("input", "tap", str(ad[0][1]), str(ad[0][2])); time.sleep(3)
        for tur in range(8):
            for a, b in ((0.05, 0), (0.05, -0.03), (0.05, 0.03)):
                sh("input", "swipe", *(str(int(v)) for v in (x, y, x + o.W * a, y + o.H * b, 900)))
            o.an(f"baskın_{tur + 1}")
    else:
        hata.append("Titan Baskını açılmadı")
    # kahraman ekranı: güç ve hikâye
    sh("am", "force-stop", PKT); time.sleep(2); o.ac(); o.bekle("lobi", o.lobide)
    bas("Kahraman"); o.an("kahraman_güç"); bas("Hikâye"); o.an("kahraman_hikâye"); bas("Görünüm"); o.an("kahraman_görünüm")
    o.gunluk_bak()


def saat_bul(mevsim, vakit, hava, bas):
    """[bas] saniyesinden sonra istenen mevsim, vakit (öğle, akşam, gece) ve havanın ortasına denk gelen an"""
    M = (1 << 64) - 1
    def rasgele(a):
        h = (a * 0x9E3779B97F4A7C15) & M
        h = ((h ^ (h >> 29)) * 0xBF58476D1CE4E5B9) & M
        return ((h ^ (h >> 32)) & 0xFFFF) / 65535
    for utc in range(int(bas), int(bas) + 5 * 604800, 40):
        hafta = (utc - 4 * 86400 - 7200) / 604800
        if (int(hafta) + 3) % 4 != mevsim or hafta % 1 > 0.8 or not 60 < utc % 480 < 400:
            continue
        t = utc % 2400 - 120
        if vakit != ("öğle" if 200 < t < GUNDUZ[mevsim] - 200 else "akşam" if 60 < t - GUNDUZ[mevsim] < 130 else "gece" if t > GUNDUZ[mevsim] + 300 else ""):
            continue
        if vakit == "gece" and utc // 2400 % 8 not in (3, 4, 5):   # dolunay çevresi
            continue
        zar = int(rasgele(utc // 480) * 100)
        for ad, n in HAVA[mevsim].items():
            if zar < n:
                break
            zar -= n
        if ad == hava:
            return utc
    raise ValueError((mevsim, vakit, hava))


def nature(apk):
    """Emülatörün saati ileri alınır; aynı yerin dört mevsimi, akşamı, gecesi ve havası görüntülenir."""
    ag(False)
    if not hazirla(apk):
        return
    adb("root"); time.sleep(5); adb("wait-for-device")
    for k in ("auto_time", "auto_time_zone"):
        sh("settings", "put", "global", k, "0")
    o = Oyun(); simdi = time.time()

    def kur(mevsim, vakit, hava):
        sh("date", "-u", time.strftime("%m%d%H%M%Y.%S", time.gmtime(saat_bul(mevsim, vakit, hava, simdi)))); time.sleep(7)

    kur(1, "öğle", "açık")
    o.ac(); o.isim()
    for i, v, h in ((1, "öğle", "açık"), (2, "akşam", "açık"), (3, "gece", "açık"), (0, "öğle", "yağmur"), (3, "öğle", "kar")):
        kur(i, v, h); o.an(f"lobi_{MEVSIM[i]}_{v}")
    o.gir()
    for i, m in enumerate(MEVSIM):
        kur(i, "öğle", "açık"); o.an(f"kamp_{m}")
    kur(3, "gece", "açık"); o.an("kamp_kış_gece")
    # Ayna Gölü'nün batı kıyısı: oyuncu kayıtla oraya konur, seviyesi yaratıklara dayanacak kadar yüksektir
    kur(1, "öğle", "açık")
    k = o.kaydi_al(); k["level"], k["last_pos"] = 40, [203.4 * 64, 248.0 * 64]; k["story"]["guide"] = 99
    k["camp"] = {"steps": 30, "harvest": 0}
    o.kayitla_ac(k); time.sleep(15); o.bekle("göl", o.oyunda, bas=(0.5, 0.45))
    x, y = o.W * 0.12, o.H * 0.76
    for i in range(3):
        sh("input", "swipe", *(str(int(v)) for v in (x, y, x + o.W * 0.11, y, 2500))); o.an(f"kıyı_{i}")
    for i, m in enumerate(MEVSIM):
        kur(i, "öğle", "açık"); o.an(f"göl_{m}")
        kur(i, "gece", "açık"); o.an(f"göl_{m}_gece")
    for i, v, h in ((1, "akşam", "açık"), (0, "öğle", "yağmur"), (1, "gece", "fırtına"), (2, "öğle", "sis"), (3, "öğle", "kar"), (3, "öğle", "tipi")):
        kur(i, v, h); o.an(f"göl_{MEVSIM[i]}_{v}_{h}")
    kur(1, "öğle", "açık"); o.balik(); o.olc()
    # on yapısı bitmiş kamp: lobi ve dünya
    k["last_pos"] = None; o.kayitla_ac(k); time.sleep(15); o.an("kamp_bitmiş")
    sh("am", "force-stop", PKT); time.sleep(2); o.ac(); o.bekle("lobi", o.lobide); time.sleep(12); o.an("lobi_kamp_bitmiş"); o.gunluk_bak()


def maps(apk):
    """Bütün bölgelerde ikişer yer ve büyük şelale: süslerin, yapıların ve zeminin birbirine uyumu gözle denetlenir."""
    ag(False)
    if not hazirla(apk):
        return
    adb("root"); time.sleep(5); adb("wait-for-device")
    for k in ("auto_time", "auto_time_zone"):
        sh("settings", "put", "global", k, "0")
    o = Oyun(); simdi = time.time()

    def kur(mevsim, vakit, hava="açık"):
        sh("date", "-u", time.strftime("%m%d%H%M%Y.%S", time.gmtime(saat_bul(mevsim, vakit, hava, simdi)))); time.sleep(6)

    kur(1, "öğle"); o.ac(); o.isim(); o.sahne_goruldu = True; o.gir(); time.sleep(4)
    k = o.kaydi_al(); k["level"] = 60; donat(k); k["story"].update(guide=99, guide_on=False, main=99, main_on=False, main_v=2)
    # bölgelerin suları Rust/Core/World.rs LAKES sırasıyla (karo)
    for ad, x, y in (("şehir", 231, 137), ("yanık", 431, 230), ("çöl", 292, 523), ("bataklık", 71, 522), ("liman", 541, 539), ("cephe", 716, 284), ("üs", 705.5, 706.5)):
        for i, (dx, dy) in enumerate(((-13, 9), (17, -11)) if ad != "üs" else ((-6, 4),)):
            k["last_pos"] = [(x + dx) * 64, (y + dy) * 64]
            o.kayitla_ac(k); time.sleep(9); o.bekle(ad, o.oyunda, bas=(0.5, 0.45)); o.an(f"{ad}_{i + 1}")
    k["last_pos"] = [209.6 * 64, 237 * 64]
    o.kayitla_ac(k); time.sleep(9); o.bekle("şelale", o.oyunda, bas=(0.5, 0.45))
    for m, v in ((1, "öğle"), (1, "gece"), (2, "akşam"), (3, "öğle"), (0, "öğle")):
        kur(m, v); o.an(f"şelale_{MEVSIM[m]}_{v}")
    o.olc(); o.gunluk_bak()


def forest_end(apk):
    """Ormanın ikinci yarısı, sonra harita ekranı"""
    forest(apk, son=True)


def forest(apk, son=False):
    """Başlangıç Ormanı'nın her yeri: gündüz, birkaçı gece ve öbür mevsimlerde; sonra harita ekranı ve köprüden geçiş."""
    ag(False)
    if not hazirla(apk):
        return
    adb("root"); time.sleep(5); adb("wait-for-device")
    for k in ("auto_time", "auto_time_zone"):
        sh("settings", "put", "global", k, "0")
    o = Oyun(); simdi = time.time()

    def kur(mevsim, vakit, hava="açık"):
        sh("date", "-u", time.strftime("%m%d%H%M%Y.%S", time.gmtime(saat_bul(mevsim, vakit, hava, simdi)))); time.sleep(6)

    kur(1, "öğle"); o.ac(); o.isim(); o.sahne_goruldu = True; o.gir(); time.sleep(4)
    k = o.kaydi_al(); k["level"] = 60; donat(k); k["story"].update(guide=99, guide_on=False, main=99, main_on=False, main_v=2)
    yerler = {"kök_kapısı": (170, 306), "hastane": (125, 284), "köprü_batı": (153, 291), "kaynak": (120, 313), "açıklık": (123, 222), "gözcü": (138, 197), "benzinlik": (184, 206),
              "gizemli_ağaç": (161, 247), "yolcu_ateşi": (174, 230), "köprü_orta": (175, 267), "nehir": (186, 265), "iskele": (203.4, 249), "şelale": (209.6, 237), "köprü_dağ": (218, 214),
              "telsiz": (242, 214), "barınak": (238, 289), "çiftlik": (228, 317), "çayır": (209, 294), "kenar": (109, 300)}
    for ad, (x, y) in list(yerler.items())[slice(10, None) if son else slice(10)]:
        k["last_pos"] = [x * 64, y * 64]
        o.kayitla_ac(k); time.sleep(9); o.bekle(ad, o.oyunda, bas=(0.5, 0.45)); time.sleep(12); o.an(ad)
        if ad in ("nehir", "hastane", "iskele"):
            kur(1, "gece"); o.an(f"{ad}_gece"); kur(2, "akşam"); o.an(f"{ad}_güz"); kur(3, "öğle", "kar"); o.an(f"{ad}_kış"); kur(1, "öğle")
        if ad == "köprü_batı":
            x0, y0 = o.W * 0.12, o.H * 0.76
            for i in range(3):
                sh("input", "swipe", *(str(int(v)) for v in (x0, y0, x0 - o.W * 0.11, y0, 1300))); o.an(f"köprü_geçiş_{i}")
    if son:
        time.sleep(25); o.dok(0.915, 0.19); time.sleep(16); o.an("harita")
        for _ in range(2): o.dok(0.965, 0.083); time.sleep(1)
        time.sleep(16); o.an("harita_genis")
    o.gunluk_bak()


def battle(apk):
    """Güçlü kahraman ağaçların arasında dövüşür: biçme, parçalama ve patlama kısa kayıtlardan kare kare çıkarılır."""
    import subprocess
    subprocess.run("command -v ffmpeg || (sudo apt-get update -qq; sudo apt-get install -y -qq ffmpeg) >/dev/null 2>&1", shell=True)
    ag(False)
    if not hazirla(apk):
        return
    adb("root"); time.sleep(5); adb("wait-for-device")
    o = Oyun(); o.ac(); o.isim(); o.sahne_goruldu = True; o.gir(); time.sleep(4)
    k = o.kaydi_al(); k["level"] = 60; donat(k); k["story"].update(guide=99, guide_on=False, main=99, main_on=False, main_v=2)
    k["inv"] = k.get("inv", {})
    kaynak = Path(__file__).parent.parent / "Rust/Core"
    metin = (kaynak / "Story.rs").read_text(encoding="utf-8")
    sira = re.findall(r'^    q!\("(\w+)"', metin[metin.index("pub const MAIN"):metin.index("/// Perdeler")], re.M)
    ini = re.search(r'Landmark \{\s*id: "hollow".*?tx: ([\d.]+),\s*ty: ([\d.]+)', (kaynak / "World.rs").read_text(encoding="utf-8"), re.S)
    for silah, x, y in (("w_katana", 128.5, 252.0), ("ev_titan_weapon", 158.0, 226.0), ("w_bat", 168.0, 320.0), ("w_handaxe", float(ini[1]) + 4.5, float(ini[2]) + 3.0)):
        k["eq"]["weapon"] = silah; k["last_pos"] = [x * 64, y * 64]
        if silah == "w_handaxe":   # Fısıldayan'a karşı: yardakçıları ve ağaçlarıyla gerçek bir dövüş
            k["level"] = 40; k["story"].update(main=sira.index("a_whisper"), main_on=True, main_n=0)
        o.kayitla_ac(k); time.sleep(9); o.bekle(silah, o.oyunda, bas=(0.5, 0.45)); ad = f"{silah}_{int(x)}"; o.an(ad)
        cekim = subprocess.Popen(["adb", "shell", "screenrecord", "--size", "1200x540", "--time-limit", "30", "--bit-rate", "10000000", "/sdcard/k.mp4"]); time.sleep(1.5)
        for tur in range(3):
            o.agir(0.86, 0.78); time.sleep(0.6)
            for a, b in ((0.05, 0), (-0.05, 0), (0, -0.09), (0, 0.09)):
                sh("input", "swipe", *(str(int(v)) for v in (o.W * 0.86, o.H * 0.78, o.W * (0.86 + a), o.H * (0.78 + b), 700)))
        cekim.wait(); time.sleep(1); OUT.mkdir(parents=True, exist_ok=True); adb("pull", "/sdcard/k.mp4", str(OUT / f"{ad}.mp4"))
        subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(OUT / f"{ad}.mp4"), "-vf", "mpdecimate,scale=1000:-2", "-vsync", "vfr", "-q:v", "3", str(OUT / f"{ad}_%03d.jpg")]); (OUT / f"{ad}.mp4").unlink(missing_ok=True)
        o.an(f"{ad}_son")
    # araba: yuvadaki tuşla çağrılır, dört yana sürülür
    k["story"].update(main=99, main_on=False); k["veh_eq"] = "veh_car"; k["last_pos"] = [128.5 * 64, 252.0 * 64]
    o.kayitla_ac(k); time.sleep(9); o.bekle("araba", o.oyunda, bas=(0.5, 0.45)); o.an("araba_yok")
    if Gezgin(o.W, o.H).bas("Araç"):
        for n, (a, b) in enumerate(((0.07, 0), (0.05, 0.1), (0, 0.13), (-0.05, 0.1), (-0.07, 0), (-0.05, -0.1), (0, -0.13), (0.05, -0.1))):
            surus = subprocess.Popen(["adb", "shell", "input", "swipe", *(str(int(v)) for v in (o.W * 0.12, o.H * 0.76, o.W * (0.12 + a), o.H * (0.76 + b), 3000))])
            time.sleep(1.8); o.an(f"araba_{n}"); surus.wait()
    else:
        hata.append("Araç tuşu bulunamadı")
    o.gunluk_bak()


def story_end(apk):
    """Son üç patron ve üç ara sahne"""
    story(apk, son=True)


def story(apk, son=False):
    """Emülatörün kök yetkisiyle kayıt dosyası ileri alınır: her patronun ve hikâye sahnesinin olduğu yerde oyuna girilir."""
    ag(False)
    if not hazirla(apk):
        return
    adb("root"); time.sleep(5); adb("wait-for-device")
    kaynak = (Path(__file__).parent.parent / "Rust/Core")
    metin = (kaynak / "Story.rs").read_text(encoding="utf-8")
    sira = re.findall(r'^    q!\("(\w+)"', metin[metin.index("pub const MAIN"):metin.index("/// Perdeler")], re.M)
    yerler = {m[0]: (float(m[1]), float(m[2])) for m in re.findall(r'Landmark \{\s*id: "(\w+)".*?tx: ([\d.]+),\s*ty: ([\d.]+)', (kaynak / "World.rs").read_text(encoding="utf-8"), re.S)}
    kare = float(re.search(r"pub const TILE: f32 = ([\d.]+)", (kaynak / "World.rs").read_text(encoding="utf-8"))[1])
    o = Oyun(); o.sahne_goruldu = True
    o.ac(); o.isim(); o.gir(); time.sleep(5)
    kayit = o.kaydi_al(); g = Gezgin(o.W, o.H)

    def bolum(ad, gorev, yer, seviye, dx=4.5, dy=3.0):
        k = json.loads(json.dumps(kayit))
        k["level"], k["last_pos"] = seviye, [(yerler[yer][0] + dx) * kare, (yerler[yer][1] + dy) * kare]
        donat(k)
        k["story"].update(guide=99, guide_on=False, main=sira.index(gorev), main_on=True, main_n=0, main_v=2)
        o.kayitla_ac(k)

    patronlar = (("Fısıldayan", "a_whisper", "hollow", 50), ("Sirenci", "b_siren", "square", 50), ("Kor_Ana", "c_ember", "kiln", 50), ("Kum_Akrebi", "d_scorpion", "wreck", 50),
                 ("Bataklık_Devi", "e_giant", "sink", 50), ("Demir_Titan", "f_iron", "hangar", 50), ("Varga", "h_varga", "ship", 50))
    for ad, gorev, yer, seviye in patronlar[4:] if son else patronlar[:4]:
        bolum(ad, gorev, yer, seviye)
        for i in range(2):
            time.sleep(3); o.an(f"{ad}_giriş_{i + 1}")
        # yavaş emülatörde bot dövüş görülmeden ölebilir: ölüm penceresi de dövüşün geldiğini gösterir
        o.bekle(f"{ad} dövüşü", lambda: o.oyunda() or any("Yeniden Doğ" in d[0] for d in g.dugmeler()), bas=(0.5, 0.45))
        x, y = o.W * 0.86, o.H * 0.78; hak = 2
        for i in range(8):
            if hak and not o.oyunda():   # öldüyse dövüşe baştan girer: sekiz görüntünün hepsi ölüm penceresi olmasın
                hak -= 1; bolum(ad, gorev, yer, seviye); time.sleep(6)
                o.bekle(f"{ad} yeniden", lambda: o.oyunda() or any("Yeniden Doğ" in d[0] for d in g.dugmeler()), bas=(0.5, 0.45))
            # olduğu yerde durmaz: patronun çevresinde döner
            p, q = o.W * 0.12, o.H * 0.76
            ux, uy = ((0.08, 0), (0, 0.16), (-0.08, 0), (0, -0.16))[i % 4]
            sh("input", "swipe", *(str(int(v)) for v in (p, q, p + o.W * ux, q + o.H * uy, 900)))
            for a, b in ((-0.05, 0), (-0.04, -0.06), (0, -0.09)):
                sh("input", "swipe", *(str(int(v)) for v in (x, y, x + o.W * a, y + o.H * b, 500)))
            o.an(f"{ad}_dövüş_{i + 1}")
    for ad, gorev, yer, seviye in (("Arşiv", "b_archive", "archive", 15), ("İtiraf", "e_find", "mire", 32), ("Gemi", "h_ship", "ship", 45)) if son else ():
        bolum(ad, gorev, yer, seviye, 0, 2.0)
        for i in range(6):
            time.sleep(4); o.an(f"{ad}_sahne_{i + 1}")
    o.gunluk_bak()


if __name__ == "__main__":
    is_, *a = sys.argv[1:] or [""]
    if is_ not in ("play", "opening", "tour", "nature", "maps", "forest", "forest_end", "story", "story_end", "battle", "deep", "long", "update", "guide", "publish"):
        sys.exit(__doc__)
    if is_ == "publish":
        sys.exit(publish(*a))
    a[0] = str(next(iter(sorted(Path().glob(a[0]))), a[0]))
    if os.environ.get("API"):
        emulator_ac()
    globals()[is_](*a)
    yaz("SONUÇ: " + ("temiz" if not hata else "HATA\n" + "\n".join(dict.fromkeys(hata[:30]))))
    sys.exit(1 if hata else 0)
