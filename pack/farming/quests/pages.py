"""How the quest book is laid out: which sets share a page, their names on it, and how many of each item to bring.

Every set keeps its first name inside the code, because the quest IDs (and so players' progress) are made from it.
"""

GROUPS = ["Start Here", "Farm and Kitchen", "Machines and Ships", "The World", "Milestones",
          "Food Collections", "Machine Collections", "Building Collections", "World Collections"]

# (group, page, icon, background from art.py, step-by-step chapters from paths.py, top to bottom)
PATH_PAGES = [
    ("Start Here", "Getting Started", "minecraft:grass_block", "farm", ["Getting Started", "Eat Different Foods"]),
    ("Farm and Kitchen", "Farm to Table", "farmersdelight:cooking_pot", "farm",
     ["Seasons and Crops", "The Kitchen", "Food From Everywhere"]),
    ("Farm and Kitchen", "Bake, Brew and Dine", "bakery:strawberry_cake_slice", "table",
     ["Bakery and Sweets", "Meadow and Cheese", "Wine, Beer and Tea", "Dinner by Candlelight"]),
    ("Farm and Kitchen", "Fishing", "aquaculture:tuna", "sea", ["Fishing"]),
    ("Machines and Ships", "Create", "create:cogwheel", "workshop",
     ["Create: First Machines", "Create: Fluids and Steam", "Create: Brass and Beyond", "Create: Packages and Contraptions"]),
    ("Machines and Ships", "Fuel, Trains and Airships", "aeronautics:propeller_bearing", "sky",
     ["Airships", "Trains", "Fuel and Power"]),
    ("Machines and Ships", "Weapons and Recruits", "cgs:revolver", "nether", ["Weapons and Radar", "Recruits"]),
    ("The World", "Out in the World", "minecraft:filled_map", "night", ["Explore", "Wildlife", "Art, Music and Film"]),
]
ONE_TREE = {"Create"}  # pages drawn as one tree instead of a box for each chapter

# Big items around the panels of each page. Flat items look best.
DECOR = {
    "Getting Started": "minecraft:golden_carrot minecraft:compass minecraft:writable_book numismatics:cog minecraft:diamond_pickaxe",
    "Farm to Table": "farm_and_charm:corn farmersdelight:tomato minecraft:golden_hoe farm_and_charm:strawberry minecraft:carrot farmersdelight:skillet",
    "Bake, Brew and Dine": "bakery:strawberry_cake_slice bakery:croissant vinery:chenet_wine minecraft:cookie minecraft:cake",
    "Fishing": "aquaculture:tuna minecraft:tropical_fish minecraft:pufferfish minecraft:nautilus_shell",
    "Create": "create:goggles create:wrench create:precision_mechanism create:brass_ingot",
    "Fuel, Trains and Airships": "minecraft:elytra create:schedule create:goggles minecraft:feather minecraft:map",
    "Weapons and Recruits": "minecraft:diamond_sword minecraft:crossbow minecraft:golden_helmet minecraft:fire_charge",
    "Out in the World": "minecraft:spyglass minecraft:ender_eye minecraft:filled_map naturalist:butterfly minecraft:music_disc_cat",
    "Travel and Life": "minecraft:golden_boots minecraft:elytra minecraft:oak_boat minecraft:emerald",
    "Monsters and Bosses": "minecraft:diamond_sword minecraft:ender_eye minecraft:nether_star minecraft:bone",
    "Crops and Fish": "farm_and_charm:corn farm_and_charm:strawberry aquaculture:tuna minecraft:carrot minecraft:golden_hoe",
    "Home Cooking": "farmersdelight:hamburger farmersdelight:tomato minecraft:cooked_beef minecraft:mushroom_stew",
    "Baking and Cheese": "bakery:croissant minecraft:cookie bakery:strawberry_cake_slice minecraft:pumpkin_pie",
    "Drinks": "vinery:chenet_wine vinery:mellohi_wine minecraft:honey_bottle minecraft:sweet_berries",
    "World Kitchen": "ubesdelight:ube minecraft:tropical_fish minecraft:cooked_salmon minecraft:nautilus_shell",
    "Nether and End Food": "mynethersdelight:hot_wings minecraft:chorus_fruit minecraft:blaze_powder minecraft:magma_cream",
    "Create Parts": "create:goggles create:wrench create:precision_mechanism create:andesite_alloy",
    "Create Add-ons": "create:wrench create:brass_ingot create:goggles minecraft:redstone",
    "Ships and Trains": "minecraft:elytra create:schedule minecraft:feather minecraft:compass",
    "Weapons and Radar": "minecraft:gunpowder minecraft:fire_charge minecraft:crossbow minecraft:spyglass",
    "Backpacks and Shops": "numismatics:sun numismatics:cog minecraft:emerald minecraft:bundle",
    "Bricks, Metal and Color": "minecraft:orange_dye minecraft:light_blue_dye minecraft:brush minecraft:brick minecraft:lime_dye",
    "Furniture": "minecraft:painting minecraft:red_bed minecraft:candle minecraft:item_frame",
    "Outfits and Art": "candlelight:dress minecraft:painting minecraft:music_disc_cat minecraft:diamond",
    "Creatures and Drops": "naturalist:butterfly minecraft:slime_ball minecraft:feather minecraft:egg minecraft:bone",
    "Treasure": "minecraft:totem_of_undying minecraft:nether_star minecraft:diamond minecraft:music_disc_cat minecraft:heart_of_the_sea",
}

