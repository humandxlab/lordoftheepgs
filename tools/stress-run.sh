#!/usr/bin/env bash
# Adds one very large Xtream provider through phone setup and watches the app: time until the guide shows,
# memory, crashes and freezes (ANR). Usage: stress-run.sh <apk> <out dir> <fake|real>
#   fake: the pretend provider at large-provider scale (FAKE_SCALE=big). Screens are saved.
#   real: a real login from REAL_XTREAM_* secrets. Only numbers are written: no screens, no logcat, no names,
#         links or logins, because the results branch is public.
set -u
APK="$1"; OUT="$2"; MODE="$3"; PKG=com.lordoftheepgs.tv
TOOLS="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
R="$OUT/result-$MODE.txt"; : > "$R"
note() { echo "$*" | tee -a "$R"; }
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done
sleep 20
adb shell input keyevent KEYCODE_WAKEUP
adb install -r "$APK" > /dev/null || { note "install failed"; exit 0; }
adb logcat -c
shot() { [ "$MODE" = fake ] && adb exec-out screencap -p > "$OUT/$MODE-$1.png"; true; }
crashed() { adb logcat -d -b crash | grep -q "Process: $PKG"; }
anr() { adb logcat -d | grep -q "ANR in $PKG"; }
alive() { adb shell pidof $PKG > /dev/null 2>&1; }
pss() { adb shell dumpsys meminfo $PKG 2>/dev/null | awk '/TOTAL PSS:/{print $3; exit} /^ *TOTAL /{print $2; exit}'; }

if [ "$MODE" = fake ]; then
  mkdir -p /tmp/lot-test
  ffmpeg -loglevel error -y -f lavfi -i testsrc2=size=640x360:rate=25 -t 120 -c:v libx264 -preset ultrafast -pix_fmt yuv420p -f mpegts /tmp/lot-test/test.ts || true
  FAKE_SCALE=big python3 "$TOOLS/fake-provider.py" 8765 /tmp/lot-test/test.ts 2> /dev/null &
  sleep 3
  PAYLOAD='{"type":"xtream","server":"http://10.0.2.2:8765","username":"tester","password":"test-pass-123"}'
else
  PAYLOAD='@env'
fi

# Point the update check at nothing so its notice (this debug build has a low version) cannot cover the guide.
adb shell am start -W -n $PKG/.MainActivity --es update_url http://127.0.0.1:9/none.json --es open_screen phone_setup > /dev/null
sleep 8
url=$(adb shell run-as $PKG cat files/pairing.txt | tr -d '\r')
case "$url" in https://matriarch.humandx.ca/pair\?c=*) ;; *) note "pairing link missing"; exit 0;; esac
node "$TOOLS/pair-phone.mjs" "$url" "$PAYLOAD" --post | sed 's/^/relay: /' | tee -a "$R"
T0=$(date +%s)
shot 01-after-pair
# Watch for up to 20 minutes: note when the guide has channels, memory every 30 s, and any crash or ANR.
peak=0; guide=""
for i in $(seq 1 40); do
  sleep 30
  p=$(pss); [ -n "$p" ] && [ "$p" -gt "$peak" ] 2>/dev/null && peak=$p
  if [ -z "$guide" ] && adb shell run-as $PKG ls databases 2>/dev/null | grep -q .; then
    n=$(adb shell "run-as $PKG sh -c 'ls -l databases'" 2>/dev/null | awk '{s+=$5} END {print s+0}')
    [ "${n:-0}" -gt 1000000 ] && guide=$(( $(date +%s) - T0 ))
  fi
  [ "$i" = 4 ] && shot 02-two-minutes
  crashed && { note "CRASH after $(( $(date +%s) - T0 )) s"; break; }
  anr && { note "ANR after $(( $(date +%s) - T0 )) s"; break; }
  alive || { note "app not running after $(( $(date +%s) - T0 )) s"; break; }
done
note "database over 1 MB after: ${guide:-never} s"
note "peak memory (PSS, KB): $peak"
# Use the guide like a viewer: page down and across, then open the Back panel; it must stay responsive.
adb shell am start -n $PKG/.MainActivity --es open_screen guide > /dev/null; sleep 5
shot 03-guide
# Each "adb shell input" call starts a process on the device (~0.4 s on the emulator), so timing a loop of them
# measures the driver, not the app. Send the presses in one call and read the app's own frame timings instead.
adb shell dumpsys gfxinfo $PKG reset > /dev/null
t=$(date +%s%N)
adb shell input keyevent $(printf 'KEYCODE_DPAD_DOWN %.0s' $(seq 1 30)) $(printf 'KEYCODE_DPAD_RIGHT %.0s' $(seq 1 10))
sleep 2
note "40 key presses sent in one call, settled after: $(( ($(date +%s%N) - t) / 1000000 )) ms (includes a 2 s wait)"
adb shell dumpsys gfxinfo $PKG | grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile" | sed 's/^ */frames: /' | while read -r l; do note "$l"; done
shot 04-guide-moved
adb shell input keyevent KEYCODE_BACK; sleep 2; shot 05-back-panel
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK
sleep 5
crashed && note "CRASH while using the guide"
anr && note "ANR while using the guide"
alive && note "still running at the end" || note "not running at the end"
# The app's own redacted crash note, fake runs only (real ones could carry provider details in messages).
[ "$MODE" = fake ] && adb shell run-as $PKG cat files/crash.log > "$OUT/fake-app-crash-log.txt" 2>/dev/null
[ "$MODE" = fake ] && adb logcat -d -b crash > "$OUT/fake-crash-buffer.txt"
exit 0
