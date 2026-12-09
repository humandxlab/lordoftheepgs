#!/usr/bin/env bash
# Maestro trial: runs J01, J04 (4 cases), J10 and J18 once and records pass/fail and time.
# Usage: trial.sh <apk> <out dir> <tunnel url> <rep>
set -u
APK="$1"; OUT="$2"; TUNNEL="$3"; REP="$4"
LOCAL=http://10.0.2.2:8080
mkdir -p "$OUT"
export PATH="$HOME/.maestro/bin:$PATH"
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done
sleep 20
adb shell input keyevent KEYCODE_WAKEUP
adb shell settings put global stay_on_while_plugged_in 7 || true
adb install -r "$APK" | tee "$OUT/install.txt"
sha256sum "$APK" > "$OUT/apk-sha256.txt"
cd qa/maestro
echo -e "tool\trep\tjourney\tresult\tseconds\tdetail" > "$OUT/results.tsv"
run() {  # run <journey> <flow> [-e K=V ...]
  local j="$1" flow="$2"; shift 2
  local t0=$(date +%s)
  maestro test --no-ansi --test-output-dir "$OUT/maestro" -e OUT="$OUT" -e TUNNEL="$TUNNEL" -e LOCAL="$LOCAL" "$@" "$flow" > "$OUT/$j.log" 2>&1 < /dev/null
  local rc=$? t1=$(date +%s)
  local detail=$(grep -E "FAILED|Assertion|not found|is false|Element" "$OUT/$j.log" | head -2 | tr '\t\n' '  ' | cut -c1-240)
  echo "$rc $((t1-t0)) $detail"
}
row() { echo -e "maestro\t$REP\t$1\t$2\t$3\t$4" >> "$OUT/results.tsv"; }

r=$(run J01 J01.yaml); set -- $r; row J01 "$([ $1 = 0 ] && echo PASS || echo FAIL)" "$2" "${*:3}"

j4=PASS; j4t=0; j4d=""
while IFS=';' read -r case server user pass good bad; do
  r=$(run "J04-$case" J04case.yaml -e CASE="$case" -e SERVER="$server" -e USER="$user" -e PASS="$pass" -e GOOD="$good" -e BAD="$bad")
  set -- $r; j4t=$((j4t+$2)); [ "$1" = 0 ] || { j4=FAIL; j4d="$j4d $case: ${*:3};"; }
done <<CASES
wrongpw;$TUNNEL;qa_user;wrong;password|login|username|sign;reach|connection
cf401https;$TUNNEL/cf401;qa_user;wrong;password|username;reach|connection
cf401http;$LOCAL/cf401;qa_user;wrong;password|username;reach|connection
noserver;http://10.0.2.2:9;qa_user;qa_pass;reach|connect|server;
CASES
row J04 "$j4" "$j4t" "$j4d"

n0=$(wc -l < /tmp/qa-requests.log)
r=$(run J10 J10.yaml); set -- $r; res=$([ $1 = 0 ] && echo PASS || echo FAIL); d="${*:3}"
if [ "$res" = PASS ] && ! tail -n +$((n0+1)) /tmp/qa-requests.log | grep -q timeshift; then res=FAIL; d="no timeshift request reached the provider"; fi
row J10 "$res" "$2" "$d"

r=$(run J18 J18.yaml); set -- $r; row J18 "$([ $1 = 0 ] && echo PASS || echo FAIL)" "$2" "${*:3}"
cp -r ~/.maestro/tests "$OUT/maestro-debug" 2>/dev/null || true
cat "$OUT/results.tsv"
exit 0
