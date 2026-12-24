#!/usr/bin/env python3
"""Builds neoplex-names.jar, the player-side jar that renames things from other mods.

    python3 -I build.py <output jar>

Wine "years" are called Vintages.
"""
import json
import sys
import zipfile

VERSION = "1.0.0"
NAMES = {
    "vinery": {
        "tooltip.vinery.age": "Vintage %s",
        "tooltip.vinery.next_upgrade": "Days until fully aged: %s",
        "hud.vinery.wine.age": "Vintage %s",
        "advancement.vinery.vintage_perfection.desc": "Obtain a bottle of Miss Lilitus Wine at Vintage 15.",
    },
}
LANGUAGES = ["en_us", "en_gb", "en_ca", "en_au", "en_nz"]
TOML = f'''modLoader = "lowcodefml"
loaderVersion = "[1,)"
license = "MIT"

[[mods]]
modId = "neoplexnames"
version = "{VERSION}"
displayName = "Neoplex Names"
description = "Names for things from other mods."

[[dependencies.neoplexnames]]
modId = "vinery"
type = "optional"
versionRange = "*"
ordering = "AFTER"
side = "BOTH"
'''


def main(output):
    with zipfile.ZipFile(output, "w") as z:
        def add(name, text):
            z.writestr(zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0)), text, zipfile.ZIP_DEFLATED)
        add("META-INF/neoforge.mods.toml", TOML)
        add("pack.mcmeta", json.dumps({"pack": {"pack_format": 34, "description": "Neoplex Names"}}))
        for mod, names in NAMES.items():
            for language in LANGUAGES:
                add(f"assets/{mod}/lang/{language}.json", json.dumps(names, indent=2) + "\n")


if __name__ == "__main__":
    main(*sys.argv[1:])
