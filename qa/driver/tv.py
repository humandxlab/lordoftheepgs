"""Drives an Android TV app the way a person does: the D-pad, OK, Back and an on-screen keyboard.

It never calls into the app. It reads the screen through the accessibility tree (uiautomator)
to know where focus is, then presses arrow keys until focus reaches the thing it wants.
"""
import os
import re
import shlex
import subprocess
import time
import xml.etree.ElementTree as ET

KEYS = {"up": "KEYCODE_DPAD_UP", "down": "KEYCODE_DPAD_DOWN", "left": "KEYCODE_DPAD_LEFT",
        "right": "KEYCODE_DPAD_RIGHT", "ok": "KEYCODE_DPAD_CENTER", "back": "KEYCODE_BACK",
        "menu": "KEYCODE_MENU", "home": "KEYCODE_HOME", "chup": "KEYCODE_CHANNEL_UP",
        "chdown": "KEYCODE_CHANNEL_DOWN", "guide": "KEYCODE_GUIDE", "pip": "KEYCODE_WINDOW",
        "last": "KEYCODE_LAST_CHANNEL", "info": "KEYCODE_INFO", "enter": "KEYCODE_ENTER"}


def sh(cmd, timeout=60, check=False):
    r = subprocess.run(cmd, shell=True, capture_output=True, text=True, timeout=timeout)
    if check and r.returncode:
        raise RuntimeError(f"{cmd}: {r.stderr.strip()}")
    return r.stdout


class Node:
    def __init__(self, el, parent=None):
        self.el, self.parent = el, parent
        a = el.attrib
        self.text = a.get("text", "")
        self.desc = a.get("content-desc", "")
        self.cls = a.get("class", "")
        self.rid = a.get("resource-id", "")
        self.focused = a.get("focused") == "true"
        self.focusable = a.get("focusable") == "true"
        self.clickable = a.get("clickable") == "true"
        self.password = a.get("password") == "true"
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", a.get("bounds", "[0,0][0,0]"))
        self.l, self.t, self.r, self.b = map(int, m.groups())
        self.children = []

    @property
    def cx(self):
        return (self.l + self.r) / 2

    @property
    def cy(self):
        return (self.t + self.b) / 2

    def all_text(self):
        parts = [self.text, self.desc] + [c.all_text() for c in self.children]
        return " ".join(p for p in parts if p).strip()

    def contains(self, other):
        return self.l <= other.cx <= self.r and self.t <= other.cy <= self.b

    def __repr__(self):
        return f"<{self.cls.split('.')[-1]} '{self.all_text()[:40]}' [{self.l},{self.t}][{self.r},{self.b}]{' F' if self.focused else ''}>"


