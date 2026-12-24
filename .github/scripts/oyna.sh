#!/usr/bin/env bash
# Deneme oyuncusunu emülatörde çalıştırır. "ikili" senaryoda ikinci bir emülatör daha açar.
# Kullanım: oyna.sh <tek|ikili|yalniz> <dil> <dakika> <api>
set -x
sen=$1 dil=$2 dk=$3 api=$4
if [ "$sen" = ikili ]; then
  echo no | "$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd --force -n ikinci --abi google_apis/x86_64 --package "system-images;android-$api;google_apis;x86_64" --device pixel_6
  nohup "$ANDROID_HOME/emulator/emulator" -avd ikinci -port 5556 -no-window -gpu swiftshader_indirect -no-snapshot -noaudio -no-boot-anim -memory 3072 > ikinci.log 2>&1 &
  timeout 300 adb -s emulator-5556 wait-for-device shell 'while [ -z "$(getprop sys.boot_completed)" ]; do sleep 2; done' || { tail -50 ikinci.log; exit 1; }
fi
adb devices
# tur sürerken de görülebilsin: her 3 dakikada bir ara sonuç
if [ -n "${GITHUB_TOKEN:-}" ] && [ -n "${ZX_DAL:-}" ]; then
  (while sleep 180; do bash .github/scripts/publish_shots.sh artifacts "$ZX_DAL" >/dev/null 2>&1; done) & ara=$!
fi
apk=paket/deneme.apk; if [ "$sen" = yalniz ]; then apk=paket/cevrimdisi.apk; fi
python3 tools/deneme/emulator.py "$apk" artifacts "$sen" "$dil" "$dk"
kill "${ara:-}" 2>/dev/null || true
adb -s emulator-5556 emu kill || true
grep -c "SORUN\|COKME" artifacts/rapor.txt || true
exit 0
