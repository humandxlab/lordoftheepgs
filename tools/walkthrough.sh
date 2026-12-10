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
shot() {
  sleep "${2:-2}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"
  # Address space, heap and thread count of the app after every shot: a 32-bit box dies near 4 GB VmSize.
  local pid; pid=$(adb shell pidof $PKG 2>/dev/null | tr -d '\r')
  if [ -n "$pid" ]; then
    echo "$1 $(adb shell "grep -E '^(VmSize|VmRSS|Threads):' /proc/$pid/status" 2>/dev/null | tr -s ' \t\r\n' ' ')" >> "$OUT/memory.txt"
  else echo "$1 (no process)" >> "$OUT/memory.txt"; fi
}
key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 0.7; done; }
open() { adb shell am start -n $PKG/.MainActivity --es open_screen "$1" > /dev/null; }
# Gate: the run must prove what it claims. Records problems in gate.txt; any line there fails the walkthrough.
gate() { echo "$*" | tee -a "$OUT/gate.txt"; }
# Is the top-left preview moving? Two raw frames 1.5 s apart, compared over the preview region only.
moving() {
  adb exec-out screencap > /tmp/mv-a.raw; sleep 1.5; adb exec-out screencap > /tmp/mv-b.raw
  python3 - /tmp/mv-a.raw /tmp/mv-b.raw <<'PY'
import sys, struct
def frame(p):
    b = open(p, 'rb').read()
    w, h = struct.unpack('<II', b[:8]); head = len(b) - w * h * 4
    return w, h, b[head:]
w, h, a = frame(sys.argv[1]); _, _, c = frame(sys.argv[2])
x0, x1, y0, y1 = int(w * 0.05), int(w * 0.24), int(h * 0.06), int(h * 0.26)
diff = sum(1 for y in range(y0, y1, 4) for x in range(x0, x1, 4) if a[(y * w + x) * 4:(y * w + x) * 4 + 3] != c[(y * w + x) * 4:(y * w + x) * 4 + 3])
sys.exit(0 if diff > 20 else 1)
PY
}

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
# Back from Details; reopen the guide fresh (a Back on the guide itself would open the panel) before the digits.
key KEYCODE_BACK
open guide; sleep 4
key KEYCODE_DPAD_DOWN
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
ok=no; for i in 1 2; do moving && { ok=yes; break; }; done
[ $ok = yes ] || gate "test playlist: preview video is not moving"
# Focus must start on a guide cell: Down and Right move it, OK goes full screen.
key KEYCODE_DPAD_DOWN
shot 31a-live-guide-down 1
key KEYCODE_DPAD_RIGHT
shot 31b-live-guide-right 1
key KEYCODE_DPAD_LEFT KEYCODE_DPAD_UP
key KEYCODE_DPAD_CENTER
shot 32-player 10
# TiviMate-style: Info shows the banner (top) and programme bar (bottom); OK opens the channel list, Right
# shows that channel's schedule, Left the groups; Menu opens the bottom menu bar.
key KEYCODE_INFO
shot 33-banner 0
# The logo strip on the banner after a zap.
key KEYCODE_CHANNEL_UP
shot 33a-banner-logo-strip 1
key KEYCODE_CHANNEL_DOWN
sleep 2
key KEYCODE_DPAD_CENTER
shot 34-channel-list 1
# Real input focus, as an accessibility client sees it (QA reads focused="true"), about 2.5 s after OK.
adb shell uiautomator dump /sdcard/ui34.xml > /dev/null 2>&1
adb shell cat /sdcard/ui34.xml 2>/dev/null | grep -o '<node [^>]*focused="true"[^>]*>' | sed 's/ bounds=.*//' > "$OUT/focus-34.txt" || true
[ -s "$OUT/focus-34.txt" ] || echo "no focused node (or the dump failed while video played)" > "$OUT/focus-34.txt"
key KEYCODE_DPAD_RIGHT
shot 34a-channel-schedule 1
key KEYCODE_BACK KEYCODE_DPAD_LEFT
shot 34b-channel-groups 1
key KEYCODE_BACK KEYCODE_BACK
key KEYCODE_MENU
shot 35-player-menu 1
key KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT
shot 35b-player-menu-moved 1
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
# Watch from the channel menu goes full screen.
key KEYCODE_DPAD_CENTER
sleep 2
key KEYCODE_DPAD_CENTER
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

