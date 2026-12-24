"""Distances to travel, things to do often and monsters to beat.

Set: (title, icon, text, kind, entries, trophy item). kind is "stat" or "kill".
Kill entry: id*count. Stat entry: (name, Minecraft statistic, amounts), one goal for each amount.
The game counts distance in centimeters, so build_quests.py turns blocks into those.
"""


def each(names, pattern):
    return " ".join(pattern.format(n) for n in names.split())


MILESTONES = [
    ("On Your Own Two Feet", "minecraft:leather_boots", "Every step counts, wherever you go.", "stat", [
        ("Walk {} Blocks", "walk_one_cm", (1000, 5000, 10000, 25000, 50000, 100000, 250000)),
        ("Sprint {} Blocks", "sprint_one_cm", (1000, 5000, 10000, 25000, 50000, 100000, 250000)),
        ("Swim {} Blocks", "swim_one_cm", (500, 2500, 10000)),
        ("Walk Underwater for {} Blocks", "walk_under_water_one_cm", (250, 1000, 5000)),
        ("Climb {} Blocks", "climb_one_cm", (250, 1000, 5000)),
        ("Sneak {} Blocks", "crouch_one_cm", (500, 2500, 10000)),
        ("Jump {} Times", "jump", (1000, 10000, 50000)),
    ], "minecraft:golden_boots"),
    ("By Land, Sea and Air", "minecraft:oak_boat", "Pick a ride and keep going.", "stat", [
        ("Sail {} Blocks in a Boat", "boat_one_cm", (1000, 5000, 10000, 25000, 50000)),
        ("Ride a Horse for {} Blocks", "horse_one_cm", (1000, 5000, 10000, 25000, 50000)),
        ("Ride a Minecart for {} Blocks", "minecart_one_cm", (500, 2500, 10000)),
        ("Glide {} Blocks with an Elytra", "aviate_one_cm", (1000, 10000, 50000, 100000, 250000)),
        ("Ride a Strider for {} Blocks", "strider_one_cm", (250, 1000, 5000)),
        ("Ride a Pig for {} Blocks", "pig_one_cm", (100, 1000)),
    ], "minecraft:saddle"),
    ("A Life Well Lived", "minecraft:cake", "Small things, done many times.", "stat", [
        ("Catch {} Fish", "fish_caught", (10, 100, 500, 1000)),
        ("Breed {} Animals", "animals_bred", (10, 50, 250, 1000)),
        ("Trade {} Times with Villagers", "traded_with_villager", (10, 100, 500)),
        ("Sleep {} Nights", "sleep_in_bed", (5, 25, 100)),
        ("Enchant {} Items", "enchant_item", (5, 25, 100)),
        ("Open {} Chests", "open_chest", (100, 1000, 5000)),
        ("Hit {} Targets", "target_hit", (10, 100, 500)),
        ("Ring a Bell {} Times", "bell_ring", (10, 100)),
        ("Win {} Raids", "raid_win", (1, 5)),
        ("Defeat {} Mobs", "mob_kills", (100, 1000, 5000, 10000)),
    ], "minecraft:cake"),
    ("Every Boss", "minecraft:wither_skeleton_skull", "The fights people will talk about. Bring everyone.", "kill",
     each("ender_dragon wither warden elder_guardian*3 ravager*3 evoker*3 breeze*5 piglin_brute*5", "minecraft:{}"),
     "minecraft:skeleton_skull"),
    ("Monster Hunter", "minecraft:iron_sword", "Keep the roads safe. Each monster has its own count.", "kill",
     each("zombie*50 skeleton*50 creeper*50 spider*50 enderman*25 witch*10 slime*25 drowned*25 husk*25 stray*25 "
          "bogged*15 cave_spider*15 silverfish*15 phantom*15 guardian*25 pillager*25 vindicator*10 vex*10 blaze*25 "
          "ghast*10 magma_cube*25 wither_skeleton*25 hoglin*15 zoglin piglin*25 shulker*15 endermite*3 "
          "zombie_villager*5", "minecraft:{}"),
     "minecraft:creeper_head"),
]
