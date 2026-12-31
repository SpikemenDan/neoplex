#!/usr/bin/env python3
"""Builds neoplex-names.jar, the player-side jar that renames things from other mods and holds the quest book's look.

    python3 -I build.py <output jar>

Wine "years" are called Vintages. quests/ holds the quest book's pictures, drawn by ../farming/quests/build_quests.py,
ftb_quests_theme.txt its colors and arrows.
"""
import base64
import json
import sys
import zipfile
from pathlib import Path

VERSION = "1.2.4"
NAMES = {
    "ftbquests": {"ftbquests.task.ftbquests.checkmark": "Mark as Done"},
    "vinery": {
        "tooltip.vinery.age": "Vintage %s",
        "tooltip.vinery.next_upgrade": "Days until fully aged: %s",
        "hud.vinery.wine.age": "Vintage %s",
        "advancement.vinery.vintage_perfection.desc": "Obtain a bottle of Miss Lilitus Wine at Vintage 15.",
    },
}
# A clear 1x1 picture
EMPTY = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGNgYGBgAAAABQABh6FO1AAAAABJRU5ErkJggg==")
LANGUAGES = ["en_us", "en_gb", "en_ca", "en_au", "en_nz"]
TOML = f'''modLoader = "lowcodefml"
loaderVersion = "[1,)"
license = "MIT"

[[mods]]
modId = "neoplexnames"
version = "{VERSION}"
displayName = "Neoplex Names"
description = "Names for things from other mods, and the look of the quest book."
''' + "".join(f'''
[[dependencies.neoplexnames]]
modId = "{mod}"
type = "optional"
versionRange = "*"
ordering = "AFTER"
side = "BOTH"
''' for mod in NAMES)


def main(output):
    with zipfile.ZipFile(output, "w") as z:
        def add(name, text):
            z.writestr(zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0)), text, zipfile.ZIP_DEFLATED)
        add("META-INF/neoforge.mods.toml", TOML)
        add("pack.mcmeta", json.dumps({"pack": {"pack_format": 34, "description": "Neoplex Names"}}))
        for mod, names in NAMES.items():
            for language in LANGUAGES:
                add(f"assets/{mod}/lang/{language}.json", json.dumps(names, indent=2) + "\n")
        here = Path(__file__).parent
        add("assets/ftbquests/ftb_quests_theme.txt", (here / "ftb_quests_theme.txt").read_text())
        for picture in sorted((here / "quests").glob("*.png")):
            add(f"assets/neoplexnames/textures/quests/{picture.name}", picture.read_bytes())
        for shape in sorted((here / "quests" / "shapes").iterdir()):
            folder = f"assets/ftbquests/textures/shapes/neoplex_{shape.name}"
            for layer in ("outline", "shape"):
                add(f"{folder}/{layer}.png", (shape / f"{layer}.png").read_bytes())
                add(f"{folder}/{layer}.png.mcmeta", '{"texture": {"blur": true}}')
            add(f"{folder}/background.png", EMPTY)  # the game wants this layer too


if __name__ == "__main__":
    main(*sys.argv[1:])