# Pictures for quests that don't ask for an item.
ICONS = {
    "Welcome to Neoplex": "ftbquests:book", "Settler or Drifter": "minecraft:shield", "Claim Your Land": "minecraft:oak_fence_gate",
    "Visit the Bank": "numismatics:bank_terminal", "Sell Something": "numismatics:cog", "Have Your Say": "minecraft:writable_book",
    "Market Day": "farm_and_charm:corn", "Mix It Up": "minecraft:rabbit_stew", "World Kitchen": "ubesdelight:ube_cake",
    "Dining Car": "farmersdelight:roast_chicken_block", "Cargo Flight": "create:cardboard_package_12x12",
    "Gunship": "createbigcannons:cannon_mount", "Find a Village": "minecraft:bell", "Old Mineshaft": "minecraft:rail",
    "Zombie Dungeon": "minecraft:zombie_head", "Desert Temple": "minecraft:chiseled_sandstone",
    "Jungle Temple": "minecraft:mossy_cobblestone", "Ocean Monument": "minecraft:prismarine_bricks",
    "Into the Nether": "minecraft:netherrack", "Nether Fortress": "minecraft:nether_bricks", "The End": "minecraft:end_stone",
    "Hire a Recruit": "minecraft:iron_helmet", "Pay Your People": "minecraft:emerald",
}

