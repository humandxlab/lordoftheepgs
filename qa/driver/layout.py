"""Layout checks on one screen: clipped focus rings, overlapping controls, text that spills out.

Works from the accessibility tree (bounds) plus the screenshot (is the focus ring drawn on all
four sides). Findings are flags for a person to look at, each tied to a screenshot.
"""
import re
from PIL import Image

MIN_OVERLAP = 6   # px both ways before two controls count as overlapping


def _area(n):
    return max(0, n.r - n.l) * max(0, n.b - n.t)


def _inter(a, b):
    w = min(a.r, b.r) - max(a.l, b.l)
    h = min(a.b, b.b) - max(a.t, b.t)
    return (w, h) if w > 0 and h > 0 else (0, 0)


def _ancestor(a, b):
    n = b.parent
    while n is not None:
        if n is a:
            return True
        n = n.parent
    return False


def _label(n):
    return (n.all_text() or n.cls.split(".")[-1])[:40]


def controls(nodes):
    """Focusable or clickable elements that have a visible label (Compose wraps a Button in a View)."""
    out = []
    for n in nodes:
        if not (n.focusable or n.clickable) or _area(n) < 400:
            continue
        if n.cls.endswith("Button") and not n.all_text() and n.parent is not None and (n.parent.focusable or n.parent.all_text()):
            continue  # the empty Button inside a labelled View is the same control
        if n.r - n.l >= 1900 and n.b - n.t >= 1000:
            continue  # the whole screen
        if not n.all_text() and not n.desc:
            continue  # an unlabelled container View, not a control a person sees
        out.append(n)
    return out


def overlaps(nodes):
    found = []
    cs = controls(nodes)
    for i, a in enumerate(cs):
        for b in cs[i + 1:]:
            if _ancestor(a, b) or _ancestor(b, a):
                continue
            w, h = _inter(a, b)
            if w >= MIN_OVERLAP and h >= MIN_OVERLAP:
                found.append(f"controls overlap by {w}x{h} px: '{_label(a)}' and '{_label(b)}'")
    texts = [n for n in nodes if n.text and _area(n) > 0 and not n.cls.endswith("EditText")]
    for i, a in enumerate(texts):
        for b in texts[i + 1:]:
            if _ancestor(a, b) or _ancestor(b, a):
                continue
            w, h = _inter(a, b)
            if w >= MIN_OVERLAP and h >= MIN_OVERLAP:
                found.append(f"text overlaps text by {w}x{h} px: '{a.text[:30]}' and '{b.text[:30]}'")
    return found


def spills(nodes):
    """Text that sticks out of the control that holds it."""
    found = []
    for n in nodes:
        if not n.text:
            continue
        p = n.parent
        while p is not None and not (p.focusable or p.clickable):
            p = p.parent
        if p is None or (p.r - p.l >= 1900):
            continue
        out = max(p.l - n.l, n.r - p.r, p.t - n.t, n.b - p.b)
        if out >= 4:
            found.append(f"text '{n.text[:30]}' sticks out of its control '{_label(p)}' by {out} px")
    return found


def _close(c1, c2, tol=40):
    return sum(abs(x - y) for x, y in zip(c1[:3], c2[:3])) <= tol


def ring(png, f, nodes):
    """Is the focus highlight drawn on all four sides of the focused control?"""
    if f is None or f.r - f.l < 30 or f.b - f.t < 20:
        return []
    found = []
    # A clipped control is cut by its container: its bounds stop exactly at the container's edge.
    p = f.parent
    while p is not None and (p.r - p.l) < 1900:
        for side, a, b in (("left", f.l, p.l), ("right", f.r, p.r), ("top", f.t, p.t), ("bottom", f.b, p.b)):
            if a == b and p.focusable is False and _area(p) > _area(f) * 1.5:
                sib = [s for s in p.children if s is not f and s.cls == f.cls and _area(s) > 0]
                if sib and side in ("left", "right") and (f.r - f.l) < 0.9 * min(s.r - s.l for s in sib):
                    found.append(f"focused '{_label(f)}' is cut off at the {side} edge of its row")
                if sib and side in ("top", "bottom") and (f.b - f.t) < 0.9 * min(s.b - s.t for s in sib):
                    found.append(f"focused '{_label(f)}' is cut off at the {side} edge of its list")
        p = p.parent
    try:
        im = Image.open(png).convert("RGB")
    except Exception:
        return found
    W, H = im.size
    px = im.load()

    def edge(points):
        return [px[x, y] for x, y in points if 0 <= x < W and 0 <= y < H]

    inset = 2
    xs = range(f.l + 12, f.r - 12, 4)
    ys = range(f.t + 12, f.b - 12, 4)
    sides = {
        "top": edge([(x, f.t + inset) for x in xs]),
        "bottom": edge([(x, f.b - 1 - inset) for x in xs]),
        "left": edge([(f.l + inset, y) for y in ys]),
        "right": edge([(f.r - 1 - inset, y) for y in ys]),
    }
    # The ring colour is the most common colour along the edges.
    allpx = [c for v in sides.values() for c in v]
    if not allpx:
        return found
    buckets = {}
    for c in allpx:
        k = (c[0] // 16, c[1] // 16, c[2] // 16)
        buckets[k] = buckets.get(k, 0) + 1
    k = max(buckets, key=buckets.get)
    ringc = (k[0] * 16 + 8, k[1] * 16 + 8, k[2] * 16 + 8)
    # A filled highlight (solid cell, pill row) is not an outline: its rounded or glowing edges read as
    # gaps. If the middle of the control is the same colour as its edges, skip the outline test.
    mid = edge([(f.cx + dx, f.cy) for dx in (-20, 0, 20)])
    if mid and sum(_close(c, ringc) for c in mid) >= 2:
        return found
    # Rounded pills and circles: the outline curves inward away from the box edge. A side counts as drawn
    # where the ring colour turns up within a short way in from that edge (up to 40 px or half the size).
    depth = max(3, min(40, (f.r - f.l) // 2, (f.b - f.t) // 2))

    def inward(x, y, dx, dy):
        return any(_close(c, ringc) for c in edge([(x + dx * k, y + dy * k) for k in range(0, depth, 2)]))

    sides = {
        "top": [inward(x, f.t + inset, 0, 1) for x in xs],
        "left": [inward(f.l + inset, y, 1, 0) for y in ys],
        "right": [inward(f.r - 1 - inset, y, -1, 0) for y in ys],
        "bottom": [True],
    }
    share = {s: (sum(v) / len(v)) if v else 1 for s, v in sides.items()}
    good = [s for s, v in share.items() if v >= 0.8]
    # The bottom edge is left out: live cells draw a progress bar there, which reads as a missing ring.
    bad = [s for s, v in share.items() if v < 0.4 and s != "bottom"]
    if len(good) >= 2 and bad:
        found.append(f"focus highlight on '{_label(f)}' is missing on the {', '.join(bad)} side (cut off?)")
    # Off-screen: a focused control that runs past the screen edge.
    if f.l <= 0 or f.t <= 0 or f.r >= W or f.b >= H:
        found.append(f"focused '{_label(f)}' runs off the screen edge")
    return found


def check(nodes, png):
    f = [n for n in nodes if n.focused]
    f = f[-1] if f else None
    flags = overlaps(nodes) + spills(nodes) + ring(png, f, nodes)
    seen, out = set(), []
    for x in flags:
        k = re.sub(r"\d+", "#", x)
        if k not in seen:
            seen.add(k)
            out.append(x)
    return out
