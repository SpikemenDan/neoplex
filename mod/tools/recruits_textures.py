"""Draws the panels and formation icons for the Villager Recruits screens (needs Pillow).

Everything is drawn here from coordinates; the only thing shared with the mod is where its slots and fields sit.
Run from mod/: python3 tools/recruits_textures.py
"""
from pathlib import Path
from PIL import Image, ImageDraw

OUT = Path("src/main/resources/resourcepacks/recruits_look/assets/recruits/textures/gui")
PAPER, FIELD, LINE, SLOT, HINT, SLOT_EDGE = "#f7f3ec", "#ffffff", "#e4ddd2", "#968a78", "#aaa399", "#62584a"
LIGHT, DARK, INK = "#ffb092", "#b9502c", "#1a1a1a"
CORAL = "#ff8559"


def rows(x, y, w, h, step, count):
    return [(x, y + i * step, w, h) for i in range(count)]


def slots(x, y, columns, lines):
    return [(x + 18 * c, y + 18 * r, 18, 18) for r in range(lines) for c in range(columns)]


def inventory(x, y):
    return slots(x, y, 9, 3) + slots(x, y + 58, 9, 1)


# name: (canvas size, panels, fields), each box as (x, y, width, height)
SCREENS = {
    "assassin_gui": ((256, 256), [(0, 0, 176, 84)], [(29, 29, 118, 18)]),
    "debug_gui": ((256, 256), [(0, 0, 176, 222)], slots(7, 92, 9, 2) + inventory(7, 139)),
    "gui_big": ((256, 256), [(0, 0, 195, 160)], []),
    "gui_small": ((256, 256), [(0, 0, 246, 84)], []),
    "hire_gui": ((256, 256), [(0, 0, 176, 222)], [(7, 17, 49, 71), (56, 17, 115, 71)] + inventory(7, 139)),
    "noble_villager": ((256, 256), [(0, 0, 256, 196)], [(4, 17, 87, 172), (97, 90, 152, 99)]),
    "select_player": ((256, 256), [(0, 0, 236, 66)], [(7, 15, 222, 20)]),
    "select_with_filter": ((256, 256), [(0, 0, 236, 82)], [(7, 31, 222, 20)]),
    "team/team_create_gui": ((256, 256), [(0, 0, 222, 240)], [(4, 23, 42, 74), (16, 99, 18, 18)] + inventory(30, 159)),
    "team/team_inspect": ((256, 256), [(0, 0, 236, 180)], [(7, 129, 222, 20)]),
    "team/team_inspect_gui": ((256, 256), [(0, 0, 220, 245)],
                              [(15, 7, 190, 14), (15, 21, 72, 92), (87, 21, 46, 92), (133, 21, 72, 92), (15, 113, 190, 14), (15, 126, 190, 89)]),
    "team/team_list_gui": ((256, 256), [(0, 0, 198, 245)], [(15, 7, 168, 14)] + rows(15, 21, 168, 24, 23, 9)),
    "team/team_manage_player_gui": ((256, 256), [(0, 0, 176, 222)], [(15, 8, 146, 14), (15, 22, 146, 58), (15, 79, 146, 14), (15, 93, 146, 114)]),
    "professions/blank_gui": ((256, 256), [(0, 0, 192, 222)], []),
    "professions/professions_main_gui": ((256, 256), [(0, 0, 198, 245)], [(15, 7, 168, 22)] + rows(15, 29, 168, 24, 23, 9)),
    "professions/waypoint_list_gui": ((384, 256), [(0, 0, 211, 248), (212, 57, 114, 137)],
                                      [(15, 7, 181, 28), (15, 35, 181, 22)] + rows(15, 57, 181, 18, 17, 10)),
}

