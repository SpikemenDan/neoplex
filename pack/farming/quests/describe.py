#!/usr/bin/env python3
"""Writes descriptions.tsv: the line under every collection item that says what it does or how to get it.

    python3 -B describe.py <folder with the server's mod jars> <Minecraft's "extra" server jar> <NeoForge's universal jar>

A line comes from descriptions.py if the item is in there, else from the mod's own description, a recipe
or a loot table. Run it again after changing the collections, the farming jar or a mod's version.
"""
import collections
import io
import json
import re
import sys
import zipfile
from pathlib import Path

from descriptions import TEXT
from food_collections import COLLECTIONS
from more_collections import MORE_COLLECTIONS

sys.path.insert(0, str(Path(__file__).parent.parent))
from build import FC, FD, ITEM_SEASONS, MERGED, REMOVED, YEAR_ROUND  # noqa: E402

LONGEST = 120  # characters
# How a recipe reads, best kind first. {} is the list of ingredients.
RECIPES = {
    "minecraft:crafting_shaped": "Craft it from {}.",
    "minecraft:crafting_shapeless": "Craft it from {}.",
    "crafting_shaped": "Craft it from {}.",
    "sophisticatedbackpacks:basic_backpack": "Craft it from {}.",
    "sophisticatedbackpacks:backpack_upgrade": "Craft it from {}.",
    "sophisticatedcore:upgrade_next_tier": "Craft it from {}.",
    "sophisticatedbackpacks:sleeping_upgrade": "Craft it from {}.",
    "xercapaint:crafting_tagless_shaped": "Craft it from {}.",
    "brewery:patterned_carpet": "Craft it from {}.",
    "farmersdelight:cooking": "Cook it in a Cooking Pot with {}.",
    "farm_and_charm:stove": "Bake it on a kitchen stove with {}.",
    "farm_and_charm:roaster": "Roast it in a Roaster with {}.",
    "farm_and_charm:crafting_bowl": "Mix it in a Crafting Bowl with {}.",
    "farm_and_charm:mincer": "Put {} in a Mincer.",
    "farm_and_charm:drying": "Dry {} in a Silo.",
    "vinery:wine_fermentation": "Ferment it in a Fermentation Barrel with {}.",
    "vinery:apple_fermenting": "Ferment {} in an Apple Press.",
    "brewery:brewing": "Brew it at a Brewing Station with {}.",
    "herbalbrews:kettle_brewing": "Brew it in a Tea Kettle with {}.",
    "meadow:cheese": "Make it in a Cheese Form with {}.",
    "meadow:felting": "Felt {}.",
    "ubesdelight:baking_mat": "Make it on a Baking Mat with {}.",
    "zenadesidelight:tandoor_cooking": "Bake it in a Tandoor with {}.",
    "bakery:blank_cake_interaction": "Put {} on a Blank Cake.",
    "minecraft:smithing_transform": "Upgrade it at a Smithing Table with {}.",
    "sophisticatedbackpacks:smithing_backpack_upgrade": "Upgrade it at a Smithing Table with {}.",
    "minecraft:smoking": "Cook {} in a smoker or furnace.",
    "minecraft:campfire_cooking": "Cook {} over a campfire.",
    "minecraft:smelting": "Smelt {} in a furnace.",
    "minecraft:blasting": "Smelt {} in a blast furnace.",
    "farmersdelight:cutting": "Cut {} on a Cutting Board.",
    "create:mechanical_crafting": "Build it in Mechanical Crafters from {}.",
    "create:sequenced_assembly": "Assemble it step by step, starting with {}.",
    "create:mixing": "Mix {} in a Mechanical Mixer.",
    "create:compacting": "Pack {} under a Mechanical Press.",
    "create:pressing": "Press {} in a Mechanical Press.",
    "create:item_application": "Use {} together by hand or with a Deployer.",
    "create:deploying": "Join {} with a Deployer.",
    "create:filling": "Fill {} at a Spout.",
    "create:sandpaper_polishing": "Polish {} with Sand Paper.",
    "create:milling": "Grind {} in a Millstone.",
    "create:crushing": "Crush {} in Crushing Wheels.",
    "create:splashing": "Wash {} with a fan blowing through water.",
    "create:haunting": "Haunt {} with a fan blowing through soul fire.",
    "create:cutting": "Cut {} with a Mechanical Saw.",
    "createdieselgenerators:compression_molding": "Press {} into a mold.",
    "createdieselgenerators:hammering": "Hammer {}.",
    "createdieselgenerators:wire_cutting": "Cut {} with Wire Cutters.",
    "aeroworks:transform_module": "Craft it from {}.",
    "minecraft:stonecutting": "Cut {} at a Stonecutter.",
    "meadow:woodcutting": "Cut {} at a Woodcutter.",
}
KINDS = list(RECIPES)
# Tags whose own name would read badly
TAGS = {"red_effect": "any red wine", "white_effect": "any white wine", "all_effect": "any wine", "all_effects": "any wine", "fishes": "any raw fish", "water_bottles": "a Water Bottle", "weak": "any sweetener",
        "milk": "Milk", "milks": "Milk", "planks": "any planks", "eggs": "Egg", "cheese": "any cheese", "logs": "any log", "wool": "any wool",
        "leafy_green": "any leafy green", "vegetable": "any vegetable", "raw_meat": "any raw meat", "safe_raw_fish": "any raw fish",
        "raw_fish": "any raw fish", "mushrooms": "any mushroom", "stripped_logs": "any stripped log", "pasta": "Raw Pasta",
        "wooden_slabs": "any wooden slab", "strings": "String", "leathers": "Leather", "chests/wooden": "Chest", "glass_blocks": "Glass",
        "glass_panes": "Glass Pane", "slime_balls": "Slimeball", "berry": "any berry", "fruit": "any fruit", "obsidians": "Obsidian"}


