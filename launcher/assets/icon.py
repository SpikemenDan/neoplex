"""Draws icon.png, icon128.png, server.png and the title bar icons. Run: python3 assets/icon.py (needs Pillow)."""
import os
from PIL import Image, ImageDraw, ImageFont
HERE = os.path.dirname(os.path.abspath(__file__))
S = 1024


def draw(back, letter):
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([64, 64, S - 64, S - 64], 170, fill=back)
    d.text((S // 2, S // 2), "N", font=ImageFont.truetype(f"{HERE}/../look/assets/Bungee-Regular.ttf", 700), fill=letter, anchor="mm")
    return im


player, host = draw((255, 133, 89), "white"), draw((35, 28, 23), (255, 133, 89))
for im, name, n in ((player, "icon", 512), (player, "icon128", 128), (host, "server", 512)):
    im.resize((n, n), Image.LANCZOS).save(f"{HERE}/{name}.png")
for im, name in ((player, "player64"), (host, "host64")):  # in the title bar
    im.resize((64, 64), Image.LANCZOS).save(f"{HERE}/../look/assets/{name}.png")

beta_player, beta_host = draw((47, 111, 235), "white"), draw((27, 36, 48), (90, 146, 255))
for im, name, n in ((beta_player, "icon-beta", 512), (beta_player, "icon128-beta", 128), (beta_host, "server-beta", 512)):
    im.resize((n, n), Image.LANCZOS).save(f"{HERE}/{name}.png")
for im, name in ((beta_player, "player64-beta"), (beta_host, "host64-beta")):
    im.resize((64, 64), Image.LANCZOS).save(f"{HERE}/../look/assets/{name}.png")
