"""Paints the border glow's pattern (textures/misc/border.png): soft pixel dots that thin out upward, a brighter
band at the ground and a darker outline row under it, so the glow shows on grass, sand, snow and dark ground alike.
The colour comes from the game; this picture only sets brightness and see-through."""
import random
from PIL import Image

OUT = "src/main/resources/assets/neoplexcore/textures/misc/border.png"
R = random.Random(11)
im = Image.new("RGBA", (16, 16))
for y in range(16):           # y 0 is the top of the glow, 15 the ground
    up = (15 - y) / 15        # 0 at the ground, 1 at the top
    for x in range(16):
        if y == 15:
            px = (110, 110, 110, 255)   # darker outline on the ground: contrast on sand and snow
        elif y == 14:
            px = (255, 255, 255, 235)   # bright line just above it
        else:
            dot = (x + y * 3) % 4 == 0 and (y % 2 == 0)     # a calm, regular pixel pattern
            base = 120 * (1 - up) ** 1.4
            a = base + (110 if dot else 0) * (1 - up) ** 0.8
            px = (255, 255, 255, int(max(0, min(255, a))))
        im.putpixel((x, y), px)
im.save(OUT)
print("written", OUT)
