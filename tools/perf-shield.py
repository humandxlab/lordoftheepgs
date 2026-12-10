#!/usr/bin/env python3
"""
Responsiveness check on a real Android TV box over adb (LAN), for MatriArch TV and, for comparison, TiviMate.

Usage (the device address is given at run time only; never write it into the repo):
    python3 tools/perf-shield.py DEVICE_IP[:PORT] [--apps matriarch,tivimate] [--runs 3] [--out perf-results]
        [--only start,memory,zap,guide] [--mem-seconds 30] [--baseline perf-results/perf-OLD.json]

--only picks the sections to run (all by default), so a run fits a 10-minute window.
--baseline prints each number next to the same number from an earlier run (for example 0.1.49 against 0.1.50).

What it measures, per app, one app at a time:
  - cold start: am start -W (TotalTime / WaitTime), several runs
  - time to usable: the "Fully drawn" line the app logs once its real content is on screen (MatriArch reports it
    from 0.1.50; apps that never report it fall back to WaitTime)
  - cold start to video playing: media session PLAYING, or the app's audio track started (works for apps without
    a media session)
  - channel up and channel down: time from the key until the session is PLAYING again
  - TV Guide open: frames and jank % (gfxinfo) for the Guide key, plus input-to-frame times
  - guide scrolling: 20 Down presses, jank % and frame time percentiles
  - key-to-frame latency for input-driven frames (gfxinfo framestats)
  - memory (PSS, Java heap, native heap) every 5 s for the first 30 s (--mem-seconds) after a cold start

The provider account allows one connection, so every other app in the list is force-stopped before an app is
measured, and each app is force-stopped when its turn ends. Nothing here reads or prints logins or stream links.
Needs: adb on PATH, Python 3.8+. Developer options and network debugging on the box.
"""
import argparse
import datetime
import json
import os
import re
import statistics
import subprocess
import sys
import time

APPS = {
    "matriarch": "com.lordoftheepgs.tv",
    "tivimate": "ar.tvplayer.tv",
}


class Adb:
    def __init__(self, serial):
        self.serial = serial

    def run(self, *args, timeout=60, check=False):
        cmd = ["adb", "-s", self.serial, *args]
        p = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout)
        if check and p.returncode != 0:
            raise RuntimeError(f"adb {' '.join(args[:2])} failed: {p.stderr.strip()[:200]}")
        return p.stdout

    def sh(self, command, timeout=60):
        return self.run("shell", command, timeout=timeout)

    def key(self, code):
        self.sh(f"input keyevent {code}")


def connect(target):
    if ":" not in target:
        target += ":5555"
    subprocess.run(["adb", "connect", target], capture_output=True, text=True, timeout=30)
    out = subprocess.run(["adb", "devices"], capture_output=True, text=True).stdout
    if target not in out or "unauthorized" in out:
        sys.exit("adb couldn't connect, or the box is waiting for you to allow debugging on screen.")
    return Adb(target)


def installed(adb, pkg):
    return f"package:{pkg}" in adb.sh(f"pm list packages {pkg}")


def launcher(adb, pkg):
    out = adb.sh(f"cmd package resolve-activity --brief -c android.intent.category.LEANBACK_LAUNCHER {pkg}").strip().splitlines()
    comp = out[-1].strip() if out else ""
    if "/" not in comp:
        out = adb.sh(f"cmd package resolve-activity --brief {pkg}").strip().splitlines()
        comp = out[-1].strip() if out else ""
    return comp if "/" in comp else None


def stop_all(adb, pkgs):
    for p in pkgs:
        adb.sh(f"am force-stop {p}")


