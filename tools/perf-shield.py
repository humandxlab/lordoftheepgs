#!/usr/bin/env python3
"""
Responsiveness check on a real Android TV box over adb (LAN), for MatriArch TV and, for comparison, TiviMate.

Usage (the device address is given at run time only; never write it into the repo):
    python3 tools/perf-shield.py DEVICE_IP[:PORT] [--apps matriarch,tivimate] [--runs 3] [--out perf-results]

What it measures, per app, one app at a time:
  - cold start: am start -W (TotalTime / WaitTime), several runs
  - cold start to video playing: time until the app's media session reports PLAYING
  - channel up and channel down: time from the key until the session is PLAYING again
  - TV Guide open: frames and jank % (gfxinfo) for the Guide key, plus input-to-frame times
  - guide scrolling: 20 Down presses, jank % and frame time percentiles
  - key-to-frame latency for input-driven frames (gfxinfo framestats)
  - memory (PSS, Java heap, native heap) every 5 s for the first 60 s after a cold start, while the guide syncs

The provider account allows one connection, so every other app in the list is force-stopped before an app is
measured, and each app is force-stopped when its turn ends. Nothing here reads or prints logins or stream links.
Needs: adb on PATH, Python 3.8+. Developer options and network debugging on the box.
"""
import argparse
import datetime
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
    """PlaybackState of the app's media session: 3 = playing, 6 = buffering, None = no session."""
    out = adb.sh("dumpsys media_session", timeout=20)
    block = None
    for chunk in out.split("\n    "):
        if f"package={pkg}" in chunk or f"ownerPackage={pkg}" in chunk or pkg in chunk.split("\n")[0]:
            block = chunk if block is None else block + chunk
    text = block if block is not None else ""
    m = re.findall(r"state=PlaybackState \{state=(\d+)", text) or re.findall(r"state=(\d+),", text)
    return int(m[0]) if m else None


def wait_playing(adb, pkg, since, timeout=30.0, need_change=False):
    """Seconds from `since` until the session reports PLAYING (3). With need_change, it must leave 3 first."""
    left = not need_change
    while time.time() - since < timeout:
        st = session_state(adb, pkg)
        if st != 3:
            left = True
        elif left:
            return time.time() - since
        time.sleep(0.15)
    return None


def gfx_reset(adb, pkg):
    adb.sh(f"dumpsys gfxinfo {pkg} reset")


def gfx_summary(adb, pkg):
    out = adb.sh(f"dumpsys gfxinfo {pkg}")
    def grab(label):
        m = re.search(label + r"\s*:?\s*([\d.]+)", out)
        return m.group(1) if m else "?"
    janky = re.search(r"Janky frames:\s*(\d+)\s*\(([\d.]+)%\)", out)
    return {
        "frames": grab("Total frames rendered"),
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


def measure(adb, name, pkg, others, runs, log):
    comp = launcher(adb, pkg)
    if not comp:
        log(f"{name}: no launcher activity found, skipped")
        return
    log(f"\n=== {name} ({pkg}) ===")
    ver = re.search(r"versionName=(\S+)", adb.sh(f"dumpsys package {pkg} | grep versionName"))
    log(f"version: {ver.group(1) if ver else '?'}")

    starts, plays = [], []
    for i in range(runs):
        stop_all(adb, others + [pkg])
        time.sleep(2)
        t0 = time.time()
        out = adb.sh(f"am start -W -n {comp}", timeout=60)
        total = re.search(r"TotalTime:\s*(\d+)", out)
        wait = re.search(r"WaitTime:\s*(\d+)", out)
        play = wait_playing(adb, pkg, t0, timeout=40)
        starts.append(int(total.group(1)) if total else None)
        plays.append(round(play, 2) if play else None)
        log(f"cold start run {i + 1}: TotalTime {total.group(1) if total else '?'} ms, WaitTime {wait.group(1) if wait else '?'} ms, "
            f"video playing after {plays[-1] if plays[-1] else 'not detected'} s")
        if i < runs - 1:
            time.sleep(6)
    ok = [s for s in starts if s]
    if ok:
        log(f"cold start median: {statistics.median(ok)} ms")
    okp = [p for p in plays if p]
    if okp:
        log(f"cold start to video median: {statistics.median(okp)} s")

    # Memory while the guide loads after the last cold start.
    log("memory after cold start (PSS / Java heap / native heap, MB):")
    t_mem = time.time()
    while time.time() - t_mem < 60:
        m = meminfo(adb, pkg)
        log(f"  +{int(time.time() - t_mem):>2}s  {m['pss_mb']} / {m['java_mb']} / {m['native_mb']}")
        time.sleep(5)

    # Zapping, from full-screen video.
    for label, code in (("channel up", "KEYCODE_CHANNEL_UP"), ("channel down", "KEYCODE_CHANNEL_DOWN")):
        times = []
        for _ in range(3):
            t0 = time.time()
            adb.key(code)
            z = wait_playing(adb, pkg, t0, timeout=20, need_change=True)
            times.append(round(z, 2) if z else None)
            time.sleep(4)
        log(f"{label} to playing: {times} s")

    # Guide open and scrolling.
    gfx_reset(adb, pkg)
    adb.key("KEYCODE_GUIDE")
    time.sleep(3)
    log(f"guide open: {gfx_summary(adb, pkg)}")
    gfx_reset(adb, pkg)
    for _ in range(20):
        adb.key("KEYCODE_DPAD_DOWN")
        time.sleep(0.12)
    time.sleep(1.5)
    log(f"guide scroll (20 x Down): {gfx_summary(adb, pkg)}")
    lat = input_latencies(adb, pkg)
    log(f"input-to-frame ms over {len(lat)} frames: median {pct(lat, 0.5)}, p90 {pct(lat, 0.9)}, max {pct(lat, 1.0)}")

    anr = adb.sh(f"dumpsys activity processes {pkg} | grep -ci 'notResponding=true'").strip()
    log(f"ANR flags: {anr or '0'}")
    stop_all(adb, [pkg])


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("device", help="box address, IP or IP:PORT (run time only)")
    ap.add_argument("--apps", default="matriarch,tivimate", help="comma list from: " + ", ".join(APPS))
    ap.add_argument("--runs", type=int, default=3)
    ap.add_argument("--out", default="perf-results")
    a = ap.parse_args()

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
        for n, pkg in zip(names, pkgs):
            if not installed(adb, pkg):
                log(f"\n{n}: not installed, skipped")
                continue
            measure(adb, n, pkg, [p for p in pkgs if p != pkg], a.runs, log)
        stop_all(adb, pkgs)
    print(f"\nSaved {path}")


if __name__ == "__main__":
    main()
