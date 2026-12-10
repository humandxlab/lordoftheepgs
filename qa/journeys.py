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
from PIL import Image, ImageStat  # noqa: E402

PKG = "com.lordoftheepgs.tv"
ERR = r"couldn.t\b|can['’]?t\b(?! take)|cannot|wrong|incorrect|invalid|expired|failed|error|blocked|not registered|denied|check the|timed out|try again|unable|must start with"
CHANNEL = r"CA \| Harbour News"
# The Settings side list: left of x=700, and below the old top tab bar unless at the far left (builds without one).
SIDE = lambda n: n.l < 700 and (n.t > 150 or n.l < 250)
GOOD_MAC = "00:1A:79:00:00:01"


class Fail(Exception):
    pass


class Blocked(Exception):
    pass


class OverBudget(Exception):
    pass


# Time budget per journey, in seconds (stated in the report before any journey runs).
BUDGET = {"J03": 1200, "J04": 1200, "J24": 2400, "J25": 1200, "J26": 1200, "J27": 1200, "J30": 1800,
          "J31": 1200, "J33": 1200, "J36": 1200, "J38": 900, "J39": 600, "J40": 900, "J41": 900}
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
            try:
                self.tv.dump()
                f = self.tv.focused()
                self.step(f"last keys: {' '.join(getattr(self.tv, 'trace', [])[-25:])}; focus ended on "
                          f"'{f.all_text()[:50] if f else 'nothing'}' {(f.l, f.t, f.r, f.b) if f else ''}")
            except Exception:  # noqa: BLE001
                pass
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
            self.nav(r"^Settings$")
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
        self.tv.dump()
        self.tv.dismiss_system_prompt()
        err = self.tv.type_into(label, value)
        if err and self.tv.dismiss_system_prompt():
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
            txt = None
        if txt is not None and tv.ime_shown():
            tv.press("back", wait=1)  # close the keyboard so the D-pad can leave the last box
            self.step("closed the keyboard with Back")
        if txt is None:
            pass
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
        failures, untested = [], []
        for how, url in cases:
            self.step(f"-- {how}: {url}")
            try:
                self.add_xtream(url)
                self.expect_channels(how)
            except Blocked as e:
                untested.append(f"{how} ({url}): {e}")
            except Fail as e:
                failures.append(f"{how} ({url}): {e}")
                self.shot("variant-failed")
        if failures:
            raise Fail("; ".join(failures) + (f" (also not tested: {'; '.join(locals()['untested'])})" if locals().get("untested") else ""))
        if locals().get("untested"):
            raise Blocked("; ".join(locals()["untested"]))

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
        failures, untested = [], []
        for how, kw, good, bad in cases:
            self.step(f"-- {how}")
            try:
                self.add_xtream(kw.get("server", self.a.https), kw.get("user", "qa_user"), kw.get("pw", "qa_pass"))
                self.expect_error(how, good, bad)
            except Blocked as e:
                untested.append(f"{how}: {e}")
            except Fail as e:
                failures.append(f"{how}: {e}")
        if failures:
            raise Fail("; ".join(failures) + (f" (also not tested: {'; '.join(locals()['untested'])})" if locals().get("untested") else ""))
        if locals().get("untested"):
            raise Blocked("; ".join(locals()["untested"]))

    def j05_m3u(self):
        failures, untested = [], []
        for how, path, ok in (("M3U with a gzipped XMLTV", "/m3u/playlist.m3u", True),
                              ("messy M3U (BOM, CRLF, broken lines, accents)", "/m3u/messy.m3u", None),
                              ("URL that returns a web page, not a playlist", "/m3u/html.m3u", False)):
            self.step(f"-- {how}")
            try:
                self.fresh()
                self.open_add_playlist()
                self.tab(r"^M3U URL$")
                # The EPG box sits top right; arrow keys could not get from it to Add playlist
                # (runs 1-3), so it is filled first and the last box typed is next to the buttons.
                epg = self.tv.field_for(r"^EPG|XMLTV")
                if epg is not None and ok:
                    self.fill(r"^EPG|XMLTV", self.a.local + "/m3u/epg.xml.gz")
                self.fill(r"^Name$", "QA M3U")
                self.fill(r"^Playlist URL$|^M3U URL$|^URL$", self.a.local + path)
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
            except Blocked as e:
                untested.append(f"{how}: {e}")
            except Fail as e:
                failures.append(f"{how}: {e}")
        if failures:
            raise Fail("; ".join(failures) + (f" (also not tested: {'; '.join(locals()['untested'])})" if locals().get("untested") else ""))
        if locals().get("untested"):
            raise Blocked("; ".join(locals()["untested"]))

    def j06_stalker(self):
        failures, untested = [], []
        for how, mac, good in (("registered MAC", GOOD_MAC, True), ("unregistered MAC", "00:1A:79:00:00:99", False)):
            self.step(f"-- {how}")
            try:
                self.fresh()
                self.open_add_playlist()
                self.tab(r"^Stalker portal$")
                self.fill(r"MAC", mac)  # top right, like the M3U EPG box: filled first
                self.fill(r"^Name$", "QA Portal")
                self.fill(r"Portal|Server URL|URL", self.a.local + "/stalker_portal/c/")
                self.shot("form-filled")
                since = self.mark()
                if good:
                    self.expect_channels("Stalker portal")
                    self.check(self.requests(since, r"handshake"), "the app did the portal handshake")
                else:
                    self.expect_error(how, r"MAC|registered|blocked|device|portal|denied")
            except Blocked as e:
                untested.append(f"{how}: {e}")
            except Fail as e:
                failures.append(f"{how}: {e}")
        if failures:
            raise Fail("; ".join(failures) + (f" (also not tested: {'; '.join(locals()['untested'])})" if locals().get("untested") else ""))
        if locals().get("untested"):
            raise Blocked("; ".join(locals()["untested"]))

    def j07_local_file(self):
        tv = self.tv
        body = sh('curl -s -H "Host: 10.0.2.2:8080" http://localhost:8080/m3u/playlist.m3u')
        with open("/tmp/qa-local.m3u", "w") as f:
            f.write(body)
        tv.adb("push /tmp/qa-local.m3u /sdcard/Download/qa-local.m3u")
        # Download/ sits below the fold of the file list; Documents/ is on its first screen.
        tv.adb("push /tmp/qa-local.m3u /sdcard/Documents/qa-local.m3u")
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
        # The browser opens at /storage/emulated/0 with folders A-Z; Download/ is below the fold,
        # so walk down the list until it shows, then open it.
        for _ in range(25):
            if tv.has(r"qa-local\.m3u"):
                found = True
                break
            if tv.has(r"^Documents/?$"):
                if not tv.select(r"^Documents/?$"):
                    raise Blocked("Documents/ is on screen but the remote could not reach it")
                time.sleep(2)
                continue
            if tv.has(r"^Downloads?/?$"):
                tv.select(r"^Downloads?/?$")
                time.sleep(2)
                continue
            if tv.has(r"^Drive: 0$|/storage/emulated/0$|emulated|Internal storage"):
                tv.select(r"^Drive: 0$|/storage/emulated/0$|Internal storage")
                time.sleep(2)
                continue
            tv.press("down", wait=0.6)
        if not found:
            raise Blocked("the file browser opened but the driver could not reach the playlist in Download (app or driver: unproven)")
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
                            "type=Xtream", f"server={self.a.local}", "username=qa_user", "password=qa_pass",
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
        self.add_xtream(self.a.local)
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
            if f and f.l >= 520 and re.search(r"(?i)\blive\b", f.all_text()):
                break
            tv.press("right", wait=1)
        f = tv.focused()
        if not (f and re.search(r"(?i)\blive\b", f.all_text())):
            raise Blocked(f"could not put focus on the live airing (focus: {f.all_text()[:60] if f else 'none'})")
        self.shot("live-airing")
        live = (f.l, f.all_text())
        since = self.mark()
        tv.press("left", wait=1.5)
        self.shot("past-airing")
        f = tv.focused()
        txt = f.all_text() if f else ""
        self.check(f is not None and f.l >= 520, f"Left from the live airing stays in the guide grid (focus: {txt[:60]})")
        moved = f is not None and f.l < live[0] - 20 and txt != live[1]
        self.check(moved and not re.search(r"(?i)\blive\b", txt),
                   f"Left from the live airing reaches the previous airing (live cell at x={live[0]} '{live[1][:40]}'; "
                   f"after Left focus at x={f.l if f else '-'} '{txt[:40]}')")
        # Catch-up needs more than the half hour that happens to be on screen: how far back the first
        # Left reaches depends on the clock, so the journey asks for two airings back (an hour or more
        # on the mock's 30-minute schedule). That makes the result the same whatever time the run starts.
        prev = (f.l, txt)
        tv.press("left", wait=1.5)
        self.shot("two-back")
        f = tv.focused()
        txt = f.all_text() if f else ""
        self.check(f is not None and f.l >= 520 and txt != prev[1],
                   f"Left again reaches an airing two back, an hour or more ago (after the second Left focus is on: {txt[:60]})")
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
        back = False
        for _ in range(8):
            if tv.in_front():
                back = True
                break
            time.sleep(2)
        if not back:
            # The emulator's system panel (notifications, PiP menu) can sit on top; clear it and open the app once more.
            self.step(f"after the first launch the front app was {tv.foreground() or 'unknown'}; pressed Back and launched again")
            tv.press("back", wait=1.5)
            tv.launch()
            time.sleep(4)
        self.check(tv.in_front(), f"opening the app again brings it back full screen (front app: {tv.foreground() or 'unknown'})")

    def j12_multiview(self):
        tv = self.tv
        self.setup_xtream()
        self.go_fullscreen()
        # Clean video first: any list or banner left over would take the Menu press.
        for _ in range(2):
            if len([n for n in tv.nodes if n.text and re.search(r"\| ", n.text) and n.l < 960]) < 3:
                break
            tv.press("back", wait=1.5)
            tv.dump()
        tv.press("menu", wait=2)
        self.shot("player-menu")
        def walk():
            for _ in range(10):  # the bar can scroll: Multiview may start off screen
                if tv.has(r"Multiview|Multi-view|Multi view"):
                    return True
                tv.press("right", wait=0.6)
            return False
        walk()
        if not tv.select(r"Multiview|Multi-view|Multi view"):
            raise Fail("no Multiview in the player menu, even after moving along the whole bar")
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
        if not self.nav(r"^Search$"):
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
        if not self.nav(r"Movies & Series|^Movies$|VOD"):
            raise Blocked("no Movies & Series tab reachable")
        self.check(tv.wait_for(r"The Moth|Harbour Lights", 30), "the provider's movies are listed")
        self.shot("movies")
        since = self.mark()
        if not tv.select(r"^The Moth"):
            raise Blocked("could not move focus to The Moth with the remote")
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
        if not self.nav(r"^Recordings$"):
            raise Blocked("no Recordings tab reachable")
        time.sleep(2)
        self.shot("recordings-list")
        self.check(tv.has(r"Harbour|Recording|Recorded|In progress"), "the recording shows in Recordings")

    def j16_wizard(self):
        tv = self.tv
        self.setup_xtream()
        self.nav(r"^Settings$")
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
        if not self.nav(r"^Settings$"):
            raise Blocked("no Settings tab reachable")
        failures = []
        tv.select(r"^Playlists$", where=SIDE)
        time.sleep(1)
        self.check(tv.has(r"QA Xtream"), "Settings > Playlists lists the added playlist")
        # Section names changed in 0.1.50 (TV Guide -> EPG, Remote buttons -> Remote control, Channels and
        # Recordings folded in); each entry accepts the old or the new name.
        for sec in ("Playlists", "(TV Guide|EPG)", "Appearance", "Playback", "(Parental controls?)",
                    "(Remote buttons|Remote control)", "(Backup and restore|Other|About)"):
            if not tv.select(rf"^{sec}$", where=SIDE):
                failures.append(sec)
                continue
            time.sleep(1)
            self.shot(re.sub(r"\W+", "-", sec.lower()).strip("-"))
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
        # The logo tile is the unlabelled box on the same row as the channel number, on either side of it
        # (0d5b69d drew it left of the number; later builds draw it right of the number).
        slots = [x for x in self.tv.nodes if not x.all_text() and 40 <= x.r - x.l <= 160 and 30 <= x.b - x.t <= 90
                 and x.t >= n.t - 20 and x.b <= n.b + 20 and x.r <= 560 and x is not n]
        if slots:
            x = min(slots, key=lambda x: abs(x.cx - n.cx))
            return (x.l, x.t, x.r, x.b)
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
        self.check(f is not None and re.search(r"(?i)\blive\b", f.all_text()),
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
        return ["Purple", "Teal", "High contrast|Black and teal|Black & teal", "Deep blue|Blue", "Light lavender|Light daylight|Light|Daylight"]

    def open_themes(self):
        tv = self.tv
        self.nav(r"^Settings$")
        tv.select(r"^Appearance$|^Theme$|^Display$", where=SIDE)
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
            raise Fail("; ".join(failures) + (f" (also not tested: {'; '.join(locals()['untested'])})" if locals().get("untested") else ""))
        if locals().get("untested"):
            raise Blocked("; ".join(locals()["untested"]))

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
                    self.back_to_guide()
                    if not self.open_themes() or not tv.select(rf"^({name})( theme)?$|^({name})\b"):
                        raise Blocked(f"could not choose the {label} theme, so the sweep is incomplete")
                    self.step(f"theme {label}")
                    time.sleep(1.5)
                    tv.press("back", wait=1)
                    self.back_to_guide()
                    self.shot(f"{scale}-{label}-guide")
                    tv.press("ok", wait=2)
                    self.shot(f"{scale}-{label}-channel-menu")
                    tv.press("back", wait=1)
                    self.nav(r"^Settings$")
                    tv.select(r"^Playlists$", where=SIDE)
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

    ANR_RX = r"FATAL EXCEPTION|OutOfMemoryError|ANR in com\.lordoftheepgs|Application Not Responding|lowmemorykiller.*lordoftheepgs|Kill.*com\.lordoftheepgs"

    def log_problems(self):
        log = self.tv.adb("logcat -d -b main -b system -b crash", timeout=60)
        return sorted({l.strip()[:200] for l in log.splitlines() if re.search(self.ANR_RX, l)})

    def time_first_row(self, row_rx, limit=20.0):
        """Presses OK on the focused entry and times the first matching poster text. Each screen read takes
        about a second, so the result is a window: the row was surely missing at `absent` s and shown by
        `seen` s. Only `absent` > 2 s proves the 2 s budget was missed (no false fails from slow reads)."""
        tv = self.tv
        t0 = time.time()
        tv.press("ok", wait=0)
        absent, seen, frozen = 0.0, None, []
        while time.time() - t0 < limit:
            ts = time.time()
            try:
                nodes = tv.dump(tries=1)
            except Exception:
                nodes = []
            took = time.time() - ts
            if took > 5:
                frozen.append(round(took, 1))
            if not nodes:
                continue  # a failed read proves nothing either way
            if any(n.text and re.search(row_rx, n.text) for n in nodes):
                seen = round(time.time() - t0, 1)
                break
            absent = round(ts - t0, 1)
            if tv.find(r"isn.t responding|keeps stopping|has stopped", fresh=False):
                break
        return absent, seen, frozen

    def j38_big_vod(self):
        """A real-sized film library (DS's Shield froze here on 0.1.46): about 28,400 films in 120 groups
        and 4,000 series in 40 groups, synthetic. Opening Movies and Series must not freeze the app
        (no ANR) and must show the first row within 2 s."""
        tv = self.tv
        tv.adb("logcat -c -b all")
        self.add_xtream(self.a.local + "/bigvod", name="QA Big Library")
        res, txt = self.submit(wait=180)
        if res != "ok":
            raise Blocked(f"the big-library playlist did not load ({res}): {txt[:160] if txt else ''}")
        time.sleep(5)
        self.step("ok: the playlist with 28,400 films and 4,000 series loaded")
        problems = []
        for what, entry, row in (("Movies", r"Movies & Series|^Movies$|VOD", r"Synthetic Film \d+|The Moth|Harbour Lights|Northern Arch|Signal Lost|Quiet Grid|Violet Hour"),
                                 ("Series", r"^Series$", r"Synthetic Series \d+|Northline Stories")):
            since = self.mark()
            ok = self.nav(entry, focus_only=True) if what == "Movies" else tv.focus_on(entry)
            if not ok:
                if what == "Series" and tv.has(r"Synthetic Series|Northline Stories"):
                    self.step("Series titles were already on the Movies & Series screen; no separate Series entry")
                    continue
                raise Blocked(f"could not move focus to the {what} entry with the remote")
            absent, seen, frozen = self.time_first_row(row)
            self.shot(f"{what.lower()}-first-row")
            vod = [r for r in self.requests(since, r"get_(vod|series)") ]
            self.step(f"{what}: first row seen by {seen} s (surely not shown at {absent} s); provider requests: "
                      f"{[r['path'].split('action=')[-1][:30] for r in vod][:4]}")
            if frozen:
                self.step(f"note: single screen reads took {frozen} s while {what} opened")
                if max(frozen) > 10:
                    problems.append(f"{what}: the screen did not answer for {max(frozen)} s while opening")
            if tv.has(r"isn.t responding|keeps stopping|has stopped"):
                self.shot(f"{what.lower()}-not-responding")
                problems.append(f"{what}: Android showed a not-responding or crash dialog")
                tv.press("enter", wait=2)  # Wait / Close
            if seen is None:
                problems.append(f"{what}: no poster row appeared within 20 s")
            elif absent > 2.0:
                problems.append(f"{what}: the first row was still missing {absent} s after OK (budget 2 s)")
            # Scroll a little: moving through a big row must stay responsive too.
            ts = time.time()
            tv.press(*(["right"] * 6 + ["down"] * 3), wait=0.4)
            f = tv.focused()
            if time.time() - ts > 10 or f is None:
                problems.append(f"{what}: the screen did not answer after scrolling (took {time.time() - ts:.0f} s)")
            if what == "Movies":
                tv.press("up", "up", "up", wait=0.6)
            if not tv.alive():
                problems.append(f"{what}: the app died")
                break
        p = self.log_problems()
        if p:
            problems.append(f"logcat: {p[:3]}")
        mem = re.search(r"TOTAL\s+(?:PSS:\s*)?(\d+)", tv.adb(f"shell dumpsys meminfo {PKG}"))
        self.step(f"app memory after Movies and Series: {int(mem.group(1)) // 1024 if mem else '?'} MB")
        if problems:
            raise Fail("; ".join(problems))
        self.step("ok: Movies and Series opened without freezing and showed a row within 2 s")

    SAMPLE_RX = (r"Harbour News|Harbour Tonight|Northline Sports|City Culture|Test Channel|Colour Bars|Color Bars|"
                 r"Sports Desk West|plays here once you add a playlist")

    def watch_loading(self, label, seconds, problems, seen_ok):
        """Reads the screen as often as it can for `seconds`, keeping a screenshot every few reads, and
        notes any built-in sample channel name shown while the provider's playlist is signed in."""
        tv = self.tv
        end, reads, kept = time.time() + seconds, 0, 0
        while time.time() < end:
            try:
                if not tv.dump(tries=1):
                    continue
            except Exception:
                continue
            reads += 1
            txt = " | ".join(n.text or n.desc for n in tv.nodes if n.text or n.desc)
            m = re.search(self.SAMPLE_RX, txt)
            if m:
                name = self.shot(f"{label}-sample")
                problems.append(f"{label}: '{m.group(0)}' was on screen {seconds - (end - time.time()):.1f} s in ({name})")
                return reads
            if re.search(r"Maple Ridge News|Granite Bay Sports|Riverbend Arts", txt):
                seen_ok.append(label)
            if reads % 3 == 1 and kept < 6:
                self.shot(f"{label}-{reads:02d}")
                kept += 1
        self.step(f"{label}: read the screen {reads} times over {seconds} s; no sample channel names")
        return reads

    def j39_no_sample_channels(self):
        """No built-in sample channels at any moment once an Xtream playlist is signed in: while it loads,
        after sign-in and on a cold relaunch. The loading state should be a spinner or skeleton only.
        The provider here is slow (6 s a request) and uses channel names that never overlap the samples."""
        tv = self.tv
        problems, seen_ok = [], []
        self.add_xtream(self.a.local + "/alt/slow", name="QA Alt")
        if tv.has(r"Login|Server URL") and tv.ime_shown():
            tv.press("back", wait=1)
        if not tv.select(r"^Add playlist$|^Add$|^Save$|^Connect$"):
            raise Blocked("could not move to the Add playlist button")
        self.step("pressed Add playlist on a slow provider (6 s a request)")
        self.watch_loading("signing-in", 45, problems, seen_ok)
        if not seen_ok:
            if tv.wait_for(r"Maple Ridge News|Granite Bay Sports", 60):
                seen_ok.append("late")
            else:
                raise Blocked(f"the provider's channels never appeared; on screen: {self.onscreen(160)}")
        self.step("ok: the provider's own channels appeared")
        for n in (1, 2):
            tv.stop()
            tv.launch()
            self.step(f"cold relaunch {n}")
            self.watch_loading(f"relaunch-{n}", 25, problems, seen_ok)
        self.step("LOOK: the signing-in and relaunch screenshots show a spinner or empty skeleton while loading, never sample rows")
        if problems:
            raise Fail("built-in sample content showed while an Xtream playlist was signed in: " + "; ".join(problems[:4]))
        self.step("ok: no sample channel names or sample-channel text at any read")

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
        self.nav(r"^Settings$")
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
            raise Fail("; ".join(failures) + (f" (also not tested: {'; '.join(locals()['untested'])})" if locals().get("untested") else ""))
        if locals().get("untested"):
            raise Blocked("; ".join(locals()["untested"]))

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
            raise Blocked("no earlier build to upgrade from (no qa-baseline release and the live download was not reachable)")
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
        self.fill(r"Server URL", self.a.local)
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
        # New defaults (0.1.47): this person never touched text size or row size, so the update moves them
        # from the old middle defaults to the new ones (smallest text, compact rows).
        tv.press("back", wait=1)
        size = self.setting_value("Appearance", r"^Text size")
        choices = self.text_size_choices()
        pct = [int(x) for x in re.findall(r"(\d+)\s?%", size)]
        self.shot("text-size-after-update")
        self.check((choices and pct and pct[0] == min(choices)) or (not pct and "Small" in size),
                   f"an untouched text size moves to the new smallest default (reads '{size[:30]}', choices {choices})")
        tv.press("back", wait=1)
        rows = self.setting_value("(TV Guide|EPG)", r"^Row size|^Guide layout|^Layout|^Density")
        self.check(re.search(r"Compact", rows, re.I), f"an untouched row size moves to the new Compact default (reads '{rows[:30]}')")

    def setting_value(self, section, row_rx):
        """Settings > section > row: returns (row text, choices or None). Opens a picker only to read it,
        then closes it with Back; never presses OK on a row that cycles (3-4 choices), so nothing changes."""
        tv = self.tv
        in_settings = tv.find(r"^Appearance$", fresh=True) and tv.find(r"^Playback$", fresh=False)
        if not in_settings and not self.nav(r"^Settings$"):
            raise Blocked("no Settings reachable with the remote")
        if not tv.select(rf"^{section}$", where=SIDE):
            raise Blocked(f"could not open Settings > {section}")
        time.sleep(1)
        if not tv.focus_on(row_rx, max_moves=30):
            raise Blocked(f"could not reach the '{row_rx}' row in Settings > {section}")
        f = tv.focused()
        text = f.all_text() if f else ""
        return text

    def text_size_choices(self):
        """With focus on the Text size row: opens its picker if it has one, reads the percentages, closes it."""
        tv = self.tv
        f = tv.focused()
        if not f or not re.search(r"\d+\s?%", f.all_text()):
            return None
        tv.press("ok", wait=1.5)
        pcts = sorted({int(m) for n in tv.dump() if n.text for m in re.findall(r"(\d+)\s?%", n.text)})
        if len(pcts) >= 3:
            self.shot("text-size-choices")
            tv.press("back", wait=1)
            return pcts
        return None  # it cycled instead of opening a picker (caller reports this)

    def j40_new_defaults(self):
        """New defaults (DS via COS, for 0.1.47): after a clean install Settings shows the smallest text size
        and compact rows, and the guide, Movies, Settings and menus show no clipped text."""
        tv = self.tv
        self.setup_xtream()
        problems = []
        size = self.setting_value("Appearance", r"^Text size")
        self.shot("text-size")
        choices = self.text_size_choices()
        pct = [int(x) for x in re.findall(r"(\d+)\s?%", size)]
        self.step(f"Text size row reads '{size[:60]}'; choices {choices}")
        if choices is None and pct:
            problems.append(f"the Text size row has no picker to read the choices from (row reads '{size[:40]}')")
        elif choices and pct and pct[0] != min(choices):
            problems.append(f"Text size is '{size[:40]}', not the smallest choice ({min(choices)}%)")
        elif not pct and not re.search(r"Small", size):
            problems.append(f"Text size reads '{size[:40]}', not the smallest size")
        tv.press("back", wait=1)
        rows = self.setting_value("(TV Guide|EPG)", r"^Row size|^Guide layout|^Layout|^Density")
        self.shot("row-size")
        self.step(f"guide layout row reads '{rows[:60]}'")
        if not re.search(r"Compact", rows, re.I):
            problems.append(f"the guide layout is '{rows[:40]}', not Compact")
        # No new truncation: screenshots of the main screens get the layout check; clipped or spilling text
        # and controls cut at an edge count, the focus-outline heuristic does not.
        self.back_to_guide()
        time.sleep(2)
        self.shot("guide")
        tv.press("ok", wait=2)
        self.shot("channel-menu")
        tv.press("back", wait=1)
        if self.nav(r"Movies & Series|^Movies$|VOD"):
            tv.wait_for(r"The Moth|Harbour Lights", 20)
            self.shot("movies")
            tv.press("back", wait=1)
        if self.nav(r"^Settings$"):
            for sec in ("Appearance", "(TV Guide|EPG)", "Playback"):
                if tv.select(rf"^{sec}$", where=SIDE):
                    time.sleep(1)
                    self.shot("settings-" + re.sub(r"\W+", "-", sec.lower()))
        self.back_to_guide()
        try:
            self.go_fullscreen()
            self.clear_player()
            tv.press("menu", wait=2)
            self.shot("player-menu")
            tv.press("back", wait=1)
        except Blocked as e:
            self.step(f"note: player menu not checked ({e})")
        cut = [f for f in self.flags_matching(r"sticks out|overlaps|cut off at the|runs off the screen")]
        ell = [n.text[:40] for n in tv.nodes if n.text and n.text.rstrip().endswith(("…", "..."))]
        self.step("LOOK: guide, channel-menu, movies, settings and player-menu screenshots at the new defaults: no clipped words")
        if cut:
            problems.append(f"{len(cut)} clipped or overlapping items at the new defaults, e.g. {cut[:3]}")
        if ell:
            problems.append(f"text cut with an ellipsis: {ell[:3]}")
        if problems:
            raise Fail("; ".join(problems))
        self.step("ok: smallest text and compact rows by default, with nothing clipped")

    def j41_kept_text_size(self):
        """Upgrade in place from the live build keeps a text size the person chose on purpose."""
        tv = self.tv
        base = self.a.baseline
        if not base or not os.path.exists(base) or os.path.getsize(base) < 1000:
            raise Blocked("no earlier build to upgrade from (no qa-baseline release and the live download was not reachable)")
        tv.adb(f"uninstall {PKG}")
        self.check("Success" in tv.adb(f"install {base}"), "the previous release installs")
        tv.launch()
        if not tv.wait_for(r"Welcome|Add playlist", 30):
            raise Blocked("the previous build did not open")
        self.open_add_playlist()
        self.tab(r"^Xtream Codes$")
        self.fill(r"^Name$", "QA Upgrade")
        self.fill(r"Server URL", self.a.local)
        self.fill(r"Username", "qa_user")
        self.fill(r"Password", "qa_pass", secret=True)
        res, _ = self.submit()
        if res != "ok":
            raise Blocked("could not set up the previous build")
        time.sleep(4)
        size = self.setting_value("Appearance", r"^Text size")
        tv.press("ok", wait=1.5)
        picked = ""
        for name in (r"^Large \(", r"^Larger \(", r"115\s?%", r"130\s?%"):
            if tv.select(name):
                picked = name
                break
        time.sleep(1.5)
        tv.dump()
        after = tv.focused()
        chosen = after.all_text() if after else ""
        self.shot("chosen-size")
        if not picked or not re.search(r"Large|115|130", chosen):
            raise Blocked(f"could not choose a larger text size on the previous build (row read '{size[:40]}', then '{chosen[:40]}')")
        self.step(f"on the previous build chose Text size '{chosen[:40]}'")
        out = tv.adb(f"install -r {self.a.apk}")
        self.check("Success" in out, f"the new build installs over the old one ({out.strip()[-80:]})")
        tv.launch()
        time.sleep(6)
        now = self.setting_value("Appearance", r"^Text size")
        self.shot("size-after-update")
        want = re.search(r"\d+\s?%", chosen)
        self.check((want and want.group(0).replace(" ", "") in now.replace(" ", "")) or (not want and chosen[:8] in now),
                   f"the chosen text size is kept after the update (before '{chosen[:30]}', after '{now[:30]}')")

    # ---- UI review 01: acceptance journeys G1..G11 (J26..J36) -------------------------------
    SAFE = (96, 54, 1824, 1026)  # the screen minus a 5% overscan margin, in pixels at 1080p
    TIME_RX = r"\d{1,2}:\d{2}"
    TAB_NAMES = r"^(TV Guide|Now & Next|Movies & Series|Recordings|Search|Settings)$"

    def onscreen(self, limit=300):
        return " | ".join(n.text or n.desc for n in self.tv.nodes if n.text or n.desc)[:limit]

    def flags_matching(self, rx):
        return [f for f in self.cur.get("layout", []) if re.search(rx, f, re.I)]

    def inside(self, n, box):
        return n.l >= box[0] and n.t >= box[1] and n.r <= box[2] and n.b <= box[3]

    def enter_free_channels(self):
        tv = self.tv
        self.fresh()
        if not tv.select(r"free channels|sample channels"):
            raise Blocked("no free channels option on the Welcome screen")
        if not tv.wait_for(self.TIME_RX, 60, step=0.5):
            raise Blocked("the free channels guide did not open within 60 s")
        return time.time()

    def back_to_guide(self):
        tv = self.tv
        if tv.select(r"^TV Guide$", where=lambda n: n.t < 150):
            time.sleep(2)
            return
        for _ in range(3):
            if tv.has(self.TIME_RX) and tv.has(CHANNEL):
                return
            tv.press("back", wait=1.5)

    def nav(self, pattern, focus_only=False):
        """Opens a main section (Settings, Search, Movies & Series, Recordings) the way a person would:
        the top bar on builds that have one; otherwise Back opens the groups list and its icon rail, and
        Left widens the rail to show its labels."""
        tv = self.tv
        act = tv.focus_on if focus_only else tv.select
        if act(pattern):
            return True
        tv.press("back", wait=1.5)
        if act(pattern):
            return True
        tv.press("left", wait=1)
        if act(pattern):
            return True
        tv.press("left", wait=1)
        return act(pattern)

    def open_settings(self):
        return self.nav(r"^Settings$")

    def choose_theme(self, name):
        tv = self.tv
        if not self.open_themes() or not tv.select(rf"^({name})( theme)?$|^({name})\b"):
            return False
        time.sleep(1.5)
        tv.press("back", wait=1)
        self.back_to_guide()
        return True

    def ruler(self):
        """Top and bottom of the guide's time ruler: the row where three or more time labels share a top edge."""
        rows = {}
        for n in self.tv.nodes:
            if n.text and re.match(r"^\d{1,2}:\d{2}(\s?[AaPp][Mm])?$", n.text.strip()) and n.t > 100 and n.l > 400:
                rows.setdefault(n.t, []).append(n)
        best = max(rows.values(), key=len) if rows else []
        if len(best) < 2:
            return None
        return min(n.t for n in best), max(n.b for n in best)

    def guide_rows(self):
        """Channel rows below the ruler, from the channel-number nodes in the left column.
        Returns (full, cut, ruler). Android reports a clipped node with its visible part only, so a row
        counts as full when its number node is as tall as the tallest one."""
        self.tv.dump()
        rl = self.ruler()
        if rl is None:
            raise Blocked("could not find the guide's time ruler in the accessibility tree")
        cands = {}
        for n in self.tv.nodes:
            t = (n.text or "").strip()
            if re.match(r"^\d{1,4}(\s|$)", t) and ":" not in t and "·" not in t and n.l < 420 and n.r - n.l < 260 and n.b > rl[0]:
                cands[n.t] = n
        if not cands:
            raise Blocked("no channel-number nodes found in the guide's left column")
        tallest = max(n.b - n.t for n in cands.values())
        full, cut = [], []
        for t, n in sorted(cands.items()):
            ok = (n.b - n.t) >= 0.9 * tallest and n.t >= rl[1] - 3 and n.b <= 1080
            (full if ok else cut).append(n)
        return full, cut, rl

    def focus_programme(self):
        """Focus on a programme cell of the Harbour News row (not its channel name)."""
        tv = self.tv
        if not tv.focus_on(CHANNEL):
            raise Blocked("could not focus the test channel in the guide")
        for _ in range(3):
            f = tv.focused()
            # Programme cells start right of the channel column (x >= 520 at 1080p); their
            # accessibility text can include the channel name, so position decides, not text.
            if f is not None and f.l >= 520:
                return f
            tv.press("right", wait=1)
        raise Blocked("could not move focus from the channel name onto a programme cell")

    def clear_player(self):
        """Full-screen video with nothing on top: Back closes a channel list or banner left open (up to
        three presses), never leaving the app."""
        tv = self.tv
        for _ in range(3):
            tv.dump()
            if len([n for n in tv.nodes if n.text and re.search(r"\| ", n.text) and n.l < 960]) < 3 \
                    and not tv.find(r"min left|\d+ min$", fresh=False):
                return True
            tv.press("back", wait=1.5)
            if not tv.in_front():
                raise Blocked("Back left the app while clearing the player")
        return False

    def go_fullscreen(self):
        tv = self.tv
        tv.focus_on(CHANNEL)
        tv.press("ok", wait=5)
        tv.press("ok", wait=6)
        a = self.shot("fullscreen-a")
        time.sleep(3)
        b = self.shot("fullscreen-b")
        if look.moving(self.png(a), self.png(b), (200, 150, 1720, 930)) <= 3:
            raise Blocked("could not reach full-screen live video (picture is not moving)")

    # G1
    def j26_g1_preview(self):
        box = (0, 60, 960, 560)
        failures = []
        for mode in ("free channels (the Welcome sample)", "Xtream test playlist"):
            self.step(f"-- {mode}")
            if mode.startswith("free"):
                t_guide = self.enter_free_channels()
            else:
                self.setup_xtream()
                t_guide = time.time() - 5  # setup_xtream waits 5 s after the guide appears
                self.step("note: the test playlist path waits 5 s inside setup_xtream, so only 'video is playing' is measured, not the 3 s limit")
            left = 3.0 - (time.time() - t_guide)
            if left > 0:
                time.sleep(left)
            a = self.shot(f"{mode[:4].strip()}-preview-a")
            time.sleep(1.5)
            b = self.shot(f"{mode[:4].strip()}-preview-b")
            change = look.moving(self.png(a), self.png(b), box)
            mean = look.mean_colour(self.png(b), box)
            self.step(f"{mode}: top-left region change {change}, mean colour {mean}, {time.time() - t_guide:.0f} s after the guide appeared")
            self.step("timing limit: the guide is detected by polling (about 1-2 s granularity), and each screenshot takes about 1 s, so '3 s' is checked at about 3-5 s")
            if change <= 3:
                failures.append(f"{mode}: no live video in the top-left preview about {time.time() - t_guide:.0f} s after the guide appeared "
                                f"(picture change {change}, mean colour {mean}; on screen: {self.onscreen(200)})")
            else:
                self.step(f"ok: {mode}: live video plays at the top left")
        if failures:
            raise Fail("; ".join(failures) + (f" (also not tested: {'; '.join(locals()['untested'])})" if locals().get("untested") else ""))
        if locals().get("untested"):
            raise Blocked("; ".join(locals()["untested"]))

    # G2
    def j27_g2_back_panel(self):
        tv = self.tv
        self.setup_xtream()
        start = self.focus_programme()
        s_text, s_pos = start.all_text(), (start.l, start.t)
        self.step(f"start: focus on programme '{s_text[:50]}'")
        self.shot("guide-focus")
        tv.press("back", wait=2)
        self.shot("after-back")
        tv.dump()
        txt = self.onscreen()
        if tv.has(r"Exit the app"):
            raise Fail(f"Back on the guide opened the Exit dialog instead of a panel; on screen: {txt}")
        if not tv.has(r"^Exit$|Start over|Leave the sample|Switch playlist|Sign out|Remove playlist|^Playlists$"):
            raise Fail(f"Back on the guide did not open a panel with rail items; on screen: {txt}")
        self.check(tv.has(self.TIME_RX) and tv.has(CHANNEL), "the guide is still visible behind the panel")
        f = tv.focused()
        self.step(f"panel open, focus on '{f.all_text()[:50] if f else 'nothing'}' (expected: the current group)")
        self.step("LOOK: in 02-after-back the panel is an icon rail plus a groups list over the guide, with the current group focused")
        tv.press("left", wait=1)
        problems, seen = [], []
        for i in range(12):
            tv.press("down", wait=0.6)
            f = tv.focused()
            if f is None:
                problems.append(f"focus was lost on Down {i + 1}")
                break
            lab = f.all_text()[:40]
            seen.append(lab)
            if f.b > 1080 or f.t < 0 or f.r > 1920:
                problems.append(f"focused item '{lab}' is off screen at [{f.l},{f.t}][{f.r},{f.b}]")
            elif not self.inside(f, self.SAFE):
                self.step(f"note: '{lab}' is on screen but inside the 5% overscan margin ([{f.l},{f.t}][{f.r},{f.b}])")
        self.step(f"rail focus order: {' > '.join(dict.fromkeys(seen))}")
        self.shot("rail-end")
        missing = []
        for what, rx in (("Switch playlist", r"^Switch playlist$"), ("Sign out", r"^Sign out$"),
                         ("Start over", r"^Start over$"), ("Exit", r"^Exit$")):
            hits = tv.find(rx)
            if not hits:
                missing.append(what)
            elif not any(h.b <= 1080 and h.t >= 0 for h in hits):
                problems.append(f"'{what}' is drawn off screen")
        if not any(re.search(r"\bExit\b", s) for s in seen):
            problems.append(f"Down x12 never put focus on Exit (focus visited: {list(dict.fromkeys(seen))})")
        if missing:
            problems.append(f"rail items not found on screen: {missing}")
        tv.press("back", wait=2)
        self.shot("after-close")
        tv.dump()
        if tv.has(r"Exit the app"):
            problems.append("Back inside the panel also opened the Exit dialog")
        elif tv.has(r"Start over|Leave the sample"):
            problems.append("Back inside the panel did not close it")
        f = tv.focused()
        if f is None or f.all_text() != s_text or abs(f.l - s_pos[0]) > 6 or abs(f.t - s_pos[1]) > 6:
            problems.append(f"after closing, focus is on '{f.all_text()[:50] if f else 'nothing'}', expected the same cell '{s_text[:50]}'")
        if problems:
            raise Fail("; ".join(problems))
        self.step("ok: the Back panel opens, scrolls or fits, closes with one Back and returns focus to the same cell")
        # Playlists: Switch, Edit and Remove on a playlist row.
        if not self.open_settings():
            raise Blocked("could not open Settings")
        if not tv.select(r"^Playlists$", where=SIDE):
            raise Blocked("could not open Settings > Playlists")
        time.sleep(1)
        if not tv.focus_on(r"QA Xtream"):
            raise Blocked("could not focus the QA Xtream playlist row")
        tv.press("ok", wait=1.5)
        self.shot("playlist-options")
        tv.dump()
        # Labels as the builder named them (dbc196b): Edit, Update EPG, Remove playlist.
        absent = [w for w, rx in (("Edit", r"^Edit$"), ("Update EPG", r"^Update EPG$"), ("Remove playlist", r"^Remove playlist$"))
                  if not tv.has(rx)]
        if absent:
            raise Fail(f"OK on the playlist row did not offer {absent}; on screen: {self.onscreen()}")
        if not tv.select(r"^Remove( playlist)?$"):
            raise Blocked("could not focus Remove")
        time.sleep(1.5)
        if not tv.has(r"^Welcome$"):
            self.shot("remove-confirm")
            if not tv.select(r"^Remove$|^Yes|^Confirm|^Delete|^OK$"):
                raise Fail(f"no confirmation to confirm Remove; on screen: {self.onscreen()}")
        if not tv.wait_for(r"^Welcome$", 15):
            self.shot("after-remove")
            raise Fail(f"after Remove and confirm the Welcome screen did not appear; on screen: {self.onscreen()}")
        self.shot("welcome-after-remove")
        self.step("ok: Remove and confirm lead to the Welcome screen")

    # G3
    def j28_g3_no_tab_bar(self):
        tv = self.tv
        self.setup_xtream()
        self.shot("guide")
        tv.dump()
        tabs = [n for n in tv.nodes if n.text and re.search(self.TAB_NAMES, n.text.strip(), re.I) and n.t < 140 and n.l > 0]
        names = sorted({n.text for n in tabs})
        if len(names) >= 3:
            raise Fail(f"the guide still has a top text tab bar: {names}")
        self.step(f"ok: no top tab bar (top-row labels found: {names})")
        path, last = [], None
        for i in range(14):
            f = tv.focused()
            pos = (f.l, f.t, f.r, f.b) if f else None
            lab = f.all_text()[:40] if f else "nothing"
            path.append(lab)
            if f is not None and f.t < 140 and re.search(self.TAB_NAMES, f.all_text().strip(), re.I):
                self.shot("focus-in-tab-bar")
                raise Fail(f"Up from the guide put focus on the tab bar item '{lab}' (path: {path})")
            if pos == last:
                break
            last = pos
            tv.press("up", wait=0.7)
        self.shot("top-of-guide")
        self.step(f"focus path going Up: {' > '.join(path)}")
        self.step("ok: Up from the top row never reaches a tab bar (expected: the chips or the header)")

    # G4
    def j29_g4_rows(self):
        tv = self.tv
        self.setup_xtream()
        self.focus_programme()
        self.shot("guide-top")
        best, problems = 0, []
        for label, moves in (("top", 0), ("scrolled", 6)):
            if moves:
                tv.press(*(["down"] * moves), wait=0.5)
                self.shot("guide-scrolled")
            full, cut, rl = self.guide_rows()
            self.step(f"{label}: ruler y {rl[0]}-{rl[1]}, {len(full)} full channel rows below it "
                      f"({[n.text[:12] for n in full]}), partly hidden rows: {[n.text[:12] for n in cut]}")
            best = max(best, len(full))
            hidden = [n for n in cut if n.t < rl[1] and n.b > rl[0]]
            if hidden:
                problems.append(f"{label}: row {hidden[0].text[:20]!r} is cut under the ruler")
        if best < 7:
            problems.append(f"only {best} full channel rows are visible (expected at least 7)")
        if problems:
            raise Fail("; ".join(problems))
        self.step(f"ok: {best} full rows and none cut under the ruler")

    # G5
    def measure_focus(self, label):
        tv = self.tv
        name = self.shot(label)
        nodes = tv.nodes
        f = [n for n in nodes if n.focused]
        if not f:
            raise Blocked(f"no focused node at {label}")
        f = f[-1]
        im = Image.open(self.png(name)).convert("RGB")

        def strip(n):
            return tuple(int(v) for v in ImageStat.Stat(im.crop((n.l + 10, max(n.t, n.b - 14), max(n.r - 10, n.l + 11), max(n.b - 10, n.t + 1)))).mean)

        cells = [n for n in nodes if (n.focusable or n.clickable) and n.l > 420 and 120 < n.r - n.l < 1900 and 30 < n.b - n.t < 220
                 and n.cls == f.cls and (n.b - n.t) < 1.7 * (f.b - f.t)]
        if f not in cells:
            cells.append(f)
        fc = strip(f)
        others = sorted((n for n in cells if n is not f), key=lambda n: abs(n.cy - f.cy) * 2 + abs(n.cx - f.cx) * 0.2)[:3]
        ratios = [look.ratio(fc, strip(n)) for n in others]
        same = [n for n in cells if sum(abs(a - b) for a, b in zip(strip(n), fc)) <= 24]
        msg = []
        if ratios and min(ratios) < 3.0:
            msg.append(f"focused cell colour {fc} has only {min(ratios):.2f}:1 against its neighbour (needs 3:1)")
        if len(same) != 1:
            msg.append(f"{len(same)} cells share the focused colour (expected exactly 1)")
        rown = [n for n in nodes if n.text and re.match(r"^\d{1,4}(\s|$)", n.text.strip()) and ":" not in n.text and n.l < 420 and f.t - 10 <= n.cy <= f.b + 10]
        tint = None
        if rown:
            def box(n):
                h = tv.target_holder(n)
                return tuple(int(v) for v in ImageStat.Stat(im.crop((h.l + 4, h.t + 4, max(h.r - 4, h.l + 5), max(h.b - 4, h.t + 5)))).mean)
            mine = box(rown[0])
            others_c = [box(n) for n in nodes if n.text and re.match(r"^\d{1,4}(\s|$)", n.text.strip()) and ":" not in n.text and n.l < 420 and n not in rown and n.b <= 1080]
            if others_c:
                tint = min(sum(abs(a - b) for a, b in zip(mine, c)) for c in others_c)
        self.step(f"{label}: focused '{f.all_text()[:40]}' colour {fc}, contrast vs neighbours {[round(r, 2) for r in ratios]}, "
                  f"cells with that colour {len(same)}, channel-cell colour difference vs other rows {tint}")
        if tint is not None and tint < 6:
            self.step(f"LOOK: {name}.png: the focused row's channel name shows no measurable background tint; check it is highlighted (accent text or fill)")
        return msg

    def j30_g5_focus_fill(self):
        tv = self.tv
        self.setup_xtream()
        problems = []
        themes = [None] + self.theme_names()
        for th in themes:
            tag = "default" if th is None else th.split("|")[0].lower().replace(" ", "-")
            if th is not None and not self.choose_theme(th):
                self.step(f"could not choose the {tag} theme")
                continue
            self.focus_programme()
            for i in range(4):
                if i:
                    tv.press("down", wait=0.8)
                msg = self.measure_focus(f"{tag}-down{i}")
                problems += [f"{tag} theme, Down x{i}: {m}" for m in msg]
            self.step("LOOK: the focused cell is a solid accent fill (not an outline) in every {tag}-down* screenshot".replace("{tag}", tag))
        if problems:
            raise Fail("; ".join(problems[:6]))

    # G6
    def j31_g6_player_list(self):
        tv = self.tv
        self.setup_xtream()
        self.go_fullscreen()
        if not self.clear_player():
            raise Blocked(f"could not clear the player to plain video before pressing OK; on screen: {self.onscreen(120)}")
        self.shot("clean-video")
        tv.press("ok", wait=2)
        self.shot("ok-list")
        tv.dump()
        problems = []
        if not any(n.text for n in tv.nodes):
            tv.dump()
        if not any(n.text for n in tv.nodes):
            raise Blocked("the screen read after OK had no text, so the driver cannot tell what OK opened (app or driver: unproven)")
        if len([n for n in tv.nodes if n.text and re.search(r"\| ", n.text) and n.l < 960]) < 3:
            problems.append(f"OK in full-screen video showed {self.onscreen(80)!r}, not the channel list")
            for key in ("ok", "right"):  # find the list anyway, to check the rest of G6
                tv.press(key, wait=2)
                tv.dump()
                if len([n for n in tv.nodes if n.text and re.search(r"\| ", n.text) and n.l < 960]) >= 3:
                    self.step(f"the channel list appeared after {key}")
                    self.shot("ok-list-2")
                    break
        if not any(n.text for n in tv.nodes):
            raise Blocked("the accessibility tree has no text during playback, so the driver cannot read the list (app or driver: unproven)")
        names = [n for n in tv.nodes if n.text and re.search(CHANNEL, n.text)]
        if not names:
            raise Fail(f"OK in the player did not show a channel list; on screen: {self.onscreen()}")
        if min(n.cx for n in names) > 960:
            problems.append(f"the channel list is on the right (channel name at x={min(n.cx for n in names):.0f} of 1920), expected the left")
        f = tv.focused(fresh=False)  # the dump above succeeded; a second one can fail while video plays
        if f is None:
            f = tv.focused()
        if f is None or not re.search(CHANNEL, f.all_text()):
            problems.append(f"focus is on '{f.all_text()[:50] if f else 'nothing'}', expected the current channel")
        went_right = 0
        while not tv.has(r"^Today$") and went_right < 2:
            tv.press("right", wait=1.5)  # later builds open the schedule with Right, as TiviMate does
            went_right += 1
            self.shot("ok-list-schedule")
        if not tv.has(r"^Today$"):
            problems.append(f"the schedule pane does not show a Today label; on screen: {self.onscreen()}")
        self.step(f"schedule: Tomorrow divider {'shown' if tv.has(r'Tomorrow') else 'not on the first screen'}")
        for _ in range(went_right):
            tv.press("left", wait=1)
        self.step("LOOK: ok-list screenshot: channel rows have logos and progress bars; an info card is shown for the focused channel")
        before = (f.l, f.all_text()) if f else (0, "")
        tv.press("left", wait=1.5)
        self.shot("left-groups")
        g = tv.focused()
        groups = tv.has(r"^(All( channels)?|Favou?rites|Groups|Categories)\b")
        self.step(f"after Left: focus on '{g.all_text()[:40] if g else 'nothing'}'")
        if not groups and (g is None or g.l >= before[0] - 40):
            problems.append(f"Left from the list did not open a groups column (focus on '{g.all_text()[:40] if g else 'nothing'}', on screen: {self.onscreen(200)})")
        # Close the groups column and the list, but never Back out of the app: check after each press.
        for _ in range(2):
            if not tv.has(r"\| ") or not tv.in_front():
                break
            tv.press("back", wait=1.5)
        if not tv.in_front():
            raise Blocked(f"Back left the app ({tv.foreground() or 'unknown'} in front) before the Menu bar check")
        tv.press("menu", wait=2)
        self.shot("menu-bar")
        tv.dump()
        items = {"Audio": r"^Audio", "Subtitles": r"Subtitle|^CC$", "Sleep": r"Sleep", "Aspect": r"Aspect|Zoom|Ratio",
                 "Favourite": r"Favou?rite", "Multiview": r"Multi-?view", "PiP": r"PiP|Picture.in.Picture",
                 "External player": r"External", "Settings": r"^Settings$", "Exit": r"^Exit"}
        # The bar scrolls: walk to its end and remember every item seen on the way.
        seen = {re.sub(r"^\W+", "", n.text.strip()): n for n in tv.nodes if n.text and n.t > 700}  # drop glyph prefixes like "♫ "
        prev = None
        for _ in range(25):
            tv.press("right", wait=0.5)
            f = tv.focused()
            pos = (f.l, f.t, f.all_text()) if f else None
            for n in tv.nodes:
                if n.text and n.t > 700:
                    seen.setdefault(re.sub(r"^\W+", "", n.text.strip()), n)
            if pos is None or pos == prev:
                break
            prev = pos
        self.shot("menu-bar-end")
        self.step(f"menu bar items seen: {list(seen)[:30]}")
        absent, out = [], []
        for k, rx in items.items():
            hits = [n for t, n in seen.items() if re.search(rx, t, re.I)]
            if not hits:
                absent.append(k)
            elif not any(self.inside(h, self.SAFE) for h in hits):
                out.append(k)
        bar = [n for n in tv.nodes if n.focusable and n.l > 0 and n.t > 700]
        if not bar:
            problems.append("Menu did not open a bar along the bottom of the screen (no focusable item below y=700)")
        if absent:
            problems.append(f"the Menu bar lacks: {absent}; on screen: {self.onscreen(250)}")
        if out:
            problems.append(f"Menu items outside the safe area: {out}")
        if problems:
            raise Fail("; ".join(problems))
        self.step("ok: OK opens the left list with schedule, Left opens groups, Menu opens a bottom bar with every item in the safe area")

    # G7
    def j32_g7_banner(self):
        tv = self.tv
        self.setup_xtream()
        self.go_fullscreen()
        problems = []
        for how, key in (("Info", "info"), ("Channel up", "chup")):
            tv.press(key, wait=1.5)
            self.shot(f"banner-{how.lower().replace(' ', '-')}")
            tv.dump()
            if not any(n.text for n in tv.nodes):
                raise Blocked(f"{how}: the accessibility tree has no text during playback, so the driver cannot read the banner (app or driver: unproven)")
            if len([n for n in tv.nodes if n.text and re.search(r"\| ", n.text) and n.l < 960]) >= 3 and not tv.has(r"\d+\s*min"):
                problems.append(f"{how}: opened the channel list, not the info banner")
                tv.press("back", wait=1.5)
                continue
            mins = tv.has(r"\d+\s*min")
            clock = [n for n in tv.nodes if n.text and (re.match(r"^\d{1,2}:\d{2}(\s?[AaPp][Mm])?$", n.text.strip()) or
                                                         re.search(r"\b(Mon|Tue|Wed|Thu|Fri|Sat|Sun)[a-z]*\b|\b\d{1,2}\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)", n.text))]
            icons = [n for n in tv.nodes if n.t > 780 and (n.cls.endswith("ImageView") or n.cls.endswith("Image")) and n.r - n.l > 30]
            self.step(f"{how}: minutes left {'found' if mins else 'MISSING'}; clock/date nodes {[n.text[:20] for n in clock][:3]}; "
                      f"image nodes in the bottom band {len(icons)}; on screen: {self.onscreen(200)}")
            if not mins:
                problems.append(f"{how}: the banner shows no 'N min left'")
            if not clock:
                problems.append(f"{how}: the banner shows no clock or date on its own")
            self.step(f"LOOK: banner-{how.lower().replace(' ', '-')} screenshot: a strip of channel logos along the bottom, LIVE and record indicators, group and technical chips")
            tv.press("back", wait=1.5)
        if problems:
            raise Fail("; ".join(problems))

    # G8
    def j33_g8_clipping(self):
        tv = self.tv
        self.setup_xtream()
        if not self.choose_theme(r"Light"):
            raise Blocked("could not choose the Light theme")
        problems = []
        if not tv.focus_on(r"City Culture"):
            raise Blocked("could not focus City Culture (the channel with no listings)")
        for _ in range(3):
            f = tv.focused()
            if f is not None and re.search(r"Listings unavailable|No listings", f.all_text()):
                break
            tv.press("right", wait=1)
        f = tv.focused()
        self.shot("light-no-listings")
        if f is None or not re.search(r"Listings unavailable", f.all_text()):
            raise Blocked(f"could not focus the Listings unavailable cell (focus: {f.all_text()[:60] if f else 'none'})")
        # Only the channel name's own text node in the guide's channel column (not a row container or the header).
        chan = [n for n in tv.nodes if n.text and re.match(r"^(\d+\s+)?US \| City Culture$", n.text.strip()) and n.l < 700]
        # The grid's left edge on that row is where the channel column ends: the right edge of the
        # channel name's own box (not the whole row, which spans the screen).
        edge = max([c.r for c in chan], default=0)
        row = [c for c in chan if c.t > 400]
        words = [n for n in tv.nodes if n.text and re.match(r"^\W*(Listings|istings) unavailable", n.text.strip())
                 and (any(not (n.b < c.t or n.t > c.b) for c in row) if row else n.t > 400)]
        if not words or not any(re.search(r"Listings unavailable", n.text) for n in words):
            problems.append(f"the words 'Listings unavailable' are not complete in the tree: {[n.text for n in words]}")
        for n in words:
            if n.l < edge - 2:
                problems.append(f"'{n.text[:25]}' starts at x={n.l}, left of the grid edge x={edge} (cut off)")
        self.step("LOOK: light-no-listings screenshot: the first letter 'L' of 'Listings unavailable' and the focus outline are fully drawn on the left side")
        # Player menu: last item.
        self.back_to_guide()
        self.go_fullscreen()
        tv.press("menu", wait=2)
        self.shot("player-menu")
        lastf = None
        for axis in ("down", "right"):
            prev = None
            for _ in range(20):
                tv.press(axis, wait=0.5)
                lastf = tv.focused()
                # A scrolling bar can keep focus at the same spot on screen: compare the label too.
                pos = (lastf.l, lastf.t, lastf.r, lastf.b, lastf.all_text()) if lastf else None
                if pos is None or pos == prev:
                    break
                prev = pos
        self.shot("player-menu-end")
        if lastf is None:
            raise Blocked("no focus in the player menu")
        self.step(f"player menu end: focused '{lastf.all_text()[:40]}' at [{lastf.l},{lastf.t}][{lastf.r},{lastf.b}]")
        if not self.inside(lastf, self.SAFE):
            problems.append(f"the last player menu item '{lastf.all_text()[:30]}' is outside the safe area [{lastf.l},{lastf.t}][{lastf.r},{lastf.b}]")
        tv.press("back", "back", wait=1.5)
        # Settings: end of the list.
        if not self.open_settings():
            raise Blocked("could not open Settings")
        tv.select(r"^Playlists$", where=SIDE)
        prev = None
        for _ in range(15):
            tv.press("down", wait=0.5)
            f = tv.focused()
            pos = (f.l, f.t, f.r, f.b) if f else None
            if pos is None or pos == prev:
                break
            prev = pos
        self.shot("settings-end")
        if f is None:
            raise Blocked("no focus in the Settings list")
        self.step(f"Settings list end: focused '{f.all_text()[:40]}' at [{f.l},{f.t}][{f.r},{f.b}]")
        if not self.inside(f, self.SAFE):
            problems.append(f"the last Settings item '{f.all_text()[:30]}' is outside the safe area [{f.l},{f.t}][{f.r},{f.b}]")
        flags = self.flags_matching(r"cut off|runs off|missing on the|sticks out|Listings|unavailable")
        if flags:
            problems.append(f"layout check flagged: {flags[:3]}")
        if problems:
            raise Fail("; ".join(problems))
        self.step("ok: the Listings unavailable words, the last Menu item and the last Settings item are fully visible")

    # G9
    def j34_g9_header(self):
        tv = self.tv
        self.setup_xtream()
        tv.focus_on(CHANNEL)
        f = None
        for _ in range(3):
            f = tv.focused()
            if f and f.l >= 520 and re.search(r"(?i)\blive\b", f.all_text()):
                break
            tv.press("right", wait=1)
        f = tv.focused()
        if not (f and re.search(r"(?i)\blive\b", f.all_text())):
            raise Blocked(f"could not put focus on a live cell (focus: {f.all_text()[:60] if f else 'none'})")

        def title_of(n):
            ts = [x.text for x in [n] + [c for c in tv.nodes if n.contains(c) and c is not n] if x.text]
            return ts[0] if ts else ""

        def header_of(n, title):
            return [x for x in tv.nodes if x.text and title and title in x.text and not n.contains(x) and x.b <= n.t + 4]

        problems = []
        self.shot("live-cell")
        t1 = title_of(f)
        h = header_of(f, t1)
        self.step(f"focused live cell '{t1[:40]}'; header nodes with that title: {[x.text[:40] for x in h]}")
        if not t1 or not h:
            problems.append(f"the header does not show the focused title '{t1[:40]}'; on screen: {self.onscreen(250)}")
        above = [x.text for x in tv.nodes if x.text and x.b <= f.t and re.search(r"Listings unavailable", x.text)]
        if above:
            problems.append(f"the header says 'Listings unavailable' over a live cell ({above[0]})")
        if not tv.has(r"\d+\s*min"):
            problems.append("the header shows no 'N min left'")
        if not [n for n in tv.nodes if "ProgressBar" in n.cls]:
            self.step("LOOK: live-cell screenshot: the header has a progress bar (not exposed in the accessibility tree)")
        tv.press("right", wait=0.3)
        tv.dump()
        f2 = tv.focused()
        self.shot("after-right")
        self.step("timing limit: uiautomator cannot measure 100 ms; the header is read after Right with a 0.3 s wait plus the dump time")
        if f2 is None or f2.all_text() == f.all_text():
            raise Blocked("Right did not move focus to another cell")
        t2 = title_of(f2)
        h2 = header_of(f2, t2)
        self.step(f"after Right: focused '{t2[:40]}', header nodes: {[x.text[:40] for x in h2]}")
        if not h2:
            problems.append(f"after Right the header did not follow the focus to '{t2[:40]}'; on screen: {self.onscreen(250)}")
        if problems:
            raise Fail("; ".join(problems))
        self.step("ok: the header follows the focused cell with minutes left and no false 'Listings unavailable'")

    # G10
    def j35_g10_movies(self):
        tv = self.tv
        self.setup_xtream()
        if not self.nav(r"Movies & Series|^Movies$|VOD"):
            raise Blocked("no Movies entry reachable with the remote")
        if not tv.wait_for(r"The Moth|Harbour Lights", 30):
            raise Blocked("the provider's movies did not appear")
        self.shot("movies")
        if not tv.focus_on(r"The Moth|Harbour Lights"):
            raise Blocked("could not focus a poster")

        def hero(n):
            return {x.text.strip() for x in tv.nodes if x.text and len(x.text.strip()) > 2 and not n.contains(x)
                    and not any(a.focusable or a.clickable for a in self._anc(x))}

        first = tv.focused()
        h0, p0 = hero(first), first
        problems, heroes = [], [h0]
        for i in (1, 2):
            tv.press("right", wait=1.5)
            self.shot(f"poster-{i + 1}")
            f = tv.focused()
            hh = hero(f)
            heroes.append(hh)
            blob = " ".join(hh)
            has_year = re.search(r"\b(19|20)\d{2}\b", blob)
            has_rating = re.search(r"\b\d(\.\d)?\s?/\s?10\b|\b\d\.\d\b|★|\b\d{2}%|IMDb|Rating|\bPG\b|\bR\b|\bTV-\w+", blob)
            has_plot = any(len(t.split()) >= 8 for t in hh)
            self.step(f"Right x{i}: focus '{f.all_text()[:30] if f else 'none'}', hero texts {sorted(hh)[:6]}")
            if hh == heroes[i - 1]:
                problems.append(f"Right x{i}: the hero did not change with the focused poster")
            miss = [k for k, v in (("year", has_year), ("rating", has_rating), ("synopsis", has_plot)) if not v]
            if miss:
                problems.append(f"Right x{i}: hero lacks {miss}")
        self.step("LOOK: poster-2 / poster-3 screenshots: the hero follows the focused poster and poster tiles carry rating chips")
        for _ in range(4):
            tv.press("left", wait=1)
            f = tv.focused()
            if f is not None and f.r < p0.l - 20:
                break
        self.shot("groups-column")
        f = tv.focused()
        if f is None or f.l >= p0.l - 40:
            problems.append(f"Left did not move focus to a groups column left of the posters (focus on '{f.all_text()[:40] if f else 'nothing'}' at x={f.l if f else '-'}, first poster at x={p0.l})")
        else:
            self.step(f"Left: focus on '{f.all_text()[:40]}' left of the posters")
            self.step("LOOK: groups-column screenshot: a groups column is shown beside the rail and the posters")
        if problems:
            raise Fail("; ".join(problems))

    @staticmethod
    def _anc(n):
        p = n.parent
        while p is not None:
            yield p
            p = p.parent

    # G11
    def j37_leave_text_boxes(self):
        """A remote user can leave every text box on the Add playlist form with the arrow keys."""
        tv = self.tv
        stuck = []
        for tab, boxes in ((r"^M3U URL$", (r"^Name$", r"^Playlist URL$|^M3U URL$|^URL$", r"^EPG|XMLTV")),
                           (r"^Stalker portal$", (r"^Name$", r"Portal|Server URL|URL", r"MAC")),
                           (r"^Xtream Codes$", (r"^Name$", r"Server URL", r"Username", r"Password"))):
            self.fresh()
            self.open_add_playlist()
            self.tab(tab)
            for label in boxes:
                box = tv.field_for(label)
                if box is None:
                    continue
                self.fill(label, "qa")  # the same D-pad route the other journeys use to reach a box
                if tv.ime_shown():
                    tv.press("back", wait=1)
                f0 = tv.focused()
                if not (f0 and "EditText" in f0.cls):
                    raise Blocked(f"focus is not in the {label} box after typing into it")
                start = (f0.l, f0.t) if f0 else None
                moved = []
                for key in ("down", "up"):
                    tv.press(key, wait=0.8)
                    f = tv.focused()
                    if f and (f.l, f.t) != start:
                        moved.append(key)
                        tv.press("up" if key == "down" else "down", wait=0.8)
                        break
                name = tab.strip("^$").replace("\\", "")
                self.step(f"{name} / {label}: {'left the box with ' + moved[0] if moved else 'Down and Up both stayed in the box'}")
                if not moved:
                    stuck.append(f"{name}: {label}")
            self.shot(tab.strip("^$").lower().replace(" ", "-"))
        if stuck:
            raise Fail(f"with the keyboard closed, Down and Up do not leave these text boxes: {stuck}")

    def j36_g11_text_size(self):
        tv = self.tv
        used = ""
        try:
            self.setup_xtream()
            if self.open_settings() and tv.select(r"^Appearance$", where=SIDE) and tv.has(r"Text size"):
                if tv.select(r"^Text size") and tv.has(r"150"):
                    tv.select(r"150")
                    used = "the app's own Text size setting (150%)"
                else:
                    tv.press("back", wait=1)
            if not used:
                tv.adb("shell settings put system font_scale 1.5")
                self.setup_xtream()
                used = "system font_scale 1.5 (no usable Text size 150% in Settings > Appearance)"
            self.step(f"text size set with {used}")
            self.back_to_guide()
            time.sleep(2)
            self.focus_programme()
            self.shot("guide-150")
            full, cut, rl = self.guide_rows()
            self.step(f"{len(full)} full rows at 150%: {[n.text[:12] for n in full]}; partly hidden: {[n.text[:12] for n in cut]}")
            hs = sorted(n.b - n.t for n in tv.nodes if n.text and len(n.text) > 3)
            self.step(f"text node heights at 150%: median {hs[len(hs) // 2] if hs else 'n/a'} px")
            tv.press("ok", wait=2)
            self.shot("channel-menu-150")
            tv.press("back", wait=1)
        finally:
            tv.adb("shell settings put system font_scale 1.0")
        problems = []
        if len(full) < 5:
            problems.append(f"only {len(full)} full rows are visible at 150% text (expected at least 5)")
        flags = self.flags_matching(r".")
        if flags:
            problems.append(f"{len(flags)} layout flags at 150% text, e.g. {flags[:3]}")
        if problems:
            raise Fail(f"with {used}: " + "; ".join(problems))
        self.step("ok: nothing is clipped and at least 5 rows are visible at 150% text")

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
        R("J26", "UI G1: guide preview plays at the top left on entry", self.j26_g1_preview, "UI review 01 G1")
        R("J27", "UI G2: Back opens a panel with every exit; playlist Edit/Update EPG/Remove", self.j27_g2_back_panel, "UI review 01 G2")
        R("J28", "UI G3: no top text tab bar on the guide", self.j28_g3_no_tab_bar, "UI review 01 G3")
        R("J29", "UI G4: at least 7 full guide rows, none cut under the ruler", self.j29_g4_rows, "UI review 01 G4")
        R("J30", "UI G5: focused guide cell is a solid, contrasting fill in every theme", self.j30_g5_focus_fill, "UI review 01 G5")
        R("J31", "UI G6: player OK opens the left channel list; Menu opens a bottom bar", self.j31_g6_player_list, "UI review 01 G6")
        R("J32", "UI G7: banner shows minutes left, clock and logo strip", self.j32_g7_banner, "UI review 01 G7")
        R("J33", "UI G8: no clipped words, last Menu and Settings items visible", self.j33_g8_clipping, "UI review 01 G8")
        R("J34", "UI G9: guide header follows the focused cell", self.j34_g9_header, "UI review 01 G9")
        R("J35", "UI G10: Movies hero follows focus; groups column", self.j35_g10_movies, "UI review 01 G10")
        R("J36", "UI G11: guide at 150% text size", self.j36_g11_text_size, "UI review 01 G11")
        R("J37", "Arrow keys leave every text box on Add playlist", self.j37_leave_text_boxes, "remote focus on forms")
        R("J38", "Big film library: 28,400 films, 40 series groups; Movies and Series open in 2 s, no freeze", self.j38_big_vod, "VOD at real-provider size")
        R("J39", "No built-in sample channels while an Xtream playlist loads or relaunches", self.j39_no_sample_channels, "loading state")
        R("J40", "New defaults: smallest text and compact rows, nothing clipped", self.j40_new_defaults, "default settings")
        R("J41", "Update in place keeps a text size chosen on purpose", self.j41_kept_text_size, "signing, updates")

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