def session_state(adb, pkg):
    """PlaybackState of the app's media session: 3 = playing, 6 = buffering, None = no session.

    dumpsys media_session lists one block per session, each starting with a line indented four spaces and holding a
    "package=" line and a "state=PlaybackState {state=N" line."""
    out = adb.sh("dumpsys media_session", timeout=20)
    blocks, cur = [], []
    for line in out.splitlines():
        if re.match(r"^    \S", line):
            if cur:
                blocks.append("\n".join(cur))
            cur = [line]
        elif cur:
            cur.append(line)
    if cur:
        blocks.append("\n".join(cur))
    states = []
    for blk in blocks:
        if re.search(r"package=" + re.escape(pkg) + r"\b", blk):
            states += [int(x) for x in re.findall(r"state=PlaybackState \{state=(\d+)", blk)]
    if not states:
        return None
    return 3 if 3 in states else states[0]


_uids = {}


def app_uid(adb, pkg):
    if pkg not in _uids:
        m = re.search(r"uid:(\d+)", adb.sh(f"cmd package list packages -U {pkg}"))
        _uids[pkg] = m.group(1) if m else None
    return _uids[pkg]


def audio_started(adb, pkg):
    """True when the app has an audio player in the started state (dumpsys audio playback configurations)."""
    uid = app_uid(adb, pkg)
    if not uid:
        return False
    out = adb.sh("dumpsys audio", timeout=20)
    for line in out.splitlines():
        if "AudioPlaybackConfiguration" in line and f"u/pid:{uid}/" in line and "state:started" in line:
            return True
    return False


def is_playing(adb, pkg):
    return session_state(adb, pkg) == 3 or audio_started(adb, pkg)


def wait_playing(adb, pkg, since, timeout=30.0, need_change=False):
    """Seconds from `since` until the session reports PLAYING (3). With need_change, it must leave 3 first."""
    left = not need_change
    while time.time() - since < timeout:
        playing = is_playing(adb, pkg)
        if not playing:
            left = True
        elif left:
            return time.time() - since
        time.sleep(0.15)
    return None


NO_FRAME = 9223372036854775807


def video_layers(adb, pkg):
    """SurfaceFlinger layers of the app's video surfaces (SurfaceView), by name."""
    out = adb.sh("dumpsys SurfaceFlinger --list", timeout=20)
    return [l.strip() for l in out.splitlines()
            if pkg in l and "SurfaceView" in l and not l.strip().startswith("Background") and "'" not in l]


def presented_ns(adb, layer):
    """Present times (ns, monotonic) of the layer's last 128 frames."""
    out = adb.sh(f"dumpsys SurfaceFlinger --latency '{layer}'", timeout=20)
    times = []
    for line in out.splitlines()[1:]:
        cols = line.split()
        if len(cols) >= 2 and cols[1].isdigit():
            t = int(cols[1])
            if 0 < t < NO_FRAME:
                times.append(t)
    return times


def zap_by_frames(adb, pkg, code, timeout=20.0, gap_ms=250):
    """Seconds from the last video frame before the key to the first frame after the picture stalled.

    Works for any player, with or without a media session: a channel change stops new video frames until the new
    stream's first frame, and that frame is what the viewer waits for. None if no video layer or no stall."""
    layers = video_layers(adb, pkg)
    if not layers:
        return None
    before = max((max(ts) for ts in (presented_ns(adb, l) for l in layers) if ts), default=None)
    if before is None:
        return None
    adb.key(code)
    t0 = time.time()
    while time.time() - t0 < timeout:
        time.sleep(0.3)
        frames = sorted({t for l in video_layers(adb, pkg) for t in presented_ns(adb, l) if t > before})
        prev = before
        for t in frames:
            if t - prev > gap_ms * 1_000_000:
                return round((t - before) / 1e9, 2)
            prev = t
    return None


def gfx_reset(adb, pkg):
    adb.sh(f"dumpsys gfxinfo {pkg} reset")


