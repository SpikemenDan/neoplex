"""Draws banner.png and icon.png. Run: python3 assets/art.py (needs Pillow)."""
import os, random
from PIL import Image, ImageDraw
HERE = os.path.dirname(os.path.abspath(__file__))
INK, NIGHT, DUSK, EMBER = (20, 32, 43), (27, 45, 60), (58, 74, 84), (200, 69, 47)
BRASS, PALE, NEAR = (217, 164, 65), (237, 230, 214), (12, 20, 28)
BAYER = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]
mix = lambda a, b, t: tuple(round(x + (y - x) * t) for x, y in zip(a, b))

def banner(W=240, H=66):
    r = random.Random(7)
    im = Image.new("RGB", (W, H)); d = ImageDraw.Draw(im)
    bands = [mix(INK, NIGHT, i / 3) for i in range(4)]
    for x in range(W):
        side = max(0, (x - W * .52) / (W * .48))            # 0 in town, 1 deep in Rogue land
        glow = mix(DUSK, mix(EMBER, INK, .2), min(1, side * 1.4))
        ramp = bands + [mix(NIGHT, glow, .35), mix(NIGHT, glow, .7), glow]
        for y in range(H):
            v = min(1, y / 49) ** 1.5 * (len(ramp) - 1) + BAYER[y % 4][x % 4] / 16
            im.putpixel((x, y), ramp[min(len(ramp) - 1, int(v))])
    for _ in range(46):
        x, y = r.randrange(W), r.randrange(H // 2)
        im.putpixel((x, y), mix(NIGHT, PALE, r.choice([.35, .6, .9])))
    # far hills
    h = 44
    for x in range(W):
        if x % 3 == 0: h = max(38, min(50, h + r.choice([-1, 0, 0, 1])))
        d.line([(x, h), (x, H)], fill=mix(INK, NIGHT, .5))
    ground = 58
    # the town: tidy roofs, lit windows, a clock tower
    x = 4
    while x < 84:
        w, t = r.choice([10, 12, 14]), r.randrange(38, 47)
        d.rectangle([x, t, x + w - 1, ground], fill=NEAR)
        for i in range(w // 2 + 1):
            d.line([(x - 1 + i, t - 1 - i), (x + w - i, t - 1 - i)], fill=NEAR)
        for wx in range(x + 2, x + w - 2, 4):
            for wy in range(t + 3, ground - 3, 5):
                if r.random() < .72: d.rectangle([wx, wy, wx + 1, wy + 1], fill=BRASS)
        x += w + r.choice([0, 1, 2])
    d.rectangle([95, 24, 104, ground], fill=NEAR); d.polygon([(93, 24), (106, 24), (99, 14), (100, 14)], fill=NEAR)
    d.rectangle([98, 28, 101, 31], fill=PALE); d.point((99, 29), fill=INK)
    for wy in range(37, 54, 6): d.rectangle([99, wy, 100, wy + 1], fill=BRASS)
    # the border: a wall, then a lantern on the last safe block
    d.rectangle([106, 50, 122, ground], fill=NEAR)
    for cx in range(106, 123, 4): d.rectangle([cx, 48, cx + 1, 50], fill=NEAR)
    d.rectangle([121, 38, 122, 50], fill=NEAR); d.rectangle([120, 35, 123, 38], fill=BRASS); d.point([(121, 36), (122, 36)], fill=PALE)
    # Rogue land: dead trees and broken walls
    for tx in (138, 163, 191, 226):
        top = r.randrange(38, 46); d.line([(tx, top), (tx, ground)], fill=NEAR)
        for k in (3, 7): s = r.choice([-1, 1]); d.line([(tx, top + k), (tx + 4 * s, top + k - 4)], fill=NEAR)
    for bx, bw in ((146, 12), (172, 14), (204, 16)):
        for i in range(bw): d.line([(bx + i, r.randrange(44, 53)), (bx + i, ground)], fill=NEAR)
        d.rectangle([bx + 4, 54, bx + 5, 55], fill=EMBER)
    # airship heading out
    ax, ay = 168, 17
    d.ellipse([ax, ay, ax + 34, ay + 10], fill=NEAR); d.rectangle([ax + 10, ay + 13, ax + 24, ay + 16], fill=NEAR)
    d.line([(ax + 11, ay + 9), (ax + 11, ay + 13)], fill=NEAR); d.line([(ax + 23, ay + 9), (ax + 23, ay + 13)], fill=NEAR)
    d.polygon([(ax - 3, ay), (ax + 3, ay + 5), (ax - 3, ay + 10)], fill=NEAR)
    for i in (13, 17, 21): d.point((ax + i, ay + 14), fill=EMBER)
    d.rectangle([0, ground, W, H], fill=NEAR)
    return im

def icon():
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    d.rectangle([1, 1, 30, 30], fill=NEAR); d.rectangle([2, 2, 29, 29], fill=NIGHT)
    for x in range(17, 30):                                  # the Rogue half
        for y in range(2, 30):
            if BAYER[y % 4][x % 4] < (x - 14) * 1.6: im.putpixel((x, y), EMBER)
    for w, c in ((1, NEAR), (0, None)):
        for i in range(18):
            d.rectangle([10 + i * 10 // 18 - w, 7 + i - w, 13 + i * 10 // 18 + w, 7 + i + w], fill=c or PALE)
        d.rectangle([7 - w, 7 - w, 10 + w, 24 + w], fill=c or BRASS)
        d.rectangle([21 - w, 7 - w, 24 + w, 24 + w], fill=c or PALE)
    return im

banner().save(f"{HERE}/banner.png")
icon().resize((256, 256), Image.NEAREST).save(f"{HERE}/icon.png")
icon().resize((128, 128), Image.NEAREST).save(f"{HERE}/icon128.png")
