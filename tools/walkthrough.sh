#!/usr/bin/env bash
# Installs the app on a running emulator, walks the main screens with remote keys and saves a
# screenshot of each. Fails if the app crashes. Usage: walkthrough.sh <apk> <out dir>
set -u
APK="$1"; OUT="$2"; PKG=com.lordoftheepgs.tv
mkdir -p "$OUT"
adb wait-for-device
# Wait for a full boot and a settled launcher before touching anything.
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done
sleep 30
adb shell wm size
adb shell input keyevent KEYCODE_WAKEUP
adb shell settings put global window_animation_scale 0
adb install -r "$APK" || exit 1
adb logcat -c
shot() { sleep "${2:-2}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }
key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 0.6; done; }
crashed() { adb logcat -d -b crash | grep -q "$PKG"; }

adb shell am start -W -n $PKG/.MainActivity | tee "$OUT/start.txt"
sleep 8
adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" | tee "$OUT/focus.txt"
shot 01-first-run 2
# "Look around with sample channels" is the second button.
key KEYCODE_DPAD_DOWN KEYCODE_DPAD_CENTER
shot 02-guide 3
key KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_CENTER
shot 03-guide-select 2
key KEYCODE_BACK
key KEYCODE_DPAD_UP KEYCODE_DPAD_UP KEYCODE_DPAD_UP
shot 04-header-focus 2
for i in 1 2 3 4 5 6; do
  key KEYCODE_DPAD_RIGHT KEYCODE_DPAD_CENTER
  shot "05-tab-$i" 3
done
key KEYCODE_SEARCH
shot 06-search 2
key KEYCODE_BACK KEYCODE_BACK
key KEYCODE_7
shot 07-number-entry 1
sleep 3
shot 08-after-number 1
key KEYCODE_PROG_RED
shot 09-red-key 2
key KEYCODE_BACK KEYCODE_BACK KEYCODE_BACK
shot 10-back 2
adb logcat -d > "$OUT/logcat.txt"
adb logcat -d -b crash > "$OUT/crash.txt"
if crashed; then echo "App crashed"; cat "$OUT/crash.txt"; exit 1; fi
echo "Walkthrough finished without a crash"