class Mods:
    def __init__(self, jars):
        self.names, self.recipes, self.loot = {}, {}, {}
        self.tags = collections.defaultdict(set)
        self.ids = {"minecraft", "neoforge", "c"}
        for jar in jars:
            with zipfile.ZipFile(jar) as z:
                self.scan(z)

    def scan(self, z):
        for name in z.namelist():
            if name.endswith(".jar"):
                self.scan(zipfile.ZipFile(io.BytesIO(z.read(name))))
            elif name == "META-INF/neoforge.mods.toml":
                self.ids |= set(re.findall(r'^\s*modId\s*=\s*"([^"]+)"', z.read(name).decode("utf-8", "ignore").split("[[dependencies")[0], re.M))
            elif m := re.fullmatch(r"(?:assets/[^/]+/lang/(en_us)|data/([^/]+)/(recipe|loot_table|tags/item)/(.+))\.json", name):
                try:
                    data = json.loads(z.read(name))
                except ValueError:
                    continue
                if m[1]:
                    self.names |= {k: v for k, v in data.items() if isinstance(v, str)}
                elif m[3] == "tags/item":
                    self.tags[f"{m[2]}:{m[4]}"] |= {v if isinstance(v, str) else v["id"] for v in data["values"]}
                elif isinstance(data, dict):
                    (self.recipes if m[3] == "recipe" else self.loot)[f"{m[2]}:{m[4]}"] = data

    def works(self, condition):
        kind = condition.get("type", "").split(":")[-1]
        if kind == "false":
            return False
        if kind == "mod_loaded":
            return condition["modid"] in self.ids
        if kind == "not":
            return not self.works(condition["value"])
        if kind == "and":
            return all(map(self.works, condition["values"]))
        if kind == "or":
            return any(map(self.works, condition["values"]))
        return True

    def members(self, tag, seen=()):
        for v in sorted(self.tags.get(tag, ())):
            if not v.startswith("#"):
                yield v
            elif v[1:] not in seen:
                yield from self.members(v[1:], (*seen, tag))

    def name(self, item):
        item = MERGED.get(item, item)
        key = item.replace(":", ".").replace("/", ".")
        return self.names.get("item." + key) or self.names.get("block." + key) or item.split(":")[1].replace("_", " ").title()

    def tag_name(self, tag):
        found = [i for i in self.members(tag) if i.split(":")[0] in self.ids and self.known(i)]
        found = list(dict.fromkeys(MERGED.get(i, i) for i in found))
        if not found:
            return None
        if len(found) == 1:
            return self.name(found[0])
        leaf = tag.split(":")[1].split("/")
        for short in (tag.split(":")[1], leaf[-1]):
            if short in TAGS:
                return TAGS[short]
        plain = {"ingots": " Ingot", "nuggets": " Nugget", "plates": " Sheet", "storage_blocks": " Block", "gems": "", "dusts": " Dust",
                 "crops": "", "foods": "", "milks": "", "drinks": "", "dyes": " Dye", "rods": " Rod", "seeds": " Seeds"}
        if len(leaf) > 1 and leaf[0] in plain:
            return leaf[-1].replace("_", " ").title() + plain[leaf[0]]
        shared = [i for i in found if i.split(":")[1] in (leaf[-1], leaf[-1].rstrip("s"))]
        return self.name(shared[0]) if shared else "any " + leaf[-1].replace("_", " ").removesuffix("s")

    def known(self, item):
        key = item.replace(":", ".").replace("/", ".")
        return "item." + key in self.names or "block." + key in self.names


def results(r):
    found = r.get("result") or r.get("results") or r.get("output") or r.get("outputItem") or []
    if r["type"] == "create:sequenced_assembly":
        found = found[:1]  # the rest is scrap
    for x in found if isinstance(found, list) else [found]:
        if isinstance(x, dict):
            x = x.get("id") or x.get("item") or x.get("give_item") or x.get("set_block")
            x = x.get("id") if isinstance(x, dict) else x
        if isinstance(x, str):
            yield MERGED.get(x, x)


