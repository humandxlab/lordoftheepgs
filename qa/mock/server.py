#!/usr/bin/env python3
"""Mock IPTV provider for the QA gate: Xtream Codes (player_api.php, get.php, xmltv.php, live,
movie, series, timeshift), a Stalker / MAG portal, and plain M3U + XMLTV files.

It behaves like a real panel behind a CDN: it reads the public host from the Host and
X-Forwarded-Proto headers, so the same server answers on http://10.0.2.2:8080 and on an https
tunnel. Path prefixes change behaviour for any endpoint:
  /slow/...      answers after 6 s
  /veryslow/...  answers after 45 s (a box should time out with a clear message, not hang)
  /r/...         301 redirect to the same path without /r
  /r302/...      302 redirect, same idea
  /cf401/...     wrong or missing logins get HTTP 401 with a small JSON body (like DS's provider)
  /bigvod/...    28,400 films in 120 groups and 4,000 series in 40 groups (like a big real panel)
  /alt/...       the normal channels under other names (no overlap with the app's sample channels)
  /big/...       a large provider: 15,000+ live channels in 300 groups, 20,000 films, 5,000 series
                 and an XMLTV of about 120 MB (36 airings per channel), streamed as it is made
Logins:
  qa_user / qa_pass      good account with live, VOD, series and catch-up
  qa_user / wrong        auth 0 (wrong password)
  qa_expired / qa_pass   status Expired
  qa_403 / qa_pass       HTTP 403 like a panel that blocks the account
Stalker: MAC 00:1A:79:00:00:01 is registered; any other MAC is refused.
Every request is logged to the request log with passwords masked, so the report can show
exactly what the app asked for.

Usage: server.py --port 8080 --media <dir made by make_media.sh> --log requests.log
"""
import argparse
import base64
import datetime as dt
import gzip
import json
import os
import re
import sys
import threading
import time
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from xml.sax.saxutils import escape

GOOD = {("qa_user", "qa_pass"), ("qa_expired", "qa_pass"), ("qa_403", "qa_pass")}
GOOD_MAC = "00:1A:79:00:00:01"

# Channel id, number, name, category id, epg id, archive days, media file.
CHANNELS = [
    (101, 1, "CA | Harbour News HD", "1", "harbour.news.ca", 3, "ch1"),
    (102, 2, "CA | Northline Sports East", "2", "northline.east.ca", 3, "ch2"),
    (103, 3, "CA | Northline Sports West", "2", "northline.west.ca", 0, "ch3"),
    (104, 4, "US | City Culture", "3", "", 0, "ch4"),  # no listings: guide must say so
    (105, 5, "UK | Test Card", "3", "testcard.uk", 0, "ch1"),
    (106, 6, "CA | Kids Club", "4", "kids.club.ca", 1, "ch2"),
    # More rows so the guide can show (and be checked for) 7+ full rows at 1080p.
    (107, 7, "CA | Lakeside Weather", "1", "lakeside.weather.ca", 0, "ch1"),
    (108, 8, "UK | Garden Hour", "3", "garden.hour.uk", 0, "ch2"),
    (109, 9, "CA | Prairie Sports", "2", "prairie.sports.ca", 0, "ch1"),
    (110, 10, "CA | Story Time", "4", "story.time.ca", 0, "ch2"),
]
CATEGORIES = [("1", "CA | News"), ("2", "CA | Sports"), ("3", "International"), ("4", "Kids")]
VOD = [(201, "The Moth (2024)", "10", "mp4"), (202, "Harbour Lights (2023)", "10", "mp4"),
       (203, "Northern Arch (2022)", "10", "mp4"), (204, "Signal Lost (2021)", "10", "mp4"),
       (205, "Quiet Grid (2020)", "10", "mp4"), (206, "Violet Hour (2019)", "10", "mp4")]
VOD_RATING = {201: "7.1", 202: "6.4", 203: "8.0", 204: "5.9", 205: "7.7", 206: "6.8"}
SERIES = [(301, "Northline Stories", "20")]
EPISODES = [(3011, 1, 1, "Pilot"), (3012, 1, 2, "Second Shift")]
TITLES = ["Morning Report", "City Desk", "Late Edition", "The Panel", "Weather Watch", "Headlines",
          "Feature Hour", "Night Desk"]

