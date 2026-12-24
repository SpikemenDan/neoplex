#!/usr/bin/env python3
"""Sorts every collection item into a difficulty from 1 (easy) to 5 (legendary), and writes difficulty.tsv.

    python3 -B difficulty.py <folder with mod jars> <Minecraft server jar> <base values CSV from /ppadmin values export>

An item is as hard as its longest chain of steps, its hardest ingredient (RAW) and its value.
Items that can't be crafted start at their collection's level (FOUND). FIXED has the last word.
Run it again after changing the collections or a mod's version.
"""
import collections
import csv
import io
import json
import re
import sys
import zipfile
from pathlib import Path

from food_collections import COLLECTIONS
from more_collections import MORE_COLLECTIONS

STEPS = [(4, 1), (6, 2), (8, 3), (99, 4)]  # up to this many crafting steps: this difficulty
VALUES = [(1000, 5), (100, 4), (24, 3), (8, 2)]  # worth at least this much base value: at least this difficulty

# Ingredients that are hard to get, wherever they are used.
RAW = {"minecraft:" + k: v for v, names in {
    2: "ender_pearl diamond slime_ball emerald phantom_membrane rabbit_foot turtle_scute obsidian",
    3: "blaze_rod blaze_powder ghast_tear nether_wart magma_cream wither_skeleton_skull chorus_fruit prismarine_shard "
       "prismarine_crystals sponge wet_sponge breeze_rod nautilus_shell end_stone crying_obsidian",
    4: "shulker_shell netherite_scrap ancient_debris echo_shard heart_of_the_sea totem_of_undying enchanted_golden_apple "
       "dragon_breath trident heavy_core netherite_upgrade_smithing_template",
    5: "nether_star elytra dragon_egg dragon_head",
}.items() for k in names.split()}
RAW["create:precision_mechanism"] = 3

FOUND = {"Every Fish": 2, "Every Little Creature": 2, "Every Mob Drop": 2, "Every Music Disc": 4,
         "Every Pottery Sherd": 3, "Every Armor Trim": 4, "Every Great Treasure": 4, "Every Outfit": 2,
         "Every Cannon and Shell": 3, "Diesel Generators": 3}
# Whole collections that are never easier, or never harder, than this.
LEAST = {"Every Nether's Delight Meal": 2, "Every End's Delight Meal": 3, "Every Miner's Delight Meal": 2,
         "Every Ocean's Delight Meal": 2, "Every Wine": 2, "Every Beer, Whiskey and Pub Meal": 2, "Every Cheese": 2,
         "Every Music Disc": 4}
MOST = {"Every Color": 1, "Create Deco: Every Brick": 1}
FIXED = {item: v for v, names in {
    3: "minecraft:torchflower minecraft:pitcher_plant aquaculture:tuna aquaculture:arapaima aquaculture:muskellunge "
       "aquaculture:pacific_halibut aquaculture:atlantic_halibut aquaculture:jellyfish aquaculture:goldfish "
       "meadow:warped_cheese_wheel meadow:amethyst_cheese_wheel oceansdelight:elder_guardian_roll "
       "oceansdelight:cooked_elder_guardian_slice oceansdelight:cabbage_wrapped_elder_guardian",
    4: "minecraft:wither_rose minecraft:end_crystal aquaculture:neptunium_ingot handson_fishing:neptunium_reel "
       "ends_delight:roasted_dragon_meat ends_delight:smoked_dragon_leg",
}.items() for item in names.split()}


def read(jars):
    recipes, tags = collections.defaultdict(list), collections.defaultdict(set)

    def results(r):
        found = r.get("result") or r.get("results") or r.get("output") or []
        for x in found if isinstance(found, list) else [found]:
            x = (x.get("id") or x.get("item")) if isinstance(x, dict) else x
            x = x.get("id") if isinstance(x, dict) else x
            if isinstance(x, str):
                yield x

    def scan(z):
        for name in z.namelist():
            if name.endswith(".jar"):
                scan(zipfile.ZipFile(io.BytesIO(z.read(name))))
                continue
            tag = re.fullmatch(r"data/([^/]+)/tags/item/(.+)\.json", name)
            if not tag and not re.fullmatch(r"data/[^/]+/recipe/.+\.json", name):
                continue
            try:
                data = json.loads(z.read(name))
            except ValueError:
                continue
            if tag:
                tags[f"{tag[1]}:{tag[2]}"] |= {v if isinstance(v, str) else v["id"] for v in data["values"]}
            elif isinstance(data, dict):
                text = json.dumps({k: v for k, v in data.items() if k not in ("result", "results", "output")})
                needs = [frozenset([i]) for i in set(re.findall(r'"(?:item|id)": "([^"#]+)"', text))]
                needs += ["#" + t for t in set(re.findall(r'"tag": "([^"]+)"', text))]
                for item in results(data):
                    recipes[item].append(needs)

    for jar in jars:
        with zipfile.ZipFile(jar) as z:
            scan(z)

    def members(tag, seen=()):
        for v in tags.get(tag, ()):
            if not v.startswith("#"):
                yield v
            elif v[1:] not in seen:
                yield from members(v[1:], (*seen, tag))

    return {item: [[frozenset(members(n[1:])) if isinstance(n, str) else n for n in r] for r in rs]
            for item, rs in recipes.items()}


def solve(recipes):
    """Fewest steps and lowest ingredient difficulty of each item. What is only unpacked from a block is raw."""
    blocks = {i for i, rs in recipes.items() if any(len(r) == 1 and any(
        any(len(b) == 1 and i in b[0] for b in recipes.get(x, ())) for x in r[0]) for r in rs)}
    known = {}

    def cost(item):
        if item in known:
            return known[item]
        if item in RAW and item != "create:precision_mechanism":
            return 0, RAW[item]
        return (0, 1) if item not in recipes else None

    changed = True
    while changed:
        changed = False
        for item, rs in recipes.items():
            for r in rs:
                parts = [min((c for c in map(cost, need) if c), default=None) if need else (0, 1) for need in r]
                if None in parts:
                    continue
                new = (1 + max((p[0] for p in parts), default=0), max([RAW.get(item, 1), *(p[1] for p in parts)]))
                if item not in known or new < known[item]:
                    known[item] = new
                    changed = True
        if not changed:  # whatever is left only comes from a loop such as wheat and hay bales, so it is raw
            for item in blocks - known.keys():
                known[item] = (0, RAW.get(item, 1))
                changed = True
                break
    return known


def main(mods, server, values):
    known = solve(read([*sorted(Path(mods).glob("*.jar")), server]))
    worth = {r["item"]: float(r["base_value"]) for r in csv.DictReader(open(values)) if r["from"] != "rarity"}
    lines = []
    for sets in [COLLECTIONS, *(s for _, s in MORE_COLLECTIONS)]:
        for title, _, _, mod, items, _ in sets:
            for item in items.split():
                item = item if ":" in item else f"{mod}:{item}"
                steps, hardest = known.get(item, (0, RAW.get(item, 1)))
                level = max(hardest, next(v for most, v in STEPS if steps <= most) if item in known else FOUND.get(title, 1),
                            next((v for least, v in VALUES if worth.get(item, 0) >= least), 1))
                level = min(max(level, LEAST.get(title, 1)), MOST.get(title, 5))
                lines.append(f"{title}\t{item}\t{FIXED.get(item, level)}\t{steps}\n")
    Path(__file__).with_name("difficulty.tsv").write_text("".join(lines), encoding="utf-8")
    print(collections.Counter(line.split("\t")[2] for line in lines))


if __name__ == "__main__":
    main(*sys.argv[1:])
