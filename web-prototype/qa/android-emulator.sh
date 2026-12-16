#!/usr/bin/env bash
set -euo pipefail
out=web-prototype/qa/evidence/android
mkdir -p "$out"
pkg=com.cinebarmix.personal.tv
trap 'adb logcat -d > "$out/logcat.txt" || true; adb shell dumpsys meminfo "$pkg" > "$out/meminfo.txt" || true; adb shell dumpsys gfxinfo "$pkg" framestats > "$out/framestats.txt" || true; adb exec-out screencap -p > "$out/final.png" || true' EXIT
adb shell wm size 1920x1080
adb install -r web-prototype/android-tv/app/build/outputs/apk/debug/app-debug.apk
adb shell dumpsys webviewupdate > "$out/webview.txt"
adb logcat -c
adb shell am start -W -n "$pkg/.MainActivity" | tee "$out/start.txt"
grep -q 'Status: ok' "$out/start.txt"
sleep 8
adb shell pidof "$pkg"
adb shell dumpsys gfxinfo "$pkg" reset
adb exec-out screencap -p > "$out/start.png"
snapshot() {
  adb shell uiautomator dump /sdcard/cine-ui.xml >/dev/null
  adb pull /sdcard/cine-ui.xml "$out/$1.xml" >/dev/null
}
snapshot home
grep -q 'Главная' "$out/home.xml"
adb shell input keyevent KEYCODE_DPAD_DOWN KEYCODE_DPAD_CENTER
sleep 2
snapshot search
grep -q 'Поиск' "$out/search.xml"
adb shell input keyevent KEYCODE_BACK
sleep 2
snapshot back
grep -q 'Главная' "$out/back.xml"
for i in $(seq 1 5); do
  adb shell input keyevent KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_CENTER
  sleep 1
  adb shell input keyevent KEYCODE_BACK
  sleep 1
done
adb shell pidof "$pkg"
# Repeated native remote navigation with periodic memory snapshots.
adb shell dumpsys meminfo "$pkg" > "$out/memory-before.txt"
adb shell dumpsys gfxinfo "$pkg" reset
for i in $(seq 1 30); do
  adb shell input keyevent KEYCODE_DPAD_DOWN KEYCODE_DPAD_CENTER
  sleep 0.4
  adb shell input keyevent KEYCODE_BACK
  sleep 0.4
  adb shell pidof "$pkg" >/dev/null
  if (( i % 10 == 0 )); then
    adb shell dumpsys meminfo "$pkg" > "$out/memory-cycle-$i.txt"
    adb exec-out screencap -p > "$out/cycle-$i.png"
  fi
done
adb shell dumpsys gfxinfo "$pkg" framestats > "$out/navigation-framestats.txt"
adb shell dumpsys meminfo "$pkg" > "$out/memory-after.txt"
adb shell dumpsys activity activities > "$out/activities.txt"
adb logcat -d -b crash > "$out/crash.txt"
if grep -q "Process: $pkg," "$out/crash.txt"; then exit 1; fi
echo 'APK launch, native key input and process survival: PASS; XML checks verify text presence, not focus or rendered FPS.'
