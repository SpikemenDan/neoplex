"""Draws the quest book's pictures: painted backgrounds, paper sheets with colored slots, and title ribbons.

build_quests.py works out what goes where. Everything is drawn here, so there are no picture files to edit.
Sizes are in quest book units, where a normal quest is one unit wide.
"""
import math
import random

from PIL import Image, ImageDraw

SHEET = 24  # pixels for each unit on sheets and ribbons
AWARD = 1.65  # an award's picture is this much wider than its round part, to fit the tails
SCENE = 10  # pixels for each unit on backgrounds, coarser so they stay in the back
# Slot colors by difficulty: (ring, inside)
SLOTS = {1: ("#7DB046", "#DDEBC0"), 2: ("#3C9CC4", "#C6E6EF"), 3: ("#8A62C8", "#DFD0F3"),
         4: ("#E0703A", "#FBD5B9"), 5: ("#E2AC1E", "#FFEEA6")}
# Frame colors: (light, normal, dark)
FRAMES = {"green": ("#A9D26A", "#6FA03C", "#456B25"), "coral": ("#FFB59C", "#F27F56", "#B03C14"),
          "blue": ("#92CDEB", "#4A93C2", "#2A5E86"), "teal": ("#8ADCCB", "#3BA491", "#1F6B60"),
          "gold": ("#FFE08A", "#E0A832", "#99691A"), "purple": ("#CBB0F0", "#8E66C6", "#5A3B8C"),
          "red": ("#F59A8C", "#CC4B41", "#872621"), "pink": ("#FFC3DA", "#E57BA8", "#A8456F")}


def rgb(color, alpha=255):
    if isinstance(color, tuple):
        return color[:3] + (alpha,)
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5)) + (alpha,)


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(rgb(a), rgb(b)))