# Formation icons: # is a soldier, ^ the leader in front.
ICONS = {
    "line": ["...^...", "#######", "#######"],
    "square": ["..^..", "#####", "#####", "#####", "#####"],
    "hsquare": ["..^..", "#####", "#...#", "#...#", "#####"],
    "triangle": ["...^...", "...#...", "..###..", ".#####."],
    "vform": ["...^...", "#.....#", ".#...#.", "..#.#..", "...#..."],
    "circle": ["..^..", ".###.", "#####", "#####", ".###."],
    "hcircle": ["..^..", ".###.", "#...#", "#...#", ".###."],
    "movement": [".^.", "###", "###", "###", "###"],
}

# The cavalry icons: a horse's head, alone and behind an arrow.
HORSE = ["......#.#....", ".....####....", "....######...", "...##o#####..", "..#########..", ".##########o.", "#######.####o",
         "####....####o", ".##....#####o", "......######o", ".....#######o", "....########o", "...##########", "..###########"]
ARROW = ["....@@@", ".....@@", "....@.@", "...@...", "..@....", "@@.....", "@@....."]


def bevel(draw, box, face, top_left, bottom_right):
    x, y, w, h = box
    draw.rectangle((x, y, x + w - 1, y + h - 1), fill=bottom_right)
    draw.rectangle((x, y, x + w - 2, y + h - 2), fill=top_left)
    draw.rectangle((x + 1, y + 1, x + w - 2, y + h - 2), fill=face)


def panel(draw, box):
    """Paper in a bevelled coral frame with a dark outline and cut corners."""
    x, y, w, h = box
    draw.rectangle((x + 1, y, x + w - 2, y + h - 1), fill=INK)
    draw.rectangle((x, y + 1, x + w - 1, y + h - 2), fill=INK)
    bevel(draw, (x + 1, y + 1, w - 2, h - 2), CORAL, LIGHT, DARK)
    draw.rectangle((x + 4, y + 4, x + w - 5, y + h - 5), fill=PAPER)


def field(draw, box):
    x, y, w, h = box
    if (w, h) == (18, 18):
        bevel(draw, box, SLOT, SLOT_EDGE, "#cdc3b4")
    else:
        draw.rectangle((x, y, x + w - 1, y + h - 1), fill=FIELD, outline=SLOT)


def main():
    for name, (size, panels, fields) in SCREENS.items():
        image = Image.new("RGBA", size)
        draw = ImageDraw.Draw(image)
        for box in panels:
            panel(draw, box)
        for box in fields:
            field(draw, box)
        if name == "team/team_create_gui":  # a hanging banner, to show what the lone slot is for
            draw.line((20, 101, 29, 101), fill=HINT)
            draw.line([(21, 102), (21, 114), (24, 111), (25, 111), (28, 114), (28, 102)], fill=HINT)
        save(image, name)

    for name, grid in ICONS.items():
        image = Image.new("RGBA", (21, 21))
        draw = ImageDraw.Draw(image)
        left = (21 - (len(grid[0]) * 3 - 1)) // 2
        top = (21 - (len(grid) * 3 - 1)) // 2
        for r, line in enumerate(grid):
            for c, mark in enumerate(line):
                if mark == ".":
                    continue
                x, y = left + c * 3, top + r * 3
                draw.rectangle((x, y, x + 1, y + 1), fill=CORAL if mark == "^" else INK)
        save(image, "image/" + name)

    for name, arrow in (("horse", False), ("horse_arrow", True)):
        image = Image.new("RGBA", (21, 21))
        shades = {"#": (90, 86, 80, 255), "o": (60, 57, 53, 255), "@": (255, 133, 89, 255)}
        for grid, left, top in [(HORSE, 4, 3)] + [(ARROW, 0, 12)] * arrow:
            for r, line in enumerate(grid):
                for c, mark in enumerate(line):
                    if mark in shades:
                        image.putpixel((left + c, top + r), shades[mark])
        image.putpixel((9, 6), (247, 243, 236, 255))  # the eye
        save(image, "image/group/" + name)

    # "No formation": a single dash.
    image = Image.new("RGBA", (21, 21))
    ImageDraw.Draw(image).rectangle((6, 10, 14, 11), fill=INK)
    save(image, "image/none")


def save(image, name):
    path = OUT / f"{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


if __name__ == "__main__":
    main()
