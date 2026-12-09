"""Measures what is on screen from screenshots: text contrast, whether video is moving, and
whether a logo stands out from its background."""
from PIL import Image, ImageChops, ImageStat


def lum(c):
    def ch(v):
        v /= 255
        return v / 12.92 if v <= 0.03928 else ((v + 0.055) / 1.055) ** 2.4
    r, g, b = c[:3]
    return 0.2126 * ch(r) + 0.7152 * ch(g) + 0.0722 * ch(b)


def ratio(a, b):
    la, lb = sorted((lum(a), lum(b)), reverse=True)
    return (la + 0.05) / (lb + 0.05)


def region_contrast(img, box):
    """Contrast between the background (most common colour) and the foreground (the pixels that
    differ most from it, ignoring anti-aliasing) inside a box."""
    crop = img.crop(box).convert("RGB")
    if crop.width < 2 or crop.height < 2:
        return None
    small = crop.quantize(colors=8).convert("RGB")
    counts = sorted(small.getcolors(64) or [], reverse=True)
    if not counts:
        return None
    bg = counts[0][1]
    total = sum(n for n, _ in counts)
    best = 1.0
    for n, c in counts[1:]:
        if n / total >= 0.02:
            best = max(best, ratio(bg, c))
    return round(best, 2)


def text_contrast(png, nodes, min_h=14):
    """Worst and typical contrast over every text label on screen."""
    img = Image.open(png)
    rows = []
    for n in nodes:
        if not n.text or n.b - n.t < min_h or n.r - n.l < 8:
            continue
        c = region_contrast(img, (n.l, n.t, n.r, n.b))
        if c is not None:
            rows.append((c, n.text[:40]))
    rows.sort()
    return rows


def moving(png_a, png_b, box=None):
    """Mean pixel change between two screenshots, 0..255; busiest grid cell; above about 3 means video is playing."""
    a, b = Image.open(png_a).convert("L"), Image.open(png_b).convert("L")
    if box:
        a, b = a.crop(box), b.crop(box)
    d = ImageChops.difference(a, b)
    # Busiest cell of an 8x8 grid, so a moving clock on a still picture still counts.
    w, h = d.size
    best = 0.0
    for i in range(8):
        for j in range(8):
            cell = d.crop((i * w // 8, j * h // 8, (i + 1) * w // 8, (j + 1) * h // 8))
            best = max(best, ImageStat.Stat(cell).mean[0])
    return round(best, 2)


def logo_visible(png, box):
    """Contrast of the strongest colour in a logo area against that area's background."""
    return region_contrast(Image.open(png), box)


def mean_colour(png, box=None):
    img = Image.open(png).convert("RGB")
    if box:
        img = img.crop(box)
    return tuple(int(v) for v in ImageStat.Stat(img).mean)
