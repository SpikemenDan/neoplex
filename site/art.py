"""Draws the site's pixel-art pictures: hero.png and icon.png. Run: python3 site/art.py (needs Pillow)."""
import random
from pathlib import Path
from PIL import Image, ImageDraw

OUT = Path(__file__).parent
R = random.Random(7)
W, H, B, MID = 640, 236, 8, 344          # canvas, block size, the claim border
DAY, DUSK = (126, 205, 214), (74, 26, 52)

im = Image.new("RGB", (W, H), DAY)
d = ImageDraw.Draw(im)
d.rectangle((MID, 0, W, H), fill=DUSK)

def box(x, y, w, h, c): d.rectangle((x, y, x + w - 1, y + h - 1), fill=c)
def mix(a, b, t): return tuple(round(p + (q - p) * t) for p, q in zip(a, b))
def shade(c, k): return tuple(max(0, min(255, round(v * k))) for v in c)

def block(x, y, c, n=.07, edge=True):
    """One 8px block: mottled pixels, a lit top edge and a dark bottom edge."""
    for i in range(0, B, 2):
        for j in range(0, B, 2):
            box(x + i, y + j, 2, 2, shade(c, 1 + R.uniform(-n, n)))
    if edge:
        box(x, y, B, 1, shade(c, 1.12)); box(x, y + B - 1, B, 1, shade(c, .84))

def cloud(x, y, w, c):
    box(x, y, w, 5, c); box(x + 8, y - 5, w - 22, 5, c); box(x + 4, y + 5, w - 14, 2, shade(c, .92))

# Sky: banded glow near the horizon on both sides
for i in range(9):
    y = 78 + i * 9
    box(0, y, MID, 9, mix(DAY, (214, 240, 226), i / 9))
    box(MID, y, W - MID, 9, mix(DUSK, (214, 84, 62), i / 9))
box(38, 30, 22, 22, (255, 244, 190)); box(42, 34, 14, 14, (255, 252, 226))
for x, y, w in [(84, 34, 58), (10, 84, 46), (214, 62, 52)]: cloud(x, y, w, (246, 252, 250))
box(588, 26, 18, 18, (240, 214, 200)); box(592, 30, 5, 5, (208, 172, 166)); box(599, 37, 4, 4, (208, 172, 166))
for _ in range(46):
    x, y = R.randrange(MID + 6, W), R.randrange(4, 84)
    if not (580 < x < 612 and 20 < y < 50): box(x, y, 1, 1, (238, 190, 180))

# Far hills in 4px steps
def hills(x0, x1, base, amp, c):
    h = base
    for x in range(x0, x1, 8):
        h = max(base - amp, min(base + amp, h + R.choice((-4, 0, 0, 4))))
        box(x, h, 8, H - h, c)
hills(0, MID, 138, 14, (146, 206, 184)); hills(MID, W, 132, 18, (122, 42, 60))
hills(0, MID, 156, 10, (104, 178, 136)); hills(MID, W, 154, 12, (92, 30, 52))