def ingredients(mods, r):
    """Names of what goes into a recipe, in the order the recipe lists them."""
    found = []

    def look(v):
        if isinstance(v, list):
            for x in v if not look.any else v[:1]:  # inside a pattern or another list: any one of these
                look(x[0] if isinstance(x, list) and x else x)
        elif isinstance(v, dict):
            if isinstance(v.get("item"), str):
                found.append(mods.name(v["item"]))
            elif isinstance(v.get("tag"), str):
                if name := mods.tag_name(v["tag"].lstrip("#")):
                    found.append(name)
            elif "fluid" in v or "fluid_tag" in v:
                fluid = str(v.get("fluid") or v.get("fluid_tag")).split(":")[-1].split("/")[-1]
                found.append(fluid.replace("_", " ").title())
            elif "tag" not in v:
                for x in v.values():
                    look(x)

    look.any = False
    if r["type"] == "create:sequenced_assembly":
        look(r["ingredient"])
    elif "key" in r:
        look.any = True
        used = "".join("".join(row) for row in r["pattern"])
        for sign in sorted(r["key"], key=lambda s: -used.count(s)):
            look(r["key"][sign])
    else:
        for part in ("base", "bucket", "juice", "ingredient", "ingredients", "finisher", "addition", "input", "inputItem"):
            if part == "juice" and part in r:
                kind = r["juice"]["type"].split("_")
                found.append(" ".join(reversed([k.title() for k in kind])).replace("General ", "") + " Grape Juice" if "apple" not in kind else "Apple Juice")
            else:
                look(r.get(part))
    return list(dict.fromkeys(found))


def join(words):
    if len(words) > 4:
        words = words[:3] + [f"{len(words) - 3} more things"]
    return " and ".join(filter(None, [", ".join(words[:-1]), words[-1]]))


def seasons_text(item):
    if item in YEAR_ROUND:
        return "Grows all year round."
    when = [s.title() for s in ITEM_SEASONS[item]]
    return f"Grows in {join(when)}."


def own_text(mods, item):
    key = item.replace(":", ".")
    for k in (f"block.{key}.tooltip.summary", f"item.{key}.tooltip.summary"):
        if text := mods.names.get(k):
            text = text.replace("_", "").replace("%%", "%").replace("- ", ", ").strip()
            first = re.split(r"(?<=[.!?]) ", text)
            line = first.pop(0)
            while first and len(line) + len(first[0]) < LONGEST:
                line += " " + first.pop(0)
            return line if line[-1] in ".!?" else line + "."


def undoes(made, r, item):
    """Whether a recipe only turns something back into what it was made from."""
    used = set(re.findall(r'"item": "([^"]+)"', json.dumps({k: v for k, v in r.items() if not k.startswith("result")})))
    return len(used) == 1 and any(f'"{item}"' in json.dumps({k: v for k, v in x.items() if not k.startswith("result")})
                                  for x in made.get(MERGED.get(*used, *used), ()))


def recipe_text(mods, made, item):
    options = []
    for r in made.get(item, ()):
        names = ingredients(mods, r)
        if names and mods.name(item) not in names:
            text = RECIPES[r["type"]].format(join(names))
            options.append((undoes(made, r, item), KINDS.index(r["type"]), len(text) > LONGEST, len(names), text))
    return min(options)[-1] if options else None


def loot_text(mods, drops, item):
    def tidy(path):
        path = re.sub(r"_(common|rare|unique|ominous.*|supply|barrel|barrels)$", "", path.split("/")[-1])
        return path.replace("_", " ").title()

    places = drops.get(item, [])
    for start, text in (("entities/", "Dropped by {}."), ("chests/", "Look in chests: {}."), ("archaeology/", "Brush suspicious blocks: {}."),
                        ("gameplay/", "Get it from {}.")):
        found = [tidy(p) for p in places if p.startswith(start)]
        if found := list(dict.fromkeys(found)):
            return text.format(join(found[:3]))


def main(folder, server, neoforge):
    farming = [j for j in Path(folder).glob("*.jar") if "neoplex-farming" in j.name]
    mods = Mods([Path(server), Path(neoforge), *sorted(j for j in Path(folder).glob("*.jar") if j not in farming), *farming])
    made, drops = collections.defaultdict(list), collections.defaultdict(list)
    for r in mods.recipes.values():
        if r.get("type") in RECIPES and all(map(mods.works, r.get("neoforge:conditions", []))):
            for item in results(r):
                made[item].append(r)
    for path, table in mods.loot.items():
        for item in set(re.findall(r'"name": "([^"]+)"', json.dumps(table))):
            drops[item].append(path.split(":")[1])
    lines, missing = [], []
    for sets in [COLLECTIONS, *(s for _, s in MORE_COLLECTIONS)]:
        for title, _, _, mod, items, _ in sets:
            for item in items.split():
                item = item if ":" in item else f"{mod}:{item}"
                text = TEXT.get(item)
                if not text and (item in YEAR_ROUND or item in ITEM_SEASONS):
                    text = seasons_text(item)
                text = text or own_text(mods, item) or recipe_text(mods, made, item) or loot_text(mods, drops, item)
                if not text:
                    missing.append(f"{title}: {item}")
                lines.append(f"{title}\t{item}\t{text}\n")
    Path(__file__).with_name("descriptions.tsv").write_text("".join(lines), encoding="utf-8")
    print(len(lines), "lines,", len(missing), "missing:", *missing, sep="\n")


if __name__ == "__main__":
    main(*sys.argv[1:])
