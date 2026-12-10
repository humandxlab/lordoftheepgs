#!/usr/bin/env python3
"""MatriArch TV release gate: every user journey, driven through the real screens with the
remote only, against the mock provider. Writes report.md, results.json and screenshots.

Usage: journeys.py --out <dir> --tunnel https://x.trycloudflare.com --local http://10.0.2.2:8080
       --reqlog <mock request log> [--only J02,J08]
"""
import argparse
import json
import os
import re
import subprocess
import sys
import signal
import time
import traceback
import urllib.parse

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "driver"))
from tv import TV, sh  # noqa: E402
import look  # noqa: E402
import layout  # noqa: E402

PKG = "com.lordoftheepgs.tv"
ERR = r"couldn.t|can.t|cannot|wrong|incorrect|invalid|expired|failed|error|blocked|not registered|denied|check the|timed out|try again|unable"
CHANNEL = r"CA \| Harbour News"
GOOD_MAC = "00:1A:79:00:00:01"


class Fail(Exception):
    pass


class Blocked(Exception):
    pass


class OverBudget(Exception):
    pass


# Time budget per journey, in seconds (stated in the report before any journey runs).
BUDGET = {"J03": 1200, "J04": 1200, "J24": 2400, "J25": 1200}
DEFAULT_BUDGET = 900


