#!/usr/bin/env python3
"""Measures the shape of a real Xtream provider without recording anything identifying: counts, byte
sizes, field coverage and guide span only. No names, links, hosts or logins are written.
Reads REAL_XTREAM_URL, REAL_XTREAM_USER, REAL_XTREAM_PASS. Usage: provider-shape.py <out.json>"""
import json, os, re, statistics, sys, time, urllib.parse, urllib.request

base = os.environ["REAL_XTREAM_URL"].strip().rstrip("/")
if "://" not in base:  # entered as host:port, as many providers write it
    base = "http://" + base
# Some providers hand out the full player_api.php or get.php link as the "server".
for tail in ("/player_api.php", "/get.php", "/xmltv.php"):
    if base.lower().endswith(tail):
        base = base[: -len(tail)]
creds = {"username": os.environ["REAL_XTREAM_USER"], "password": os.environ["REAL_XTREAM_PASS"]}
UA = {"User-Agent": "MatriArchTV/shape-check"}
out = {}

def get(path, **q):
    url = f"{base}/{path}?" + urllib.parse.urlencode({**creds, **q})
    t = time.time()
    try:
        with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=300) as r:
            data = r.read()
        return data, round(time.time() - t, 1), None
    except Exception as e:  # report the kind of failure only; the message could hold the link
        return b"", round(time.time() - t, 1), type(e).__name__

def arr(action):
    data, secs, err = get("player_api.php", action=action)
    info = {"bytes": len(data), "seconds": secs}
    if err: info["error"] = err; return info, []
    try: items = json.loads(data)
    except ValueError: info["error"] = "not json"; return info, []
    if isinstance(items, dict): items = list(items.values())
    info["count"] = len(items)
    return info, items

data, secs, err = get("player_api.php")
try:
    ui = json.loads(data).get("user_info", {}) if not err else {}
except ValueError:
    ui = {}
out["login"] = {"ok": str(ui.get("auth")) == "1", "seconds": secs, "error": err, "max_connections": ui.get("max_connections"),
                "formats": ui.get("allowed_output_formats")}

for a in ("get_live_categories", "get_vod_categories", "get_series_categories"):
    out[a], _ = arr(a)
out["live"], live = arr("get_live_streams")
if live:
    names = [len(str(x.get("name", ""))) for x in live]
    out["live"].update(
        with_epg_id=sum(1 for x in live if x.get("epg_channel_id")),
        with_icon=sum(1 for x in live if x.get("stream_icon")),
        with_archive=sum(1 for x in live if str(x.get("tv_archive")) == "1"),
        with_category=sum(1 for x in live if x.get("category_id")),
        distinct_epg_ids=len({x.get("epg_channel_id") for x in live if x.get("epg_channel_id")}),
        name_len_median=statistics.median(names), name_len_max=max(names),
        keys=sorted({k for x in live[:200] for k in x}),
        num_types=sorted({type(x.get("num")).__name__ for x in live[:500]}),
        id_types=sorted({type(x.get("stream_id")).__name__ for x in live[:500]}),
        category_ids_lists=sum(1 for x in live if isinstance(x.get("category_ids"), list)),
        null_names=sum(1 for x in live if x.get("name") in (None, "")))
out["vod"], vod = arr("get_vod_streams")
if vod: out["vod"]["keys"] = sorted({k for x in vod[:200] for k in x})
out["series"], series = arr("get_series")
if series:
    out["series"]["keys"] = sorted({k for x in series[:200] for k in x})
    plots = [len(str(x.get("plot") or "")) for x in series]
    out["series"]["plot_len_median"] = statistics.median(plots)
del live, vod, series

# The guide, streamed: count channels and programmes, span, description lengths, without keeping text.
url = f"{base}/xmltv.php?" + urllib.parse.urlencode(creds)
g = {"bytes": 0}
t = time.time()
try:
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=900) as r:
        g["content_type"] = r.headers.get("Content-Type", "").split(";")[0]
        g["gzip"] = r.headers.get("Content-Encoding") == "gzip"
        chans = progs = 0; starts = []; descs = []; tail = b""
        pchan = re.compile(rb"<channel\b"); pprog = re.compile(rb'<programme\b[^>]*start="(\d{12})')
        pdesc = re.compile(rb"<desc[^>]*>(.*?)</desc>", re.S)
        while True:
            chunk = r.read(1 << 20)
            if not chunk: break
            g["bytes"] += len(chunk)
            buf = tail + chunk
            cut = buf.rfind(b">") + 1
            body, tail = buf[:cut], buf[cut:]
            chans += len(pchan.findall(body))
            for m in pprog.finditer(body):
                progs += 1
                if progs % 50 == 1: starts.append(m.group(1))
            for m in pdesc.finditer(body):
                if len(descs) < 20000: descs.append(len(m.group(1)))
        g.update(channels=chans, programmes=progs, seconds=round(time.time() - t, 1))
        if starts:
            s = sorted(starts); g["first_start"] = s[0][:8].decode(); g["last_start"] = s[-1][:8].decode()
        if descs: g["desc_len_median"] = statistics.median(descs); g["desc_len_max"] = max(descs)
except Exception as e:
    g["error"] = type(e).__name__; g["seconds"] = round(time.time() - t, 1)
out["xmltv"] = g
json.dump(out, open(sys.argv[1], "w"), indent=1)
print(json.dumps(out, indent=1))
