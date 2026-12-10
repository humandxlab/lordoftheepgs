#!/usr/bin/env python3
"""A pretend IPTV provider for the emulator check: an Xtream Codes panel with a big lineup and a
two-week guide, a plain M3U playlist with its own guide, and a Stalker portal. Streams are one
short local test video. The emulator reaches it at http://10.0.2.2:<port>.
Usage: fake-provider.py <port> <test.ts>
Logins: Xtream tester / test-pass-123; Stalker MAC 00:1A:79:12:34:56."""
import datetime as dt
import json
import os
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse
from xml.sax.saxutils import escape

PORT = int(sys.argv[1]); TS = sys.argv[2]
HOST = f"http://10.0.2.2:{PORT}"
USER, PASS, MAC = "tester", "test-pass-123", "00:1A:79:12:34:56"
GROUPS = ["News", "Sports", "Movies", "Kids", "Documentary", "Music", "Comedy", "Lifestyle", "Local", "World", "Business", "Classic TV"]
# Sizes can be raised for the stress run (FAKE_SCALE=big): shaped like a large real provider.
BIG = os.environ.get("FAKE_SCALE") == "big"
XT_CHANNELS = 24000 if BIG else 6000    # live lineup, sent as one JSON array
XT_GUIDE = 2600 if BIG else 200         # channels with listings
# FAKE_VOD / FAKE_SERIES override the catalogue size (the walkthrough uses a real big provider's 28,348 films).
XT_VOD = int(os.environ.get("FAKE_VOD") or (60000 if BIG else 300))
XT_SERIES = int(os.environ.get("FAKE_SERIES") or (12000 if BIG else 60))
GUIDE_DAYS_BACK, GUIDE_DAYS_AHEAD = (2, 7) if BIG else (14, 14)
DESC = ("A long programme description of the kind real guides carry, repeated so the guide is as heavy "
        "as a big provider's. ") * (4 if BIG else 7)
now = dt.datetime.now(dt.timezone.utc).replace(minute=0, second=0, microsecond=0)
fmt = lambda t: t.strftime("%Y%m%d%H%M%S +0000")
TITLES = ["Morning Report", "City Desk", "Match Day", "Feature Film", "Cartoon Club", "Planet Wild", "Top 40", "Stand-up Hour", "Home Fix", "Local Live", "World Now", "Market Close", "Classic Rerun"]

def xmltv(ids, names, days_back, days_ahead, desc):
    yield '<?xml version="1.0" encoding="UTF-8"?>\n<tv>\n'
    for cid, name in zip(ids, names):
        yield f'<channel id="{cid}"><display-name>{escape(name)}</display-name></channel>\n'
    start = now - dt.timedelta(days=days_back)
    hours = (days_back + days_ahead) * 24
    for n, cid in enumerate(ids):
        buf = []
        for h in range(hours):
            t = start + dt.timedelta(hours=h)
            title = TITLES[(n + h) % len(TITLES)]
            buf.append(f'<programme start="{fmt(t)}" stop="{fmt(t + dt.timedelta(hours=1))}" channel="{cid}"><title>{title}</title><desc>{escape(desc)}</desc></programme>\n')
        yield "".join(buf)
    yield "</tv>\n"

