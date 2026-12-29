#!/usr/bin/env python3
"""Builds neoplex-farming.jar: the datapack that joins the farming mods together.

    python3 -I build.py <folder with the pack's mod jars> <output jar>

It reads recipes and advancements from the mod jars, so run it again after
updating Farmer's Delight, Farm & Charm, Candlelight, Bakery, Brewery or Meadow.
"""
import json
import re
import sys
import zipfile
from pathlib import Path

VERSION = "1.2.0"
OFF = [{"type": "neoforge:false"}]
FD = "farmersdelight:"
FC = "farm_and_charm:"

# Every item on the left becomes the item on the right, recipes and drops included.
MERGE = {
    FD + "tomato": [FC + "tomato"],
    FD + "tomato_seeds": [FC + "tomato_seeds"],
    FD + "onion": [FC + "onion"],
    FD + "bacon": [FC + "bacon"],
    FD + "cooked_bacon": [FC + "cooked_bacon"],
    FD + "minced_beef": [FC + "minced_beef"],
    FD + "raw_pasta": [FC + "raw_pasta"],
    FD + "chicken_cuts": [FC + "chicken_parts"],
    FD + "cooked_chicken_cuts": [FC + "cooked_chicken_parts"],
    FD + "wheat_dough": ["create:dough", FC + "dough"],
    FC + "butter": ["zenadesidelight:butter"],
    "ubesdelight:garlic": ["zenadesidelight:garlic"],
    "ubesdelight:ginger": ["zenadesidelight:ginger"],
    "ubesdelight:garlic_crate": ["zenadesidelight:garlic_crate"],
    "ubesdelight:ginger_crate": ["zenadesidelight:ginger_crate"],
    FD + "onion_soup": [FC + "onion_soup"],
    FD + "rotten_tomato": [FC + "rotten_tomato"],
    FD + "apple_pie": ["bakery:apple_pie"],
    FD + "apple_pie_slice": ["bakery:apple_pie_slice"],
    FD + "dumplings": ["brewery:dumplings"],
    "brewery:mashed_potatoes": ["moredelight:mashed_potatoes"],
    "brewery:potato_salad": ["moredelight:potato_salad"],
    "bakery:toast": ["moredelight:toast"],
    "bakery:chocolate_box": ["candlelight:chocolate_box"],
    "minersdelight:tentacles": ["oceansdelight:tentacles"],
    "aquaculture:piranha": ["naturalist:piranha"],
    "createbigcannons:steel_ingot": ["cgs:steel_ingot"],
    "createbigcannons:steel_block": ["cgs:steel_block"],
    "createbigcannons:steel_scrap": ["cgs:steel_nugget"],
    "ends_delight:end_stove": ["candlelight:end_stove"],
    **{f"{FD}{wood}_cabinet": [f"candlelight:{wood}_cabinet"] for wood in (
        "oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "bamboo", "crimson", "warped")},
}
# Left apart although they share a name: rope (hops only climb Farm & Charm's, tomatoes only Farmer's
# Delight's), dog food (the pet bowl only takes Farm & Charm's) and stuffed squid (Ocean's Delight's is raw, Miner's Delight's is a finished feast).
MERGED = {old: new for new, olds in MERGE.items() for old in olds}

# Stations replaced by Farmer's Delight's cooking pot, skillet and cutting board.
REMOVED = [
    FC + "cooking_pot", FC + "cutting_board",
    "candlelight:cooking_pot", "candlelight:cooking_pan",
    "bakery:small_cooking_pot", "meadow:cookpot",
]

# Meadow's pot also boils plain meat (one piece in, two out), which other stations
# already cook. Only the recipes for its own ingredients and dishes move over.
MEADOW_POT = ["rennet", "grain_milk", "amethyst_milk", "alpine_salt_from_calcite",
              "alpine_salt_from_limestone", "roasted_buffalo_ham", "ham_cheese", "leather"]

# One beef cuts into two minced beef, so cooking each into a steak would double it. They cook into patties.
MINCED_STEAK = ["cooking/cooked_beef_from_minced_beef_smelting", "cooking/cooked_beef_from_minced_beef_smoking",
                "cooking/cooked_minced_beef_campfire_cooking"]

EXTRA_INGREDIENT = {
    FC + "chicken_nest": [{"item": "minecraft:stick"}],  # three wheat is bread
    "bakery:sandwich": [{"tag": FC + "butter"}],  # More Delight's steak sandwich
    "candlelight:chocolate_box": [{"item": "candlelight:rose"}],  # Bakery's chocolate box
}

# "Place this station" goals point at the station that is still craftable.
PLACE = {
    FC + "cooking_pot": FD + "cooking_pot",
    "candlelight:cooking_pot": FD + "cooking_pot",
    "bakery:small_cooking_pot": FD + "cooking_pot",
    "meadow:cookpot": FD + "cooking_pot",
    "candlelight:cooking_pan": FC + "roaster",
    FC + "cutting_board": FD + "cutting_board",
}

SPRING, SUMMER, AUTUMN, WINTER = "spring", "summer", "autumn", "winter"
SEASONS = {
    FC + "strawberry_crop": [SPRING, SUMMER],
    FC + "lettuce_crop": [SPRING, AUTUMN],
    FC + "onion_crop": [SPRING, SUMMER, AUTUMN],
    FC + "tomato_crop": [SUMMER],
    FC + "tomato_crop_body": [SUMMER],
    FC + "corn_crop": [SUMMER, AUTUMN],
    FC + "barley_crop": [AUTUMN, WINTER, SPRING],
    FC + "oat_crop": [SPRING, AUTUMN],
    "brewery:hops_crop": [SUMMER, AUTUMN],
    "brewery:hops_crop_body": [SUMMER, AUTUMN],
    "vinery:red_grape_bush": [SUMMER, AUTUMN],
    "vinery:white_grape_bush": [SUMMER, AUTUMN],
    "vinery:savanna_grape_bush_red": [SUMMER, AUTUMN],
    "vinery:savanna_grape_bush_white": [SUMMER, AUTUMN],
    "vinery:taiga_grape_bush_red": [AUTUMN, WINTER],
    "vinery:taiga_grape_bush_white": [AUTUMN, WINTER],
    "vinery:jungle_grape_bush_red": [SPRING, SUMMER],
    "vinery:jungle_grape_bush_white": [SPRING, SUMMER],
    "vinery:apple_tree_sapling": [SPRING, AUTUMN],
    "vinery:dark_cherry_sapling": [SPRING, SUMMER],
    "herbalbrews:coffee_plant": [SUMMER],
    "herbalbrews:hibiscus": [SUMMER],
    "herbalbrews:lavender": [SPRING, SUMMER],
    "herbalbrews:rooibos_plant": [SUMMER, AUTUMN],
    "herbalbrews:tea_plant": [SPRING, SUMMER],
    "herbalbrews:yerba_mate_plant": [AUTUMN, WINTER],
    "zenadesidelight:bay_leaves_crop": [SPRING, SUMMER],
    "zenadesidelight:chili_pepper_crop": [SUMMER, AUTUMN],
    "zenadesidelight:cloves_crop": [SUMMER, AUTUMN],
    "zenadesidelight:coriander_crop": [SPRING, AUTUMN],
    "zenadesidelight:cumin_crop": [WINTER, SPRING],
    "zenadesidelight:fennel_crop": [SPRING, AUTUMN],
    "zenadesidelight:garlic_crop": [AUTUMN, WINTER, SPRING],
    "zenadesidelight:ginger_crop": [SUMMER, AUTUMN],
    "zenadesidelight:peppercorn_crop": [SUMMER],
    "zenadesidelight:star_anise_crop": [AUTUMN, WINTER],
    "zenadesidelight:cashew_sapling": [SUMMER],
    "zenadesidelight:cinnamon_sapling": [SPRING, SUMMER],
    "ubesdelight:lemongrass_crop": [SPRING, SUMMER],
    "meadow:alpine_birch_sapling": [SPRING, AUTUMN],
    "meadow:pine_sapling": [SPRING, AUTUMN, WINTER],
    "meadow:yellow_pine_sapling": [SPRING, AUTUMN, WINTER],
}

# Seeds and harvests that show their seasons when hovered. Serene Seasons only knows the names of the
# blocks above, so without this list most seeds and all harvests would show nothing.
ITEM_SEASONS = {item: when for items, when in [
    ("minecraft:wheat minecraft:wheat_seeds", [SUMMER, AUTUMN]),
    ("minecraft:potato", [SPRING]),
    ("minecraft:carrot", [SPRING, AUTUMN]),
    ("minecraft:beetroot minecraft:beetroot_seeds minecraft:pumpkin minecraft:pumpkin_seeds", [AUTUMN]),
    ("minecraft:melon minecraft:melon_slice minecraft:melon_seeds minecraft:cocoa_beans minecraft:sugar_cane "
     "minecraft:cactus minecraft:torchflower minecraft:torchflower_seeds minecraft:pitcher_plant minecraft:pitcher_pod", [SUMMER]),
    ("minecraft:sweet_berries", [WINTER, SPRING]),
    ("minecraft:bamboo", [SPRING, SUMMER]),
    (FD + "cabbage " + FD + "cabbage_seeds", [AUTUMN, WINTER]),
    (FD + "onion " + FC + "onion", [SPRING, AUTUMN]),
    (FD + "rice " + FD + "rice_panicle", [SUMMER, AUTUMN]),
    (f"{FD}tomato {FD}tomato_seeds {FC}tomato {FC}tomato_seeds", [SUMMER]),
    (f"{FC}strawberry {FC}strawberry_seeds", [SPRING, SUMMER]),
    (f"{FC}lettuce {FC}lettuce_seeds", [SPRING, AUTUMN]),
    (f"{FC}corn {FC}kernels", [SUMMER, AUTUMN]),
    (f"{FC}barley {FC}barley_seeds", [AUTUMN, WINTER, SPRING]),
    (f"{FC}oat {FC}oat_seeds", [SPRING, AUTUMN]),
    ("supplementaries:flax supplementaries:flax_seeds", [SPRING]),
    ("brewery:hops", [SUMMER, AUTUMN]),
    ("ubesdelight:ube ubesdelight:lemongrass ubesdelight:lemongrass_seeds", [SPRING, SUMMER]),
    ("ubesdelight:garlic ubesdelight:ginger zenadesidelight:garlic zenadesidelight:ginger", [SUMMER, AUTUMN]),
    ("vinery:red_grape vinery:red_grape_seeds vinery:white_grape vinery:white_grape_seeds", [SUMMER, AUTUMN]),
    ("vinery:savanna_grapes_red vinery:savanna_grape_seeds_red vinery:savanna_grapes_white vinery:savanna_grape_seeds_white", [SUMMER, AUTUMN]),
    ("vinery:taiga_grapes_red vinery:taiga_grape_seeds_red vinery:taiga_grapes_white vinery:taiga_grape_seeds_white", [AUTUMN, WINTER]),
    ("vinery:jungle_grapes_red vinery:jungle_grape_seeds_red vinery:jungle_grapes_white vinery:jungle_grape_seeds_white", [SPRING, SUMMER]),
    ("vinery:cherry vinery:dark_cherry_sapling", [SPRING, SUMMER]),
    ("vinery:apple_tree_sapling meadow:alpine_birch_sapling", [SPRING, AUTUMN]),
    ("meadow:pine_sapling meadow:yellow_pine_sapling", [AUTUMN, WINTER, SPRING]),
    ("herbalbrews:coffee_beans herbalbrews:hibiscus", [SUMMER]),
    ("herbalbrews:lavender herbalbrews:lavender_blossom herbalbrews:green_tea_leaf herbalbrews:tea_blossom", [SPRING, SUMMER]),
    ("herbalbrews:rooibos_leaf", [SUMMER, AUTUMN]),
    ("herbalbrews:yerba_mate_leaf", [AUTUMN, WINTER]),
    ("zenadesidelight:bay_leaves zenadesidelight:tejpat_seeds zenadesidelight:cinnamon zenadesidelight:cinnamon_sapling", [SPRING, SUMMER]),
    ("zenadesidelight:red_chili zenadesidelight:green_chili zenadesidelight:chili_pepper_seeds zenadesidelight:cloves", [SUMMER, AUTUMN]),
    ("zenadesidelight:coriander zenadesidelight:coriander_seeds zenadesidelight:fennel", [SPRING, AUTUMN]),
    ("zenadesidelight:cumin", [WINTER, SPRING]),
    ("zenadesidelight:peppercorn zenadesidelight:raw_cashew zenadesidelight:cashew_sapling", [SUMMER]),
    ("zenadesidelight:star_anise", [AUTUMN, WINTER]),
] for item in items.split()}
# These grow in caves, in the Nether or on any oak, so no season slows them down.
YEAR_ROUND = ["minecraft:apple", "minecraft:nether_wart", "minecraft:glow_berries", "minersdelight:cave_carrot",
              "mynethersdelight:bullet_pepper", "mynethersdelight:powder_cannon", "mynethersdelight:ghasmati"]

files = {}


def put(path, data):
    files["data/" + path] = data


def read_mods(folder):
    """Recipes, advancements and item tags in the pack, keyed by (kind, namespace, path)."""
    found = {}
    for jar in sorted(Path(folder).glob("*.jar")):
        if "neoplex-farming" in jar.name:
            continue
        with zipfile.ZipFile(jar) as z:
            for name in z.namelist():
                m = re.fullmatch(r"data/([^/]+)/(recipe|advancement|tags/item)/(.+)\.json", name)
                if m:
                    try:
                        data = json.loads(z.read(name))
                    except ValueError:
                        continue
                    key = m[2], m[1], m[3]
                    if m[2] == "tags/item":  # every mod adds to the same tag
                        data = found.get(key, []) + data["values"]
                    found[key] = data
    return found


def ingredient_key(ing):
    ing = {k: v for k, v in swap(ing, MERGED).items() if k in ("item", "tag")}
    return json.dumps(ing, sort_keys=True)


def cooking(r, container=None):
    out = {
        "type": FD + "cooking",
        "cookingtime": r.get("cooking_time", 200),
        "experience": r.get("experience", 0.35),
        "ingredients": r["ingredients"],
        "recipe_book_tab": "meals",
        "result": {"id": r["result"]["id"], "count": r["result"].get("count", 1)},
    }
    if container:
        out["container"] = {"id": container, "count": 1}
        if container == "minecraft:glass_bottle":
            out["recipe_book_tab"] = "drinks"
    return out


def convert_recipes(mods):
    recipes = {k[1:]: v for k, v in mods.items() if k[0] == "recipe"}
    already_cut = {
        ingredient_key(i)
        for r in recipes.values() if r.get("type") == FD + "cutting"
        for i in r["ingredients"]
    }
    already_cut.add(ingredient_key({"tag": FC + "dough"}))
    off = lambda r: {**r, "neoforge:conditions": OFF}

    for (ns, path), r in sorted(recipes.items()):
        r = swap(r, MERGED)
        kind, where = r.get("type"), f"{ns}/recipe/{path}.json"
        if kind == FC + "pot_cooking":
            if r["result"]["id"].startswith("minecraft:"):
                put(where, off(r))  # Farmer's Delight cooks these already.
            else:
                bowl = r["container"]["id"] if r.get("requireContainer", True) else None
                put(where, cooking(r, bowl))
        elif kind == "bakery:jam_cooking":
            if path.endswith("chocolate_jam"):  # or it clashes with chocolate truffles
                r["ingredients"].append({"tag": "bakery:chocolate"})
            put(where, cooking(r))
        elif kind == "meadow:cooking":
            keep = path.removeprefix("cooking_pot/") in MEADOW_POT
            put(where, cooking(r, r.get("container")) if keep else off(r))
        elif kind == FC + "cutting_board":
            out = r["result"]["id"]
            axe = out == FC + "lamb_ham"  # a knife already turns mutton into chops
            skip = ingredient_key(r["ingredient"]) in already_cut and not axe
            if skip or out in ("minecraft:wheat", FC + "tomato_seeds"):
                put(where, off(r))
                continue
            results = [r["result"], *r.get("byproducts", [])]
            tool = "axe_strip" if axe else "knife_dig"
            tag = "minecraft:axes" if axe else "c:tools/knife"
            put(where, {
                "type": FD + "cutting",
                "ingredients": [r["ingredient"]],
                "result": [{"item": {"id": i["id"], "count": i.get("count", 1)}} for i in results],
                "tool": [{"type": FD + "item_ability", "action": tool}, {"tag": tag}],
            })
        elif kind == FC + "cutting_board_assembly":
            items = r["ingredients"] + ([r["finisher"]] if "finisher" in r else [])
            # Without the board, these would match another recipe on the crafting table.
            items = items + EXTRA_INGREDIENT.get(r["result"]["id"], [])
            put(where, {
                "type": "minecraft:crafting_shapeless",
                "category": "misc",
                "ingredients": items,
                "result": {"id": r["result"]["id"], "count": r["result"].get("count", 1)},
            })
        elif str(kind).endswith("crafting_shaped") and r.get("result", {}).get("id") in REMOVED:
            put(where, off(r))
        elif ns == "farm_and_charm" and path in MINCED_STEAK:
            put(where, off(r))
        elif ns == "candlelight" and f"{ns}:{path}" in MERGED:  # the kept cabinet or stove has its own recipe
            put(where, off(r))


def swap(value, table):
    if isinstance(value, dict):
        # A tag can share its name with an item, so tags are left alone.
        return {k: v if k == "tag" else swap(v, table) for k, v in value.items()}
    if isinstance(value, list):
        return [swap(v, table) for v in value]
    return table.get(value, value) if isinstance(value, str) else value


def merge_tags(mods):
    """Gives each kept item every tag its duplicates had."""
    for (kind, ns, path), values in sorted(mods.items()):
        if kind != "tags/item":
            continue
        values = [v["id"] if isinstance(v, dict) else v for v in values]
        extra = {MERGED[v] for v in values if v in MERGED} - set(values)
        if extra:
            put(f"{ns}/tags/item/{path}.json", tag(sorted(extra)))


def reload_after_start():
    """One Enough Item only applies its list on a reload, so reload once after each start.

    The reload runs these functions again; the flag tells that run apart from a start.
    """
    put("minecraft/tags/function/load.json", {"values": ["neoplex_farming:load"]})
    functions = {
        "load": ["scoreboard objectives add neoplex_farming dummy",
                 "scoreboard players add reloading neoplex_farming 0",
                 "execute if score reloading neoplex_farming matches 0 run schedule function neoplex_farming:reload 1s",
                 "scoreboard players set reloading neoplex_farming 0"],
        "reload": ["scoreboard players set reloading neoplex_farming 1", "reload"],
    }
    for name, lines in functions.items():
        files[f"data/neoplex_farming/function/{name}.mcfunction"] = "\n".join(lines) + "\n"


def patch_advancements(mods):
    table = {**MERGED, **PLACE}
    for (kind, ns, path), a in sorted(mods.items()):
        if kind != "advancement" or not path.startswith("main/"):
            continue
        new = {**a, "criteria": swap(a["criteria"], table)}
        if "display" in a:
            new["display"] = swap(a["display"], table)
        if path == "main/find_wild_crops":
            for c in new["criteria"].values():
                for i in c["conditions"]["items"]:
                    if "item" in i:
                        i["items"] = i.pop("item")
        if new != a:
            put(f"{ns}/advancement/{path}.json", new)


# Crops and meat the mods leave out of the shared tags. Neoplex Core prices the market from those tags.
CROPS = """
vinery:red_grape vinery:white_grape vinery:cherry
vinery:jungle_grapes_red vinery:jungle_grapes_white vinery:savanna_grapes_red vinery:savanna_grapes_white
vinery:taiga_grapes_red vinery:taiga_grapes_white
brewery:hops farm_and_charm:wild_nettle farm_and_charm:wild_ribwort
herbalbrews:green_tea_leaf herbalbrews:coffee_beans herbalbrews:hibiscus herbalbrews:lavender_blossom
herbalbrews:rooibos_leaf herbalbrews:yerba_mate_leaf
herbalbrews:dried_green_tea herbalbrews:dried_black_tea herbalbrews:dried_oolong_tea
""".split()


def tag(values):
    return {"values": [{"id": v, "required": False} for v in values]}


def main(mod_folder, output):
    mods = read_mods(mod_folder)
    convert_recipes(mods)
    patch_advancements(mods)
    merge_tags(mods)
    reload_after_start()
    # Neoplex Core strips villager trades that sell these; cheese wheels don't count as food.
    put("neoplexcore/tags/item/no_villager_sales.json",
        tag([f"meadow:{k}cheese_wheel" for k in ("", "sheep_", "grain_", "amethyst_", "buffalo_", "goat_", "warped_")]))
    put("oei/replacements/neoplex_farming.json",
        [{"matchItems": olds, "resultItems": new} for new, olds in MERGE.items()])
    put("c/tags/item/crops.json", tag(CROPS))
    put("c/tags/item/foods/raw_meat.json", tag(["meadow:raw_buffalo_meat"]))
    put("c/tags/item/hidden_from_recipe_viewers.json", tag(REMOVED))
    for season in (SPRING, SUMMER, AUTUMN, WINTER):
        blocks = [b for b, when in SEASONS.items() if season in when]
        put(f"sereneseasons/tags/block/{season}_crops.json", tag(blocks))
        put(f"sereneseasons/tags/item/{season}_crops.json", tag([i for i, when in ITEM_SEASONS.items() if season in when]))
    put("sereneseasons/tags/item/year_round_crops.json", tag(YEAR_ROUND))

    deps = ["farmersdelight", "farm_and_charm", "candlelight", "bakery", "brewery", "vinery",
            "herbalbrews", "meadow", "sereneseasons", "ubesdelight", "zenadesidelight", "moredelight", "minersdelight",
            "oceansdelight", "ends_delight", "createbigcannons", "cgs", "naturalist", "aquaculture", "oneenoughitem"]
    toml = f'''modLoader = "lowcodefml"
loaderVersion = "[1,)"
license = "All Rights Reserved"

[[mods]]
modId = "neoplex_farming"
version = "{VERSION}"
displayName = "Neoplex Farming"
description = "Joins the pack's farming and cooking mods: one cooking pot, one cutting board, no duplicate ingredients, crop seasons."
'''
    toml += "".join(f'''
[[dependencies.neoplex_farming]]
modId = "{d}"
type = "optional"
versionRange = "*"
ordering = "AFTER"
side = "BOTH"
''' for d in deps)

    with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as z:
        def add(name, text):
            z.writestr(zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0)), text, zipfile.ZIP_DEFLATED)
        add("META-INF/neoforge.mods.toml", toml)
        add("pack.mcmeta", json.dumps({"pack": {"pack_format": 48, "description": "Neoplex Farming"}}))
        for name, data in sorted(files.items()):
            add(name, data if isinstance(data, str) else json.dumps(data, indent=2) + "\n")
    print(f"{len(files)} files -> {output}")


if __name__ == "__main__":
    main(*sys.argv[1:])
