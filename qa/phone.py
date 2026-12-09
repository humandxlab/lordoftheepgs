"""Plays the phone in the QR setup journey: opens the link from the TV's QR code in a mobile
browser, fills in the playlist form like a person and submits it.

Usage: phone.py <url> <out dir> key=value ...   (keys: type, server, username, password, url, mac, name)
Prints a JSON line with what it saw.
"""
import json
import re
import sys

from playwright.sync_api import sync_playwright

url, out = sys.argv[1], sys.argv[2]
values = dict(a.split("=", 1) for a in sys.argv[3:])
report = {"url": url, "filled": [], "errors": []}

# Words a form might use for each value.
LABELS = {
    "name": r"name|title|label",
    "server": r"server|host|portal|address|url|domain",
    "username": r"user|login|account",
    "password": r"pass|pwd|secret",
    "url": r"m3u|playlist|url|link",
    "mac": r"mac",
}

with sync_playwright() as p:
    browser = p.chromium.launch()
    ctx = browser.new_context(**p.devices["Pixel 7"])
    page = ctx.new_page()
    page.on("console", lambda m: report["errors"].append(f"console {m.type}: {m.text}") if m.type == "error" else None)
    page.on("pageerror", lambda e: report["errors"].append(f"page error: {e}"))
    try:
        page.goto(url, timeout=20000)
        page.wait_for_load_state("networkidle", timeout=10000)
    except Exception as e:  # noqa: BLE001
        report["errors"].append(f"open failed: {e}")
        print(json.dumps(report))
        sys.exit(0)
    page.screenshot(path=f"{out}/phone-1-opened.png", full_page=True)
    report["title"] = page.title()
    report["text"] = page.inner_text("body")[:1500]
    # Pick the playlist type if the page offers a choice.
    kind = values.get("type", "")
    if kind:
        for loc in (page.get_by_role("tab", name=re.compile(kind, re.I)),
                    page.get_by_role("button", name=re.compile(kind, re.I)),
                    page.get_by_role("radio", name=re.compile(kind, re.I)),
                    page.get_by_label(re.compile(kind, re.I)),
                    page.get_by_text(re.compile(kind, re.I))):
            try:
                if loc.count():
                    if loc.first.evaluate("e => e.tagName") == "OPTION":
                        continue
                    loc.first.click(timeout=2000)
                    report["filled"].append(f"chose {kind}")
                    break
            except Exception:  # noqa: BLE001
                pass
        for sel in page.locator("select").all():
            try:
                opts = sel.locator("option").all_inner_texts()
                match = next((o for o in opts if re.search(kind, o, re.I)), None)
                if match:
                    sel.select_option(label=match)
                    report["filled"].append(f"selected {match}")
            except Exception:  # noqa: BLE001
                pass
    inputs = [i for i in page.locator("input, textarea").all() if i.is_visible()]
    used = set()

    def describe(i):
        bits = [i.get_attribute(a) or "" for a in ("name", "id", "placeholder", "aria-label", "type", "autocomplete")]
        try:
            bits.append(i.evaluate("e => (e.labels && e.labels[0] && e.labels[0].innerText) || ''"))
        except Exception:  # noqa: BLE001
            pass
        return " ".join(bits)

    descs = [describe(i) for i in inputs]
    for key in ("password", "mac", "username", "server", "url", "name"):
        if key not in values:
            continue
        for idx, (i, d) in enumerate(zip(inputs, descs)):
            if idx in used:
                continue
            if key == "password" and "password" in d.lower() or re.search(LABELS[key], d, re.I):
                if key in ("server", "url") and re.search(r"user|pass", d, re.I):
                    continue
                i.fill(values[key])
                used.add(idx)
                report["filled"].append(f"{key} -> {d.strip()[:60]}")
                break
        else:
            report["errors"].append(f"no field for {key}; fields: {descs}")
    page.screenshot(path=f"{out}/phone-2-filled.png", full_page=True)
    clicked = False
    for loc in (page.get_by_role("button", name=re.compile(r"send|add|save|submit|connect|continue|done|tv", re.I)),
                page.locator("button[type=submit], input[type=submit]"), page.locator("button")):
        try:
            if loc.count():
                label = (loc.first.inner_text(timeout=2000) or "submit")[:40]
                loc.first.click(timeout=3000)
                clicked = True
                report["filled"].append(f"clicked {label}")
                break
        except Exception as e:  # noqa: BLE001
            report["errors"].append(f"click failed: {e}")
    if not clicked:
        report["errors"].append("no submit button")
    page.wait_for_timeout(5000)
    try:
        report["after"] = page.inner_text("body", timeout=5000)[:800]
        page.screenshot(path=f"{out}/phone-3-sent.png", full_page=True, timeout=5000)
    except Exception as e:  # noqa: BLE001
        report["after"] = f"(page gone: {str(e)[:120]})"
    browser.close()
print(json.dumps(report))