class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, f, *a): sys.stderr.write("fake: " + (f % a) + "\n")

    def send(self, code, body, ctype="application/json"):
        data = body if isinstance(body, bytes) else body.encode()
        self.send_response(code); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(data))); self.end_headers()
        self.wfile.write(data)

    def stream(self, chunks, ctype):
        self.send_response(200); self.send_header("Content-Type", ctype); self.send_header("Transfer-Encoding", "chunked"); self.end_headers()
        for c in chunks:
            b = c.encode()
            if b: self.wfile.write(b"%x\r\n%s\r\n" % (len(b), b))
        self.wfile.write(b"0\r\n\r\n")

    def do_GET(self):
        u = urlparse(self.path); q = {k: v[0] for k, v in parse_qs(u.query).items()}
        authed = q.get("username") == USER and q.get("password") == PASS
        p = u.path
        if p == "/version.json":
            return self.send(200, json.dumps({"versionCode": 999999, "versionName": "9.9.9", "url": "https://matriarch.humandx.ca/tv"}))
        if p == "/player_api.php":
            # Like some real panels (and Cloudflare-fronted ones): a bad login is HTTP 401 with auth 0.
            if not authed: return self.send(401, json.dumps({"user_info": {"auth": 0}}))
            a = q.get("action")
            if a is None:
                return self.send(200, json.dumps({"user_info": {"auth": 1, "status": "Active", "exp_date": str(int((now + dt.timedelta(days=300)).timestamp())), "max_connections": "2", "active_cons": "0", "allowed_output_formats": ["ts", "m3u8"]},
                                                  "server_info": {"url": "10.0.2.2", "port": str(PORT), "server_protocol": "http", "timezone": "UTC"}}))
            if a == "get_live_categories":
                return self.send(200, json.dumps([{"category_id": str(i + 1), "category_name": g} for i, g in enumerate(GROUPS)]))
            if a == "get_live_streams":
                def gen():
                    yield "["
                    for i in range(XT_CHANNELS):
                        o = {"num": i + 1, "name": f"{GROUPS[i % len(GROUPS)]} {i + 1}", "stream_id": i + 1, "stream_icon": "",
                             "epg_channel_id": f"x{i + 1}.fake" if i < XT_GUIDE else "", "category_id": str(i % len(GROUPS) + 1),
                             "tv_archive": 1 if i % 10 == 0 else 0, "tv_archive_duration": 3 if i % 10 == 0 else 0}
                        yield ("," if i else "") + json.dumps(o)
                    yield "]"
                return self.stream(gen(), "application/json")
            if a in ("get_vod_categories", "get_series_categories"):
                return self.send(200, json.dumps([{"category_id": str(100 + i), "category_name": f"{g} {k}"} for i, g in enumerate(GROUPS) for k in ("EN", "FR", "4K")]))
            if a == "get_vod_streams":
                def vod():
                    yield "["
                    for i in range(XT_VOD):
                        o = {"num": i + 1, "name": f"Film {i + 1} ({1970 + i % 55})", "stream_type": "movie", "stream_id": 100000 + i, "stream_icon": "",
                             "rating": str(i % 10), "added": str(1700000000 + i), "category_id": str(100 + i % (len(GROUPS) * 3)), "container_extension": "mp4"}
                        yield ("," if i else "") + json.dumps(o)
                    yield "]"
                return self.stream(vod(), "application/json")
            if a == "get_vod_info":
                vid = q.get("vod_id", "0")
                return self.send(200, json.dumps({"info": {"plot": f"Synopsis for film {vid}: " + DESC[:160], "genre": "Drama", "duration_secs": 5400},
                                                  "movie_data": {"stream_id": int(vid) if vid.isdigit() else 0, "container_extension": "mp4"}}))
            if a == "get_series":
                def ser():
                    yield "["
                    for i in range(XT_SERIES):
                        o = {"num": i + 1, "name": f"Series {i + 1}", "series_id": 200000 + i, "cover": "", "plot": DESC[:200],
                             "genre": GROUPS[i % len(GROUPS)], "rating": str(i % 10), "last_modified": str(1700000000 + i), "category_id": str(100 + i % (len(GROUPS) * 3))}
                        yield ("," if i else "") + json.dumps(o)
                    yield "]"
                return self.stream(ser(), "application/json")
            return self.send(200, "[]")
        if p == "/xmltv.php":
            if not authed: return self.send(401, "", "text/plain")
            ids = [f"x{i + 1}.fake" for i in range(XT_GUIDE)]
            return self.stream(xmltv(ids, [f"{GROUPS[i % len(GROUPS)]} {i + 1}" for i in range(XT_GUIDE)], GUIDE_DAYS_BACK, GUIDE_DAYS_AHEAD, DESC), "application/xml")
        if p in ("/playlist.m3u", "/get.php"):
            lines = [f'#EXTM3U x-tvg-url="{HOST}/epg.xml"']
            for i in range(40):
                lines.append(f'#EXTINF:-1 tvg-id="m{i + 1}.fake" tvg-chno="{500 + i}" group-title="{GROUPS[i % len(GROUPS)]}",M3U {GROUPS[i % len(GROUPS)]} {i + 1}')
                lines.append(f"{HOST}/live/m3u/m3u/{i + 1}.ts")
            return self.send(200, "\n".join(lines) + "\n", "audio/x-mpegurl")
        if p == "/epg.xml":
            ids = [f"m{i + 1}.fake" for i in range(40)]
            return self.stream(xmltv(ids, [f"M3U {i + 1}" for i in range(40)], 1, 3, "A test listing."), "application/xml")
        if p.endswith("/server/load.php") or p.endswith("/portal.php"):
            return self.stalker(q)
        if p.startswith("/live/"):
            return self.video()
        return self.send(404, "not found", "text/plain")

    def stalker(self, q):
        cookie = self.headers.get("Cookie", "")
        if MAC.lower() not in cookie.lower(): return self.send(200, json.dumps({"js": {}}))
        t, a = q.get("type"), q.get("action")
        if (t, a) == ("stb", "handshake"): return self.send(200, json.dumps({"js": {"token": "fake-token"}}))
        if (t, a) == ("stb", "get_profile"): return self.send(200, json.dumps({"js": {"name": "Test portal", "status": 1}}))
        if (t, a) == ("itv", "get_genres"): return self.send(200, json.dumps({"js": [{"id": str(i + 1), "title": g} for i, g in enumerate(GROUPS)]}))
        if (t, a) == ("itv", "get_all_channels"):
            data = [{"id": str(i + 1), "name": f"Portal {GROUPS[i % len(GROUPS)]} {i + 1}", "number": str(800 + i), "cmd": f"ffmpeg http://localhost/ch/{i + 1}", "tv_genre_id": str(i % len(GROUPS) + 1), "logo": ""} for i in range(30)]
            return self.send(200, json.dumps({"js": {"total_items": len(data), "data": data}}))
        if (t, a) == ("itv", "create_link"):
            n = q.get("cmd", "").rsplit("/", 1)[-1]
            return self.send(200, json.dumps({"js": {"cmd": f"ffmpeg {HOST}/live/stb/stb/{n}.ts"}}))
        if (t, a) == ("itv", "get_epg_info"):
            start = now - dt.timedelta(hours=6)
            data = {str(i + 1): [{"name": TITLES[(i + h) % len(TITLES)], "descr": "A portal listing.", "start_timestamp": str(int((start + dt.timedelta(hours=h)).timestamp())),
                                  "stop_timestamp": str(int((start + dt.timedelta(hours=h + 1)).timestamp()))} for h in range(48)] for i in range(30)}
            return self.send(200, json.dumps({"js": {"data": data}}))
        return self.send(200, json.dumps({"js": []}))

    def video(self):
        size = os.path.getsize(TS)
        rng = self.headers.get("Range")
        start = int(rng.split("=")[1].split("-")[0]) if rng else 0
        self.send_response(206 if rng else 200)
        self.send_header("Content-Type", "video/mp2t"); self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(size - start))
        if rng: self.send_header("Content-Range", f"bytes {start}-{size - 1}/{size}")
        self.end_headers()
        with open(TS, "rb") as f:
            f.seek(start)
            try:
                while chunk := f.read(65536): self.wfile.write(chunk)
            except (BrokenPipeError, ConnectionResetError):
                pass

ThreadingHTTPServer(("0.0.0.0", PORT), H).serve_forever()