class Gate:
    def __init__(self, a):
        self.a = a
        self.tv = TV(PKG, a.out)
        self.results = []
        self.cur = None

    # ---- bookkeeping -------------------------------------------------------------------
    def step(self, text):
        self.cur["steps"].append(text)
        print(f"    {text}", flush=True)

    def shot(self, label):
        name = f"{self.cur['id']}-{len(self.cur['shots']) + 1:02d}-{label}"
        self.cur["shots"].append(self.tv.shot(name))
        # Every screenshot also gets the layout check (clipped focus, overlaps, spilling text).
        try:
            self.tv.dump()
            for flag in layout.check(self.tv.nodes, self.png(name)):
                self.cur.setdefault("layout", []).append(f"{name}: {flag}")
        except Exception as e:  # a layout check must never break a journey
            self.cur.setdefault("layout", []).append(f"{name}: layout check could not run ({e})")
        return name

    def mark(self):
        try:
            with open(self.a.reqlog) as f:
                return sum(1 for _ in f)
        except OSError:
            return 0

    def requests(self, since, pattern=""):
        try:
            with open(self.a.reqlog) as f:
                lines = f.readlines()[since:]
        except OSError:
            return []
        rows = [json.loads(x) for x in lines if x.strip()]
        return [r for r in rows if re.search(pattern, r["path"])] if pattern else rows

    def check(self, cond, msg):
        if not cond:
            raise Fail(msg)
        self.step(f"ok: {msg}")

    def run(self, jid, title, fn, covers=""):
        if self.a.only and jid not in self.a.only:
            return
        print(f"== {jid} {title}", flush=True)
        self.cur = {"id": jid, "title": title, "covers": covers, "status": "PASS", "steps": [], "shots": [],
                    "detail": "", "requests": []}
        self.results.append(self.cur)
        self.tv.adb("logcat -c")
        since = self.mark()
        t0 = time.time()
        budget = BUDGET.get(jid, DEFAULT_BUDGET)
        self.cur["budget"] = budget

        def over(*_):
            raise OverBudget(f"over its {budget // 60} min time budget")
        signal.signal(signal.SIGALRM, over)
        signal.alarm(budget)
        try:
            if getattr(self, "selftest_error", ""):
                raise Blocked(f"the gate's self-test failed before any journey: {self.selftest_error}")
            fn()
        except Fail as e:
            # An app defect: the remote reached the screen and the app did the wrong thing.
            self.cur["status"], self.cur["detail"] = "FAIL", str(e)
        except (Blocked, OverBudget) as e:
            # The driver could not get there: the journey was not tested. Never a silent pass or fail.
            self.cur["status"], self.cur["detail"] = "NOT TESTED", str(e)
        except Exception as e:  # noqa: BLE001
            self.cur["status"], self.cur["detail"] = "NOT TESTED", f"gate error: {e}\n{traceback.format_exc()[-800:]}"
        finally:
            signal.alarm(0)
        if self.tv.notes:
            for n in dict.fromkeys(self.tv.notes):
                self.step(f"usability: {n}")
            self.cur["notes"] = list(dict.fromkeys(self.tv.notes))
            self.tv.notes = []
        crashes = self.tv.crashes()
        if crashes:
            self.cur["status"] = "FAIL"
            self.cur["detail"] = (self.cur["detail"] + "\nApp crashed:\n" + crashes[0][:3000]).strip()
        if self.cur["status"] != "PASS":
            try:
                self.shot("end")
                self.tv.dump()
                self.tv.save_dump(f"{jid}-screen")
            except Exception:  # noqa: BLE001
                pass
            with open(os.path.join(self.a.out, f"{jid}-logcat.txt"), "w") as f:
                f.write(self.tv.adb("logcat -d -v time", timeout=60)[-200000:])
        self.cur["requests"] = [f'{r["method"]} {r["proto"]}://{r["host"]}{r["path"]} -> {r["status"]} {r["note"]}'
                                for r in self.requests(since)][:60]
        self.cur["seconds"] = round(time.time() - t0)
        print(f"   {self.cur['status']} {self.cur['detail'][:300]}", flush=True)

    # ---- shared moves ------------------------------------------------------------------
    def fresh(self):
        tv = self.tv
        tv.stop()
        tv.reset()
        tv.adb("logcat -c")
        tv.launch()
        if not tv.wait_for(r"Welcome|Add playlist", 30):
            raise Blocked("Welcome screen did not appear after a fresh install")

    def open_add_playlist(self):
        tv = self.tv
        if tv.has(r"^Welcome$"):
            if not tv.select(r"^Add playlist$"):
                raise Blocked("could not reach Add playlist on the Welcome screen")
        elif not tv.has(r"Server URL|Xtream Codes"):
            tv.select(r"^Settings$")
            tv.select(r"^Playlists$")
            if not tv.select(r"^Add playlist$"):
                raise Blocked("could not reach Add playlist from Settings")
        if not tv.wait_for(r"Xtream Codes|M3U URL", 10):
            raise Blocked("Add playlist form did not open")
        self.step("Add playlist form open")

    def tab(self, name):
        if not self.tv.select(name):
            raise Blocked(f"could not select the {name} tab with the remote")
        self.step(f"chose {name}")

    def fill(self, label, value, secret=False):
        err = self.tv.type_into(label, value)
        if err:
            raise Blocked(err)
        self.step(f"typed {label}: {'***' if secret else value}")

    def submit(self, wait=90):
        """Presses Add playlist and waits for channels or an error. Returns ('ok'|'error'|'none', text)."""
        tv = self.tv
        txt = tv.screen_text()
        if re.search(CHANNEL, txt) or not re.search(r"Server URL|Username|Portal|M3U|Playlist URL|MAC|Local file", txt):
            self.step("the keyboard's Done on the last box sent the form")
        elif not tv.select(r"^Add playlist$|^Add$|^Save$|^Connect$"):
            time.sleep(2)
            if tv.has(r"Server URL|Username|Portal|Playlist URL|MAC") and not tv.has(CHANNEL):
                raise Blocked("could not move to the Add playlist button")
            self.step("the keyboard's Done on the last box sent the form")
        else:
            self.step("pressed Add playlist")
        end = time.time() + wait
        while time.time() < end:
            if not tv.alive():
                raise Fail("the app closed after pressing Add playlist")
            if not tv.in_front():
                raise Fail(f"the app left the screen after pressing Add playlist (now showing {tv.foreground() or 'another app'})")
            txt = tv.screen_text()
            if re.search(CHANNEL, txt):
                return "ok", txt
            if re.search(ERR, txt, re.I) and re.search(r"Server URL|Username|Portal|M3U|Playlist URL|MAC", txt, re.I):
                return "error", txt
            time.sleep(3)
        return "none", tv.screen_text()

    def expect_channels(self, how):
        res, txt = self.submit()
        self.shot("after-add")
        if res == "error":
            msg = re.findall(rf"[^|]*(?:{ERR})[^|]*", txt, re.I)
            raise Fail(f"{how}: the app showed an error instead of loading channels: {msg[:2]}")
        if res == "none":
            raise Fail(f"{how}: no channels and no error after 90 s; screen: {txt[:300]}")
        self.check(self.tv.wait_for(CHANNEL, 5), f"{how}: channels from the mock provider are on screen")

    def expect_error(self, how, good_words=ERR, bad_words=None):
        res, txt = self.submit(wait=75)
        self.shot("after-add")
        if res == "ok":
            raise Fail(f"{how}: the app accepted it and loaded channels")
        if res == "none":
            raise Fail(f"{how}: no message after 75 s; the person is left waiting. Screen: {txt[:200]}")
        msg = " ".join(re.findall(rf"[^|]*(?:{ERR})[^|]*", txt, re.I))
        self.step(f"message: {msg.strip()[:200]}")
        if bad_words and re.search(bad_words, msg, re.I):
            raise Fail(f"{how}: the message is misleading: {msg.strip()[:200]}")
        self.check(re.search(good_words, msg, re.I), f"{how}: a clear message ({msg.strip()[:120]})")
        self.check(self.tv.alive() and self.tv.in_front(), f"{how}: the app stays open on the form")

    def add_xtream(self, server, user="qa_user", pw="qa_pass", name="QA Xtream"):
        self.fresh()
        self.open_add_playlist()
        self.tab(r"^Xtream Codes$")
        self.fill(r"^Name$", name)
        self.fill(r"Server URL", server)
        self.fill(r"Username", user)
        self.fill(r"Password", pw, secret=True)
        self.shot("form-filled")

    # ---- journeys ----------------------------------------------------------------------
    def j01_first_run(self):
        self.fresh()
        self.shot("welcome")
        for label in (r"^Add playlist$", r"Set up from your phone", r"free channels|sample channels"):
            self.check(self.tv.focus_on(label), f"remote reaches '{label.strip('^$')}' on Welcome")

    def j02_xtream_https(self):
        self.add_xtream(self.a.https)
        since = self.mark()
        self.expect_channels("Xtream with an https server URL")
        if self.a.https != self.a.tunnel:
            # The hosted https mock keeps no request log: channels on screen are the evidence.
            self.step(f"https server {self.a.https} keeps no request log; channels on screen are the evidence")
        else:
            reqs = self.requests(since, r"player_api")
            self.check(any(r["proto"] == "https" for r in reqs), "the app called player_api.php over https")

    def j03_xtream_variants(self):
        host = self.a.https.split("://", 1)[1]  # keeps a base path such as /qa-mock
        cases = [("trailing slash", self.a.https + "/"), ("no https:// typed", host),
                 ("plain http with a port", self.a.local), ("server answers with a 301 redirect", self.a.local + "/r"),
                 ("https server that answers slowly (6 s)", self.a.https + "/slow"),
                 ("URL pasted with player_api.php on the end", self.a.https + "/player_api.php"),
                 ("https panel that answers 401 to bad logins (like the real provider)", self.a.https + "/cf401"),
                 ("http panel that answers 401 to bad logins", self.a.local + "/cf401")]
        failures = []
        for how, url in cases:
            self.step(f"-- {how}: {url}")
            try:
                self.add_xtream(url)
                self.expect_channels(how)
            except (Fail, Blocked) as e:
                failures.append(f"{how} ({url}): {e}")
                self.shot("variant-failed")
        if failures:
            raise Fail("; ".join(failures))

    def j04_xtream_errors(self):
        cases = [("wrong password", dict(pw="wrong"), r"password|login|username|sign", r"reach|connection"),
                 ("wrong password on an https panel that answers HTTP 401 (like the real provider)",
                  dict(pw="wrong", server=self.a.https + "/cf401"), r"password|username", r"reach|connection"),
                 ("wrong password on an http panel that answers HTTP 401",
                  dict(pw="wrong", server=self.a.local + "/cf401"), r"password|username", r"reach|connection"),
                 ("expired account", dict(user="qa_expired"), r"expired|inactive|account", None),
                 ("account blocked (HTTP 403)", dict(user="qa_403"), r"denied|blocked|refused|login|403|account|password", None),
                 ("server that does not exist", dict(server="http://10.0.2.2:9"), r"reach|connect|server", None),
                 ("server that never answers (45 s)", dict(server=self.a.https + "/veryslow"), r"reach|time|respond|slow|server", None)]
        if os.environ.get("QA_J04_QUICK"):
            # Trial subset: the same four cases the Maestro port runs.
            cases = cases[:3] + [cases[5]]
        failures = []
        for how, kw, good, bad in cases:
            self.step(f"-- {how}")
            try:
                self.add_xtream(kw.get("server", self.a.https), kw.get("user", "qa_user"), kw.get("pw", "qa_pass"))
                self.expect_error(how, good, bad)
            except (Fail, Blocked) as e:
                failures.append(f"{how}: {e}")
        if failures:
            raise Fail("; ".join(failures))

    def j05_m3u(self):
        failures = []
        for how, path, ok in (("M3U over https with a gzipped XMLTV", "/m3u/playlist.m3u", True),
                              ("messy M3U (BOM, CRLF, broken lines, accents)", "/m3u/messy.m3u", None),
                              ("URL that returns a web page, not a playlist", "/m3u/html.m3u", False)):
            self.step(f"-- {how}")
            try:
                self.fresh()
                self.open_add_playlist()
                self.tab(r"^M3U URL$")
                self.fill(r"^Name$", "QA M3U")
                self.fill(r"^Playlist URL$|^M3U URL$|^URL$", self.a.tunnel + path)
                epg = self.tv.field_for(r"^EPG|XMLTV")
                if epg is not None and ok:
                    self.fill(r"^EPG|XMLTV", self.a.tunnel + "/m3u/epg.xml.gz")
                if ok:
                    self.expect_channels(how)
                    if not self.tv.wait_for(r"Morning Report|City Desk|Late Edition|The Panel|Weather Watch|Headlines|Feature Hour|Night Desk", 60):
                        raise Fail(f"{how}: channels loaded but no TV Guide listings from the XMLTV")
                    self.step("ok: listings from the XMLTV are on screen")
                elif ok is None:
                    res, txt = self.submit()
                    self.shot("messy")
                    self.check(self.tv.alive(), f"{how}: imported without crashing ({res})")
                    if res == "ok" or re.search(r"No Attributes|Caf", txt):
                        self.step("ok: the usable rows imported")
                else:
                    self.expect_error(how, r"playlist|M3U|valid|read|format|empty|address|wrong")
            except (Fail, Blocked) as e:
                failures.append(f"{how}: {e}")
        if failures:
            raise Fail("; ".join(failures))

    def j06_stalker(self):
        failures = []
        for how, mac, good in (("registered MAC", GOOD_MAC, True), ("unregistered MAC", "00:1A:79:00:00:99", False)):
            self.step(f"-- {how}")
            try:
                self.fresh()
                self.open_add_playlist()
                self.tab(r"^Stalker portal$")
                self.fill(r"^Name$", "QA Portal")
                self.fill(r"Portal|Server URL|URL", self.a.tunnel + "/stalker_portal/c/")
                self.fill(r"MAC", mac)
                self.shot("form-filled")
                since = self.mark()
                if good:
                    self.expect_channels("Stalker portal")
                    self.check(self.requests(since, r"handshake"), "the app did the portal handshake")
                else:
                    self.expect_error(how, r"MAC|registered|blocked|device|portal|denied")
            except (Fail, Blocked) as e:
                failures.append(f"{how}: {e}")
        if failures:
            raise Fail("; ".join(failures))

    def j07_local_file(self):
        tv = self.tv
        body = sh('curl -s -H "Host: 10.0.2.2:8080" http://localhost:8080/m3u/playlist.m3u')
        with open("/tmp/qa-local.m3u", "w") as f:
            f.write(body)
        tv.adb("push /tmp/qa-local.m3u /sdcard/Download/qa-local.m3u")
        self.fresh()
        self.open_add_playlist()
        self.tab(r"^Local file$")
        self.shot("local-tab")
        if not tv.select(r"Choose|Browse|Pick|Select file|Open"):
            raise Blocked("no button to open a file browser on the Local file tab")
        time.sleep(3)
        self.shot("file-browser")
        if tv.has(r"Allow|permission"):
            tv.select(r"^Allow$|^ALLOW$")
        found = False
        for _ in range(3):
            if tv.has(r"qa-local\.m3u"):
                found = True
                break
            if tv.has(r"^Downloads?$"):
                tv.select(r"^Downloads?$")
            elif tv.has(r"Internal|Drive: 0|emulated|storage"):
                tv.select(r"Internal|Drive: 0|emulated|storage")
            else:
                tv.press("left")
            time.sleep(2)
        if not found:
            raise Fail("the file browser opened but the playlist in Download could not be reached with the remote")
        tv.select(r"qa-local\.m3u")
        time.sleep(3)
        if tv.has(r"Server URL|Local file") and tv.has(r"^Add playlist$"):
            self.expect_channels("local .m3u file")
        else:
            self.check(tv.wait_for(CHANNEL, 60), "channels from the local file are on screen")

    def j08_phone_qr(self, entry="form"):
        tv = self.tv
        self.fresh()
        if entry == "welcome":
            if not tv.select(r"Set up from your phone"):
                raise Blocked("no Set up from your phone on Welcome")
        else:
            self.open_add_playlist()
            self.tab(r"^Xtream Codes$")
            if not tv.select(r"Set up from your phone"):
                raise Blocked("no Set up from your phone on the form")
        time.sleep(3)
        png = self.shot("qr")
        decoded = sh(f"zbarimg -q --raw {os.path.join(self.a.out, png + '.png')}").strip()
        if not decoded:
            raise Fail("the QR code on screen could not be read by a phone camera decoder")
        url = decoded.splitlines()[0]
        self.step(f"QR code opens {url}")
        u = urllib.parse.urlsplit(url)
        if not u.scheme.startswith("http"):
            raise Fail(f"the QR code is not a web link: {url}")
        phone_url = url
        host = u.hostname or ""
        if re.match(r"^(10\.|192\.168\.|172\.|127\.)", host):
            port = u.port or 80
            tv.adb(f"forward tcp:{port} tcp:{port}")
            phone_url = url.replace(u.netloc, f"127.0.0.1:{port}")
            self.step(f"phone on the same Wi-Fi reaches the box at {host}:{port}")
        shown = tv.screen_text()
        r = subprocess.run([sys.executable, os.path.join(os.path.dirname(__file__), "phone.py"), phone_url, self.a.out,
                            "type=Xtream", f"server={self.a.tunnel}", "username=qa_user", "password=qa_pass",
                            "name=QA Phone"], capture_output=True, text=True, timeout=120)
        for i in (1, 2, 3):
            src = os.path.join(self.a.out, f"phone-{i}-{['opened', 'filled', 'sent'][i - 1]}.png")
            if os.path.exists(src):
                dst = f"{self.cur['id']}-phone-{i}.png"
                os.replace(src, os.path.join(self.a.out, dst))
                self.cur["shots"].append(dst)
        try:
            rep = json.loads(r.stdout.strip().splitlines()[-1])
        except Exception:  # noqa: BLE001
            raise Blocked(f"phone browser step failed: {r.stderr[-600:]}")
        self.step(f"phone filled: {rep.get('filled')}")
        if rep.get("errors"):
            self.step(f"phone page problems: {rep['errors'][:3]}")
        if "open failed" in " ".join(rep.get("errors", [])):
            raise Fail(f"the phone could not open the QR link {url}: {rep['errors'][0][:200]}")
        self.step(f"phone page after sending: {rep.get('after', '')[:160]}")
        end = time.time() + 90
        while time.time() < end:
            if not tv.alive():
                raise Fail("the TV app closed after the phone sent the login (the box falls back to the previous app)")
            if not tv.in_front():
                raise Fail(f"the TV app left the screen after the phone sent the login (now showing {tv.foreground()})")
            if tv.has(CHANNEL):
                break
            time.sleep(3)
        else:
            self.shot("tv-after-phone")
            raise Fail(f"the phone sent the login but the TV shows no channels after 90 s; TV screen: {tv.screen_text()[:200]}")
        self.shot("tv-after-phone")
        self.step("ok: the TV loaded channels from the phone's login and stayed open")

    def j08b_phone_qr_welcome(self):
        self.j08_phone_qr("welcome")

    def setup_xtream(self):
        """A working Xtream playlist for the viewing journeys."""
        self.add_xtream(self.a.tunnel)
        res, _ = self.submit()
        if res != "ok":
            raise Blocked("could not add the Xtream playlist needed for this journey (see J02)")
        time.sleep(5)

    def j09_guide_playback(self):
        tv = self.tv
        self.setup_xtream()
        self.shot("guide")
        self.check(tv.has(r"Morning Report|City Desk|Late Edition|The Panel|Weather Watch|Headlines|Feature Hour|Night Desk"),
                   "the TV Guide shows listings from the provider's XMLTV")
        self.check(tv.has(r"Listings unavailable|No listings|No information"),
                   "City Culture, which has no listings, says so instead of inventing them")
        since = self.mark()
        if not tv.focus_on(CHANNEL):
            tv.press("left", "left")
        tv.press("ok", wait=6)
        self.shot("preview")
        self.check(self.requests(since, r"/live/|\.m3u8|\.ts"), "OK on a channel starts its stream (mock saw the request)")
        tv.press("ok", wait=6)
        self.check(self.video_plays("full-screen"), "the channel's video is playing full screen")
        since = self.mark()
        tv.press("chup", wait=6)
        self.shot("channel-up")
        self.check(self.requests(since, r"/live/"), "Channel up tunes another stream")
        since = self.mark()
        tv.digits("3")
        time.sleep(6)
        self.shot("number-3")
        self.check(self.requests(since, r"/live/[^/]+/[^/]+/103"), "typing 3 on the remote tunes channel 3")
        since = self.mark()
        tv.press("last", wait=5)
        if not self.requests(since, r"/live/"):
            self.step("note: the Last channel key did not retune (checked as part of zapping)")
        tv.press("back", wait=2)
        self.shot("back-to-guide")
        self.check(tv.alive() and tv.in_front(), "Back from the player returns to the app's guide")

    def j10_catchup(self):
        tv = self.tv
        self.setup_xtream()
        tv.focus_on(CHANNEL)
        # Start on the channel's live airing: focus_on may land on the channel name, so step right
        # until the focused cell is the live one.
        for _ in range(3):
            f = tv.focused()
            if f and re.search(r"Live", f.all_text()) and not re.search(CHANNEL, f.all_text()):
                break
            tv.press("right", wait=1)
        f = tv.focused()
        if not (f and re.search(r"Live", f.all_text())):
            raise Blocked(f"could not put focus on the live airing (focus: {f.all_text()[:60] if f else 'none'})")
        self.shot("live-airing")
        since = self.mark()
        tv.press("left", wait=1.5)
        self.shot("past-airing")
        f = tv.focused()
        txt = f.all_text() if f else ""
        self.check(not re.search(CHANNEL, txt), f"Left from the live airing stays in the guide grid (focus: {txt[:60]})")
        self.check(txt and not re.search(r"Live", txt),
                   f"Left from the live airing reaches the previous airing (focus is still on: {txt[:60]})")
        tv.press("ok", wait=3)
        self.shot("after-ok")
        if tv.has(r"Catch-up|Start over|Play from start|Watch from start|Replay"):
            tv.select(r"Catch-up|Start over|Play from start|Watch from start|Replay")
            time.sleep(6)
        self.shot("catchup")
        self.check(self.requests(since, r"timeshift"), "a past airing on an archive channel plays through the provider's catch-up")

    def j11_pip(self):
        tv = self.tv
        self.setup_xtream()
        tv.focus_on(CHANNEL)
        tv.press("ok", wait=5)
        tv.press("ok", wait=5)
        tv.press("pip", wait=4)
        self.shot("pip")
        self.check(tv.pinned(), "the picture-in-picture key puts the playing channel in a corner window")
        tv.launch()
        time.sleep(3)
        self.check(tv.in_front(), "opening the app again brings it back full screen")

    def j12_multiview(self):
        tv = self.tv
        self.setup_xtream()
        tv.focus_on(CHANNEL)
        tv.press("ok", wait=5)
        tv.press("ok", wait=5)
        tv.press("menu", wait=2)
        self.shot("player-menu")
        if not tv.select(r"Multiview|Multi-view|Multi view"):
            raise Fail("no Multiview in the player menu")
        time.sleep(2)
        self.shot("multiview-pick")
        since = self.mark()
        tv.press("ok", wait=8)
        self.shot("multiview")
        streams = {re.sub(r"\?.*", "", r["path"]) for r in self.requests(since, r"/live/")}
        self.check(len(streams) >= 1 and tv.alive(), "a second channel plays in multiview")

    def j13_search(self):
        tv = self.tv
        self.setup_xtream()
        if not tv.select(r"^Search$"):
            raise Blocked("no Search tab reachable with the remote")
        time.sleep(1)
        err = tv.type_into(r"Search|Channel|name", "Harbour")
        if err:
            raise Blocked(err)
        time.sleep(2)
        self.shot("search")
        self.check(tv.has(CHANNEL), "searching 'Harbour' finds the channel")

    def j14_vod(self):
        tv = self.tv
        self.setup_xtream()
        if not tv.select(r"Movies & Series|Movies|VOD"):
            raise Blocked("no Movies & Series tab reachable")
        self.check(tv.wait_for(r"The Moth|Harbour Lights", 30), "the provider's movies are listed")
        self.shot("movies")
        since = self.mark()
        tv.select(r"The Moth")
        time.sleep(2)
        if tv.has(r"^Play$|^Watch$|Resume"):
            tv.select(r"^Play$|^Watch$|Resume")
        time.sleep(6)
        self.shot("movie-playing")
        self.check(self.requests(since, r"/movie/"), "a movie plays from the provider")
        tv.press("back", "back", wait=1.5)
        if tv.has(r"Series"):
            tv.select(r"^Series$")
        if not tv.wait_for(r"Northline Stories", 10):
            tv.press("down", "down", "down", wait=1)
        self.check(tv.wait_for(r"Northline Stories", 10), "the provider's series are listed")
        tv.select(r"Northline Stories")
        self.check(tv.wait_for(r"Pilot|Second Shift|Episode", 20), "a series opens to its episodes")
        self.shot("series")

    def j15_recording(self):
        tv = self.tv
        self.setup_xtream()
        tv.focus_on(CHANNEL)
        tv.press("ok", wait=5)
        tv.press("ok", wait=5)
        tv.press("menu", wait=2)
        if not tv.select(r"^Record"):
            tv.press("back", "back", wait=1.5)
            tv.focus_on(CHANNEL)
            tv.press("left", "left", "left", "left", "ok", wait=1.5)
            if not tv.select(r"^Record"):
                raise Fail("no Record action in the player menu or the channel menu")
        time.sleep(3)
        if tv.has(r"^Record$|^Start$|^OK$|Confirm"):
            tv.select(r"^Record$|^Start$|^OK$|Confirm")
        time.sleep(15)
        self.shot("recording")
        tv.press("back", "back", "back", wait=1.5)
        if not tv.select(r"^Recordings$"):
            raise Blocked("no Recordings tab reachable")
        time.sleep(2)
        self.shot("recordings-list")
        self.check(tv.has(r"Harbour|Recording|Recorded|In progress"), "the recording shows in Recordings")

    def j16_wizard(self):
        tv = self.tv
        self.setup_xtream()
        tv.select(r"^Settings$")
        if not tv.select(r"EPG Wizard"):
            raise Blocked("EPG Wizard not reachable from Settings")
        time.sleep(2)
        self.shot("wizard-1")
        for i in range(2, 9):
            if tv.has(r"^Done$|^Finish|^Apply"):
                tv.select(r"^Done$|^Finish|^Apply")
                break
            if not tv.select(r"^Next|^Continue|^Skip"):
                raise Fail(f"EPG Wizard step {i - 1} has no Next the remote can reach")
            time.sleep(2)
            self.shot(f"wizard-{i}")
        self.check(tv.alive() and tv.in_front(), "the EPG Wizard runs through its steps with the remote")

    def j17_relaunch(self):
        tv = self.tv
        self.setup_xtream()
        tv.focus_on(CHANNEL)
        tv.press("ok", wait=5)
        tv.stop()
        tv.launch()
        time.sleep(6)
        self.shot("relaunch")
        self.check(not tv.has(r"^Welcome$"), "after a restart the app does not ask to set up again")
        self.check(tv.has(CHANNEL) or tv.has(r"QA CH|Harbour"), "after a restart the playlist and channels are still there")

    def j18_settings(self):
        tv = self.tv
        self.setup_xtream()
        if not tv.select(r"^Settings$"):
            raise Blocked("no Settings tab reachable")
        failures = []
        tv.select(r"^Playlists$", where=lambda n: n.l < 700 and n.t > 150)
        time.sleep(1)
        self.check(tv.has(r"QA Xtream"), "Settings > Playlists lists the added playlist")
        for sec in ("Playlists", "TV Guide", "Appearance", "Playback", "Channels", "Recordings", "Parental control",
                    "Remote buttons", "Backup and restore"):
            if not tv.select(rf"^{sec}$", where=lambda n: n.l < 700 and n.t > 150):
                failures.append(sec)
                continue
            time.sleep(1)
            self.shot(re.sub(r"\W+", "-", sec.lower()))
            if not tv.alive():
                raise Fail(f"the app closed opening Settings > {sec}")
        if failures:
            raise Fail(f"the remote could not reach Settings sections: {failures}")


    # ---- helpers that measure the picture ------------------------------------------------
    def png(self, name):
        return os.path.join(self.a.out, name + ".png")

    def video_plays(self, label):
        a = self.shot(f"{label}-a")
        time.sleep(3)
        b = self.shot(f"{label}-b")
        change = look.moving(self.png(a), self.png(b), (200, 150, 1720, 930))
        self.step(f"picture change over 3 s: {change}")
        return change > 3

    def row_box(self, pattern):
        """Screen box from the left edge to the channel name, where a row's logo sits."""
        hits = [h for h in self.tv.find(pattern) if h.l < 560 and h.t > 450]
        if not hits:
            return None
        n = hits[0]
        # The logo tile sits left of the channel number, from the number's top to about 60 px below.
        return (max(0, n.l - 130), n.t - 15, max(n.l - 12, 1), n.t + 60)

    # ---- demo lineup, themes, logos, name --------------------------------------------------
    def j19_demo(self):
        tv = self.tv
        self.fresh()
        if not tv.select(r"sample channels|free channels|demo|try it|look around"):
            raise Blocked("no demo or free channels option on the Welcome screen")
        if not tv.wait_for(r"\d{1,2}:\d{2}", 60):
            raise Fail("the demo lineup did not open a guide")
        time.sleep(8)
        self.shot("demo-guide")
        names = [n.text for n in tv.nodes if n.text]
        self.step(f"on screen: {' | '.join(names[:25])[:300]}")
        self.check(not tv.has(r"^Harbour News|Northline|Sample channel \d"),
                   "the demo shows a real free lineup, not made-up placeholder channels")
        f = tv.focused()
        self.check(f is not None and re.search(r"Live", f.all_text()),
                   f"the guide opens on a live programme (focus is on: {f.all_text()[:60] if f else 'nothing'})")
        tv.press("ok", wait=8)
        self.check(self.video_plays("demo-preview"), "a demo channel actually plays video in the guide preview")
        tv.press("ok", wait=6)
        self.check(self.video_plays("demo-full"), "the demo channel plays full screen")
        tv.press("chup", wait=8)
        self.check(self.video_plays("demo-chup"), "Channel up plays the next demo channel")
        tv.press("back", wait=2)
        self.check(tv.alive() and tv.in_front(), "Back returns to the guide")

    def theme_names(self):
        return ["Purple", "Teal", "High contrast|Black and teal|Black & teal", "Deep blue|Blue", "Light"]

    def open_themes(self):
        tv = self.tv
        tv.select(r"^Settings$")
        tv.select(r"^Appearance$|^Theme$|^Display$", where=lambda n: n.l < 700 and n.t > 150)
        time.sleep(1)
        return tv.select(r"^Colou?r theme$|^Theme$|^Colou?r scheme$")

    def j20_themes(self):
        tv = self.tv
        self.setup_xtream()
        if not self.open_themes():
            raise Fail("no Colour theme setting in Settings > Appearance")
        time.sleep(1)
        self.shot("theme-list")
        offered = [n.text for n in tv.nodes if n.text]
        self.step(f"theme list shows: {' | '.join(offered)[:300]}")
        found, failures = [], []
        for name in self.theme_names():
            label = name.split("|")[0]
            if not tv.select(rf"^({name})( theme)?$|^({name})\b"):
                failures.append(f"no '{label}' theme")
                self.open_themes()
                continue
            time.sleep(1.5)
            found.append(label)
            tv.press("back", wait=1)
            tv.select(r"^TV Guide$", where=lambda n: n.t < 150)
            time.sleep(3)
            shot = self.shot("guide-" + re.sub(r"\W+", "-", label.lower()))
            tv.dump()
            rows = look.text_contrast(self.png(shot), tv.nodes)
            low = [f"{t} {c}:1" for c, t in rows if c < 4.5]
            self.step(f"{label}: {len(rows)} labels measured, worst {rows[0] if rows else None}")
            if rows and len(low) > max(1, len(rows) // 10):
                failures.append(f"{label} theme has text under 4.5:1 contrast: {low[:5]}")
            self.open_themes()
            time.sleep(1)
        if not tv.has(r"Custom"):
            tv.press("back", wait=1)
        self.check(tv.has(r"Custom"), "a Custom colour option is offered")
        self.step(f"themes found: {found}")
        if failures:
            raise Fail("; ".join(failures))

    def j24_layout_sweep(self):
        """Every main screen in every preset theme, at normal and large system text."""
        tv = self.tv
        flags = []
        try:
            for scale in ("1.0", "1.3"):
                tv.adb(f"shell settings put system font_scale {scale}")
                self.step(f"-- system text size {scale}")
                self.setup_xtream()
                for name in self.theme_names():
                    label = name.split("|")[0].lower().replace(" ", "-")
                    if not self.open_themes() or not tv.select(rf"^({name})( theme)?$|^({name})\b"):
                        self.step(f"could not choose the {label} theme")
                        continue
                    time.sleep(1.5)
                    tv.press("back", wait=1)
                    tv.select(r"^TV Guide$", where=lambda n: n.t < 150)
                    time.sleep(2)
                    self.shot(f"{scale}-{label}-guide")
                    tv.press("ok", wait=2)
                    self.shot(f"{scale}-{label}-channel-menu")
                    tv.press("back", wait=1)
                    tv.select(r"^Settings$")
                    tv.select(r"^Playlists$", where=lambda n: n.l < 700 and n.t > 150)
                    time.sleep(1)
                    self.shot(f"{scale}-{label}-settings")
                    if tv.select(r"^Add playlist$"):
                        time.sleep(1.5)
                        self.shot(f"{scale}-{label}-add-playlist")
                        tv.press("back", wait=1)
                flags = list(self.cur.get("layout", []))
        finally:
            tv.adb("shell settings put system font_scale 1.0")
        if flags:
            raise Fail(f"{len(flags)} layout flags across themes and text sizes; first: {flags[:3]}")

    def j25_scale(self):
        """A big real-world provider: 15,000+ channels, 20,000 films, 5,000 series and a ~170 MB XMLTV,
        on a 2 GB box. The guide must stay responsive while the guide data imports."""
        tv = self.tv
        bad = r"FATAL EXCEPTION|OutOfMemoryError|ANR in com\.lordoftheepgs|Application Not Responding|lowmemorykiller.*lordoftheepgs|Kill.*com\.lordoftheepgs"
        def problems():
            log = tv.adb("logcat -d -b main -b system -b crash", timeout=60)
            return sorted({l.strip()[:200] for l in log.splitlines() if re.search(bad, l)})
        self.add_xtream(self.a.local + "/big")
        tv.adb("logcat -c -b all")
        res, txt = self.submit(wait=240)
        self.shot("after-add")
        if res != "ok":
            p = problems()
            raise Fail(f"the big playlist did not load ({res}); {p[:3] if p else txt[:200]}")
        self.step("ok: the 15,000-channel lineup loaded")
        keys = ["down"] * 15 + ["right"] * 4 + ["up"] * 8 + ["left"] * 3 + ["down"] * 30 + ["up"] * 12
        end, i, checks, slow = time.time() + 300, 0, 0, []
        while time.time() < end:
            t0 = time.time()
            tv.press(keys[i % len(keys)], wait=0.6)
            i += 1
            if i % 20 == 0:
                checks += 1
                if not tv.alive():
                    raise Fail(f"the app died {int(300 - (end - time.time()))} s into scrolling the big guide: {problems()[:3]}")
                if not tv.in_front() or tv.has(r"isn.t responding|keeps stopping|has stopped"):
                    self.shot("not-responding")
                    raise Fail(f"the app stopped responding while scrolling the big guide: {problems()[:3]}")
                ts = time.time()
                tv.focused()
                if time.time() - ts > 5:
                    slow.append(round(time.time() - ts, 1))
                if checks % 5 == 1:
                    self.shot(f"scroll-{checks:02d}")
        mem = re.search(r"TOTAL\s+(?:PSS:\s*)?(\d+)", tv.adb("shell dumpsys meminfo com.lordoftheepgs.tv"))
        self.step(f"pressed {i} keys over 5 minutes; app memory {int(mem.group(1)) // 1024 if mem else '?'} MB")
        if slow:
            self.step(f"note: the screen took over 5 s to answer {len(slow)} times: {slow[:5]}")
        reqs = self.requests(0, r"xmltv")
        self.step(f"guide data requests: {[r.get('note', '') for r in reqs][:3]}")
        p = problems()
        self.check(not p, f"no crash, out-of-memory or not-responding while the big guide imported and scrolled ({p[:3]})")
        self.check(tv.alive() and tv.in_front(), "the app is still open on the guide after 5 minutes")

    def selftest(self):
        """Before any journey: can the gate focus a text box, type, reach a button and scroll a list?"""
        tv = self.tv
        try:
            self.fresh()
            if not tv.focus_on(r"Set up from your phone") or not tv.focus_on(r"^Add playlist$"):
                return "could not move focus between the Welcome buttons"
            if not tv.select(r"^Add playlist$") or not tv.wait_for(r"Xtream Codes", 10):
                return "could not open Add playlist"
            err = tv.type_into(r"^Name$", "gate check")
            if err:
                return f"could not type into a text box: {err}"
            if not tv.has(r"^gate check$"):
                return "typed text did not appear in the box"
            if not tv.focus_on(r"^Cancel$"):
                return "could not move from a text box to a button"
            self.fresh()
            if not tv.select(r"free channels|sample channels") or not tv.wait_for(r"\d{1,2}:\d{2}", 60):
                return "could not open the free channels guide"
            time.sleep(5)
            first = tv.focused()
            before = first.all_text() if first else ""
            tv.press(*(["down"] * 8), wait=0.5)
            after = tv.focused()
            if not after or after.all_text() == before:
                return "the remote could not scroll the guide"
            tv.stop()
            return ""
        except Exception as e:  # noqa: BLE001
            return f"self-test error: {e}"

    def j21_logos(self):
        tv = self.tv
        self.setup_xtream()
        time.sleep(10)
        shot = self.shot("guide-logos")
        tv.dump()
        failures = []
        checks = (("^1$", "black logo on a dark guide"), ("^2$", "white logo"),
                  ("^3$", "missing logo, needs a fallback badge"))
        for name, what in checks:
            box = self.row_box(name)
            if not box:
                failures.append(f"{name} row not on screen")
                continue
            c = look.logo_visible(self.png(shot), box)
            self.step(f"{name} ({what}): logo area contrast {c}")
            if c is None or c < 3:
                failures.append(f"{name}: {what} is not visible (contrast {c}:1 against the guide)")
        tv.select(r"^Settings$")
        found_toggle = False
        for sec in (r"^Appearance$", r"^TV Guide$", r"^Channels$"):
            tv.select(sec)
            time.sleep(1)
            if tv.has(r"logo"):
                found_toggle = tv.focus_on(r"logo")
                break
        if found_toggle:
            tv.press("ok", wait=1.5)
            self.shot("logo-toggle")
            tv.select(r"^TV Guide$")
            time.sleep(3)
            self.shot("guide-no-logos")
            box = self.row_box("^1$")
            c = look.logo_visible(self.png(self.cur["shots"][-1][:-4]), box) if box else None
            self.step(f"after turning logos off, logo area contrast {c}")
            if c and c >= 3:
                failures.append("turning channel logos off still shows logos")
        else:
            failures.append("no setting to turn channel logos off")
        if failures:
            raise Fail("; ".join(failures))

    def j22_name(self):
        tv = self.tv
        label = ""
        try:
            label = open(os.path.join(self.a.out, "app-label.txt")).read().strip()
        except OSError:
            pass
        self.step(f"launcher name from the APK: {label or 'unknown'}")
        self.fresh()
        self.shot("welcome-brand")
        txt = tv.screen_text()
        self.check(re.search(r"MatriArch TV", txt), "the Welcome screen says MatriArch TV")
        self.check(not re.search(r"LordOfTheEPGs|SirenTV|Matriarch TV|MATRIARCH|Matriarch(?! TV)", txt),
                   "no old names or wrong capitalisation on Welcome")
        if label:
            self.check("MatriArch TV" in label, f"the launcher name is MatriArch TV (APK says {label})")
        tv.press("home", wait=2)
        self.shot("launcher-banner")
        self.step("the moth logo is checked by eye from the welcome and launcher screenshots")

    def j00_release(self):
        """The APK people install: signed with the release key, and newer than the last release."""
        out = self.a.out
        read = lambda n: open(os.path.join(out, n)).read().strip() if os.path.exists(os.path.join(out, n)) else ""
        signer, code = read("signer.txt"), read("version-code.txt")
        here = os.path.dirname(__file__)
        want = open(os.path.join(here, "release-cert.txt")).read().strip().replace(":", "").lower()
        last = open(os.path.join(here, "last-release-version.txt")).read().strip()
        self.step(f"signer: {signer or 'unknown'}")
        self.step(f"versionCode {code or 'unknown'}, last release {last}")
        got = re.sub(r"[^0-9a-f]", "", (re.search(r"SHA-256 digest:\s*([0-9a-fA-F:]+)", signer) or [None, ""])[1].lower())
        self.check(got == want, "the APK is signed with the release key (not the debug fallback)")
        if last.isdigit():
            self.check(code.isdigit() and int(code) > int(last), f"versionCode {code} is higher than the last release ({last})")
        else:
            self.step("no earlier release recorded, so the versionCode check starts with this build")

    def j23_upgrade(self):
        """Install the last passed build, set it up, update in place, and check nothing is lost."""
        tv = self.tv
        base = self.a.baseline
        if not base or not os.path.exists(base) or os.path.getsize(base) < 1000:
            self.step("no earlier passed build is stored yet, so the upgrade check starts with the next build")
            return
        tv.adb(f"uninstall {PKG}")
        out = tv.adb(f"install {base}")
        self.check("Success" in out, "the previous release installs")
        self.add_xtream_installed = True
        tv.launch()
        if not tv.wait_for(r"Welcome|Add playlist", 30):
            raise Blocked("the previous build did not open")
        self.open_add_playlist()
        self.tab(r"^Xtream Codes$")
        self.fill(r"^Name$", "QA Upgrade")
        self.fill(r"Server URL", self.a.tunnel)
        self.fill(r"Username", "qa_user")
        self.fill(r"Password", "qa_pass", secret=True)
        res, _ = self.submit()
        if res != "ok":
            raise Blocked("could not set up the previous build")
        time.sleep(4)
        tv.focus_on(CHANNEL)
        tv.press("left", "left", "left", "ok", wait=1.5)
        favourite = tv.select(r"Add to Favou?rites")
        self.step(f"added a favourite: {favourite}")
        tv.press("back", wait=1)
        theme = ""
        if self.open_themes():
            time.sleep(1)
            for name in ("Teal", "Deep blue", "Light", "High contrast"):
                if tv.select(rf"^{name}"):
                    theme = name
                    break
        self.step(f"chose theme: {theme or 'none offered'}")
        self.shot("before-update")
        out = tv.adb(f"install -r {self.a.apk}")
        self.check("Success" in out, f"the new build installs over the old one ({out.strip()[-80:]})")
        tv.launch()
        time.sleep(6)
        self.shot("after-update")
        self.check(not tv.has(r"^Welcome$"), "after the update the app does not ask to set up again")
        self.check(tv.wait_for(CHANNEL, 20), "the playlist and channels are kept")
        if favourite:
            tv.select(r"^Favou?rites$")
            time.sleep(2)
            self.check(tv.has(CHANNEL), "the favourite is kept")
        if theme:
            self.open_themes()
            time.sleep(1)
            self.check(tv.has(rf"{theme}"), f"the {theme} theme is kept")
            self.shot("theme-after-update")

    def all(self):
        R = self.run
        R("J00", "Release key and version", self.j00_release, "signing, updates")
        R("J01", "First run: Welcome screen and remote focus", self.j01_first_run, "first-run setup")
        R("J02", "Xtream login with an https server URL (the case from the real box)", self.j02_xtream_https, "Xtream Codes login")
        R("J08", "Phone QR setup from Add playlist", self.j08_phone_qr, "Add a playlist from a phone by QR code")
        R("J08b", "Phone QR setup from the Welcome screen", self.j08b_phone_qr_welcome, "Add a playlist from a phone by QR code")
        R("J03", "Xtream server URL as people type it", self.j03_xtream_variants, "Xtream Codes login")
        R("J04", "Xtream logins that should fail clearly", self.j04_xtream_errors, "Xtream Codes login")
        R("J05", "M3U URL with XMLTV", self.j05_m3u, "M3U URL; XMLTV .gz; I1 messy M3U")
        R("J06", "Stalker portal", self.j06_stalker, "Stalker / MAG portal login")
        R("J07", "Local .m3u file through the file browser", self.j07_local_file, "local .m3u file")
        R("J09", "Guide, preview, playback and zapping", self.j09_guide_playback, "guide, preview, zapping, honest gaps")
        R("J10", "Catch-up from a past airing", self.j10_catchup, "C1, C2 catch-up")
        R("J11", "Picture-in-picture", self.j11_pip, "PiP")
        R("J12", "Multiview", self.j12_multiview, "Multiview")
        R("J13", "Search", self.j13_search, "Search channels")
        R("J14", "Movies and series", self.j14_vod, "VOD and series")
        R("J15", "Recording", self.j15_recording, "Record the live channel")
        R("J16", "EPG Wizard", self.j16_wizard, "EPG Wizard")
        R("J17", "Restart keeps the playlist", self.j17_relaunch, "Last channel on app start")
        R("J18", "Settings sections", self.j18_settings, "Settings")
        R("J19", "Free demo lineup plays real channels", self.j19_demo, "demo lineup")
        R("J20", "Colour themes and contrast", self.j20_themes, "themes, custom colours")
        R("J21", "Channel logos: fallback, inversion, hide", self.j21_logos, "logos")
        R("J22", "Name reads MatriArch TV", self.j22_name, "branding")
        R("J23", "Update in place keeps everything", self.j23_upgrade, "updates")
        R("J25", "Big provider: 15,000 channels, 170 MB guide, 2 GB box", self.j25_scale, "scale, memory")
        R("J24", "Layout: no cut-off focus or overlaps, all themes and text sizes", self.j24_layout_sweep, "layout")

    def report(self, build):
        passed = sum(r["status"] == "PASS" for r in self.results)
        failed = [r["id"] for r in self.results if r["status"] == "FAIL"]
        untested = [r["id"] for r in self.results if r["status"] not in ("PASS", "FAIL")]
        # PASS only when every journey passed. App defects make it FAIL. Journeys the driver could not
        # finish make it INCOMPLETE: never a release, never counted as app defects.
        verdict = "FAIL" if failed else ("PASS" if self.results and passed == len(self.results) else "INCOMPLETE")
        signer = ""
        try:
            signer = open(os.path.join(self.a.out, "signer.txt")).read().strip().replace("\n", "; ")
        except OSError:
            pass
        nlay = sum(len(r.get("layout", [])) for r in self.results)
        lines = [f"# MatriArch TV release gate: {verdict}", "", f"Layout flags on screenshots: {nlay} (listed under each journey)  ",
                 f"Build: {build}  ", f"Signer: {signer or 'unknown'}  ", f"Journeys passed: {passed} of {len(self.results)}  ",
                 f"App defects (FAIL): {', '.join(failed) or 'none'}  ",
                 f"Not tested (the gate could not finish them; not app defects): {', '.join(untested) or 'none'}  ",
                 f"Gate version: {os.environ.get('GITHUB_SHA', 'local')[:7]}, frozen for this run  ",
                 f"Gate self-test (focus a text box, type, reach a button, scroll): {('FAILED: ' + self.selftest_error) if getattr(self, 'selftest_error', '') else 'ok' if hasattr(self, 'selftest_error') else 'see shard reports'}  ",
                 f"Time budget: {DEFAULT_BUDGET // 60} min per journey ({', '.join(f'{k} {v // 60} min' for k, v in BUDGET.items())}); run limit 90 min  ",
                 "Driven on an Android TV emulator (API 30, 1080p) with remote keys only, against the mock provider "
                 "over https (public certificate) and plain http. Typing uses the keyboard input a remote's "
                 "keyboard or voice would. An emulator run does not replace one test on the real box.", "",
                 "| Journey | Result | Detail |", "| --- | --- | --- |"]
        for r in self.results:
            lines.append(f"| {r['id']} {r['title']} | {r['status']} | {r['detail'].splitlines()[0][:220] if r['detail'] else ''} |")
        for r in self.results:
            lines += ["", f"## {r['id']} {r['title']}: {r['status']}", f"Covers: {r['covers']}. Took {r.get('seconds', 0)} s.", ""]
            if r["detail"]:
                lines += ["```", r["detail"][:4000], "```", ""]
            lines += [f"- {s}" for s in r["steps"]]
            if r.get("layout"):
                lines += ["", f"Layout flags ({len(r['layout'])}), for a person to look at:"] + [f"- {x}" for x in r["layout"][:40]]
            if r["shots"]:
                lines += ["", " ".join(f"[{s}]({s})" for s in r["shots"])]
            if r["requests"]:
                lines += ["", "<details><summary>Requests the app made</summary>", "", "```"] + r["requests"] + ["```", "</details>"]
        with open(os.path.join(self.a.out, "report.md"), "w") as f:
            f.write("\n".join(lines) + "\n")
        with open(os.path.join(self.a.out, "results.json"), "w") as f:
            json.dump({"verdict": verdict, "build": build, "results": self.results}, f, indent=1)
        with open(os.path.join(self.a.out, "verdict.txt"), "w") as f:
            f.write(verdict + "\n")
        return verdict


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True)
    ap.add_argument("--tunnel", required=True)
    ap.add_argument("--local", default="http://10.0.2.2:8080")
    ap.add_argument("--reqlog", required=True)
    ap.add_argument("--build", default="")
    ap.add_argument("--only", default="")
    ap.add_argument("--apk", default="")
    ap.add_argument("--baseline", default="")
    ap.add_argument("--https", default="", help="https Xtream mock with a public certificate (J02-J04); default: the tunnel")
    a = ap.parse_args()
    a.only = [x for x in a.only.split(",") if x]
    a.https = (a.https or a.tunnel).rstrip("/")
    g = Gate(a)
    g.selftest_error = g.selftest()
    print(f"gate self-test: {g.selftest_error or 'ok'}", flush=True)
    g.all()
    print(g.report(a.build))


if __name__ == "__main__":
    main()
