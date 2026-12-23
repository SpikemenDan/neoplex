"""Draws icon.png and icon128.png. Run: python3 assets/icon.py (needs Pillow)."""
import os
from PIL import Image, ImageDraw, ImageFont
HERE = os.path.dirname(os.path.abspath(__file__))
S = 1024
im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
d = ImageDraw.Draw(im)
d.rounded_rectangle([64, 64, S - 64, S - 64], 170, fill=(230, 159, 0))
d.text((S // 2, S // 2), "N", font=ImageFont.truetype(f"{HERE}/Bungee-Regular.ttf", 700), fill="white", anchor="mm")
for name, n in (("icon", 512), ("icon128", 128)):
    im.resize((n, n), Image.LANCZOS).save(f"{HERE}/{name}.png")
