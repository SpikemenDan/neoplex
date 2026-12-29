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


def gear(d, x, y, r, color, hole):
    teeth = max(8, int(r / 3))
    for i in range(teeth):
        a = i * math.tau / teeth
        c, s, t = math.cos(a), math.sin(a), math.pi * r / teeth * .55
        d.polygon([(x + c * r * .85 - s * t, y + s * r * .85 + c * t), (x + c * r * 1.15 - s * t * .8, y + s * r * 1.15 + c * t * .8),
                   (x + c * r * 1.15 + s * t * .8, y + s * r * 1.15 - c * t * .8), (x + c * r * .85 + s * t, y + s * r * .85 - c * t)], fill=color)
    d.ellipse([x - r * .92, y - r * .92, x + r * .92, y + r * .92], fill=color)
    d.ellipse([x - r * .62, y - r * .62, x + r * .62, y + r * .62], fill=hole)
    for i in range(3):
        a = i * math.pi / 3 + .3
        d.line([x - math.cos(a) * r * .7, y - math.sin(a) * r * .7, x + math.cos(a) * r * .7, y + math.sin(a) * r * .7],
               fill=color, width=max(2, int(r * .16)))
    d.ellipse([x - r * .25, y - r * .25, x + r * .25, y + r * .25], fill=color)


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
            for _ in some(26):  # bushes, flowers and crops
                x = rng.randrange(4, W - 4)
                y = tops[x] + rng.randrange(2, max(3, int(H * .12)))
                r = rng.randrange(2, 4 + i)
                d.ellipse([x - r, y - r, x + r, y + r], fill=mix(c, "#B8DB5C", rng.uniform(.15, .5)))
                if rng.random() < .5:
                    d.rectangle([x, y - 1, x + 1, y], fill=rgb(rng.choice(["#FF8559", "#FFD75E", "#F3A6C8", "#FFFFFF"])))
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
        for _ in some(5):  # crumbs, plates' rings and flour
            x, y, r = rng.randrange(W), rng.randrange(H), rng.randrange(12, 26)
            d.ellipse([x - r, y - r, x + r, y + r], outline=rgb("#A4683F"), width=2)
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
        for c, y0, tall in (("#12406B", .9, .3), ("#0C2E52", .97, .2)):
            for _ in some(26):  # kelp
                x, top = rng.randrange(W), H * y0 - rng.uniform(.3, 1) * H * tall
                for y in range(int(top), H, 3):
                    dx = math.sin(y * .08 + x) * 4
                    d.ellipse([x + dx - 3, y - 2, x + dx + 3, y + 3], fill=rgb(c))
        for _ in some(20):  # coral
            x, c = rng.randrange(W), rgb(rng.choice(["#E0607E", "#F08A5D", "#B05BC4", "#F2C14E"]))
            for i in range(5):
                a = -math.pi * (i + .5) / 5
                r = rng.randrange(10, 26)
                ex, ey = x + math.cos(a) * r, H - 4 + math.sin(a) * r
                d.line([x, H, ex, ey], fill=c, width=4)
                d.ellipse([ex - 4, ey - 4, ex + 4, ey + 4], fill=c)
        for _ in some(60):
            x, y, r = rng.randrange(W), rng.randrange(H), rng.choice([1, 1, 2, 3, 4])
            d.ellipse([x - r, y - r, x + r, y + r], outline=rgb("#8FD9E0"))
    elif kind == "workshop":
        d = bands(im, ["#4A3340", "#5B3B38", "#6E4732", "#4B2F2A"])
        for y in range(0, H, 24):  # brick wall
            for x in range(-(y // 24 % 2) * 24, W, 48):
                if rng.random() < .55:
                    d.rectangle([x + 1, y + 1, x + 46, y + 22], fill=mix("#6B4334", "#855640", rng.random()))
                    d.line([x + 1, y + 1, x + 46, y + 1], fill=rgb("#96654B"))
        for _ in some(9):
            r = rng.randrange(18, 62)
            x, y = rng.randrange(W), rng.randrange(H)
            c = rng.choice(["#8A5F35", "#7A4E30", "#94683C", "#6F5148"])
            gear(d, x + 3, y + 4, r, rgb("#33201E"), rgb("#4B2F2A"))
            gear(d, x, y, r, rgb(c), rgb("#4B2F2A"))
        for _ in some(50):
            x, y = rng.randrange(W), rng.randrange(H)
            d.point([(x, y), (x + 1, y)], fill=rgb("#FFC765"))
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
        for i, c in enumerate(("#4A1519", "#350F15", "#230A10")):
            tops = hill(d, im, H * (.66 + .13 * i), H * .09, rgb(c), rng)
            for _ in some(5):
                x = rng.randrange(6, W - 6)
                d.rectangle([x, tops[x], x + 4, H], fill=rgb("#FF9A2E"))
                d.line([x + 1, tops[x], x + 1, H], fill=rgb("#FFD75E"))
        for _ in some(16):
            x, l = rng.randrange(W), rng.randrange(14, 60)
            d.polygon([(x, 0), (x + 16, 0), (x + 8, l)], fill=rgb("#1C080D"))
        for _ in some(70):
            x, y = rng.randrange(W), rng.randrange(H)
            d.rectangle([x, y, x + 1, y + 1], fill=rgb(rng.choice(["#FFB13D", "#FF6B2E", "#FFE08A"])))
    elif kind == "night":
        d = bands(im, ["#141B3F", "#26306A", "#4A4A8F", "#8A62A0", "#E08A7A"])
        for _ in some(130):
            x, y = rng.randrange(W), rng.randrange(int(H * .75))
            d.point((x, y), fill=rgb(rng.choice(["#FFFFFF", "#FFE9A0", "#B9C6FF"])))
            if rng.random() < .15:
                d.point([(x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)], fill=rgb("#C9D3FF"))
        d.ellipse([W * .12, H * .07, W * .12 + 54, H * .07 + 54], fill=rgb("#F4EFD0"))
        for dx, dy, r in ((14, 14, 6), (34, 26, 8), (18, 36, 4)):
            d.ellipse([W * .12 + dx - r, H * .07 + dy - r, W * .12 + dx + r, H * .07 + dy + r], fill=rgb("#DAD3AE"))
        for i, c in enumerate(("#4D4683", "#38376B", "#262A52", "#1B2142")):
            tops = hill(d, im, H * (.64 + .1 * i), H * .06, rgb(c), rng)
            for _ in some(12) if i > 1 else ():  # pines
                x = rng.randrange(8, W - 8)
                for k in range(4):
                    d.polygon([(x, tops[x] - 30 + k * 6), (x - 3 - k * 2, tops[x] - 20 + k * 7), (x + 3 + k * 2, tops[x] - 20 + k * 7)], fill=rgb(c))
    else:
        raise ValueError(f"no background called {kind}")
    return im.convert("RGB").quantize(64, dither=Image.Dither.NONE)