# ---- Every kind of source, end to end, against a pretend provider on this machine ----
# Xtream (6,000 channels and a 127 MB two-week guide, the size that crashed phone setup), M3U URL
# over plain http, a Stalker portal with its own guide, a local file, and phone setup by QR code
# (a wrong password first, which must reopen the form for the remote, then a working one).
TOOLS="$(cd "$(dirname "$0")" && pwd)"
ffmpeg -loglevel error -y -f lavfi -i testsrc2=size=1280x720:rate=25 -f lavfi -i sine=frequency=440 -t 600 \
  -c:v libx264 -preset ultrafast -pix_fmt yuv420p -c:a aac -f mpegts /tmp/lot-test/test.ts || echo "ffmpeg missing: streams won't play"
# Movies at a real big provider's size (28,348 films froze 0.1.46 on a Shield when Movies opened).
FAKE_VOD=28348 FAKE_SERIES=4000 python3 "$TOOLS/fake-provider.py" 8765 /tmp/lot-test/test.ts 2> "$OUT/fake-provider.log" &
FAKE=$!
sleep 3
P=http://10.0.2.2:8765
src() { adb shell am start -n $PKG/.MainActivity "$@" > /dev/null; }
crashed() { adb logcat -d -b crash | grep -q "Process: $PKG"; }

# Phone setup through the live humandx.ca relay: this machine plays the phone (WebCrypto, like the page).
open phone_setup
shot 50-phone-setup 6
pair_post() {
  local url; url=$(adb shell run-as $PKG cat files/pairing.txt | tr -d '\r')
  echo "$url" | grep -q '^https://matriarch.humandx.ca/pair?c=' || echo "pairing url is not the relay" | tee -a "$OUT/sources.txt"
  node "$TOOLS/pair-phone.mjs" "$url" "$2" --post | sed "s/^/$1 /" | tee -a "$OUT/sources.txt"
}
pair_post wrong "{\"type\":\"xtream\",\"server\":\"$P\",\"username\":\"tester\",\"password\":\"test-pass-12\"}"
shot 51-phone-wrong-password 14
crashed && echo "CRASH after phone post (wrong password)" | tee -a "$OUT/sources.txt"
# The remote fallback: the form is open with the phone's details; fix the password and add.
key KEYCODE_DPAD_DOWN KEYCODE_DPAD_RIGHT KEYCODE_DPAD_DOWN
shot 52-remote-password-focus 1
key KEYCODE_DPAD_CENTER
sleep 1
adb shell input keyevent KEYCODE_MOVE_END
adb shell input text 3
shot 53-remote-typed 1
# Done on the password field submits the form.
key KEYCODE_ENTER
shot 55-xtream-loading 10
for i in 1 2 3 4 5 6 7 8 9 10 11 12; do sleep 20; crashed && break; done
shot 56-xtream-added 1
crashed && echo "CRASH while adding the big Xtream provider" | tee -a "$OUT/sources.txt"

# Phone setup that works: an M3U link over plain http.
open phone_setup
sleep 6
pair_post m3u "{\"type\":\"m3u\",\"m3u\":\"$P/playlist.m3u\"}"
shot 57-phone-m3u-added 30
crashed && echo "CRASH after phone post (M3U)" | tee -a "$OUT/sources.txt"

# Stalker portal (its own guide) and a local file, through the Add playlist form's path.
src --es src_kind stalker --es src_name Portal --es src_url $P/stalker/c/ --es src_mac 00:1A:79:12:34:56
shot 58-stalker-added 30
printf '#EXTM3U x-tvg-url="%s/epg.xml"\n' $P > /tmp/lot-test/local.m3u
for i in 1 2 3 4 5; do printf '#EXTINF:-1 tvg-id="m%s.fake" tvg-chno="%s" group-title="Local file",Local %s\n%s/live/local/local/%s.ts\n' $i $((900+i)) $i $P $i >> /tmp/lot-test/local.m3u; done
adb shell mkdir -p /sdcard/Android/data/$PKG/files
adb push /tmp/lot-test/local.m3u /sdcard/Android/data/$PKG/files/local.m3u > /dev/null
src --es src_kind local --es src_name Local --es src_url local.m3u
shot 59-local-added 20
crashed && echo "CRASH after Stalker or local file" | tee -a "$OUT/sources.txt"

