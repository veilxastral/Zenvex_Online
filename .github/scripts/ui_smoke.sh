#!/usr/bin/env bash
# Emülatörde uygulamayı açar: önce normal açılış (lobi), sonra otomatik gösterim (Demo.kt) ekranları gezer.
# Çıktı: artifacts/ altında ekran görüntüleri, logcat ve özet.
set -x
mkdir -p artifacts
APK=$(ls apk/*.apk | head -1)
adb install -r -g "$APK" || exit 1
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
# sistem uyarıları görüntüyü kapatmasın: tam ekran ipucu ve yavaş başlatıcının "yanıt vermiyor" penceresi
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put global hide_error_dialogs 1
adb shell settings put global anr_show_background 0
sleep 20
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
adb logcat -c

WHY='ANR in|am_anr|Killing [0-9]|am_kill|am_proc_died|has died|Force finishing|FATAL|Fatal signal|backtrace|#0[0-9] pc|AndroidRuntime|panicked|lowmemorykiller|am_crash|WIN DEATH'
# uygulamayı açar; yavaş emülatörde sistem öldürürse nedenini yazıp yeniden dener
launch() {
  for i in 1 2 3; do
    adb shell am start -W -n com.zenvex.online/.MainActivity "$@"
    sleep 6
    if adb shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity|ResumedActivity:' | grep -q com.zenvex.online; then return 0; fi
    echo "== açılış $i: uygulama önde değil" >> artifacts/summary.txt
    adb logcat -b all -d | grep -E "$WHY" | grep -iE 'zenvex|DEBUG|libc|lowmem' | tail -40 >> artifacts/summary.txt
    adb shell dumpsys activity activities | grep -E 'ResumedActivity' >> artifacts/summary.txt
    # "yanıt vermiyor" ise ana iş parçacığı nerede takılmış
    adb root > /dev/null 2>&1 || true; sleep 2
    adb shell 'for f in $(ls -t /data/anr/* 2>/dev/null | head -1); do grep -A45 "\"main\" prio" $f | head -60; grep -A14 "\"RenderThread\"" $f | head -20; done' >> artifacts/summary.txt 2>&1 || true
  done
  return 1
}

# 1) normal açılış: açılış ekranı + lobi
launch
sleep 6
adb exec-out screencap -p > artifacts/00_lobby.png
sleep 8
# ilk açılış bilgilendirmesini kapat (düğme ekranın altında, ortada), lobiyi gör
read -r A B <<< "$(adb shell wm size | tr -d '\r' | tail -1 | sed 's/.*: //; s/x/ /')"
W=$((A > B ? A : B)); H=$((A > B ? B : A))
adb shell input tap $((W / 2)) $((H * 915 / 1000))
sleep 6
adb exec-out screencap -p > artifacts/00_lobby_b.png
adb shell am force-stop com.zenvex.online

# 2) otomatik gösterim: uygulama "ZXDEMO: ready <ad>" yazınca ekranı yakala
adb logcat -c
launch --es screen Loading --ez demo true --es lang "${DEMO_LANG:-tr}"
mkdir -p artifacts/demo
timeout 420 adb logcat -v brief -s ZXDEMO:I | while read -r line; do
  case "$line" in
    *"ready "*) n=$(echo "$line" | sed 's/.*ready //' | tr -d '\r'); adb exec-out screencap -p > "artifacts/demo/$n.png" < /dev/null ;;
    *" done"*) break ;;
  esac
done
adb exec-out screencap -p > artifacts/99_last.png
adb logcat -d > artifacts/logcat.txt
grep -E "ZXDEMO|libzenvex|$WHY" artifacts/logcat.txt | tail -200 >> artifacts/summary.txt || true

# 3) ilk kurulum açılışı 5 kez: her seferinde veri ve çizim önbelleği silinir, kaçında "yanıt vermiyor" çıktığı sayılır
adb shell am force-stop com.zenvex.online
bad=0
for i in 1 2 3 4 5; do
  adb shell pm clear com.zenvex.online > /dev/null
  adb logcat -b all -c || true
  adb shell am start -W -n com.zenvex.online/.MainActivity | grep TotalTime || true
  sleep 14
  if adb logcat -b all -d | grep -E 'am_anr|am_crash' | grep -q com.zenvex.online; then bad=$((bad + 1)); fi
done
echo "== temiz ilk açılış: 5 denemede $bad takılma" | tee -a artifacts/summary.txt
ls -la artifacts artifacts/demo || true
# eksik tur yeşil görünmesin (görüntüler yine de dala konur)
n=$(ls artifacts/demo/*.png 2>/dev/null | wc -l)
[ "$n" -ge 24 ] || { echo "Tur eksik: $n ekran"; exit 1; }
exit 0
