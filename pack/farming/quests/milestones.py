"""Distances to travel, things to do often and monsters to beat.

Set: (title, icon, text, kind, entries, trophy item). kind is "stat" or "kill".
Kill entry: id*count@difficulty (2 when left out). Stat entry: (name, Minecraft statistic, amounts), one goal for each amount.
The game counts distance in centimeters, so build_quests.py turns blocks into those.
"""


def each(names, pattern):
    return " ".join(pattern.format(n) for n in names.split())


ICONS = {"walk_one_cm": "leather_boots", "sprint_one_cm": "golden_boots", "swim_one_cm": "water_bucket",
         "walk_under_water_one_cm": "turtle_helmet", "climb_one_cm": "ladder", "crouch_one_cm": "leather_leggings",
         "jump": "rabbit_foot", "boat_one_cm": "oak_boat", "horse_one_cm": "saddle", "minecart_one_cm": "minecart",
         "aviate_one_cm": "elytra", "strider_one_cm": "warped_fungus_on_a_stick", "pig_one_cm": "carrot_on_a_stick",
         "fish_caught": "fishing_rod", "animals_bred": "wheat", "traded_with_villager": "emerald", "sleep_in_bed": "red_bed",
         "enchant_item": "enchanting_table", "open_chest": "chest", "target_hit": "target", "bell_ring": "bell",
         "raid_win": "crossbow", "mob_kills": "iron_sword"}

# The line under each goal
GOALS = {
    "walk_one_cm": "Take the long way and see what's out there.",
    "sprint_one_cm": "Double-tap forward and bring snacks.",
    "swim_one_cm": "Sprint while you're in the water to swim.",
    "walk_under_water_one_cm": "Stroll along the sea floor. Heavy boots and a diving helmet help.",
    "climb_one_cm": "Ladders, vines and scaffolding all count.",
    "crouch_one_cm": "Hold the sneak key and take it slow.",
    "jump": "Every hop counts, even in a farm you shouldn't jump on.",
    "boat_one_cm": "Follow a river and see where it ends.",
    "horse_one_cm": "Tame a horse, saddle it up and go.",
    "minecart_one_cm": "Lay some rails, power them and enjoy the ride.",
    "aviate_one_cm": "Find an elytra in an End city and take off.",
    "strider_one_cm": "Saddle a strider and cross the lava lakes of the Nether.",
    "pig_one_cm": "A saddle, a carrot on a stick and no dignity.",
    "fish_caught": "Cast a line and wait for a bite.",
    "animals_bred": "Feed two animals of the same kind their favorite food.",
    "traded_with_villager": "Find a villager with a job and strike a deal.",
    "sleep_in_bed": "Get some rest. It keeps the phantoms away too.",
    "enchant_item": "Use an enchanting table with lapis and some levels.",
    "open_chest": "Your own chests count, so tidy up now and then.",
    "target_hit": "Shoot a target block with a bow or crossbow.",
    "bell_ring": "Ding dong. The neighbors will love it.",
    "raid_win": "Defend a village until the last raider falls.",
    "mob_kills": "Anything that moves counts, friend or foe.",
    "ender_dragon": "Break the crystals on the towers in the End first, then go for the dragon.",
    "wither": "Place soul sand and three wither skulls, then step back.",
    "warden": "It wakes up when you make noise in the deep dark. It hits very hard.",
    "elder_guardian": "Three of them guard every ocean monument.",
    "ravager": "They charge in with the later waves of a raid.",
    "evoker": "Look in woodland mansions and big raids.",
    "breeze": "It jumps around in trial chambers and shoots wind.",
    "piglin_brute": "They guard bastions in the Nether. Gold won't calm them.",
    "zombie": "They come out at night. Thin them out near your home.",
    "skeleton": "Get close fast, or hide behind a shield.",
    "creeper": "Hit it, step back, and hit it again.",
    "spider": "They climb walls, so give yours a roof.",
    "enderman": "Don't look them in the eye until you're ready.",
    "witch": "Look for huts in swamps. They throw potions.",
    "slime": "They bounce around in swamps and deep caves.",
    "drowned": "Look in rivers and oceans at night.",
    "husk": "They walk the desert, even by day.",
    "stray": "They roam the snow and slow you with their arrows.",
    "bogged": "They live in swamps and trial chambers. Their arrows are poisoned.",
    "cave_spider": "Look for cobwebs in mineshafts. Their bite is poison.",
    "silverfish": "They hide in the stones of strongholds.",
    "phantom": "Stay awake for three nights and look up.",
    "guardian": "They swim around ocean monuments.",
    "pillager": "Look for their towers, or wait for a raid.",
    "vindicator": "Look in woodland mansions and raids. Mind the axe.",
    "vex": "Evokers call them. They fly through walls.",
    "blaze": "Look in Nether fortresses. Snowballs hurt them.",
    "ghast": "Hit its fireball back at it.",
    "magma_cube": "They bounce around in basalt deltas and fortresses.",
    "wither_skeleton": "Look in Nether fortresses. A low roof keeps you safe from them.",
    "hoglin": "Look in crimson forests. They run from warped fungus.",
    "zoglin": "Bring a hoglin to the Overworld and wait.",
    "piglin": "Look in the Nether. Wear gold and they leave you alone.",
    "shulker": "They guard End cities and make you float.",
    "endermite": "Sometimes one shows up where an ender pearl lands.",
    "zombie_villager": "They look like villagers, but green. Some players cure them instead.",
}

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
     each("ender_dragon@5 wither@5 warden@5 elder_guardian*3@4 ravager*3@4 evoker*3@3 breeze*5@3 piglin_brute*5@3", "minecraft:{}"),
     "minecraft:skeleton_skull"),
    ("Monster Hunter", "minecraft:iron_sword", "Keep the roads safe. Each monster has its own count.", "kill",
     each("zombie*50@1 skeleton*50@1 creeper*50@1 spider*50@1 enderman*25@3 witch*10@3 slime*25@1 drowned*25 husk*25 stray*25 "
          "bogged*15 cave_spider*15 silverfish*15 phantom*15@3 guardian*25@3 pillager*25 vindicator*10@3 vex*10@3 blaze*25@3 "
          "ghast*10 magma_cube*25 wither_skeleton*25@3 hoglin*15@3 zoglin@4 piglin*25 shulker*15@4 endermite*3 "
          "zombie_villager*5", "minecraft:{}"),
     "minecraft:creeper_head"),
]