# Each kind plays: tune by number (Xtream 1, M3U 500, Stalker 800, local 901).
open guide; sleep 3
shot 60-guide-all-sources 1
for ch in 1 500 800 901; do
  open guide; sleep 2
  for d in $(echo $ch | grep -o .); do adb shell input keyevent KEYCODE_$d; done
  shot "61-play-$ch" 12
done
key KEYCODE_BACK
# Movies and Series with content from the Xtream provider (28,348 films, 4,000 series): categories on the left,
# the header follows the focused poster. The first row must show within 2 s with no ANR.
adb logcat -b main -b system -c
open vod
shot 62a-movies-1s 1
shot 62a-movies-2s 0
sleep 4
shot 62-movies 1
if adb logcat -d | grep -qE "ANR in $PKG|Input dispatching timed out"; then gate "ANR when Movies opened with 28,348 films"; fi
adb logcat -d | grep -E "ANR in|Input dispatching" | head -5 >> "$OUT/sources.txt"
# Focus starts on the first category; Right goes into its posters, Left comes back to the same category.
key KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT
shot 62b-movies-poster-focus 2
key KEYCODE_DPAD_LEFT KEYCODE_DPAD_LEFT KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN
shot 62c-movies-categories 1
# Up from the first category reaches the Movies tab; Right then OK opens Series.
key KEYCODE_DPAD_UP KEYCODE_DPAD_UP KEYCODE_DPAD_UP KEYCODE_DPAD_RIGHT KEYCODE_DPAD_CENTER
shot 63-series 3
# Relaunch with real playlists: no sample channel name may appear while they load (DS saw them flash).
adb shell am force-stop $PKG
adb shell am start -n $PKG/.MainActivity > /dev/null
shot 80-relaunch-0s 0
shot 80-relaunch-1s 1
shot 80-relaunch-4s 3
# Settings scrolled to the last row: it must be fully visible.
open settings; sleep 3
for i in $(seq 1 16); do adb shell input keyevent KEYCODE_DPAD_DOWN; done
shot 64-settings-last-row 2
key KEYCODE_DPAD_RIGHT
for i in $(seq 1 30); do adb shell input keyevent KEYCODE_DPAD_DOWN; done
shot 64b-settings-about-end 2
key KEYCODE_BACK
adb shell run-as $PKG ls -l files files/playlists >> "$OUT/sources.txt" 2>&1
adb shell run-as $PKG cat files/crash.log > "$OUT/app-crash-log.txt" 2>/dev/null || true
grep -c "GET /live/" "$OUT/fake-provider.log" | sed 's/^/stream requests: /' >> "$OUT/sources.txt"
grep -oE "GET /[a-z_./]+" "$OUT/fake-provider.log" | sort | uniq -c >> "$OUT/sources.txt"
kill $FAKE 2>/dev/null

# ---- Free channels from a clean start: what a new viewer sees ----
adb logcat -d -b crash > "$OUT/crash-before-free.txt"
adb shell pm clear $PKG > /dev/null
adb shell am start -W -n $PKG/.MainActivity > /dev/null
shot 70-welcome 5
adb shell am start -n $PKG/.MainActivity --ez free_channels true > /dev/null
shot 71-free-loading 10
sleep 80
# The guide on first open, before any key press: the preview at the top left should already be playing.
shot 72-free-guide 1
ok=no; for i in 1 2; do moving && { ok=yes; break; }; done
[ $ok = yes ] || gate "free channels: preview video is not moving"
key KEYCODE_BACK
shot 72b-free-guide-one-back 2
key KEYCODE_BACK
shot 72c-free-guide-panel-closed 1
key KEYCODE_DPAD_CENTER
shot 73-free-preview 12
key KEYCODE_DPAD_DOWN KEYCODE_DPAD_CENTER
shot 74-free-preview-2 12
key KEYCODE_DPAD_CENTER
shot 75-free-player 12
key KEYCODE_INFO
shot 76-free-banner 0
key KEYCODE_DPAD_CENTER
shot 76b-free-player-ok 2
key KEYCODE_BACK
key KEYCODE_MENU
shot 76c-free-player-menu 2
key KEYCODE_BACK
key KEYCODE_BACK KEYCODE_BACK
for n in 4 9 14 20 25 35; do
  open guide; sleep 2
  for d in $(echo $n | grep -o .); do adb shell input keyevent KEYCODE_$d; done
  shot "77-free-ch$n" 14
