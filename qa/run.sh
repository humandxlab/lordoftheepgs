#!/usr/bin/env bash
# Runs inside the emulator step: installs the APK and drives every journey.
# Usage: run.sh <apk> <out dir> <tunnel url> <build label>
set -u
APK="$1"; OUT="$2"; TUNNEL="$3"; BUILD="$4"; BASELINE="${5:-}"
mkdir -p "$OUT"
# qa/shards.txt, when present, limits a re-check to some shards (e.g. "e").
SHARD="${LIVE_BRANCH##*-}"
if [ -s qa/shards.txt ] && ! grep -qw "$SHARD" qa/shards.txt; then echo "shard $SHARD skipped"; exit 0; fi
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done
sleep 20
adb shell input keyevent KEYCODE_WAKEUP
adb shell settings put global stay_on_while_plugged_in 7 || true
adb install -r "$APK" | tee "$OUT/install.txt"
# Pre-grant the keyboard's microphone so its "Allow Gboard to record audio?" prompt can't steal focus mid-journey.
for ime in com.google.android.inputmethod.latin com.google.android.tvkeyboard com.google.android.leanback.ime; do
  adb shell pm grant "$ime" android.permission.RECORD_AUDIO >/dev/null 2>&1 || true
done
adb shell wm size > "$OUT/screen-size.txt"
AAPT=$(ls "$ANDROID_HOME"/build-tools/*/aapt 2>/dev/null | tail -1)
SIGNER=$(ls "$ANDROID_HOME"/build-tools/*/apksigner 2>/dev/null | tail -1)
[ -n "$SIGNER" ] && "$SIGNER" verify --print-certs "$APK" 2>/dev/null | grep -E "DN:|SHA-256" > "$OUT/signer.txt"
sha256sum "$APK" > "$OUT/apk-sha256.txt"
[ -n "$AAPT" ] && "$AAPT" dump badging "$APK" | grep -oE "application-label:'[^']*'" | cut -d"'" -f2 > "$OUT/app-label.txt"
[ -n "$AAPT" ] && "$AAPT" dump badging "$APK" | grep -oE "versionCode='[0-9]+'" | grep -oE "[0-9]+" > "$OUT/version-code.txt"
# Push partial results every few minutes so defects can go out before the run ends.
( while sleep 180; do
    [ -n "${PUSH_URL:-}" ] || break
    rm -rf /tmp/live; cp -r "$OUT" /tmp/live
    ( cd /tmp/live && git init -q && git checkout -q -b "${LIVE_BRANCH:-qa-live}" && git add -A \
      && git -c user.name=DS -c user.email=humandxlab@users.noreply.github.com commit -qm "QA gate in progress" \
      && git push -qf "$PUSH_URL" "${LIVE_BRANCH:-qa-live}" ) > /dev/null 2>&1
  done ) > /dev/null 2>&1 < /dev/null &
LIVE_PID=$!
python3 qa/journeys.py --out "$OUT" --tunnel "$TUNNEL" --local http://10.0.2.2:8080 \
  --reqlog /tmp/qa-requests.log --build "$BUILD" --apk "$APK" ${BASELINE:+--baseline "$BASELINE"} ${QA_ONLY:+--only "$QA_ONLY"} $( [ -s qa/https-mock.txt ] && echo --https "$(cat qa/https-mock.txt)" ) 2>&1 | tee "$OUT/run-log.txt"
cp /tmp/qa-requests.log "$OUT/mock-requests.log" 2>/dev/null || true
# Stop the live-results loop, or the emulator step waits on it until the job times out.
kill "$LIVE_PID" 2>/dev/null; pkill -P "$LIVE_PID" 2>/dev/null
exit 0
