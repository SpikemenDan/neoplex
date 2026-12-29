"""Paints the corner display's art: a rosette per season with its icon, a painted day sky, sun and moon (needs Pillow).

All drawn here from shapes, at 2x so the mod can show them at half size with finer detail.
Run from mod/: python3 tools/hud_textures.py
"""
import math, random
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

OUT = Path("src/main/resources/assets/neoplexcore/textures/gui/hud")
OUT.mkdir(parents=True, exist_ok=True)

SEASONS = {  # main, dark, light (frame and ribbon colours, so the season reads at a glance)
    "spring": ("#7bb662", "#4f8a3c", "#a6d68c"),
    "summer": ("#e9b53b", "#b9831c", "#f6d77c"),
    "autumn": ("#e0763f", "#a84a22", "#f2a374"),
    "winter": ("#5b9bd5", "#3a6fa6", "#9cc6ee"),
    "none":   ("#b49a7a", "#7f6850", "#d6c3a8"),
}
CREAM, CREAM_D, INK = "#fcf8f1", "#e8dccb", "#3a2e25"


def hexc(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def mix(a, b, t):
    a, b = hexc(a), hexc(b)
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


def noise(im, amt, seed):
    """Painted grain: small random light and dark specks on the opaque pixels."""
    rnd = random.Random(seed)
    px = im.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = px[x, y]
            if a > 200:
                d = rnd.randint(-amt, amt)
                px[x, y] = (max(0, min(255, r + d)), max(0, min(255, g + d)), max(0, min(255, b + d)), a)


def blossom(d, cx, cy, s):
    for k in range(5):
        ang = -math.pi / 2 + k * 2 * math.pi / 5
        px, py = cx + math.cos(ang) * 7 * s, cy + math.sin(ang) * 7 * s
        d.ellipse((px - 6 * s, py - 6 * s, px + 6 * s, py + 6 * s), fill=hexc("#f6a6c1"), outline=hexc("#c9607f"), width=max(1, int(s)))
        d.ellipse((px - 3 * s, py - 4 * s, px + 1 * s, py), fill=hexc("#fcd3e1"))
    d.ellipse((cx - 4 * s, cy - 4 * s, cx + 4 * s, cy + 4 * s), fill=hexc("#f3cf4f"), outline=hexc("#b98b1c"), width=max(1, int(s)))


def sun(d, cx, cy, s):
    for k in range(8):
        ang = k * math.pi / 4
        x1, y1 = cx + math.cos(ang) * 9 * s, cy + math.sin(ang) * 9 * s
        x2, y2 = cx + math.cos(ang) * 14 * s, cy + math.sin(ang) * 14 * s
        d.line((x1, y1, x2, y2), fill=hexc("#e9a21c"), width=int(3 * s))
    d.ellipse((cx - 8 * s, cy - 8 * s, cx + 8 * s, cy + 8 * s), fill=hexc("#ffd34d"), outline=hexc("#d98d12"), width=max(1, int(s)))
    d.ellipse((cx - 5 * s, cy - 5 * s, cx - 1 * s, cy - 1 * s), fill=hexc("#fff0a6"))


def leaf(d, cx, cy, s):
    pts = []
    for k in range(10):
        ang = -math.pi / 2 + k * 2 * math.pi / 10
        r = (13 if k % 2 == 0 else 7) * s
        pts.append((cx + math.cos(ang) * r, cy + 1 * s + math.sin(ang) * r))
    d.polygon(pts, fill=hexc("#e06a2c"), outline=hexc("#9c3d14"))
    d.line((cx, cy - 8 * s, cx, cy + 14 * s), fill=hexc("#8a3410"), width=max(1, int(1.5 * s)))
    for k in (-1, 1):
        d.line((cx, cy + 2 * s, cx + k * 7 * s, cy - 4 * s), fill=hexc("#a9461c"), width=max(1, int(s)))
    d.polygon([(cx - 6 * s, cy - 3 * s), (cx - 2 * s, cy - 9 * s), (cx - 1 * s, cy - 2 * s)], fill=hexc("#f39a5e"))


def flake(d, cx, cy, s):
    for k in range(6):
        ang = k * math.pi / 3
        x2, y2 = cx + math.cos(ang) * 13 * s, cy + math.sin(ang) * 13 * s
        d.line((cx, cy, x2, y2), fill=hexc("#4f8fd3"), width=int(3 * s))
        for t in (0.55,):
            bx, by = cx + math.cos(ang) * 13 * s * t, cy + math.sin(ang) * 13 * s * t
            for side in (-1, 1):
                a2 = ang + side * math.pi / 4
                d.line((bx, by, bx + math.cos(a2) * 5 * s, by + math.sin(a2) * 5 * s), fill=hexc("#4f8fd3"), width=int(2 * s))
    d.ellipse((cx - 3 * s, cy - 3 * s, cx + 3 * s, cy + 3 * s), fill=hexc("#2f6aa8"))


def compass(d, cx, cy, s):
    d.ellipse((cx - 11 * s, cy - 11 * s, cx + 11 * s, cy + 11 * s), outline=hexc("#7f6850"), width=int(2 * s))
    d.polygon([(cx, cy - 10 * s), (cx + 3 * s, cy), (cx, cy + 10 * s), (cx - 3 * s, cy)], fill=hexc("#c0392b"))
    d.polygon([(cx, cy), (cx + 3 * s, cy), (cx, cy + 10 * s), (cx - 3 * s, cy)], fill=hexc("#d9d2c5"))


ICONS = {"spring": blossom, "summer": sun, "autumn": leaf, "winter": flake, "none": compass}


def rosette(name):
    main, dark, light = SEASONS[name]
    S = 4  # draw at 4x, then shrink to 64 px for smooth painted edges
    W = 64 * S
    im = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    c = W / 2
    # soft shadow
    sh = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    ImageDraw.Draw(sh).ellipse((c - 27 * S, c - 25 * S, c + 29 * S, c + 31 * S), fill=(40, 25, 10, 110))
    im.alpha_composite(sh.filter(ImageFilter.GaussianBlur(3 * S)))
    # scalloped edge
    pts = []
    for k in range(96):
        ang = k * 2 * math.pi / 96
        r = (29 - 2.2 * (0.5 + 0.5 * math.cos(ang * 16))) * S
        pts.append((c + math.cos(ang) * r, c + math.sin(ang) * r))
    d.polygon(pts, fill=hexc(dark))
    pts2 = [(c + (x - c) * 0.9, c + (y - c) * 0.9) for x, y in pts]
    d.polygon(pts2, fill=hexc(main))
    # highlight on the upper left of the ring
    hl = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    ImageDraw.Draw(hl).pieslice((c - 25 * S, c - 25 * S, c + 25 * S, c + 25 * S), 180, 290, fill=hexc(light, 150))
    im.alpha_composite(hl)
    # cream centre with an ink-brown ring
    d.ellipse((c - 19 * S, c - 19 * S, c + 19 * S, c + 19 * S), fill=hexc(dark))
    d.ellipse((c - 17 * S, c - 17 * S, c + 17 * S, c + 17 * S), fill=hexc(CREAM))
    d.ellipse((c - 17 * S, c - 17 * S, c + 17 * S, c + 17 * S), outline=hexc(CREAM_D), width=S)
    ICONS[name](d, c, c, S * 1.05)
    out = im.resize((64, 64), Image.LANCZOS)
    noise(out, 6, hash(name) & 0xFFFF)
    out.save(OUT / f"rosette_{name}.png")


def sky():
    """A painted day, midnight to midnight, 256 x 16: night with stars, a warm sunrise, blue day with clouds, sunset."""
    W, H = 256, 16
    im = Image.new("RGBA", (W, H))
    px = im.load()
    stops = [(0.0, "#1b2340"), (0.20, "#1f2a4d"), (0.25, "#e88a6a"), (0.29, "#f6c27a"), (0.34, "#8fcdf2"),
             (0.70, "#86c4ee"), (0.75, "#f2b06a"), (0.79, "#d9746a"), (0.84, "#26305a"), (1.0, "#1b2340")]
    for x in range(W):
        t = x / (W - 1)
        for i in range(len(stops) - 1):
            if stops[i][0] <= t <= stops[i + 1][0]:
                a, b = stops[i], stops[i + 1]
                col = mix(a[1], b[1], (t - a[0]) / (b[0] - a[0]))
                break
        for y in range(H):
            k = 0.88 + 0.12 * (y / (H - 1))  # a little darker at the bottom, like distance
            px[x, y] = (round(col[0] * k), round(col[1] * k), round(col[2] * k), 255)
    d = ImageDraw.Draw(im)
    rnd = random.Random(7)
    for _ in range(22):  # stars at night only
        x = rnd.choice([rnd.randint(2, 48), rnd.randint(216, 253)])
        d.point((x, rnd.randint(1, 9)), fill=(255, 255, 230, 255))
    for cx, cy in ((110, 5), (150, 9), (178, 4)):  # soft day clouds
        for dx, r in ((-5, 3), (0, 4), (5, 3)):
            d.ellipse((cx + dx - r * 1.4, cy - r * 0.9, cx + dx + r * 1.4, cy + r * 0.9), fill=(255, 255, 255, 190))
    # distant hills along the bottom
    for x in range(W):
        h = 3 + 1.6 * math.sin(x / 13.0) + 1.0 * math.sin(x / 5.3 + 1)
        t = x / (W - 1)
        night = t < 0.24 or t > 0.82
        col = (34, 52, 46, 255) if night else (92, 140, 78, 255)
        for y in range(H - int(h), H):
            px[x, y] = col
    noise(im, 5, 3)
    im.save(OUT / "sky.png")


def disc(name, body, rim, glow):
    S = 4
    W = 16 * S
    im = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    g = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    ImageDraw.Draw(g).ellipse((4 * S, 4 * S, 12 * S, 12 * S), fill=hexc(glow, 170))
    im.alpha_composite(g.filter(ImageFilter.GaussianBlur(2.5 * S)))
    d = ImageDraw.Draw(im)
    d.ellipse((4.5 * S, 4.5 * S, 11.5 * S, 11.5 * S), fill=hexc(body), outline=hexc(rim), width=S)
    if name == "moon":
        d.ellipse((7.5 * S, 3.5 * S, 13 * S, 9.5 * S), fill=(0, 0, 0, 0))
    im.resize((16, 16), Image.LANCZOS).save(OUT / f"{name}.png")


for n in SEASONS:
    rosette(n)
sky()
disc("sun", "#ffd34d", "#d98d12", "#fff2a0")
disc("moon", "#eef2ff", "#9aa6c8", "#c8d4ff")
print("written to", OUT)