# The large provider behind /big: the six channels above plus 15,000 more.
BIG_N = 15000
BIG_CATS = [(str(100 + i), f"{('CA', 'US', 'UK', 'FR', 'DE', 'IT', 'ES', 'IN', 'AR', 'PT')[i % 10]} | Group {i}")
            for i in range(300)]
BIG_CHANNELS = [(10000 + i, 100 + i, f"{BIG_CATS[i % 300][1].split(' |')[0]} | Channel {i} HD", BIG_CATS[i % 300][0],
                 f"big{i}.qa", 7 if i % 10 == 0 else 0, f"ch{1 + i % 4}") for i in range(BIG_N)]
BIG_VOD = [(500000 + i, f"QA Film {i} ({1980 + i % 45})", "10", "mp4") for i in range(20000)]
BIG_SERIES = [(700000 + i, f"QA Series {i}", "20") for i in range(5000)]

# The large film library behind /bigvod: about 28,400 films in 120 groups and 4,000 series in 40 groups,
# with the normal live channels. All synthetic; sized like a real panel whose get_vod_streams is ~11 MB.
BIGVOD_CATS = [(str(1000 + i), f"{('EN', 'FR', 'ES', 'DE', 'IT', 'PT')[i % 6]} | Films {i}") for i in range(120)]
BIGVOD = [(800000 + i, f"Synthetic Film {i} ({1960 + i % 65})", BIGVOD_CATS[i % 120][0], "mkv" if i % 3 else "mp4")
          for i in range(28400)]
BIGSER_CATS = [(str(2000 + i), f"{('EN', 'FR', 'ES', 'DE')[i % 4]} | Series {i}") for i in range(40)]
BIGSER = [(900000 + i, f"Synthetic Series {i}", BIGSER_CATS[i % 40][0]) for i in range(4000)]

# /alt: the same channels under other names, so a journey can tell provider channels from the
# app's own built-in sample channels (which reuse names like Harbour News and City Culture).
ALT_NAMES = {101: "CA | Maple Ridge News HD", 102: "CA | Granite Bay Sports East", 103: "CA | Granite Bay Sports West",
             104: "US | Riverbend Arts", 105: "UK | Pattern Card", 106: "CA | Little Owls",
             107: "CA | Lakeside Weather", 108: "UK | Garden Hour", 109: "CA | Prairie Sports", 110: "CA | Story Time"}

LOG_LOCK = threading.Lock()
ARGS = None


def now():
    return dt.datetime.now(dt.timezone.utc).replace(second=0, microsecond=0)


def airings(epg_id, idx):
    """30 and 60 minute slots from 3 days ago to 2 days ahead."""
    start = now().replace(minute=0) - dt.timedelta(days=3)
    end = now() + dt.timedelta(days=2)
    t, k, out = start, idx, []
    while t < end:
        length = dt.timedelta(minutes=(30, 60, 30, 60)[k % 4])
        title = TITLES[k % len(TITLES)]
        out.append((t, t + length, title, f"{title}: a QA listing on {epg_id}."))
        t += length
        k += 1
    return out