def gfx_summary(adb, pkg):
    out = adb.sh(f"dumpsys gfxinfo {pkg}")
    def grab(label):
        m = re.search(label + r"\s*:?\s*([\d.]+)", out)
        return m.group(1) if m else "?"
    janky = re.search(r"Janky frames:\s*(\d+)\s*\(([\d.]+)%\)", out)
    # Each window has its own "Total frames rendered"; report the busiest one so a second window (an overlay or a
    # separate guide activity) is not missed.
    frames = [int(x) for x in re.findall(r"Total frames rendered:\s*(\d+)", out)]
    return {
        "frames": str(max(frames)) if frames else "?",
        "jank_pct": float(janky.group(2)) if janky else None,
        "janky": f"{janky.group(1)} ({janky.group(2)}%)" if janky else "?",
        "p50_ms": grab("50th percentile"),
        "p90_ms": grab("90th percentile"),
        "p99_ms": grab("99th percentile"),
    }


def input_latencies(adb, pkg):
    """ms from the frame's intended vsync to frame completed, for frames that handled input."""
    out = adb.sh(f"dumpsys gfxinfo {pkg} framestats")
    lat = []
    header = None
    for line in out.splitlines():
        line = line.strip().rstrip(",")
        if line.startswith("Flags,"):
            header = line.split(",")
            continue
        if header and line and line[0].isdigit():
            cols = line.split(",")
            if len(cols) < len(header):
                continue
            row = dict(zip(header, cols))
            try:
                if int(row.get("Flags", "1")) != 0:
                    continue
                if int(row.get("InputEventId", "0") or 0) == 0 and int(row.get("HandleInputStart", "0") or 0) == 0:
                    continue
                start = int(row.get("IntendedVsync", "0"))
                done = int(row.get("FrameCompleted", "0"))
                if start and done > start:
                    lat.append((done - start) / 1e6)
            except ValueError:
                continue
    return lat


def pct(values, q):
    if not values:
        return None
    v = sorted(values)
    return round(v[min(len(v) - 1, int(q * (len(v) - 1) + 0.5))], 1)


def meminfo(adb, pkg):
    out = adb.sh(f"dumpsys meminfo {pkg}")
    def kb(label):
        m = re.search(r"^\s*" + re.escape(label) + r"\s+(\d+)", out, re.M)
        return int(m.group(1)) // 1024 if m else None
    total = re.search(r"TOTAL PSS:\s*(\d+)", out) or re.search(r"^\s*TOTAL\s+(\d+)", out, re.M)
    return {
        "pss_mb": int(total.group(1)) // 1024 if total else None,
        "java_mb": kb("Java Heap:"),
        "native_mb": kb("Native Heap:"),
    }


def fully_drawn_ms(adb, pkg, timeout=20.0):
    """ms from launch to the app's reportFullyDrawn(), from the "Fully drawn" logcat line, or None."""
    t0 = time.time()
    while time.time() - t0 < timeout:
        out = adb.run("logcat", "-d", "-s", "ActivityTaskManager:I", "ActivityManager:I", timeout=20)
        for line in out.splitlines():
            if "Fully drawn" in line and pkg in line:
                m = re.search(r"\+(?:(\d+)s)?(\d+)ms", line)
                if m:
                    return int(m.group(1) or 0) * 1000 + int(m.group(2))
        time.sleep(0.5)
    return None


def med(values):
    ok = [v for v in values if v is not None]
    return statistics.median(ok) if ok else None