class TV:
    def __init__(self, pkg, out):
        self.pkg, self.out = pkg, out
        os.makedirs(out, exist_ok=True)
        self.nodes = []
        self.shots = 0
        self.notes = []

    # ---- device ------------------------------------------------------------------------
    def adb(self, args, timeout=60):
        return sh(f"adb {args}", timeout)

    def press(self, *keys, wait=0.6):
        for k in keys:
            self.adb(f"shell input keyevent {KEYS.get(k, k)}")
            time.sleep(wait)
            if not hasattr(self, "trace"):
                self.trace = []
            self.trace = (self.trace + [k])[-40:]

    def digits(self, s):
        for ch in s:
            self.adb(f"shell input keyevent KEYCODE_{ch}")
            time.sleep(0.3)

    def alive(self):
        return bool(self.adb(f"shell pidof {self.pkg}").strip())

    def foreground(self):
        out = self.adb("shell dumpsys activity activities")
        m = re.search(r"mResumedActivity: ActivityRecord\{\S+ \S+ ([^ /]+)/", out) or \
            re.search(r"ResumedActivity: ActivityRecord\{\S+ \S+ ([^ /]+)/", out)
        return m.group(1) if m else ""

    def in_front(self):
        return self.foreground() == self.pkg

    def pinned(self):
        out = self.adb("shell dumpsys activity activities")
        return "pinned" in out.lower() and self.pkg in out

    def launch(self):
        self.adb(f"shell monkey -p {self.pkg} -c android.intent.category.LEANBACK_LAUNCHER 1")
        time.sleep(5)

    def stop(self):
        self.adb(f"shell am force-stop {self.pkg}")

    def reset(self):
        self.adb(f"shell pm clear {self.pkg}")
        time.sleep(1)

    def crashes(self):
        out = self.adb("logcat -d -b crash")
        blocks = re.findall(rf"FATAL EXCEPTION.*?(?=\n\S|\Z)", out, re.S)
        return [b for b in out.split("--------- beginning of crash") if self.pkg in b] or \
            [b for b in blocks if self.pkg in b]

    def shot(self, name):
        self.shots += 1
        fname = f"{name}.png"
        with open(os.path.join(self.out, fname), "wb") as f:
            f.write(subprocess.run("adb exec-out screencap -p", shell=True, capture_output=True).stdout)
        return fname

    # ---- screen reading ---------------------------------------------------------------
    def dump(self, tries=4):
        for i in range(tries):
            raw = self.adb("exec-out uiautomator dump /dev/tty", timeout=40)
            start = raw.find("<?xml")
            end = raw.rfind("</hierarchy>")
            if start >= 0 and end > 0:
                try:
                    root = ET.fromstring(raw[start:end + len("</hierarchy>")])
                except ET.ParseError:
                    time.sleep(1)
                    continue
                self.nodes = []

                def walk(el, parent):
                    n = Node(el, parent)
                    if parent:
                        parent.children.append(n)
                    self.nodes.append(n)
                    for c in el:
                        if c.tag == "node":
                            walk(c, n)
                for c in root:
                    walk(c, None)
                self.nodes = [n for n in self.nodes if n.el.attrib.get("package", self.pkg) == self.pkg
                              or "inputmethod" not in n.el.attrib.get("package", "")]
                return self.nodes
            time.sleep(1.5)
        self.nodes = []
        return []

    def screen_text(self):
        self.dump()
        return " | ".join(n.text or n.desc for n in self.nodes if n.text or n.desc)

    def save_dump(self, name):
        with open(os.path.join(self.out, f"{name}.txt"), "w") as f:
            f.write("\n".join(repr(n) for n in self.nodes))

    def find(self, pattern, fresh=True):
        if fresh:
            self.dump()
        rx = re.compile(pattern, re.I)
        hits = [n for n in self.nodes if (n.text and rx.search(n.text)) or (n.desc and rx.search(n.desc))]
        where = getattr(self, "_where", None)
        if where:
            hits = [h for h in hits if where(h)]
        return hits

    def has(self, pattern):
        return bool(self.find(pattern))

    def wait_for(self, pattern, timeout=30, step=2):
        end = time.time() + timeout
        while time.time() < end:
            if self.find(pattern):
                return True
            if not self.alive():
                return False
            time.sleep(step)
        return False

    def focused(self, fresh=True):
        if fresh:
            if not self.dump():
                time.sleep(2)
                if not self.dump():
                    # uiautomator often can't get an idle state while video plays: unknown, not "nothing focused".
                    raise RuntimeError("uiautomator dump failed twice, so the focused element is unknown")
        f = [n for n in self.nodes if n.focused]
        # The innermost focused node is the one the D-pad is on.
        return f[-1] if f else None

    # ---- moving focus -----------------------------------------------------------------
    def target_holder(self, target):
        """The focusable element that holds the target text (a button holds its label)."""
        n = target
        while n is not None:
            if n.focusable or n.clickable:
                return n
            n = n.parent
        # Compose often puts the focusable button beside its label rather than around it.
        boxes = [x for x in self.nodes if (x.focusable or x.clickable) and x.contains(target)
                 and (x.r - x.l) < 1900]
        if boxes:
            return min(boxes, key=lambda x: (x.r - x.l) * (x.b - x.t))
        return target

    def focus_on(self, pattern, max_moves=25, where=None):
        """Moves focus with the arrow keys until the focused element shows the pattern.
        where(node) can limit which matches count, e.g. only the Settings side list."""
        rx = re.compile(pattern, re.I)
        self._where = where
        stuck = 0
        last = None
        tried = set()
        for _ in range(max_moves):
            f = self.focused()
            hits = self.find(pattern, fresh=False)
            if f is not None and (f.r - f.l) < 1900 and any(f.contains(h) for h in hits):
                self._where = None
                return True
            if f is not None and not where and rx.search(f.all_text()):
                self._where = None
                return True
            if not hits:
                self._where = None
                return False
            holders = [self.target_holder(h) for h in hits]
            usable = [h for h in holders if h.focusable or h.clickable] or holders
            target = usable[0]
            if f is None:
                self.press("down")
                continue
            if f.contains(target) and rx.search(f.all_text() or ""):
                return True
            dx, dy = target.cx - f.cx, target.cy - f.cy
            overlap_v = not (target.b < f.t or target.t > f.b)
            overlap_h = not (target.r < f.l or target.l > f.r)
            if overlap_v and not overlap_h:
                key = "right" if dx > 0 else "left"
            elif overlap_h and not overlap_v:
                key = "down" if dy > 0 else "up"
            else:
                key = ("down" if dy > 0 else "up") if abs(dy) >= abs(dx) * 0.6 else ("right" if dx > 0 else "left")
            if "EditText" in f.cls and key in ("left", "right"):
                # Left and Right move the cursor inside a text box: leave it vertically.
                key = "down" if dy >= 0 else "up"
            pos = (f.l, f.t, f.r, f.b)
            if pos == last and "EditText" in f.cls and "enter" not in tried:
                self.notes.append(f"arrow keys could not leave the text box at {pos}; used the keyboard's Next")
                tried.add("enter")
                self.press("enter", wait=0.8)
                self.hide_ime()
                last = None
                continue
            if pos == last and stuck == 0 and prev_key not in tried:
                # Lists can take a moment to move: try the same key once more before changing direction.
                stuck = 1
                tried.add("retry-" + prev_key)
                time.sleep(0.6)
                self.press(prev_key, wait=0.6)
                continue
            if pos == last:
                stuck += 1
                tried.add(prev_key)
                alts = [k for k in (("right" if dx > 0 else "left"), ("down" if dy > 0 else "up"),
                                    "down", "right", "up", "left") if k not in tried]
                if not alts or stuck > 4:
                    return False
                key = alts[0]
            elif pos != last:
                stuck, tried = 0, set()
            last, prev_key = pos, key
            self.press(key, wait=0.4)
        f = self.focused()
        self._where = None
        if f is None:
            return False
        return bool(rx.search(f.all_text())) or ((f.r - f.l) < 1900 and any(f.contains(h) for h in self.find(pattern, fresh=False)))

    def select(self, pattern, max_moves=25, where=None):
        if not self.focus_on(pattern, max_moves, where):
            return False
        self.press("ok", wait=1.2)
        return True

    # ---- text fields ------------------------------------------------------------------
    def fields(self):
        return [n for n in self.nodes if "EditText" in n.cls]

    def field_for(self, label):
        """The text box under or beside a label like 'Server URL'."""
        self.dump()
        rx = re.compile(label, re.I)
        edits = self.fields()
        labels = [n for n in self.nodes if n.text and rx.search(n.text) and "EditText" not in n.cls]
        best, score = None, 1e9
        for lab in labels:
            for e in edits:
                if e.t >= lab.t - 5 and not (e.r < lab.l or e.l > lab.r + 400):
                    s = (e.t - lab.b) + abs(e.l - lab.l) * 0.5
                    if s < score:
                        best, score = e, s
        if best is None:
            for e in edits:
                if rx.search(e.desc):
                    return e
        return best

    def ime_shown(self):
        return "mInputShown=true" in self.adb("shell dumpsys input_method")

    def hide_ime(self):
        if self.ime_shown():
            self.press("back", wait=0.8)

    def dismiss_system_prompt(self):
        """A system permission dialog (e.g. the keyboard asking for the microphone) takes focus from the app."""
        if self.find(r"^Allow .+\?|record audio"):
            if self.focus_on(r"^Don.t allow$|^Deny$|^DENY$"):
                self.press("ok", wait=1)
                self.notes.append("dismissed a system permission prompt that had taken focus")
                return True
        return False

    def type_into(self, label, value):
        """Moves to the text box by D-pad, opens it with OK, clears it and types like a keyboard."""
        e = self.field_for(label)
        if e is None:
            return f"no text box labelled {label!r}"
        prev = None
        used_enter = False
        for _ in range(20):
            f = self.focused()
            if f is not None and (f.contains(e) or e.contains(f)):
                break
            pos = (f.l, f.t, f.r, f.b) if f else None
            if pos is not None and pos == prev and "EditText" in f.cls and not used_enter:
                self.notes.append(f"arrow keys could not leave a text box to reach {label!r}; used the keyboard's Next")
                used_enter = True
                self.press("enter", wait=0.8)
                self.hide_ime()
                prev = None
                continue
            prev = pos
            dx, dy = (e.cx - f.cx, e.cy - f.cy) if f else (0, 1)
            same_column = f is not None and not (e.r < f.l or e.l > f.r)
            if f is not None and "EditText" in f.cls and not same_column and not f.password and not used_enter:
                # Left and Right move the cursor inside a text box; the keyboard's Next moves on.
                used_enter = True
                self.press("enter", wait=0.8)
                self.hide_ime()
                prev = None
                continue
            if f is not None and "EditText" in f.cls and not same_column:
                # Next did not get there (e.g. the last box in a column): leave the box vertically,
                # through the row above, and come back down into the other column.
                self.press("up", wait=0.5)
                self.notes.append(f"left a text box with Up to reach {label!r} in the other column")
                continue
            key = ("down" if dy > 0 else "up") if (abs(dy) > 30 or same_column) else ("right" if dx > 0 else "left")
            self.press(key, wait=0.4)
            e = self.field_for(label) or e
        else:
            return f"could not move focus to {label!r}"
        self.press("ok", wait=1.0)
        got = None
        for attempt in range(3):
            self.adb("shell input keyevent KEYCODE_MOVE_END")
            self.adb("shell input keyevent " + " ".join(["KEYCODE_DEL"] * 90))
            # Long strings typed in one go can drop characters on a busy emulator: type in pieces.
            for i in range(0, len(value), 12):
                safe = value[i:i + 12].replace(" ", "%s")
                self.adb(f"shell input text {shlex.quote(shlex.quote(safe))}")
                time.sleep(0.25)
            time.sleep(0.8)
            got = self.field_for(label)
            if got is None or got.password or value in got.text:
                break
        self.hide_ime()
        got = self.field_for(label)
        if got is not None and not got.password and value not in got.text:
            return f"typed {value!r} into {label!r} but it shows {got.text!r}"
        return ""
