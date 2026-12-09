#!/usr/bin/env bash
# Installs the debug app on a running emulator, opens each main screen, saves a screenshot of it and
# tries the remote on a few. Fails if the app crashes. Usage: walkthrough.sh <apk> <out dir>
set -u
APK="$1"; OUT="$2"; PKG=com.lordoftheepgs.tv
mkdir -p "$OUT"
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done
sleep 30
adb shell wm size | tee "$OUT/screen-size.txt"
adb shell input keyevent KEYCODE_WAKEUP
adb install -r "$APK" || exit 1
adb logcat -c
shot() { sleep "${2:-2}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }
key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 0.7; done; }
open() { adb shell am start -n $PKG/.MainActivity --es open_screen "$1" > /dev/null; }

adb shell am start -W -n $PKG/.MainActivity | tee "$OUT/start.txt"
shot 00-launch 6
n=1
for s in first_run guide now_next search settings add_playlist vod recordings reminders rules details_live details_next record pin exit sports followed schedule; do
  open "$s"
  shot "$(printf '%02d' $n)-$s" 3
  n=$((n+1))
done
# Remote checks on the guide.
open guide; sleep 2
key KEYCODE_DPAD_DOWN KEYCODE_DPAD_RIGHT
shot 20-guide-moved 1
key KEYCODE_DPAD_CENTER
shot 21-guide-select 2
key KEYCODE_BACK
key KEYCODE_2 KEYCODE_4
shot 22-number-entry 1
sleep 3
shot 23-after-number 1
open first_run; sleep 2
key KEYCODE_DPAD_DOWN
shot 24-first-run-focus 1
key KEYCODE_DPAD_RIGHT
shot 25-first-run-focus-right 1
open settings; sleep 2
key KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN
shot 26-settings-moved 1
# Live video: a test playlist of public HLS streams with a TV Guide around now. Checks playback,
# the banner, mini guide, menu, the preview inside the guide, PiP and multiview.
python3 "$(dirname "$0")/test-guide.py" /tmp/lot-test > /dev/null
adb shell run-as $PKG mkdir -p files
for f in test.m3u test.xml; do
  # adb joins arguments with spaces, so the inner command is quoted for the device shell.
  adb exec-in "run-as $PKG sh -c 'cat > files/$f'" < "/tmp/lot-test/$f"
done
adb shell run-as $PKG ls -l files | tee "$OUT/test-files.txt"
adb shell am start -n $PKG/.MainActivity --ez test_playlist true > /dev/null
shot 30-live-loading 4
sleep 25
shot 31-live-guide 1
key KEYCODE_DPAD_CENTER
shot 32-player 10
# OK shows the banner; it hides after a few seconds, so the shot is taken straight away.
key KEYCODE_DPAD_CENTER
shot 33-banner 0
key KEYCODE_DPAD_LEFT
shot 34-mini-guide 1
key KEYCODE_BACK
key KEYCODE_MENU
shot 35-player-menu 1
key KEYCODE_BACK
key KEYCODE_BACK
shot 36-guide-preview 4
# First OK on another live programme plays it in the preview; the guide stays put.
key KEYCODE_DPAD_DOWN KEYCODE_DPAD_CENTER
shot 37-guide-preview-switched 6
key KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT
shot 37b-guide-scrolled 2
key KEYCODE_DPAD_LEFT KEYCODE_DPAD_LEFT KEYCODE_DPAD_LEFT KEYCODE_DPAD_LEFT KEYCODE_DPAD_CENTER
shot 42-channel-menu 2
key KEYCODE_BACK
shot 42b-channel-menu-closed 1
# Second OK on the channel already in the preview goes full screen.
key KEYCODE_DPAD_RIGHT KEYCODE_DPAD_CENTER
sleep 6
key KEYCODE_CHANNEL_UP
shot 38-channel-up 8
key KEYCODE_WINDOW
shot 39-pip 6
key KEYCODE_BACK
shot 39a-pip-corner 3
# Opening the app again brings the PiP window back to full screen.
adb shell am start -n $PKG/.MainActivity > /dev/null
shot 39b-pip-return 4
key KEYCODE_MENU KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_CENTER
shot 40-multiview-pick 3
key KEYCODE_DPAD_CENTER
shot 41-multiview 10
key KEYCODE_BACK KEYCODE_BACK
adb shell dumpsys activity activities | grep -iE "pinned|mResumedActivity" > "$OUT/activities.txt" || true
adb logcat -d > "$OUT/logcat.txt"
adb logcat -d -b crash > "$OUT/crash.txt"
if grep -q "Process: $PKG" "$OUT/crash.txt"; then echo "App crashed"; grep -A20 "Process: $PKG" "$OUT/crash.txt"; exit 1; fi
echo "Walkthrough finished without a crash"