def measure(adb, name, pkg, others, runs, only, mem_seconds, log):
    res = {}
    comp = launcher(adb, pkg)
    if not comp:
        log(f"{name}: no launcher activity found, skipped")
        return res
    log(f"\n=== {name} ({pkg}) ===")
    ver = re.search(r"versionName=(\S+)", adb.sh(f"dumpsys package {pkg} | grep versionName"))
    res["version"] = ver.group(1) if ver else "?"
    log(f"version: {res['version']}")

    def cold_start():
        stop_all(adb, others + [pkg])
        time.sleep(2)
        adb.run("logcat", "-c")
        t0 = time.time()
        out = adb.sh(f"am start -W -n {comp}", timeout=60)
        total = re.search(r"TotalTime:\s*(\d+)", out)
        wait = re.search(r"WaitTime:\s*(\d+)", out)
        return t0, (int(total.group(1)) if total else None), (int(wait.group(1)) if wait else None)

    if "start" in only:
        totals, waits, drawn, usable, plays = [], [], [], [], []
        for i in range(runs):
            t0, total, wait = cold_start()
            play = wait_playing(adb, pkg, t0, timeout=40)
            fd = fully_drawn_ms(adb, pkg, timeout=5)
            totals.append(total); waits.append(wait); drawn.append(fd)
            # TotalTime is 0 for apps that open through a trampoline activity, so fall back to WaitTime.
            usable.append(fd if fd is not None else wait)
            plays.append(round(play, 2) if play else None)
            log(f"cold start run {i + 1}: TotalTime {total} ms, WaitTime {wait} ms, fully drawn {fd if fd is not None else 'not reported'} ms, "
                f"video playing after {plays[-1] if plays[-1] else 'not detected'} s")
            if i < runs - 1:
                time.sleep(4)
        res.update(start_total_ms=med(totals), start_wait_ms=med(waits), fully_drawn_ms=med(drawn),
                   usable_ms=med(usable), start_to_video_s=med(plays))
        log(f"cold start median: TotalTime {res['start_total_ms']} ms, WaitTime {res['start_wait_ms']} ms; "
            f"time to usable {res['usable_ms']} ms ({'fully drawn' if res['fully_drawn_ms'] is not None else 'WaitTime'}); "
            f"to video {res['start_to_video_s']} s")
    else:
        cold_start()
        wait_playing(adb, pkg, time.time(), timeout=30)

    if "memory" in only:
        log("memory after cold start (PSS / Java heap / native heap, MB):")
        t_mem = time.time()
        samples = []
        while time.time() - t_mem < mem_seconds:
            m = meminfo(adb, pkg)
            samples.append(m)
            log(f"  +{int(time.time() - t_mem):>2}s  {m['pss_mb']} / {m['java_mb']} / {m['native_mb']}")
            time.sleep(5)
        if samples:
            res["pss_first_mb"], res["pss_last_mb"] = samples[0]["pss_mb"], samples[-1]["pss_mb"]

    if "zap" in only:
        for label, code in (("channel up", "KEYCODE_CHANNEL_UP"), ("channel down", "KEYCODE_CHANNEL_DOWN")):
            times = []
            how = set()
            for _ in range(3):
                z = zap_by_frames(adb, pkg, code)
                if z is not None:
                    how.add("video frames")
                else:
                    # No video layer found: fall back to the media session or audio track.
                    t0 = time.time()
                    adb.key(code)
                    z = wait_playing(adb, pkg, t0, timeout=20, need_change=True)
                    z = round(z, 2) if z else None
                    how.add("session/audio")
                times.append(z)
                time.sleep(4)
            res[label.replace(" ", "_") + "_s"] = med(times)
            log(f"{label} to first new video frame: {times} s (from {', '.join(sorted(how))})")

    if "guide" in only:
        # Let the launch and any zapping settle, then count only the frames the Guide key causes.
        time.sleep(3)
        gfx_reset(adb, pkg)
        adb.key("KEYCODE_GUIDE")
        time.sleep(3)
        g = gfx_summary(adb, pkg)
        if g["frames"] in ("0", "?"):
            # Some apps ignore the Guide key from the player; Back reaches the guide in both apps.
            gfx_reset(adb, pkg)
            adb.key("KEYCODE_BACK")
            time.sleep(3)
            g = gfx_summary(adb, pkg)
            g["via"] = "Back"
        log(f"guide open: {g}")
        res["guide_open_frames"] = g["frames"]
        gfx_reset(adb, pkg)
        for _ in range(20):
            adb.key("KEYCODE_DPAD_DOWN")
            time.sleep(0.12)
        time.sleep(1.5)
        g = gfx_summary(adb, pkg)
        log(f"guide scroll (20 x Down): {g}")
        res.update(scroll_jank_pct=g["jank_pct"], scroll_p50_ms=g["p50_ms"], scroll_p90_ms=g["p90_ms"], scroll_p99_ms=g["p99_ms"])
        lat = input_latencies(adb, pkg)
        res["input_median_ms"], res["input_p90_ms"] = pct(lat, 0.5), pct(lat, 0.9)
        log(f"input-to-frame ms over {len(lat)} frames: median {pct(lat, 0.5)}, p90 {pct(lat, 0.9)}, max {pct(lat, 1.0)}")
        if g["jank_pct"] is not None:
            log(f"guide scroll jank target under 5%: {'met' if g['jank_pct'] < 5 else 'not met'}")

    anr = adb.sh(f"dumpsys activity processes {pkg} | grep -ci 'notResponding=true'").strip()
    res["anr_flags"] = anr or "0"
    log(f"ANR flags: {res['anr_flags']}")
    stop_all(adb, [pkg])
    return res