# (group, page, icon, background, [(set, name on the page)])
SET_PAGES = [
    ("Milestones", "Travel and Life", "minecraft:leather_boots", "sky", [
        ("On Your Own Two Feet", "On Foot"), ("By Land, Sea and Air", "Rides"), ("A Life Well Lived", "Everyday Life")]),
    ("Milestones", "Monsters and Bosses", "minecraft:iron_sword", "night", [("Monster Hunter", "Monsters"), ("Every Boss", "Bosses")]),
    ("Food Collections", "Crops and Fish", "farm_and_charm:corn", "farm", [
        ("Every Crop", "Crops"), ("Every Flower and Sapling", "Flowers and Saplings"), ("Every Fish", "Fish")]),
    ("Food Collections", "Home Cooking", "farmersdelight:roast_chicken_block", "table", [
        ("Every Farmer's Delight Meal", "Farmer's Delight"), ("Every Farm & Charm Dish", "Farm & Charm"),
        ("Every Candlelight Dish", "Candlelight"), ("Every More Delight Meal", "More Delight")]),
    ("Food Collections", "Baking and Cheese", "bakery:croissant", "table", [("Every Bakery Treat", "Bakery"), ("Every Cheese", "Meadow Cheese")]),
    ("Food Collections", "Drinks", "vinery:chenet_wine", "table", [
        ("Every Wine", "Vinery"), ("Every Beer, Whiskey and Pub Meal", "Brewery"), ("Every Tea and Coffee", "HerbalBrews")]),
    ("Food Collections", "World Kitchen", "ubesdelight:ube_cake", "sea", [
        ("Every Ube's Delight Dish", "Ube's Delight"), ("Every Miner's Delight Meal", "Miner's Delight"),
        ("Every Desi Delight Dish", "Desi Delight"), ("Every Ocean's Delight Meal", "Ocean's Delight")]),
    ("Food Collections", "Nether and End Food", "mynethersdelight:hot_wings", "nether", [
        ("Every Nether's Delight Meal", "My Nether's Delight"), ("Every End's Delight Meal", "End's Delight")]),
    ("Machine Collections", "Create Parts", "create:large_cogwheel", "workshop", [
        ("Create: Every Moving Part", "Moving Parts"), ("Create: Every Machine", "Machines"),
        ("Create: Fluids and Contraptions", "Fluids and Contraptions"), ("Create: Every Signal and Display", "Signals and Displays"),
        ("Create: Every Tool and Gadget", "Tools and Gadgets"), ("Create: Every Material and Treat", "Materials and Treats")]),
    ("Machine Collections", "Create Add-ons", "create_connected:brass_gearbox", "workshop", [
        ("Create: Connected", "Connected"), ("Diesel Generators", "Diesel Generators"), ("Every Copycat", "Copycats")]),
    ("Machine Collections", "Ships and Trains", "aeronautics:propeller_bearing", "sky", [
        ("Every Airship Part", "Aeronautics"), ("Thrusters and Off-Road", "Propulsion and Off-Road"),
        ("Every Train Part", "Trains and Loconautics"), ("Every Cockpit Control", "Aeroworks")]),
    ("Machine Collections", "Weapons and Radar", "createbigcannons:cannon_mount", "nether", [
        ("Every Cannon and Shell", "Big Cannons"), ("Every Gun and Upgrade", "Gunsmithing"), ("Every Radar Part", "Radars")]),
    ("Machine Collections", "Backpacks and Shops", "sophisticatedbackpacks:diamond_backpack", "workshop", [
        ("Every Backpack and Upgrade", "Backpacks"), ("Every Coin and Shop Block", "Numismatics")]),
    ("Building Collections", "Bricks, Metal and Color", "createdeco:dusk_bricks", "sky", [
        ("Every Color", "Colors"), ("Create Deco: Every Metal Piece", "Create Deco Metal"), ("Create Deco: Every Brick", "Create Deco Bricks")]),
    ("Building Collections", "Furniture", "candlelight:cherry_chair", "table", [
        ("Every Table and Chair", "Tables and Chairs"), ("Every Kitchen", "Kitchens"), ("Every Cozy Meadow Thing", "Meadow"),
        ("Every Bakery, Bar and Cellar Piece", "Bakery, Bar and Cellar")]),
    ("Building Collections", "Outfits and Art", "candlelight:dress", "night", [("Every Outfit", "Outfits"), ("Every Art and Film Tool", "Art and Film")]),
    ("World Collections", "Creatures and Drops", "naturalist:butterfly", "farm", [
        ("Every Little Creature", "Little Creatures"), ("Every Mob Drop", "Mob Drops"), ("Every Rod Part and Fish Mount", "Rods and Fish Mounts")]),
    ("World Collections", "Treasure", "minecraft:totem_of_undying", "night", [
        ("Every Great Treasure", "Great Treasures"), ("Every Pottery Sherd", "Pottery Sherds"),
        ("Every Armor Trim", "Armor Trims"), ("Every Music Disc", "Music Discs")]),
]

# Sets that ask for several of each item: {difficulty: (how many, Plex)}. Anything else is one item at the normal pay.
CROPS = {1: (64, 20), 2: (32, 25), 3: (16, 30)}
FOOD = {1: (8, 6), 2: (4, 8), 3: (2, 12)}
BULK = {
    "Every Crop": CROPS,
    "Every Flower and Sapling": {1: (16, 5), 2: (8, 8), 3: (4, 12)},
    "Every Fish": {1: (8, 15), 2: (4, 15), 3: (2, 20)},
    "Every Mob Drop": {1: (32, 15), 2: (16, 20), 3: (4, 20)},
    "Every Color": {1: (16, 3), 2: (16, 4)},
    "Create: Every Material and Treat": {1: (32, 5), 2: (16, 8), 3: (4, 12)},
    **{name: FOOD for _, page, _, _, sets in SET_PAGES for name, _ in sets
       if page in ("Home Cooking", "Baking and Cheese", "Drinks", "World Kitchen", "Nether and End Food")},
}