done
key KEYCODE_BACK
open guide; sleep 2
key KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN
shot 78-free-guide-scrolled 3
# Each colour theme on the guide and the Appearance settings.
for t in teal contrast blue light daylight custom purple; do
  adb shell am start -n $PKG/.MainActivity --es theme $t --es custom "'#000000,#F472B6'" > /dev/null
  open guide
  shot "80-theme-$t-guide" 4
  open settings; sleep 2
  key KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN
  shot "81-theme-$t-settings" 2
done
# Largest text size: the guide, settings, add playlist and the Back menu must not clip or overlap.
adb shell am start -n $PKG/.MainActivity --es font_scale 1.5 > /dev/null
open guide
shot 82-large-text-guide 4
key KEYCODE_BACK
shot 83-back-menu 2
key KEYCODE_DPAD_RIGHT
open settings
shot 84-large-text-settings 3
open add_playlist_real
shot 85-large-text-add-playlist 3
adb shell am start -n $PKG/.MainActivity --es font_scale 0.9 > /dev/null
open guide; sleep 3
key KEYCODE_BACK
shot 86-back-menu-normal 2
key KEYCODE_DPAD_LEFT
shot 86b-back-menu-rail-wide 2
key KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN
shot 86c-rail-bottom 1
# Start over asks first; Back cancels it.
key KEYCODE_DPAD_UP KEYCODE_DPAD_UP KEYCODE_DPAD_CENTER
shot 86e-start-over-confirm 1
key KEYCODE_BACK
sleep 1
# One Back opens the panel, the next closes it with focus back on the cell; a third within 3 s asks to exit.
key KEYCODE_BACK
key KEYCODE_BACK
shot 86d-panel-closed-focus 0
key KEYCODE_BACK
shot 87-exit-prompt 2
key KEYCODE_BACK
# Update notice from a newer version.json on the fake provider; OK dismisses it.
mkdir -p /tmp/lot-update && echo '{"versionCode":999999,"versionName":"9.9.9","url":"https://matriarch.humandx.ca/tv"}' > /tmp/lot-update/version.json
python3 -m http.server 8766 --directory /tmp/lot-update > /dev/null 2>&1 & UPD=$!
sleep 1
adb shell am start -n $PKG/.MainActivity --es update_url http://10.0.2.2:8766/version.json > /dev/null
shot 90-update-notice 5
key KEYCODE_DPAD_CENTER
shot 91-update-dismissed 2
kill $UPD 2>/dev/null
adb logcat -d > "$OUT/logcat.txt"
adb logcat -d -b crash > "$OUT/crash.txt"
cat "$OUT/crash-before-free.txt" >> "$OUT/crash.txt" 2>/dev/null || true
if grep -q "Process: $PKG" "$OUT/crash.txt"; then echo "App crashed"; grep -A20 "Process: $PKG" "$OUT/crash.txt"; exit 1; fi
# Native crashes (the render thread, the allocator) are logged differently.
if grep -q ">>> $PKG <<<" "$OUT/crash.txt"; then echo "App crashed (native)"; grep -B2 -A6 ">>> $PKG <<<" "$OUT/crash.txt" | head -20; exit 1; fi
# Key screens must all differ from each other and from Settings and Welcome; identical files mean a step never
# happened (a playlist that didn't load, a key that went nowhere).
key_shots="62a-movies-2s 80-relaunch-0s 80-relaunch-1s 26-settings-moved 70-welcome 31-live-guide 31a-live-guide-down 32-player 33-banner 34-channel-list 34a-channel-schedule 35-player-menu 72-free-guide 62-movies 62b-movies-poster-focus 62c-movies-categories 63-series"
dups=$(cd "$OUT" && for f in $key_shots; do [ -f "$f.png" ] && echo "$(md5sum < "$f.png" | cut -c1-32) $f"; done | sort | awk '{ if ($1 == p) print pf" = "$2; p = $1; pf = $2 }')
[ -n "$dups" ] && gate "identical key screens: $(echo $dups)"
for f in $key_shots; do [ -f "$OUT/$f.png" ] || gate "missing screen $f"; done
if [ -s "$OUT/gate.txt" ]; then echo "Walkthrough gate failed:"; cat "$OUT/gate.txt"; exit 1; fi
echo "Walkthrough finished without a crash; gate passed"