KEYS = [("usable_ms", "time to usable, ms"), ("start_wait_ms", "cold start WaitTime, ms"), ("start_to_video_s", "start to video, s"),
        ("channel_up_s", "channel up, s"), ("channel_down_s", "channel down, s"), ("guide_open_frames", "guide open frames"),
        ("scroll_jank_pct", "guide scroll jank %"), ("scroll_p90_ms", "guide scroll p90, ms"), ("input_p90_ms", "input-to-frame p90, ms"),
        ("pss_last_mb", "PSS at end, MB"), ("anr_flags", "ANR flags")]


def summary_table(results, baseline, log):
    """One row per number: each app now, and the same app in the baseline run when given."""
    cols = []
    for n, r in results.items():
        if baseline and n in baseline:
            cols.append((f"{n} {baseline[n].get('version', 'before')}", baseline[n]))
        cols.append((f"{n} {r.get('version', '')}", r))
    log("\n=== summary ===")
    log("| measure | " + " | ".join(c for c, _ in cols) + " |")
    log("|---|" + "---|" * len(cols))
    for k, label in KEYS:
        log(f"| {label} | " + " | ".join(str(r.get(k, '')) for _, r in cols) + " |")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("device", help="box address, IP or IP:PORT (run time only)")
    ap.add_argument("--apps", default="matriarch,tivimate", help="comma list from: " + ", ".join(APPS))
    ap.add_argument("--runs", type=int, default=3)
    ap.add_argument("--out", default="perf-results")
    ap.add_argument("--only", default="start,memory,zap,guide", help="sections: start, memory, zap, guide")
    ap.add_argument("--mem-seconds", type=int, default=30)
    ap.add_argument("--baseline", help="perf-*.json from an earlier run, shown next to this run")
    a = ap.parse_args()
    only = {x.strip() for x in a.only.split(",") if x.strip()}
    baseline = None
    if a.baseline:
        with open(a.baseline, encoding="utf-8") as bf:
            baseline = json.load(bf)

    adb = connect(a.device)
    names = [n.strip() for n in a.apps.split(",") if n.strip() in APPS]
    pkgs = [APPS[n] for n in names]
    os.makedirs(a.out, exist_ok=True)
    stamp = datetime.datetime.now().strftime("%Y%m%d-%H%M%S")
    path = os.path.join(a.out, f"perf-{stamp}.txt")
    with open(path, "w", encoding="utf-8") as f:
        def log(s):
            print(s)
            f.write(s + "\n")
            f.flush()
        model = adb.sh("getprop ro.product.model").strip()
        android = adb.sh("getprop ro.build.version.release").strip()
        log(f"device: {model}, Android {android}, {stamp}")
        results = {}
        for n, pkg in zip(names, pkgs):
            if not installed(adb, pkg):
                log(f"\n{n}: not installed, skipped")
                continue
            results[n] = measure(adb, n, pkg, [p for p in pkgs if p != pkg], a.runs, only, a.mem_seconds, log)
        stop_all(adb, pkgs)
        summary_table(results, baseline, log)
    jpath = path[:-4] + ".json"
    with open(jpath, "w", encoding="utf-8") as jf:
        json.dump(results, jf, indent=1)
    print(f"\nSaved {path} and {jpath}")


if __name__ == "__main__":
    main()