def mask(s):
    s = re.sub(r"(password=)[^&]*", r"\1***", s)
    s = re.sub(r"/(live|movie|series|timeshift)/([^/]+)/([^/]+)/", r"/\1/\2/***/", s)
    return s


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_version = "nginx"

    def log_message(self, fmt, *args):
        pass

    def log(self, status, note=""):
        line = json.dumps({
            "t": dt.datetime.now(dt.timezone.utc).isoformat(timespec="seconds"),
            "method": self.command, "path": mask(self.path), "status": status,
            "host": self.headers.get("Host", ""), "proto": self.headers.get("X-Forwarded-Proto", "http"),
            "ua": self.headers.get("User-Agent", ""), "note": note})
        with LOG_LOCK, open(ARGS.log, "a") as f:
            f.write(line + "\n")

    # ---- helpers -------------------------------------------------------------------------
    def base(self):
        proto = self.headers.get("X-Forwarded-Proto", "http")
        return f"{proto}://{self.headers.get('Host', 'localhost')}"

    def send(self, status, body=b"", ctype="application/json", extra=None, note=""):
        if isinstance(body, str):
            body = body.encode()
        self.send_response(status)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        for k, v in (extra or {}).items():
            self.send_header(k, v)
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(body)
        self.log(status, note)

    def json(self, obj, status=200):
        self.send(status, json.dumps(obj))

    def file(self, path, ctype):
        try:
            with open(path, "rb") as f:
                data = f.read()
        except OSError:
            return self.send(404, "not found", "text/plain")
        rng = self.headers.get("Range")
        if rng and rng.startswith("bytes="):
            a, _, b = rng[6:].partition("-")
            a = int(a or 0)
            b = int(b) if b else len(data) - 1
            chunk = data[a:b + 1]
            return self.send(206, chunk, ctype, {"Content-Range": f"bytes {a}-{b}/{len(data)}",
                                                  "Accept-Ranges": "bytes"})
        self.send(200, data, ctype, {"Accept-Ranges": "bytes"})

    def live_ts(self, name, note="live"):
        """Endless MPEG-TS, like a real live channel: loops the channel's clip until the client
        disconnects."""
        path = os.path.join(ARGS.media, f"{name}.ts")
        if not os.path.exists(path):
            return self.send(404, "no stream", "text/plain")
        self.send_response(200)
        self.send_header("Content-Type", "video/mp2t")
        self.send_header("Connection", "close")
        self.end_headers()
        self.log(200, note)
        if self.command == "HEAD":
            return
        try:
            while True:
                with open(path, "rb") as f:
                    sent = 0
                    while True:
                        chunk = f.read(188 * 500)
                        if not chunk:
                            break
                        self.wfile.write(chunk)
                        sent += 1
                        # A short burst to fill the player's buffer, then about real time.
                        time.sleep(0.02 if sent < 20 else 1.0)
        except (BrokenPipeError, ConnectionResetError, OSError):
            pass
        self.close_connection = True

    def hls(self, name, path):
        """Live HLS with a sliding window over the clip's segments."""
        d = os.path.join(ARGS.media, f"{name}_hls")
        if path.endswith(".ts"):
            return self.file(os.path.join(d, os.path.basename(path)), "video/mp2t")
        segs = sorted(x for x in os.listdir(d) if x.endswith(".ts")) if os.path.isdir(d) else []
        if not segs:
            return self.send(404, "no stream", "text/plain")
        seq = int(time.time() // 4)
        lines = ["#EXTM3U", "#EXT-X-VERSION:3", "#EXT-X-TARGETDURATION:4", f"#EXT-X-MEDIA-SEQUENCE:{seq}"]
        prefix = path.rsplit("/", 1)[0]
        for i in range(5):
            if (seq + i) % len(segs) == 0 and i:
                lines.append("#EXT-X-DISCONTINUITY")
            lines += ["#EXTINF:4.0,", f"{prefix}/{name}_hls/{segs[(seq + i) % len(segs)]}"]
        self.send(200, "\n".join(lines) + "\n", "application/vnd.apple.mpegurl")

    # ---- routing -------------------------------------------------------------------------
    def do_HEAD(self):
        self.do_GET()

    def do_POST(self):
        self.do_GET()

    def do_GET(self):
        self.strict401 = False
        self.big = False
        self.bigvod = False
        self.alt = False
        path = self.path
        if path.startswith("/bigvod/"):
            path = path[len("/bigvod"):]
            self.bigvod = True
        if path.startswith("/alt/"):
            path = path[len("/alt"):]
            self.alt = True
        if path.startswith("/big/"):
            path = path[len("/big"):]
            self.big = True
        if path.startswith("/veryslow/"):
            time.sleep(45)
            path = path[len("/veryslow"):]
        elif path.startswith("/slow/"):
            time.sleep(6)
            path = path[len("/slow"):]
        elif path.startswith("/cf401/"):
            # Like a panel behind Cloudflare: missing or wrong logins get HTTP 401 with a small JSON body.
            path = path[len("/cf401"):]
            self.strict401 = True
        elif path.startswith("/r302/"):
            return self.send(302, "", "text/plain", {"Location": self.base() + path[len("/r302"):]}, "redirect")
        elif path.startswith("/r/"):
            return self.send(301, "", "text/plain", {"Location": self.base() + path[len("/r"):]}, "redirect")
        u = urllib.parse.urlsplit(path)
        q = dict(urllib.parse.parse_qsl(u.query))
        if self.command == "POST":
            n = int(self.headers.get("Content-Length") or 0)
            q.update(dict(urllib.parse.parse_qsl(self.rfile.read(n).decode(errors="replace"))))
        p = u.path
        try:
            if p in ("/player_api.php", "/panel_api.php"):
                return self.xtream(q)
            if p == "/get.php":
                return self.xtream_m3u(q)
            if p == "/xmltv.php":
                return self.xtream_xmltv(q)
            if p in ("/portal.php", "/stalker_portal/server/load.php", "/c/portal.php", "/server/load.php"):
                return self.stalker(q)
            if p in ("/c/", "/stalker_portal/c/", "/c", "/stalker_portal/c"):
                return self.send(200, "<html><body>portal</body></html>", "text/html")
            if p == "/streaming/timeshift.php":
                return self.catchup(q.get("username"), q.get("password"), q.get("stream", ""))
            m = re.match(r"^/(live|movie|series)/([^/]+)/([^/]+)/(\d+)(\.\w+)?(/.*)?$", p)
            if m:
                return self.xtream_media(*m.groups())
            m = re.match(r"^/live/[^/]+/[^/]+/(ch\d_hls/[^/]+\.ts)$", p)
            if m:
                return self.file(os.path.join(ARGS.media, m.group(1)), "video/mp2t")
            m = re.match(r"^/timeshift/([^/]+)/([^/]+)/(\d+)/([^/]+)/(\d+)\.\w+$", p)
            if m:
                return self.catchup(m.group(1), m.group(2), m.group(5))
            if p.startswith("/m3u/"):
                return self.m3u_files(p[5:])
            m = re.match(r"^/stream/(\d+)\.(ts|m3u8)$", p)
            if m:
                ch = self.channel(int(m.group(1)))
                if not ch:
                    return self.send(404, "", "text/plain")
                return self.live_ts(ch[6]) if m.group(2) == "ts" else self.hls(ch[6], p)
            m = re.match(r"^/stream/(ch\d_hls/.+\.ts)$", p)
            if m:
                return self.file(os.path.join(ARGS.media, m.group(1)), "video/mp2t")
            m = re.match(r"^/stalker/(\d+)\.ts$", p)
            if m:
                ch = self.channel(int(m.group(1)))
                return self.live_ts(ch[6]) if ch else self.send(404, "", "text/plain")
            m = re.match(r"^/logos/(\d+)\.png$", p)
            if m:
                sid = int(m.group(1))
                if sid == 103:
                    return self.send(404, "", "text/plain")
                name = {101: "logo_black.png", 102: "logo_white.png"}.get(sid, "logo.png")
                return self.file(os.path.join(ARGS.media, name), "image/png")
            if p in ("/", "/health"):
                return self.send(200, "ok", "text/plain")
            return self.send(404, "not found", "text/plain")
        except (BrokenPipeError, ConnectionResetError):
            pass

    @staticmethod
    def channel(sid):
        if 10000 <= sid < 10000 + BIG_N:
            return BIG_CHANNELS[sid - 10000]
        return next((c for c in CHANNELS if c[0] == sid), None)

    def base_chans(self):
        if getattr(self, "alt", False):
            return [(c[0], c[1], ALT_NAMES.get(c[0], c[2])) + tuple(c[3:]) for c in CHANNELS]
        return CHANNELS

    def chans(self):
        return self.base_chans() + BIG_CHANNELS if getattr(self, "big", False) else self.base_chans()

    # ---- Xtream --------------------------------------------------------------------------
    def auth(self, q):
        user, pw = q.get("username", ""), q.get("password", "")
        if user == "qa_403" and pw == "qa_pass":
            self.send(403, "Forbidden", "text/html")
            return None
        if (user, pw) not in GOOD:
            if getattr(self, "strict401", False):
                self.send(401, json.dumps({"user_info": {"auth": 0}, "error": "Unauthorized"}), "application/json",
                          {"Server": "cloudflare", "CF-RAY": "8f00qa-YYZ"})
            else:
                self.json({"user_info": {"auth": 0}})
            return None
        return user

    def xtream(self, q):
        user = self.auth(q)
        if not user:
            return
        action = q.get("action", "")
        host = self.headers.get("Host", "localhost").split(":")[0]
        https = self.headers.get("X-Forwarded-Proto") == "https"
        if not action:
            status = "Expired" if user == "qa_expired" else "Active"
            return self.json({
                "user_info": {"username": user, "password": q.get("password"), "message": "Welcome",
                              "auth": 1, "status": status, "exp_date": "1700000000" if status == "Expired" else "1830297600", "is_trial": "0",
                              "active_cons": "0", "created_at": "1700000000", "max_connections": "1",
                              "allowed_output_formats": ["m3u8", "ts"]},
                "server_info": {"url": host, "port": "80", "https_port": "443",
                                "server_protocol": "https" if https else "http", "rtmp_port": "8880",
                                "timezone": "America/Toronto", "timestamp_now": int(time.time()),
                                "time_now": dt.datetime.now().strftime("%Y-%m-%d %H:%M:%S"), "xui": True}})
        if action == "get_live_categories":
            cats = CATEGORIES + (BIG_CATS if self.big else [])
            return self.json([{"category_id": c, "category_name": n, "parent_id": 0} for c, n in cats])
        if action == "get_live_streams":
            cat = q.get("category_id")
            return self.json([{
                "num": num, "name": name, "stream_type": "live", "stream_id": sid,
                "stream_icon": f"{self.base()}/logos/{sid}.png", "epg_channel_id": epg or None,
                "added": "1700000000", "is_adult": 0, "category_id": c, "category_ids": [int(c)],
                "custom_sid": "", "tv_archive": 1 if arch else 0, "direct_source": "",
                "tv_archive_duration": arch} for sid, num, name, c, epg, arch, _ in self.chans()
                if not cat or cat == c])
        if action == "get_vod_categories":
            return self.json([{"category_id": c, "category_name": n, "parent_id": 0}
                              for c, n in [("10", "Movies")] + (BIGVOD_CATS if self.bigvod else [])])
        if action == "get_vod_streams":
            return self.json([{"num": i + 1, "name": n, "stream_type": "movie", "stream_id": sid,
                               "stream_icon": f"{self.base()}/logos/{sid}.png", "rating": VOD_RATING.get(sid, "7.1"),
                               "rating_5based": round(float(VOD_RATING.get(sid, "7.1")) / 2, 1), "added": "1700000000", "category_id": c,
                               "container_extension": ext, "custom_sid": "", "direct_source": ""}
                              for i, (sid, n, c, ext) in enumerate(VOD + (BIG_VOD if self.big else []) + (BIGVOD if self.bigvod else []))
                              if not q.get("category_id") or q.get("category_id") == c])
        if action == "get_vod_info":
            sid = int(q.get("vod_id", 0))
            v = next((x for x in VOD if x[0] == sid), VOD[0])
            year = v[1][-5:-1] if v[1].endswith(")") else "2024"
            return self.json({"info": {"name": v[1], "plot": f"{v[1][:-7]} is a QA test film about a quiet town, a lost signal and the people who wait for it.",
                                       "duration_secs": 120, "duration": "00:02:00", "movie_image": f"{self.base()}/logos/{v[0]}.png",
                                       "genre": "Drama", "releasedate": f"{year}-01-01", "rating": VOD_RATING.get(v[0], "7.1")},
                              "movie_data": {"stream_id": v[0], "name": v[1], "container_extension": v[3]}})
        if action == "get_series_categories":
            return self.json([{"category_id": c, "category_name": n, "parent_id": 0}
                              for c, n in [("20", "Series")] + (BIGSER_CATS if self.bigvod else [])])
        if action == "get_series":
            return self.json([{"num": 1, "name": n, "series_id": sid, "cover": f"{self.base()}/logos/{sid}.png",
                               "plot": "A QA test series.", "genre": "Drama", "releaseDate": "2024-01-01",
                               "rating": "7", "category_id": c, "last_modified": "1700000000"}
                              for sid, n, c in SERIES + (BIG_SERIES if self.big else []) + (BIGSER if self.bigvod else [])
                              if not q.get("category_id") or q.get("category_id") == c])
        if action == "get_series_info":
            return self.json({"seasons": [{"season_number": 1, "name": "Season 1", "episode_count": 2}],
                              "info": {"name": SERIES[0][1], "plot": "A QA test series.",
                                       "cover": f"{self.base()}/logos/301.png"},
                              "episodes": {"1": [{"id": str(eid), "episode_num": e, "season": s, "title": t,
                                                  "container_extension": "mp4",
                                                  "info": {"duration_secs": 120, "plot": t}}
                                                 for eid, s, e, t in EPISODES]}})
        if action in ("get_short_epg", "get_simple_data_table"):
            ch = self.channel(int(q.get("stream_id", 0) or 0))
            if not ch or not ch[4]:
                return self.json({"epg_listings": []})
            rows = []
            limit = int(q.get("limit", 0) or 0)
            for i, (a, b, title, desc) in enumerate(airings(ch[4], ch[1])):
                if action == "get_short_epg" and b <= now():
                    continue
                rows.append({"id": str(i), "epg_id": "1", "channel_id": ch[4],
                             "title": base64.b64encode(title.encode()).decode(),
                             "description": base64.b64encode(desc.encode()).decode(), "lang": "en",
                             "start": a.strftime("%Y-%m-%d %H:%M:%S"), "end": b.strftime("%Y-%m-%d %H:%M:%S"),
                             "start_timestamp": str(int(a.timestamp())), "stop_timestamp": str(int(b.timestamp())),
                             "now_playing": 1 if a <= now() < b else 0,
                             "has_archive": 1 if (ch[5] and b <= now()) else 0})
            if limit:
                rows = rows[:limit]
            return self.json({"epg_listings": rows})
        return self.json([])

    def xtream_m3u(self, q):
        user = self.auth(q)
        if not user:
            return
        u, pw = q.get("username"), q.get("password")
        out = q.get("output", "ts")
        ext = "m3u8" if out in ("m3u8", "hls") else "ts"
        lines = [f'#EXTM3U url-tvg="{self.base()}/xmltv.php?username={u}&password={pw}"']
        groups = dict(CATEGORIES + BIG_CATS)
        for sid, num, name, c, epg, arch, _ in self.chans():
            group = groups[c]
            extra = f' catchup="xc" catchup-days="{arch}"' if arch else ""
            lines.append(f'#EXTINF:-1 tvg-id="{epg}" tvg-name="{name}" tvg-logo="{self.base()}/logos/{sid}.png" '
                         f'group-title="{group}"{extra},{name}')
            lines.append(f"{self.base()}/live/{u}/{pw}/{sid}.{ext}")
        self.send(200, "\n".join(lines) + "\n", "audio/x-mpegurl")

    def xmltv(self):
        out = ['<?xml version="1.0" encoding="UTF-8"?>', '<tv generator-info-name="qa-mock">']
        for sid, num, name, *_rest in self.base_chans():
            epg = _rest[1]
            if epg:
                out.append(f'  <channel id="{epg}"><display-name>{escape(name)}</display-name>'
                           f'<icon src="{self.base()}/logos/{sid}.png"/></channel>')
        fmt = lambda t: t.strftime("%Y%m%d%H%M%S +0000")
        for sid, num, name, c, epg, arch, _ in self.base_chans():
            if not epg:
                continue
            for a, b, title, desc in airings(epg, num):
                cat = "Sports" if c == "2" else ("Kids" if c == "4" else "News")
                out.append(f'  <programme start="{fmt(a)}" stop="{fmt(b)}" channel="{epg}">'
                           f'<title lang="en">{escape(title)}</title><desc lang="en">{escape(desc)}</desc>'
                           f'<category lang="en">{cat}</category></programme>')
        out.append("</tv>")
        return "\n".join(out) + "\n"

    def xtream_xmltv(self, q):
        if not self.auth(q):
            return
        if self.big:
            return self.big_xmltv()
        self.send(200, self.xmltv(), "application/xml")

    def big_xmltv(self):
        """About 120 MB of XMLTV, written as it is made (no Content-Length, like many panels)."""
        self.send_response(200)
        self.send_header("Content-Type", "application/xml")
        self.send_header("Connection", "close")
        self.end_headers()
        sent = 0
        fmt = lambda t: t.strftime("%Y%m%d%H%M%S +0000")
        try:
            head = self.xmltv().rsplit("</tv>", 1)[0]
            self.wfile.write(head.encode())
            sent += len(head)
            buf = []
            for sid, num, name, *_r in BIG_CHANNELS:
                buf.append(f'  <channel id="big{sid - 10000}.qa"><display-name>{escape(name)}</display-name>'
                           f'<icon src="{self.base()}/logos/{sid}.png"/></channel>\n')
            chunk = "".join(buf).encode()
            self.wfile.write(chunk)
            sent += len(chunk)
            start = now().replace(minute=0) - dt.timedelta(hours=6)
            slots = [(fmt(start + dt.timedelta(minutes=30 * k)), fmt(start + dt.timedelta(minutes=30 * (k + 1))))
                     for k in range(36)]
            for i in range(BIG_N):
                buf = []
                for k, (a, b) in enumerate(slots):
                    t = TITLES[(i + k) % len(TITLES)]
                    buf.append(f'  <programme start="{a}" stop="{b}" channel="big{i}.qa"><title lang="en">{t}</title>'
                               f'<desc lang="en">{t}: a QA listing for channel {i}, slot {k}, long enough to look '
                               f'like a real description from a provider guide.</desc>'
                               f'<category lang="en">News</category></programme>\n')
                chunk = "".join(buf).encode()
                self.wfile.write(chunk)
                sent += len(chunk)
            self.wfile.write(b"</tv>\n")
        except (BrokenPipeError, ConnectionResetError):
            self.log(200, f"big xmltv: client stopped after {sent // 1_000_000} MB")
            return
        self.log(200, f"big xmltv: {sent // 1_000_000} MB")

    def xtream_media(self, kind, user, pw, sid, ext, rest):
        if (user, pw) not in GOOD:
            return self.send(401, "", "text/plain", note="bad stream login")
        sid = int(sid)
        if kind == "live":
            ch = self.channel(sid)
            if not ch:
                return self.send(404, "", "text/plain")
            if ext == ".m3u8" or (rest or "").endswith(".m3u8"):
                return self.hls(ch[6], self.path.split("?")[0])
            return self.live_ts(ch[6])
        return self.file(os.path.join(ARGS.media, "vod.mp4"), "video/mp4")

    def catchup(self, user, pw, sid):
        if (user, pw) not in GOOD:
            return self.send(401, "", "text/plain", note="bad catch-up login")
        return self.live_ts("catchup", note=f"catch-up {sid}")

    # ---- M3U files -----------------------------------------------------------------------
    def m3u_files(self, name):
        if name in ("playlist.m3u", "playlist.m3u8"):
            lines = [f'#EXTM3U url-tvg="{self.base()}/m3u/epg.xml.gz"']
            for sid, num, name_, c, epg, arch, _ in CHANNELS:
                extra = f' catchup="shift" catchup-days="{arch}"' if arch else ""
                lines.append(f'#EXTINF:-1 tvg-id="{epg}" tvg-chno="{num}" tvg-name="{name_}" '
                             f'tvg-logo="{self.base()}/logos/{sid}.png" group-title="{dict(CATEGORIES)[c]}"'
                             f'{extra},{name_}')
                lines.append(f"{self.base()}/stream/{sid}.ts")
            return self.send(200, "\n".join(lines) + "\n", "audio/x-mpegurl")
        if name == "messy.m3u":
            body = ("﻿#EXTM3U\r\n#EXTINF:-1,No Attributes Channel\r\n" + f"{self.base()}/stream/101.ts\r\n"
                    "#EXTINF:-1 tvg-id=\"broken\n#EXTINF:-1 group-title=\"Émissions\",Café Télé\r\n"
                    f"{self.base()}/stream/102.ts\r\nnot a url at all\r\n#EXTVLCOPT:http-user-agent=QA\r\n"
                    f"#EXTINF:-1,Orphan\r\n")
            return self.send(200, body, "audio/x-mpegurl")
        if name == "epg.xml":
            return self.send(200, self.xmltv(), "application/xml")
        if name == "epg.xml.gz":
            return self.send(200, gzip.compress(self.xmltv().encode()), "application/gzip")
        if name == "empty.m3u":
            return self.send(200, "", "audio/x-mpegurl")
        if name == "html.m3u":
            return self.send(200, "<html><body>Login required</body></html>", "text/html")
        return self.send(404, "not found", "text/plain")

    # ---- Stalker -------------------------------------------------------------------------
    def stalker(self, q):
        cookie = self.headers.get("Cookie", "")
        m = re.search(r"mac=([0-9A-Fa-f%:]+)", cookie)
        mac = urllib.parse.unquote(m.group(1)).upper() if m else q.get("mac", "").upper()
        t, action = q.get("type", ""), q.get("action", "")
        good = mac == GOOD_MAC
        if t == "stb" and action == "handshake":
            return self.json({"js": {"token": "QATOKEN1234567890", "random": "abc"}})
        if not self.headers.get("Authorization", "").startswith("Bearer"):
            return self.json({"js": [], "text": "Authorization failed."})
        if t == "stb" and action == "get_profile":
            if not good:
                return self.json({"js": {"id": None, "status": 1, "block_msg": "Device not registered",
                                         "msg": "Your STB is blocked."}})
            return self.json({"js": {"id": "1", "name": "QA", "mac": mac, "status": 0, "parent_password": "0000",
                                     "timezone": "America/Toronto", "locale": "en_GB.utf8", "play_in_preview_by_ok": True,
                                     "storages": {}, "tv_archive_continued": 0}})
        if not good:
            return self.json({"js": {"error": "Device not registered"}})
        if t == "account_info":
            return self.json({"js": {"mac": mac, "phone": "", "end_date": "2027-12-31 00:00:00"}})
        if t == "itv" and action == "get_genres":
            return self.json({"js": [{"id": "*", "title": "All", "alias": "All"}] +
                              [{"id": c, "title": n, "alias": n} for c, n in CATEGORIES]})
        if t == "itv" and action in ("get_all_channels", "get_ordered_list"):
            data = [{"id": str(sid), "name": name, "number": str(num), "cmd": f"ffmpeg {self.base()}/stalker/{sid}.ts",
                     "tv_genre_id": c, "logo": f"{self.base()}/logos/{sid}.png", "xmltv_id": epg,
                     "tv_archive": 1 if arch else 0, "tv_archive_duration": arch * 24, "use_http_tmp_link": "0"}
                    for sid, num, name, c, epg, arch, _ in CHANNELS
                    if q.get("genre", "*") in ("*", "", c)]
            page = int(q.get("p", 1) or 1)
            if action == "get_ordered_list" and page > 1:
                data = []
            return self.json({"js": {"total_items": len(data), "max_page_items": 14, "cur_page": page,
                                     "selected_item": 0, "data": data}})
        if t == "itv" and action == "create_link":
            cmd = q.get("cmd", "")
            m = re.search(r"/stalker/(\d+)\.ts", cmd)
            sid = m.group(1) if m else "101"
            return self.json({"js": {"id": sid, "cmd": f"ffmpeg {self.base()}/stalker/{sid}.ts?play_token=QA"}})
        if t == "itv" and action in ("get_short_epg", "get_epg_info"):
            sid = int(q.get("ch_id", 0) or 0)
            rows = {}
            for sid_, num, name, c, epg, arch, _ in CHANNELS:
                if not epg or (sid and sid_ != sid):
                    continue
                rows[str(sid_)] = [{"id": str(i), "ch_id": str(sid_), "name": title, "descr": desc,
                                    "time": a.strftime("%Y-%m-%d %H:%M:%S"), "time_to": b.strftime("%Y-%m-%d %H:%M:%S"),
                                    "start_timestamp": int(a.timestamp()), "stop_timestamp": int(b.timestamp()),
                                    "duration": int((b - a).total_seconds()), "mark_archive": 1 if arch and b <= now() else 0}
                                   for i, (a, b, title, desc) in enumerate(airings(epg, num))
                                   if now() - dt.timedelta(hours=6) < b < now() + dt.timedelta(hours=24)]
            if action == "get_short_epg":
                return self.json({"js": rows.get(str(sid), [])})
            return self.json({"js": {"data": rows}})
        if t == "vod" and action == "get_categories":
            return self.json({"js": [{"id": "10", "title": "Movies"}]})
        if t == "vod" and action == "get_ordered_list":
            return self.json({"js": {"total_items": 0, "max_page_items": 14, "data": []}})
        if t == "watchdog":
            return self.json({"js": {"data": {"msgs": 0}}})
        return self.json({"js": []})


def main():
    global ARGS
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=8080)
    ap.add_argument("--media", default="media")
    ap.add_argument("--log", default="requests.log")
    ARGS = ap.parse_args()
    srv = ThreadingHTTPServer(("0.0.0.0", ARGS.port), Handler)
    srv.daemon_threads = True
    print(f"mock provider on :{ARGS.port}", flush=True)
    srv.serve_forever()


if __name__ == "__main__":
    main()
