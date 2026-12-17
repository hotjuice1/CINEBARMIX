#!/usr/bin/env bash
set -euo pipefail
# No network interface except loopback. adb and the emulator share this ephemeral namespace.
test "$(id -u)" != 0
test "$(ip -o link show | wc -l)" = 1
ip -brief link show lo
test -z "$(ip route show)"
test -z "$(ip -6 route show default)"
adb start-server
finish() {
  if [[ $? != 0 ]]; then
    tail -40 tv-results/emulator.log || true
    adb devices
    for dump in tv-results/*.xml; do
      if [[ -s "$dump" ]]; then echo "$dump"; head -c 1200 "$dump"; echo; fi
    done
    timeout 10 adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" || true
    timeout 10 adb exec-out screencap -p > tv-results/failure.png || true
    timeout 10 adb logcat -d -t 500 > tv-results/logcat.txt || true
  fi
  timeout 10 adb logcat -d CINEBARMIX:I AndroidRuntime:E '*:S' | tee tv-results/player.log || true
  timeout 10 adb emu kill || true
}
trap finish EXIT
emulator -avd cinebar -no-metrics -cores 2 -memory 3072 -partition-size 3072 -port 5554 -accel on -no-window -no-snapshot -no-audio \
  -no-boot-anim -gpu swangle > tv-results/emulator.log 2>&1 &
pid=$!
deadline=$((SECONDS + 300))
until [[ "$(timeout 5 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == 1 ]]; do
  kill -0 "$pid" || { echo "::error::TV emulator exited during boot"; exit 1; }
  (( SECONDS < deadline )) || { echo "::error::TV boot timed out"; exit 1; }
  sleep 3
done
timeout 90 adb wait-for-device
until timeout 6 adb shell pm path android | grep -q '^package:' && timeout 5 adb shell wm size | grep -q 'Physical size'; do
  (( SECONDS < deadline )) || exit 1
  sleep 3
done
adb shell settings put global device_provisioned 1
adb shell settings put secure user_setup_complete 1
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard

apk=app/build/outputs/apk/debug/app-debug.apk
if [[ -f upgrade/previous.apk ]]; then
  timeout 90 adb wait-for-device install --no-streaming upgrade/previous.apk
  python3 -u tools/offline-tv.py --upgrade "$apk"
  mkdir tv-results/upgrade
  mv tv-results/*.xml tv-results/upgrade/
  adb shell am force-stop com.cinebarmix
else
  timeout 90 adb wait-for-device install --no-streaming "$apk"
fi
adb logcat -v threadtime -T 1 'CINEBARMIX:I' 'AndroidRuntime:E' 'ActivityManager:W' 'HWUI:W' '*:E' > tv-results/live.log &
python3 -u tools/offline-tv.py