def ribbon(d, x, y, w, h, frame):
    """A title ribbon with folded tails."""
    light, normal, dark = (rgb(c) for c in FRAMES[frame])
    for left, out in ((x, -1), (x + w - 1, 1)):  # tails behind
        d.polygon([(left - out * 4, y + 4), (left + out * 9, y + 4), (left + out * 5, y + 4 + h // 2),
                   (left + out * 9, y + 4 + h), (left - out * 4, y + 4 + h)], fill=dark)
    d.rectangle([x, y, x + w - 1, y + h - 1], fill=normal, outline=dark)
    d.line([x + 1, y + 1, x + w - 2, y + 1], fill=light)
    for i in range(x + 4, x + w - 5, 6):  # stitches
        d.line([i, y + 3, i + 2, y + 3], fill=light)
        d.line([i, y + h - 4, i + 2, y + h - 4], fill=light)


def rosette(d, cx, cy, r, frame):
    """The big award behind a set's trophy."""
    light, normal, dark = (rgb(c) for c in FRAMES[frame])
    for side in (-1, 1):
        d.polygon([(cx + side * 3, cy), (cx + side * r, cy + r * 1.5), (cx + side * r * .55, cy + r * 1.32),
                   (cx + side * r * .2, cy + r * 1.6)], fill=dark)
    for i in range(14):
        a = i * math.tau / 14
        x, y = cx + math.cos(a) * r * .86, cy + math.sin(a) * r * .86
        d.ellipse([x - r * .25, y - r * .25, x + r * .25, y + r * .25], fill=normal, outline=dark)
    d.ellipse([cx - r * .9, cy - r * .9, cx + r * .9, cy + r * .9], fill=normal)
    d.ellipse([cx - r * .74, cy - r * .74, cx + r * .74, cy + r * .74], fill=rgb("#FFF8EA"), outline=light, width=max(2, round(r * .06)))


def sheet(w, h, frame, trophy):
    """A paper sheet pinned to the page. trophy: where its award goes, in units from the left."""
    W, H = round(w * SHEET), round(h * SHEET)
    im = Image.new("RGBA", (W, H))
    d = ImageDraw.Draw(im)
    light, normal, dark = (rgb(c) for c in FRAMES[frame])
    m = 6  # room for the shadow
    d.rectangle([m + 4, m + 5, W - m + 3, H - m + 4], fill=mix(FRAMES[frame][2], "#1A1420", .45))  # the game draws no soft shadows here
    d.rectangle([m, m, W - m, H - m], fill=normal, outline=dark)
    d.rectangle([m + 1, m + 1, W - m - 1, H - m - 1], outline=light)
    for x in range(m + 2, W - m - 2, 8):  # gingham border
        for y in range(m + 2, H - m - 2, 8):
            if (x + y) // 8 % 2:
                d.rectangle([x, y, min(x + 7, W - m - 2), min(y + 7, H - m - 2)], fill=mix(FRAMES[frame][1], FRAMES[frame][0], .35))
    b = m + 9
    d.rectangle([b, b, W - b, H - b], fill=rgb("#FFF7E8"), outline=dark)
    for y in range(b + 14, H - b - 4, 12):  # faint writing lines
        d.line([b + 5, y, W - b - 5, y], fill=rgb("#F6E9D2"))
    c = 15  # turned corner
    d.polygon([(b, H - b - c), (b + c, H - b), (b, H - b)], fill=normal)
    d.polygon([(b, H - b - c), (b + c, H - b - c), (b + c, H - b)], fill=rgb("#E9D6B8"), outline=rgb("#C9B08A"))
    ribbon(d, 14, round(.35 * SHEET), round((trophy - 1.3) * SHEET) - 14, round(1.15 * SHEET), frame)
    return im


def board(w, h, frame):
    """A blueprint for a chapter's steps."""
    W, H = round(w * SHEET), round(h * SHEET)
    im = Image.new("RGBA", (W, H))
    d = ImageDraw.Draw(im)
    dark = FRAMES[frame][2]
    d.rounded_rectangle([11, 20, W - 4, H - 2], 12, fill=mix(dark, "#1A1420", .6))
    d.rounded_rectangle([7, 15, W - 9, H - 7], 12, fill=mix(dark, "#1B2A4A", .62), outline=rgb(FRAMES[frame][1]), width=4)
    grid, strong = mix(dark, "#2C4066", .6), mix(dark, "#3D5580", .6)
    for i, x in enumerate(range(19, W - 14, 12)):
        d.line([x, 21, x, H - 13], fill=grid if i % 4 else strong)
    for i, y in enumerate(range(27, H - 12, 12)):
        d.line([13, y, W - 15, y], fill=grid if i % 4 else strong)
    d.rounded_rectangle([11, 19, W - 13, H - 11], 9, outline=rgb(FRAMES[frame][0]))
    return im


def shapes():
    """The buttons behind the icons, as FTB Quests shapes: {name: (picture, clickable area)}.

    The game draws a shape and its icon around the same middle, so icons stay centered at every zoom.
    A slot or award painted on a sheet would be up to two pixels off.
    """
    side, big = 128, 512
    c = big / 2

    def draw(paint):
        im = Image.new("RGBA", (big, big))
        paint(ImageDraw.Draw(im))
        return im.resize((side, side), Image.LANCZOS)

    def outline(kind, r):
        if kind == "hexagon":
            return [(c + r * math.sin(i * math.tau / 6), c - r * math.cos(i * math.tau / 6)) for i in range(6)]
        points = []  # a cogwheel with eight teeth, or a circle
        for i in range(360):
            tooth = kind == "gear" and (i + 11.25) % 45 < 22.5
            q = r if kind != "gear" or tooth else r * .87
            points.append((c + q * math.sin(math.radians(i)), c - q * math.cos(math.radians(i))))
        return points

    made = {}
    for level, (ring, inside) in SLOTS.items():
        def slot(d, ring=ring, inside=inside):
            d.polygon(outline("circle", 254), fill=mix(ring, "#000000", .35))
            d.polygon(outline("circle", 240), fill=rgb(ring))
            d.polygon(outline("circle", 206), fill=rgb(inside))
        made[f"slot_{level}"] = slot
        for kind in ("circle", "hexagon", "gear"):
            def step(d, kind=kind, ring=ring):
                d.polygon(outline(kind, 254), fill=mix(ring, "#000000", .45))
                d.polygon(outline(kind, 240), fill=rgb(ring))
                d.polygon(outline(kind, 200 if kind != "gear" else 214), fill=mix(ring, "#FFFFFF", .5))
                d.polygon(outline("circle" if kind == "gear" else kind, 188 if kind != "gear" else 176), fill=rgb("#33363F"))
            made[f"{kind}_{level}"] = step
    made["award"] = lambda d: rosette(d, c, c, big / 2 / AWARD, "gold")
    solid = {name: draw(lambda d, n=name: d.polygon(outline(n.split("_")[0], 254 if n != "award" else 254 / AWARD), fill="white")) for name in made}
    return {name: (draw(paint), solid[name]) for name, paint in made.items()}


def title(w, frame):
    im = Image.new("RGBA", (round(w * SHEET) + 20, round(1.2 * SHEET) + 6))
    ribbon(ImageDraw.Draw(im), 10, 0, im.width - 20, round(1.2 * SHEET), frame)
    return im


def bands(im, colors):
    """A sky in flat steps, with a dithered row between them."""
    d = ImageDraw.Draw(im)
    n = 3 * len(colors)
    for i in range(n):
        t = i / (n - 1) * (len(colors) - 1)
        k = min(int(t), len(colors) - 2)
        color = mix(colors[k], colors[k + 1], t - k)
        y1, y2 = im.height * i // n, im.height * (i + 1) // n
        d.rectangle([0, y1, im.width, y2], fill=color)
        for x in range(0, im.width, 2):
            if i:
                d.point([(x, y1 - 1), (x + 1, y1 - 2 if x % 4 else y1 - 1)], fill=color)
    return d


def cloud(d, x, y, s, colors):
    """A puffy cloud: a shaded body, a lit middle and a bright top, all from the same round puffs on a soft base."""
    rng = random.Random(round(x * 31 + y * 17))
    s *= 1.15
    n = rng.randrange(4, 7)
    puffs = []
    for i in range(n):
        t = i / (n - 1) * 2 - 1  # -1 on the left to 1 on the right
        r = s * (1.15 - .6 * abs(t) ** 1.5) * rng.uniform(.85, 1.2)
        puffs.append((x + t * s * n * .38, y - r * .6 * (1 - abs(t)) - r * .1 + s * .15 * abs(t), r))
    base = y + s * .3
    shade, body, light, rim = colors

    def blob(color, dx, dy, k):
        for px, py, r in puffs:
            r *= k
            left, right = px + dx - r, px + dx + r
            for row in range(int(py + dy - r), int(py + dy + r) + 1):
                # The lower half is squashed, which gives the flat but rounded bottom.
                v = (row - py - dy) / r
                if row > base + dy * .5:
                    v = min(1, v + (row - base - dy * .5) / (s * .5))
                half = r * math.sqrt(max(0, 1 - v * v))
                if half >= 1:
                    d.line([px + dx - half, row, px + dx + half, row], fill=color)

    blob(shade, 0, s * .1, 1.0)
    blob(body, 0, 0, 1.0)
    blob(light, -s * .06, -s * .2, .9)
    blob(rim, -s * .1, -s * .42, .76)


def sun(im, x, y, r, core, glow):
    """A sun with a soft glow in rings and slim rays, long and short by turns."""
    for k, alpha in ((3.6, 14), (3.0, 16), (2.45, 20), (1.95, 28), (1.5, 44)):
        ring = Image.new("RGBA", im.size)
        ImageDraw.Draw(ring).ellipse([x - r * k, y - r * k, x + r * k, y + r * k], fill=rgb(core, alpha))
        im.alpha_composite(ring)
    d = ImageDraw.Draw(im)
    for i in range(16):
        a = i * math.tau / 16 + .1
        c, t = math.cos(a), math.sin(a)
        near, far, half = r * 1.22, r * (1.75 if i % 2 else 2.15), r * .1
        d.polygon([(x + c * near - t * half, y + t * near + c * half), (x + c * far, y + t * far),
                   (x + c * near + t * half, y + t * near - c * half)], fill=mix(glow, core, .45))
    d.ellipse([x - r, y - r, x + r, y + r], fill=rgb(glow))
    d.ellipse([x - r * .88, y - r * .88, x + r * .88, y + r * .88], fill=mix(glow, core, .55))
    d.ellipse([x - r * .82, y - r * .86, x + r * .62, y + r * .58], fill=rgb(core))
    d.ellipse([x - r * .55, y - r * .6, x + r * .05, y], fill=mix(core, "#FFFFFF", .7))


def hill(d, im, base, height, color, rng):
    p, q = rng.uniform(0, 6), rng.uniform(.012, .022)
    tops = [min(im.height - 1, round(base - height * (math.sin(x * q + p) + .4 * math.sin(x * q * 2.7 + p)) / 1.4)) for x in range(im.width)]
    for x, y in enumerate(tops):
        d.line([x, y, x, im.height], fill=color)
    return tops


def shine(im, x, y, r, color, alpha=30):
    """A soft glow in rings."""
    size = int(r * 2) + 2
    for k in (1, .72, .46):
        ring = Image.new("RGBA", (size, size))
        ImageDraw.Draw(ring).ellipse([r - r * k, r - r * k, r + r * k, r + r * k], fill=rgb(color, alpha))
        px, py = round(x - r), round(y - r)
        cut = (max(0, -px), max(0, -py), min(size, im.width - px), min(size, im.height - py))
        if cut[2] > cut[0] and cut[3] > cut[1]:
            im.alpha_composite(ring.crop(cut), (max(0, px), max(0, py)))


def ball(d, x, y, r, dark, body, light, squash=1.0):
    """Something round, lit from the top left."""
    for color, dx, dy, k in ((dark, 0, 0, 1), (body, -.08, -.1, .86), (light, -.26, -.3, .46)):
        d.ellipse([x + (dx - k) * r, y + (dy - k) * r * squash, x + (dx + k) * r, y + (dy + k) * r * squash], fill=color)


def gear(d, x, y, r, color, back, turn=0.0):
    """A cast gear: a shadow, a dark edge, a lit face, round holes and a bolted hub."""
    dark, light, deep = mix(color, "#1D1014", .55), mix(color, "#FFD9A0", .4), mix(color, "#1D1014", .3)
    teeth = max(8, round(r / 3.6))

    def body(dx, dy, grow, fill):
        points = []
        for i in range(teeth):
            for part, k in ((-.30, .86), (-.19, 1.12), (.19, 1.12), (.30, .86)):
                a = turn + (i + part) * math.tau / teeth
                points.append((x + dx + math.cos(a) * (r * k + grow), y + dy + math.sin(a) * (r * k + grow)))
        d.polygon(points, fill=fill)

    def disc(k, fill, dx=0.0, dy=0.0):
        d.ellipse([x + dx - r * k, y + dy - r * k, x + dx + r * k, y + dy + r * k], fill=fill)

    body(3, 4, 1, mix(back, "#120A0E", .55))
    body(0, 0, 1, dark)
    body(-.6, -.8, 0, light)
    body(.6, .8, -.6, rgb(color))
    disc(.80, deep)
    disc(.77, rgb(color), .5, .7)
    holes = 5 if r > 30 else 4
    for i in range(holes):
        a = turn + (i + .5) * math.tau / holes
        hx, hy, k = x + math.cos(a) * r * .5, y + math.sin(a) * r * .5, r * (.17 if holes == 5 else .19)
        d.ellipse([hx - k, hy - k, hx + k, hy + k], fill=light)
        d.ellipse([hx - k, hy - k, hx + k - 1, hy + k - 1], fill=dark)
        d.ellipse([hx - k + 2, hy - k + 2, hx + k - 1, hy + k - 1], fill=rgb(back))
    disc(.27, dark, .6, .8)
    disc(.25, light)
    disc(.22, rgb(color), .5, .6)
    disc(.09, dark)
    if r > 26:
        for i in range(holes):
            a = turn + i * math.tau / holes
            bx, by = x + math.cos(a) * r * .66, y + math.sin(a) * r * .66
            d.rectangle([bx - 1, by - 1, bx + 1, by + 1], fill=dark)
            d.point((bx - 1, by - 1), fill=light)


def pipe(d, x1, y1, x2, y2, wide, color):
    """A straight copper pipe with a lit side and a collar at each end and every so often."""
    flat = abs(x2 - x1) > abs(y2 - y1)
    tones = [mix(color, "#1D1014", .6), mix(color, "#FFE3C0", .12), mix(color, "#FFE3C0", .5), rgb(color), rgb(color),
             mix(color, "#1D1014", .25), mix(color, "#1D1014", .6)]

    def strip(a, b, w):
        for i in range(-w, w + 1):
            tone = tones[min(len(tones) - 1, (i + w) * len(tones) // (2 * w + 1))]
            d.line([a, y1 + i, b, y1 + i] if flat else [x1 + i, a, x1 + i, b], fill=tone)

    a, b = sorted((x1, x2) if flat else (y1, y2))
    strip(a, b, wide)
    for at in range(int(a) + 20, int(b), 74):
        strip(at, at + 6, wide + 2)


def pine(d, x, y, tall, color, light):
    """A pine with ragged layers and a lit left side."""
    d.rectangle([x - 1, y - 3, x + 1, y + 3], fill=mix(color, "#0B0D1E", .4))
    layers = max(3, round(tall / 8))
    for k in range(layers):
        top, half = y - tall + k * tall * .82 / layers, tall * (.1 + .23 * (k + 1) / layers)
        low = top + tall * 1.35 / layers
        d.polygon([(x, top), (x - half, low), (x - half * .45, low - 1), (x, low + 1), (x + half * .5, low - 1), (x + half, low)], fill=color)
        d.polygon([(x, top), (x - half, low), (x - half * .4, low - 2)], fill=light)


def moon(im, x, y, r):
    shine(im, x, y, r * 2.7, "#CFD6FF", 16)
    d = ImageDraw.Draw(im)
    face = Image.new("RGBA", (int(r * 2) + 1,) * 2)
    f = ImageDraw.Draw(face)
    f.ellipse([0, 0, r * 2, r * 2], fill=rgb("#C9C3B4"))
    f.ellipse([-r * .16, -r * .14, r * 1.84, r * 1.86], fill=rgb("#EAE4CB"))
    f.ellipse([-r * .34, -r * .32, r * 1.55, r * 1.57], fill=rgb("#FBF6DF"))
    for dx, dy, k in ((.62, .62, .3), (1.22, .86, .22), (.78, 1.34, .24), (1.3, 1.42, .13), (1.16, .36, .11), (.32, 1.04, .1)):
        f.ellipse([(dx - k) * r, (dy - k) * r, (dx + k) * r, (dy + k) * r], fill=rgb("#FFFFF2"))
        f.ellipse([(dx - k) * r - 1, (dy - k) * r - 1, (dx + k) * r - 1, (dy + k) * r - 1], fill=rgb("#CFC7AC"))
        f.ellipse([(dx - k * .7) * r, (dy - k * .7) * r, (dx + k * .8) * r - 1, (dy + k * .8) * r - 1], fill=rgb("#DDD6BC"))
    mask = Image.new("L", face.size)
    ImageDraw.Draw(mask).ellipse([0, 0, r * 2, r * 2], fill=255)
    im.paste(face, (round(x - r), round(y - r)), mask)
    return d


def coral(d, x, y, r, color, rng, kind):
    dark, light = mix(color, "#1A1240", .45), mix(color, "#FFFFFF", .4)
    if kind == "brain":
        ball(d, x, y, r, dark, rgb(color), mix(color, "#FFFFFF", .18), .8)
        for i in range(-2, 3):
            d.arc([x + i * r * .36 - r * .3, y - r * .7, x + i * r * .36 + r * .3, y + r * .5], 200, 340, fill=dark)
    elif kind == "tubes":
        for i in range(5):
            tx, top, half = x + (i - 2) * r * .42, y - r * rng.uniform(.7, 1.7), max(2, r * .17)
            d.rectangle([tx - half, top, tx + half, y + r * .4], fill=rgb(color))
            d.line([tx - half, top, tx - half, y + r * .4], fill=light)
            d.line([tx + half, top, tx + half, y + r * .4], fill=dark)
            d.ellipse([tx - half - 1, top - 2, tx + half + 1, top + 2], fill=light)
            d.ellipse([tx - half + 1, top - 1, tx + half - 1, top + 1], fill=dark)
    else:
        def branch(bx, by, a, length, wide):
            ex, ey = bx + math.cos(a) * length, by + math.sin(a) * length
            d.line([bx + 1, by + 1, ex + 1, ey + 1], fill=dark, width=wide + 1)
            d.line([bx, by, ex, ey], fill=rgb(color), width=wide)
            if length > r * .3:
                for turn in (-.5, .45):
                    branch(ex, ey, a + turn + rng.uniform(-.15, .15), length * .68, max(1, wide - 1))
            else:
                d.rectangle([ex - 1, ey - 1, ex, ey], fill=light)
        branch(x, y + r * .4, -math.pi / 2 + rng.uniform(-.15, .15), r * .75, 4)


def fish(d, x, y, r, color, way):
    dark, light = mix(color, "#0A1B3D", .4), mix(color, "#FFFFFF", .5)
    d.polygon([(x - way * r * .8, y), (x - way * r * 1.6, y - r * .6), (x - way * r * 1.4, y), (x - way * r * 1.6, y + r * .6)], fill=dark)
    d.polygon([(x - r * .3, y - r * .4), (x, y - r * .85), (x + r * .3, y - r * .4)], fill=dark)
    d.ellipse([x - r, y - r * .52, x + r, y + r * .52], fill=dark)
    d.ellipse([x - r, y - r * .52, x + r, y + r * .3], fill=rgb(color))
    d.line([x - r * .5, y - r * .3, x + r * .4, y - r * .3], fill=light)
    d.point((x + way * r * .6, y - 1), fill=rgb("#10142C"))


def leaf(d, x, y, r, a, color):
    """A leaf with a lit half and a vein."""
    c, s = math.cos(a), math.sin(a)
    side = lambda k: [(x, y)] + [(x + c * r * t - s * r * k * w, y + s * r * t + c * r * k * w) for t, w in ((.25, .22), (.55, .3), (.85, .15))] + [(x + c * r, y + s * r)]
    d.polygon(side(1), fill=mix(color, "#16240F", .35))
    d.polygon(side(-1), fill=rgb(color))
    d.line([x - c * r * .15, y - s * r * .15, x + c * r * .9, y + s * r * .9], fill=mix(color, "#F4FFD0", .45))


def bush(d, x, y, r, color, rng):
    dark, light = mix(color, "#12331F", .45), mix(color, "#E6F08A", .38)
    puffs = [(x - r * .8, y, r * .62), (x + r * .8, y, r * .66), (x, y - r * .35, r * .85)]
    for tone, dy, k in ((dark, .12, 1), (rgb(color), -.05, .9), (light, -.3, .5)):
        for px, py, pr in puffs:
            d.ellipse([px - pr * k, py + pr * dy - pr * k, px + pr * k, py + pr * dy + pr * k], fill=tone)
    if rng.random() < .5:
        berry = rgb(rng.choice(["#FF8559", "#FFD75E", "#F3A6C8"]))
        for _ in range(4):
            bx, by = x + rng.uniform(-1, 1) * r, y + rng.uniform(-.6, .3) * r
            d.rectangle([bx, by, bx + 1, by + 1], fill=berry)


def tree(d, x, y, r, color):
    d.rectangle([x - r * .14, y - r, x + r * .14, y], fill=rgb("#5E3E2A"))
    d.line([x - r * .14, y - r, x - r * .14, y], fill=rgb("#8A6240"))
    dark, light = mix(color, "#12331F", .5), mix(color, "#E6F08A", .4)
    puffs = [(-.62, -1.2, .56), (.62, -1.15, .58), (0, -1.75, .7), (0, -1.15, .66)]
    for tone, dx, dy, k in ((dark, .05, .1, 1), (rgb(color), -.05, -.04, .88), (light, -.2, -.24, .48)):
        for px, py, pr in puffs:
            cx, cy, q = x + (px + dx * pr) * r, y + (py + dy * pr) * r, pr * k * r
            d.ellipse([cx - q, cy - q, cx + q, cy + q], fill=tone)


def flower(d, x, y, color):
    d.line([x, y, x, y + 4], fill=rgb("#2B5E2E"))
    d.point((x + 1, y + 3), fill=rgb("#7DB046"))
    d.line([x - 1, y, x + 1, y], fill=rgb(color))
    d.line([x, y - 1, x, y + 1], fill=rgb(color))
    d.point((x, y), fill=rgb("#FFE9A0" if color != "#FFD75E" else "#D9822E"))


def plate(d, x, y, r, rim):
    for color, k, o in ((mix("#5C331E", "#2A1510", .5), 1.02, 3), (rgb("#C9BBA6"), 1, 0), (rgb("#F6EFE0"), .97, -.7), (rgb(rim), .84, -.3),
                        (rgb("#F6EFE0"), .77, -.3), (rgb("#CFC2AD"), .62, -.4), (rgb("#FFFBF0"), .59, .5)):
        d.ellipse([x + o - r * k, y + o - r * k, x + o + r * k, y + o + r * k], fill=color)


def apart(rng, count, W, H, sizes, gap):
    """Places that keep their distance, biggest first."""
    spots = []
    for r in sorted((rng.uniform(*sizes) for _ in range(count)), reverse=True):
        for _ in range(12):
            x, y = rng.randrange(W), rng.randrange(H)
            if all(math.hypot(x - a, y - b) > (r + c) * gap for a, b, c in spots):
                spots.append((x, y, r))
                break
    return spots


def scene(kind, w, h, seed):
    W, H = round(w * SCENE), round(h * SCENE)
    im = Image.new("RGBA", (W, H))
    rng = random.Random(seed)
    some = lambda n: range(max(3, round(W * H / 90000 * n)))
    if kind == "farm":
        d = bands(im, ["#2E6E9E", "#5FA6C4", "#A9D3C8", "#F6DFA4"])
        sun(im, W * .5, 52, 13, "#FFF3B8", "#FFC65C")
        d = ImageDraw.Draw(im)
        spread = max(1, W * H // 60000)
        for i in range(spread):  # big ones in front, small ones far off
            for size in (rng.uniform(8, 11), rng.uniform(15, 21)):
                x, y = (i + rng.random()) * W / spread, rng.uniform(.03, .42) * H
                if abs(x - W * .5) < 26 + size * 2.4 and y < 82:
                    y = 82 + size  # not in front of the sun
                cloud(d, x, y, size,
                      [rgb(c) for c in ("#8FBFD6", "#C9E4EA", "#EDF8F6", "#FFFFFF")])
        for i, c in enumerate(("#5E9A74", "#4C8A55", "#3E7A42", "#336A35")):
            tops = hill(d, im, H * (.5 + .13 * i), H * .05, rgb(c), rng)
            for _ in range(len(some(5)) if i < 3 else 0):  # trees, small ones far off
                x = rng.randrange(8, W - 8)
                tree(d, x, tops[x] + 4 + i * 2, 7 + i * 3.5, rng.choice(["#4F9448", "#5FA24A", "#3F8450"]))
            places = [(rng.randrange(4, W - 4), rng.random()) for _ in some(22)]
            for x, t in sorted(places, key=lambda p: p[1]):
                y = tops[x] + 4 + t * max(3, H * .12)
                if rng.random() < .3:
                    bush(d, x, y, 3 + i * 1.6, rng.choice(["#5BA04A", "#74AE4C", "#4A9150"]), rng)
                elif rng.random() < .5:
                    d.line([x - 2, y - 3, x, y, x + 2, y - 4], fill=mix(c, "#C8E070", .5))
                else:
                    color = rng.choice(["#FF8559", "#FFD75E", "#F3A6C8", "#FFFFFF"])
                    for _ in range(rng.randrange(1, 4)):
                        flower(d, x + rng.randrange(-6, 7), y + rng.randrange(-3, 4), color)
    elif kind == "table":
        d = ImageDraw.Draw(im)
        for i, y in enumerate(range(0, H, 34)):
            base = mix("#8A5433", "#6E3F26", rng.random())
            d.rectangle([0, y, W, y + 33], fill=base)
            for _ in range(W // 14):
                x, l, yy = rng.randrange(W), rng.randrange(12, 60), y + rng.randrange(4, 31)
                d.line([x, yy, x + l, yy], fill=mix("#5C331E", "#A4683F", rng.random()))
            d.line([0, y, W, y], fill=rgb("#B07748"))
            d.line([0, y + 33, W, y + 33], fill=rgb("#3F2214"))
            x = rng.randrange(W)
            d.line([x, y, x, y + 33], fill=rgb("#3F2214"))
        for _ in some(7):  # knots in the wood
            x, y = rng.randrange(W), rng.randrange(H // 34 + 1) * 34 + 17
            for k, color in ((9, "#5C331E"), (7, "#8A5433"), (5, "#5C331E"), (3, "#3F2214")):
                d.ellipse([x - k * 1.5, y - k, x + k * 1.5, y + k], fill=rgb(color))
        for x, y, r in apart(rng, len(some(9)), W, H, (17, 30), 1.7):
            if rng.random() < .55:
                plate(d, x, y, r, rng.choice(["#6FA9C9", "#E58C6C", "#7DB08A"]))
                for side, tall in ((-1, .8), (1, .85)):  # fork and knife
                    fx = x + side * (r + 7)
                    d.line([fx + 2, y - r * tall + 2, fx + 2, y + r * tall + 2], fill=rgb("#3F2214"), width=2)
                    d.line([fx, y - r * tall, fx, y + r * tall], fill=rgb("#D5DADF"), width=2)
                    if side < 0:
                        for dx in (-3, 0, 3):
                            d.line([fx + dx, y - r * tall - 5, fx + dx, y - r * tall + 3], fill=rgb("#D5DADF"))
                        d.line([fx - 3, y - r * tall + 4, fx + 3, y - r * tall + 4], fill=rgb("#D5DADF"))
                    else:
                        d.polygon([(fx, y - r * tall - 6), (fx + 4, y - r * tall + 2), (fx + 3, y), (fx, y)], fill=rgb("#EEF2F5"))
            else:
                a = rng.uniform(0, math.tau)  # a sprig of herbs
                for t in range(4):
                    bx, by = x + math.cos(a) * r * .3 * t, y + math.sin(a) * r * .3 * t
                    for turn in (-.9, .9):
                        leaf(d, bx + 1, by + 1, r * (.62 - .08 * t), a + turn, rng.choice(["#6E9A45", "#5C8A3E"]))
                leaf(d, x + math.cos(a) * r, y + math.sin(a) * r, r * .5, a, "#7DAA4E")
        for x, y, r in apart(rng, len(some(4)), W, H, (16, 28), 2):  # flour
            for _ in range(int(r * 7)):
                a, k = rng.uniform(0, math.tau), r * abs(rng.gauss(0, .5))
                d.point((x + math.cos(a) * k * 1.4, y + math.sin(a) * k), fill=rgb(rng.choice(["#F7EBD3", "#E2CBA6"])))
        for _ in some(120):
            x, y = rng.randrange(W), rng.randrange(H)
            d.rectangle([x, y, x + 1, y + 1], fill=rgb(rng.choice(["#F2D9A6", "#D9A566", "#FFF3DC"])))
    elif kind == "sea":
        d = bands(im, ["#2FA3B8", "#1C6F9C", "#144A7C", "#0D2A57", "#0A1B3D"])
        light = Image.new("RGBA", im.size)
        l = ImageDraw.Draw(light)
        for i in range(max(4, W // 90)):
            x = i * 90 + rng.randrange(40)
            l.polygon([(x, 0), (x + 26, 0), (x - 50, H * .75), (x - 110, H * .75)], fill=(190, 240, 240, 26))
        im.alpha_composite(light)
        for c, y0, high in (("#14477A", .8, .05), ("#103A66", .88, .05)):  # far reefs
            hill(d, im, H * y0, H * high, rgb(c), rng)
        for x, y, r in apart(rng, len(some(5)), W, round(H * .7), (6, 12), 6):  # small schools of fish
            color, way = rng.choice(["#F2A14E", "#5FC4D0", "#F0C95A", "#E77F8E"]), rng.choice((-1, 1))
            for _ in range(rng.randrange(1, 5)):
                fish(d, x + rng.uniform(-3, 3) * r, y + rng.uniform(-2, 2) * r, r * rng.uniform(.6, 1), color, way)
        for _ in some(13):  # kelp with leaves
            x, top, r = rng.randrange(W), H * (1 - rng.uniform(.16, .42)), rng.uniform(7, 11)
            c = rng.choice(["#1F6E63", "#2A8068", "#1A5C66"])
            sway = lambda y: x + math.sin(y * .05 + x) * 5
            for n, y in enumerate(range(H, int(top), -9)):
                d.line([sway(y), y, sway(y - 9), y - 9], fill=mix(c, "#0A1B3D", .3), width=2)
                leaf(d, sway(y), y, r * 1.35, -math.pi / 2 + (.75 if n % 2 else -.75), c)
            leaf(d, sway(top), top + 3, r, -math.pi / 2, c)
        floor = hill(d, im, H - 13, 5, rgb("#B89B6E"), rng)
        for x, y in enumerate(floor):
            d.line([x, y, x, y + 1], fill=rgb("#E6CF9C"))
            if rng.random() < .3:
                d.point((x, rng.randrange(y, H) if y < H else y), fill=rgb(rng.choice(["#8F7550", "#E6CF9C"])))
        for _ in some(5):
            x, r = rng.randrange(W), rng.uniform(7, 15)
            ball(d, x, floor[x] + r * .2, r, rgb("#26375C"), rgb("#41557E"), rgb("#6C82A8"), .75)
        for _ in some(15):
            x, r = rng.randrange(W), rng.uniform(10, 19)
            coral(d, x, floor[x] - r * .2, r, rng.choice(["#E0607E", "#F08A5D", "#B05BC4", "#F2C14E"]), rng, rng.choice(["brain", "tubes", "branch", "branch"]))
        for x, y, _ in apart(rng, len(some(12)), W, round(H * .9), (5, 9), 4):  # bubbles rise in little groups
            for k in range(rng.randrange(2, 6)):
                bx, by, r = x + rng.uniform(-5, 5), y - k * 9, rng.choice([1, 2, 3, 4]) * (1 - k * .1)
                d.ellipse([bx - r, by - r, bx + r, by + r], outline=rgb("#8FD9E0"))
                if r > 2:
                    d.point([(bx - r * .4, by - r * .5), (bx - r * .4 + 1, by - r * .5)], fill=rgb("#F2FFFF"))
    elif kind == "workshop":
        d = bands(im, ["#4A3340", "#5B3B38", "#6E4732", "#4B2F2A"])
        for y in range(0, H, 24):  # brick wall
            for x in range(-(y // 24 % 2) * 24, W, 48):
                t = rng.random()
                c = mix("#5B392F", "#7C503C", t * .6 + (.4 if rng.random() < .25 else 0))
                d.rectangle([x + 1, y + 1, x + 46, y + 22], fill=c)
                d.line([x + 1, y + 1, x + 46, y + 1], fill=mix("#7C503C", "#A8755A", t * .7))
                d.line([x + 1, y + 22, x + 46, y + 22], fill=rgb("#472B28"))
                for _ in range(3):
                    bx, by = x + rng.randrange(4, 43), y + rng.randrange(4, 20)
                    d.line([bx, by, bx + 2, by], fill=mix("#4B2F2A", "#8A5B45", rng.random()))
        for i in range(max(1, W // 330)):  # pipes along the wall
            x = round((i + rng.uniform(.15, .85)) * W / max(1, W // 330))
            pipe(d, x, 0, x, H, 5, "#A8623C")
        for i in range(max(1, H // 300)):
            y = round((i + rng.uniform(.15, .85)) * H / max(1, H // 300))
            pipe(d, 0, y, W, y, 4, "#7E6A5C")
        for x, y, r in apart(rng, len(some(7)), W, H, (24, 62), 1.35):
            turn, back = rng.uniform(0, 1), "#50332D"
            color = rng.choice(["#A06F38", "#8C5A36", "#B07F3E", "#7F6660"])
            a, small = rng.uniform(0, math.tau), r * rng.uniform(.4, .6)  # a smaller one beside it, tooth to tooth
            gear(d, x + math.cos(a) * (r + small) * 1.02, y + math.sin(a) * (r + small) * 1.02, small, rng.choice(["#C08E45", "#8E7770"]), back, turn + .2)
            gear(d, x, y, r, color, back, turn)
        for _ in some(16):
            x, y = rng.randrange(W), rng.randrange(H)
            shine(im, x, y, 5, "#FFB84D", 22)
            d.rectangle([x, y, x + 1, y + 1], fill=rgb("#FFE3A0"))
    elif kind == "sky":
        d = bands(im, ["#2B4C8C", "#4A7DBE", "#8BB8DE", "#F3C9A5", "#F7A98A"])
        sun(im, W * .5, 52, 14, "#FFF6D2", "#FFD27A")
        d = ImageDraw.Draw(im)
        spots = [(W * .5, 52, 12)]  # the sun
        for _ in some(60):  # spread out, so that the sky stays open between them
            x, y, size = rng.randrange(W), rng.randrange(H), rng.choice((9, 12, 17, 24)) * rng.uniform(.9, 1.15)
            if all(abs(x - a) > (size + b) * 2.4 or abs(y - c) > (size + b) * 1.15 for a, c, b in spots):
                spots.append((x, y, size))
        for x, y, size in spots[1:]:
            t = y / H
            cloud(d, x, y, size, [mix(a, b, t) for a, b in (
                ("#6E95C9", "#D98F8C"), ("#B5CFEA", "#F6BFA8"), ("#DCEAF8", "#FFDCC4"), ("#FFFFFF", "#FFF4E2"))])
    elif kind == "nether":
        d = bands(im, ["#2A0E14", "#4B1418", "#6E1D1A", "#A33A1C", "#E0742A"])
        for _ in some(4):  # glowstone hanging from the roof
            x, y = rng.randrange(W), rng.randrange(10, 34)
            shine(im, x, y, 32, "#FFC25C", 15)
            for _ in range(9):
                bx, by = x + rng.randrange(-13, 10), y - rng.randrange(0, 22)
                d.rectangle([bx, by, bx + 7, by + 7], fill=rgb(rng.choice(["#E0A24A", "#F6CC74", "#B9773A"])))
                d.line([bx, by, bx + 7, by], fill=rgb("#FFEDB0"))
        for _ in some(22):
            x, l, half = rng.randrange(W), rng.randrange(16, 70), rng.randrange(6, 13)
            d.polygon([(x - half, 0), (x + half, 0), (x + half * .4, l * .5), (x + 1, l), (x - half * .5, l * .45)], fill=rgb("#1C080D"))
            d.polygon([(x - half, 0), (x - half * .2, 0), (x + 1, l), (x - half * .5, l * .45)], fill=rgb("#4A1C20"))
        for x, y, r in apart(rng, len(some(9)), W, round(H * .56), (12, 26), 2.6):  # floating rocks
            if y < 90:
                continue
            for color, k in (("#250A10", 1), ("#451419", .82)):
                d.polygon([(x - r * 1.5 * k, y), (x + r * 1.5 * k, y), (x + r * 1.1 * k, y + r * .45 * k), (x + r * .5 * k, y + r * .5 * k), (x + r * .2 * k, y + r * 1.1 * k),
                           (x - r * .35 * k, y + r * .55 * k), (x - r * k, y + r * .6 * k)], fill=rgb(color))
            d.rectangle([x - r * 1.5, y - 3, x + r * 1.5, y], fill=rgb("#8E2430"))
            d.line([x - r * 1.5, y - 3, x + r * 1.5, y - 3], fill=rgb("#D0483F"))
            for k in range(-3, 4):  # roots and vines
                vx, long = x + k * r * .4, rng.uniform(2, r * .6)
                d.line([vx, y, vx, y + long], fill=rgb("#B5303A"))
            if rng.random() < .4:
                fx = x + r * rng.uniform(-.8, .8)
                shine(im, fx, y + r * .8, r, "#FF7A2A", 20)
                d.rectangle([fx - 2, y - 3, fx + 2, y + r * 1.7], fill=rgb("#FF8A2A"))
                d.line([fx - 1, y - 3, fx - 1, y + r * 1.4], fill=rgb("#FFD75E"))
        for i, c in enumerate(("#5A1B1D", "#40131A", "#290C13")):
            tops = hill(d, im, H * (.62 + .13 * i), min(26, H * .08), rgb(c), rng)
            for x, y in enumerate(tops):
                d.line([x, y, x, y + 1 + (x // 5 % 3 == 0)], fill=mix(c, "#E0603A", .45))
            for _ in some(7):  # netherrack cracks
                x = rng.randrange(6, W - 20)
                y = tops[x] + rng.randrange(10, max(12, round(H * .12)))
                d.line([x, y, x + 5, y + 2, x + 9, y, x + 15, y + 3], fill=mix(c, "#120408", .5))
            for _ in range(max(1, min(4, len(some(3 - i))) if i < 2 else 1)):  # lava falls into a pool
                x, wide = rng.randrange(14, W - 14), rng.randrange(4, 8) + i * 2
                y, end = tops[x], min(H - 3, tops[x] + min(54, round(H * .11)))
                shine(im, x, (y + end) / 2, (end - y) * .75, "#FF7A2A", 22)
                for color, k in (("#C93F1A", 1), ("#FF8A2A", .72), ("#FFC548", .34)):
                    d.rectangle([x - wide * k, y, x + wide * k, end], fill=rgb(color))
                    d.ellipse([x - wide * 3 * k, end - 5 * k, x + wide * 3 * k, end + 5 * k], fill=rgb(color))
                for _ in range(5):
                    yy = rng.randrange(y, end)
                    d.line([x - wide * .3, yy, x - wide * .3, yy + 5], fill=rgb("#FFF0A8"))
            for _ in some(5):  # giant fungus, crimson and warped
                x, r = rng.randrange(10, W - 10), 7 + i * 3
                y, cap = tops[x] + 3, rng.choice(["#B5303A", "#C23B34", "#1F8C82"])
                stem = mix(cap, "#200810", .55)
                d.rectangle([x - r * .16, y - r * 2, x + r * .2, y], fill=stem)
                d.pieslice([x - r, y - r * 2.9, x + r, y - r * 1.2], 180, 360, fill=mix(cap, "#200810", .35))
                d.pieslice([x - r, y - r * 2.9, x + r * .7, y - r * 1.3], 180, 360, fill=rgb(cap))
                d.rectangle([x - r, y - r * 2.05, x - r * .7, y - r * 1.75], fill=rgb(cap))
                d.rectangle([x + r * .6, y - r * 2.05, x + r, y - r * 1.6], fill=mix(cap, "#200810", .35))
                for dx, dy in ((-.5, 2.35), (.1, 2.6), (.4, 2.25)):
                    d.rectangle([x + dx * r, y - dy * r, x + dx * r + 1, y - dy * r + 1], fill=rgb("#FFB45A"))
        for _ in some(45):  # embers
            x, y = rng.randrange(W), rng.randrange(H)
            if rng.random() < .3:
                shine(im, x, y, 5, "#FF7A2A", 40)
            d.rectangle([x, y, x + 1, y + 1], fill=rgb(rng.choice(["#FFB13D", "#FF6B2E", "#FFE08A"])))
    elif kind == "night":
        d = bands(im, ["#141B3F", "#26306A", "#4A4A8F", "#8A62A0", "#E08A7A"])
        for _ in some(130):
            x, y = rng.randrange(W), rng.randrange(int(H * .75))
            d.point((x, y), fill=rgb(rng.choice(["#FFFFFF", "#FFE9A0", "#B9C6FF"])))
            if rng.random() < .15:
                d.point([(x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)], fill=rgb("#C9D3FF"))
        for _ in range(max(1, W // 500)):  # shooting stars
            x, y = rng.randrange(W // 3, W), rng.randrange(12, max(14, int(H * .3)))
            for k in range(26):
                d.point((x + k, y - k // 2), fill=mix("#FFFFFF", "#33407C", k / 26))
        d = moon(im, W * .12 + 30, max(44, H * .07 + 27), 29)
        for _ in some(5):  # thin clouds in the last light
            x, y, size = rng.randrange(W), H * rng.uniform(.3, .52), rng.uniform(7, 13)
            cloud(d, x, y, size, [rgb(c) for c in ("#3C3C7C", "#4F4A90", "#665A9E", "#8670AA")])
        for layer, (c, snow) in enumerate((("#5B5390", "#B9A6CC"), ("#4A477F", "#8D83B4"))):  # mountains
            x, base = -rng.randrange(60), H * (.66 + .06 * layer)
            while x < W:
                half, tall = rng.randrange(46, 92), min(H * .2, rng.randrange(44, 92))
                top = base - tall
                d.polygon([(x, base), (x + half, top), (x + half * 2, base)], fill=rgb(c))
                d.polygon([(x + half, top), (x + half * 2, base), (x + half * 1.25, base), (x + half * 1.1, top + tall * .4)], fill=mix(c, "#1B2142", .35))
                k = .3
                d.polygon([(x + half, top), (x + half * (1 - k), top + tall * k), (x + half * .85, top + tall * k * .75), (x + half * .97, top + tall * k * 1.15),
                           (x + half * 1.08, top + tall * k * .7), (x + half * (1 + k), top + tall * k)], fill=rgb(snow))
                x += round(half * rng.uniform(.9, 1.5))
            d.rectangle([0, base, W, H], fill=rgb(c))
        for i, c in enumerate(("#38376B", "#2A2D58", "#1D2347")):
            tops = hill(d, im, H * (.74 + .09 * i), H * .05, rgb(c), rng)
            for x, y in enumerate(tops):
                d.point((x, y), fill=mix(c, "#A79AD0", .35))
            for _ in some(13):
                x = rng.randrange(8, W - 8)
                pine(d, x, tops[x] + rng.randrange(2, 8), rng.uniform(16, 26) + i * 7, mix(c, "#10142C", .25), mix(c, "#8C8FD0", .3))
            for _ in some(6):  # fireflies
                x = rng.randrange(W)
                y = tops[x] + rng.randrange(-6, max(6, round(H * .08)))
                shine(im, x, y, 5, "#FFE27A", 34)
                d.rectangle([x, y, x + 1, y + 1], fill=rgb("#FFF3B0"))
    else:
        raise ValueError(f"no background called {kind}")
    return im.convert("RGB").quantize(96, dither=Image.Dither.NONE)
