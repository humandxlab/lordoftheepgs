#!/usr/bin/env python3
"""Checks which free, legitimately published English channels from the Free-TV/IPTV list play
right now, and which public XMLTV files carry their listings. Writes probe.json and probe.txt.
Usage: probe-free.py <out dir>"""
import gzip, io, json, os, re, sys, urllib.request, concurrent.futures as cf
import xml.etree.ElementTree as ET

out = sys.argv[1]; os.makedirs(out, exist_ok=True)
UA = {"User-Agent": "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36"}
def get(url, limit=None, timeout=25):
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read(limit) if limit else r.read()

GROUPS = {"News", "USA", "Canada", "UK", "Business", "Weather", "Music (EN)", "Documentaries (EN)", "VOD Movies (EN)", "Ireland", "Australia"}
src = get("https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8").decode("utf-8", "replace").splitlines()
cands = []
for i, l in enumerate(src):
    if not l.startswith("#EXTINF") or i + 1 >= len(src): continue
    g = re.search(r'group-title="([^"]*)"', l); g = g.group(1) if g else ""
    if g not in GROUPS: continue
    name = l.rsplit(",", 1)[1].strip(); url = src[i + 1].strip()
    if any(m in name for m in "ⒼⓎⓈ"): continue  # geo-blocked, YouTube, or not 24/7
    if re.match(r"https?://\d", url) or any(b in url for b in ("youtube", "jmp2.uk", "cammonitor", "mjh.nz", "lsn.lv", "sharp-stream", "streamtheworld", "broadcasting.news", "armelin")): continue
    a = lambda k: (re.search(k + r'="([^"]*)"', l) or [None, ""])[1]
    cands.append({"group": g, "name": name, "id": a("tvg-id"), "logo": a("tvg-logo"), "url": url})

def probe(c):
    try:
        body = get(c["url"], 4096).decode("utf-8", "replace")
        c["ok"] = "#EXTM3U" in body or "<MPD" in body
    except Exception as e:
        c["ok"] = False; c["err"] = type(e).__name__
    return c
with cf.ThreadPoolExecutor(16) as ex: cands = list(ex.map(probe, cands))

guides = ["US1", "CA1", "UK1", "PLEX1", "DISTROTV1", "RAKUTEN_EN1", "ALJAZEERA1", "IE1", "AU1"]
ids = {c["id"].lower(): c for c in cands if c["id"]}
names = {re.sub(r"[^a-z0-9]", "", c["name"].lower()): c for c in cands}
sizes = {}
for g in guides:
    url = f"https://epgshare01.online/epgshare01/epg_ripper_{g}.xml.gz"
    try:
        raw = get(url, timeout=120); sizes[g] = len(raw)
        chan_names = {}
        counts = {}
        for ev, el in ET.iterparse(io.BytesIO(gzip.decompress(raw))):
            if el.tag == "channel":
                chan_names[el.get("id")] = [d.text or "" for d in el.findall("display-name")]
                el.clear()
            elif el.tag == "programme":
                k = el.get("channel"); counts[k] = counts.get(k, 0) + 1; el.clear()
        for cid, dn in chan_names.items():
            hit = ids.get(cid.lower())
            if not hit:
                for d in dn:
                    hit = names.get(re.sub(r"[^a-z0-9]", "", d.lower()))
                    if hit: break
            if hit:
                hit.setdefault("guides", []).append({"file": g, "id": cid, "programmes": counts.get(cid, 0)})
    except Exception as e:
        sizes[g] = "error " + type(e).__name__

json.dump({"sizes": sizes, "channels": cands}, open(os.path.join(out, "probe.json"), "w"), indent=1, ensure_ascii=False)
with open(os.path.join(out, "probe.txt"), "w") as f:
    f.write(f"guide sizes: {sizes}\n")
    for c in cands:
        gs = ",".join(f"{x['file']}:{x['id']}:{x['programmes']}" for x in c.get("guides", []))
        f.write(f"{'OK ' if c['ok'] else 'BAD'} | {c['group']} | {c['name']} | {c['id']} | {gs}\n")
print(open(os.path.join(out, "probe.txt")).read())