# Ground
GY = 184
def ground(x):
    if x < MID: return GY
    return GY + (0, 0, 8, 8, 8, 0, 0, -8, -8, 0, 8, 16, 16, 8, 0, 0, 0, 8, 8, 0)[(x - MID) // B % 20]
for x in range(0, W, B):
    g = ground(x)
    for y in range(g, H, B):
        n = (y - g) // B
        if x < MID: c = (98, 176, 74) if n == 0 else (140, 98, 66) if n < 3 else (126, 128, 132)
        else: c = (112, 58, 58) if n == 0 else (78, 42, 48) if n < 3 else (64, 50, 66)
        block(x, y, c)
        if n == 0 and x < MID:
            for i in range(0, 8, 2): box(x + i, y + 2, 2, R.choice((1, 2, 3)), (84, 158, 64))

# Town: hall, bank, house, windmill, farm, lanterns
def wall(x, y, w, h, c):
    for i in range(w):
        for j in range(h): block(x + i * B, y + j * B, c, .05)
def window(x, y, c=(255, 226, 138)):
    box(x, y, 8, 8, (84, 62, 52)); box(x + 1, y + 1, 6, 6, c); box(x + 4, y + 1, 1, 6, (84, 62, 52))
def roof(x, y, w, c):
    i = 0
    while w - 2 * i > 0:
        for k in range(w - 2 * i): block(x + (i + k) * B, y - i * B, c, .05)
        i += 1
def door(x, y): box(x, y, 8, 16, (112, 70, 44)); box(x + 1, y + 1, 6, 14, (142, 92, 58)); box(x + 5, y + 8, 1, 2, (240, 200, 110))

# government hall
wall(136, GY - 48, 10, 6, (228, 222, 206))
for i in range(0, 10, 3): box(136 + i * 8, GY - 48, 7, 48, (246, 242, 230)); box(136 + i * 8 + 5, GY - 48, 2, 48, (206, 198, 180))
roof(128, GY - 56, 12, (62, 132, 128))
door(172, GY - 16); 
for x in (148, 196): window(x, GY - 36); window(x, GY - 18)
window(172, GY - 38)
box(175, GY - 134, 2, 40, (90, 70, 60)); box(177, GY - 132, 20, 12, (232, 104, 62)); box(177, GY - 126, 20, 2, (255, 236, 200)); box(193, GY - 132, 4, 12, (206, 84, 48))
# house
wall(34, GY - 32, 7, 4, (196, 146, 94)); roof(26, GY - 40, 9, (184, 78, 58)); door(54, GY - 16); window(40, GY - 24); window(74, GY - 24)
box(78, GY - 72, 8, 24, (132, 112, 108)); box(80, GY - 82, 5, 4, (236, 246, 244)); box(84, GY - 90, 8, 4, (236, 246, 244))
# windmill
for j in range(8): block(246, GY - 8 - j * 8, (206, 188, 156), .05); block(254, GY - 8 - j * 8, (188, 170, 138), .05)
roof(238, GY - 72, 4, (62, 132, 128)); cx, cy = 254, GY - 60
for dx, dy in ((1, 1), (1, -1), (-1, 1), (-1, -1)):
    for k in range(3, 26, 2):
        box(cx + dx * k, cy + dy * k, 2, 2, (110, 76, 52))
        if k > 7: box(cx + dx * k + (2 if dx * dy > 0 else -6), cy + dy * k - 2, 6, 5, (250, 244, 226))
box(cx - 2, cy - 2, 6, 6, (214, 134, 72)); door(250, GY - 16)
# crops
for x in range(282, 330, 4): box(x, GY - 7 - R.randrange(3), 2, 9, (226, 186, 84)); box(x + 2, GY - 5, 1, 5, (150, 170, 72))
for x in range(280, 332, 8): block(x, GY, (104, 70, 50))
# trees and lanterns
def tree(x, lit=True):
    for j in range(3): block(x, GY - 8 - j * 8, (118, 82, 56))
    for i, j in [(-1, 3), (0, 3), (1, 3), (-1, 4), (0, 4), (1, 4), (0, 5)]: block(x + i * 8, GY - 8 - j * 8, (78, 154, 78))
tree(8); tree(112)
for x in (100, 228): box(x, GY - 18, 2, 18, (86, 72, 70)); box(x - 2, GY - 24, 6, 6, (255, 216, 116))

# Rogue side: ruin, fires, dead trees, outpost and cannon
def dead(x):
    g = ground(x)
    for j in range(5): block(x, g - 8 - j * 8, (58, 34, 44), .08)
    box(x - 10, g - 34, 10, 3, (58, 34, 44)); box(x - 10, g - 42, 3, 8, (58, 34, 44)); box(x + 8, g - 26, 10, 3, (58, 34, 44)); box(x + 15, g - 36, 3, 10, (58, 34, 44))
dead(384); dead(616)
def fire(x, y, s=1):
    for w, h, c in ((8, 10, (232, 92, 44)), (6, 7, (248, 156, 62)), (2, 4, (255, 232, 158))): box(x + (8 - w) // 2 * s, y - h * s, w * s, h * s, c)
for k, hh in enumerate((5, 6, 3, 2, 4, 1)):
    x = 416 + k * 8; g = ground(x)
    for j in range(hh): block(x, g - 8 - j * 8, (112, 86, 98) if (j + k) % 3 else (90, 66, 82), .09)
fire(436, ground(440) - 14); fire(468, ground(468))
base = 184
for i in range(9):
    for j in range(4):
        if (i, j) not in ((3, 0), (3, 1)): block(520 + i * 8, ground(520 + i * 8) - 8 - j * 8, (70, 44, 56), .07)
for i in (0, 2, 4, 6, 8): block(520 + i * 8, ground(520 + i * 8) - 40, (70, 44, 56), .07)
for j in range(9): block(576, 184 - 8 - j * 8, (84, 54, 64), .07); block(584, 184 - 8 - j * 8, (70, 44, 56), .07)
box(570, 104, 28, 6, (96, 62, 70)); box(582, 76, 2, 28, (50, 30, 38)); box(562, 78, 20, 14, (196, 40, 50)); box(568, 82, 3, 3, (40, 16, 26)); box(574, 82, 3, 3, (40, 16, 26)); box(569, 87, 8, 2, (40, 16, 26))
box(578, 116, 5, 8, (248, 156, 62)); box(534, 160, 6, 7, (248, 156, 62))
box(500, 136, 26, 8, (54, 52, 64)); box(496, 134, 6, 12, (76, 74, 88)); box(516, 144, 14, 8, (100, 70, 56))

# The claim border: a glowing dashed line
for y in range(0, H, 8):
    box(MID - 1, y, 2, 5, (255, 246, 214))

# Airship crossing the border
def ship(x, y):
    can, dark, light = (236, 226, 204), (198, 180, 152), (252, 246, 230)
    rows = [(34, 60), (20, 88), (10, 108), (4, 120), (0, 128), (0, 128), (4, 120), (10, 108), (20, 88), (34, 60)]
    for i, (o, w) in enumerate(rows): box(x + o, y + i * 4, w, 4, light if i < 2 else can if i < 6 else dark)
    for k in (26, 60, 94): box(x + k, y + 1, 4, 38, (224, 108, 64))
    box(x - 16, y + 6, 20, 8, (224, 108, 64)); box(x - 16, y + 26, 20, 8, (190, 84, 50)); box(x - 12, y + 16, 14, 6, dark)
    for k in (36, 60, 88): box(x + k, y + 40, 1, 12, (92, 70, 60))
    box(x + 26, y + 52, 74, 10, (148, 96, 60)); box(x + 26, y + 52, 74, 2, (184, 124, 78)); box(x + 32, y + 62, 62, 5, (112, 70, 46))
    for k in (36, 50, 64, 78): box(x + k, y + 55, 6, 4, (255, 226, 138))
    box(x + 14, y + 54, 12, 5, (118, 116, 126)); box(x + 10, y + 46, 3, 21, (206, 206, 214))
    box(x + 100, y + 54, 10, 4, (76, 74, 88))
ship(286, 42)

im.resize((W * 4, H * 4), Image.NEAREST).quantize(200, dither=0).save(OUT / "hero.png")
ic = Image.new("RGB", (16, 16), DAY); d = ImageDraw.Draw(ic)
box(8, 0, 8, 16, DUSK); box(0, 12, 8, 4, (98, 176, 74)); box(8, 12, 8, 4, (112, 58, 58))
for y in range(3, 12): box(3, y, 2, 1, (255, 255, 255)); box(11, y, 2, 1, (255, 255, 255)); box(3 + (y - 3), y, 2, 1, (255, 255, 255))
ic.resize((192, 192), Image.NEAREST).save(OUT / "icon.png")
