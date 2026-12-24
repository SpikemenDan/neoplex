"""The Neoplex quest book. build_quests.py turns this into FTB Quests files.

Quest:      (title, item or task, count, text[, reward item, reward count])
Collection: every listed item once, then a trophy.
"""

GROUPS = ["Start Here", "Farming and Food", "Machines and Ships", "The World", "Milestones and Fighting",
          "Food Collections", "Machine Collections", "Building Collections", "World Collections"]

CHAPTERS = [
    # ---------------------------------------------------------------- Start Here
    ("Start Here", "Getting Started", "minecraft:grass_block", [
        ("Welcome to Neoplex", "check", 1, "Quests are optional. They show you what each mod does and give you a few useful items. They never pay Plex."),
        ("Settler or Drifter", "check", 1, "You start as a Drifter: dying drops your things. Settlers pay for insurance and get their things back for a fee. Type /pp status settler to sign up; it starts after a day."),
        ("Claim Your Land", "check", 1, "Stand where you want to build. /land price shows the cost and /oclaims claim buys the chunk you stand in. Drifters need a land warrant from the government first. To share land with friends, make a party in Open Parties and Claims, not in FTB Teams."),
        ("Visit the Bank", "check", 1, "Right-click the bank book at the government bank to put coins in or take them out. Land and insurance are paid from your bank balance."),
        ("Sell Something", "check", 1, "The farmer's market buys crops, meals and drinks. The government market buys other raw goods. Use the book at the counter; prices drop as stock grows. /price shows what the item in your hand is worth."),
        ("Have Your Say", "check", 1, "Everyone can vote and run for office, Drifters too. Votes happen outside the game."),
        ("Your First Tools", "minecraft:stone_pickaxe", 1, "Mine some stone and make a pickaxe.", "minecraft:torch", 16),
        ("Carry More", "sophisticatedbackpacks:backpack", 1, "Craft a backpack. Wear it on your back so your hands stay free.", "minecraft:string", 8),
        ("Bigger Backpack", "sophisticatedbackpacks:iron_backpack", 1, "Upgrade it with metal for more slots. Look up copper, iron, gold and diamond in the recipe list.", "minecraft:leather", 4),
        ("Pick Things Up", "sophisticatedbackpacks:pickup_upgrade", 1, "Upgrades go in the slots on the side of the backpack. This one puts items straight into it.", "sophisticatedbackpacks:upgrade_base", 1),
        ("A Good Knife", "farmersdelight:flint_knife", 1, "Knives cut food and give straw when you cut grass.", "farmersdelight:straw", 8),
    ]),
    ("Start Here", "Eat Different Foods", "minecraft:golden_carrot", [
        ("Mix It Up", "check", 1, "The same food fills you less each time it comes up in your last 5 meals. Hover over a food to see how much. Drinks don't count."),
        ("Food History Book", "solclassic:food_history_book", 1, "It shows what you have eaten lately.", "minecraft:wheat_seeds", 8),
        ("Pack a Lunch", "solclassic:basket", 1, "Fill it with different foods and take it with you.", "minecraft:paper", 8),
        ("Wicker Basket", "solclassic:wicker_basket", 1, "Eat straight from it. It picks the food that fills you the most.", "minecraft:gold_ingot", 2),
    ]),

    # ---------------------------------------------------------- Farming and Food
    ("Farming and Food", "Seasons and Crops", "farm_and_charm:corn", [
        ("Know the Season", "sereneseasons:calendar", 1, "Crops grow about 6 times slower out of season. Hover over seeds to see when they grow.", "minecraft:bone_meal", 8),
        ("Grow Anything", "minecraft:glass", 32, "Crops under a glass roof grow at full speed all year.", "minecraft:glass", 16),
        ("Find Wild Crops", "farm_and_charm:strawberry", 4, "Wild crops grow around the world. Break them for food and seeds.", "farm_and_charm:strawberry_seeds", 4),
        ("Better Soil", "farm_and_charm:fertilizer", 4, "Fertilizer helps crops along.", "minecraft:bone_meal", 16),
        ("Water Without Buckets", "farm_and_charm:water_sprinkler", 1, "A sprinkler keeps the farmland around it wet.", "minecraft:copper_ingot", 4),
        ("Chicken Coop", "farm_and_charm:chicken_coop", 1, "A home for your chickens.", "farm_and_charm:chicken_feed", 6),
        ("Feed the Animals", "farm_and_charm:feeding_trough", 1, "Animals eat from the trough on their own.", "minecraft:wheat", 16),
        ("Bigger Harvests", "farm_and_charm:silo_wood", 1, "Build a silo to dry and store your crops.", "farm_and_charm:barley_seeds", 8),
    ]),
    ("Farming and Food", "The Kitchen", "farmersdelight:cooking_pot", [
        ("Cutting Board", "farmersdelight:cutting_board", 1, "One cutting board works for every food mod here. Use a knife on the food you place on it.", "farmersdelight:cabbage_seeds", 4),
        ("Cooking Pot", "farmersdelight:cooking_pot", 1, "One pot cooks every pot meal in the game. Put it over a stove or campfire.", "minecraft:bowl", 16),
        ("Stove", "farmersdelight:stove", 1, "It heats pots and pans and cooks on top.", "minecraft:coal", 16),
        ("Skillet", "farmersdelight:skillet", 1, "Fry food in your hand over a fire, or place it on a stove.", "farmersdelight:onion", 4),
        ("Grow Rice", "farmersdelight:rice", 8, "Plant rice in shallow water.", "farmersdelight:tomato_seeds", 4),
        ("A Real Meal", "farmersdelight:beef_stew", 1, "Big meals keep you full for longer.", "minecraft:carrot", 8),
        ("Roaster", "farm_and_charm:roaster", 1, "Many Farm & Charm and Candlelight dishes are fried here.", "farm_and_charm:flour", 8),
        ("Baking Oven", "farm_and_charm:stove", 1, "Bread, pies and roasts from the Let's Do mods bake in this stove.", "minecraft:charcoal", 16),
        ("Mincer and Bowl", "farm_and_charm:mincer", 1, "Turn the crank to mince meat. Also make a crafting bowl to stir dough and butter.", "farm_and_charm:crafting_bowl", 1),
    ]),
    ("Farming and Food", "Food From Everywhere", "ubesdelight:halo_halo_feast", [
        ("Filipino: Ube", "ubesdelight:ube", 4, "Find ube, garlic, ginger and lemongrass in the wild.", "ubesdelight:lemongrass_seeds", 4),
        ("Filipino: Lumpia", "ubesdelight:lumpia", 1, "Crispy rolls from Ube's Delight.", "ubesdelight:sugar_brown", 4),
        ("Indian: Spices", "zenadesidelight:garam_masala", 1, "Dry spices from Desi Delight and mix them.", "zenadesidelight:cumin", 4),
        ("Indian: Butter Chicken", "zenadesidelight:butter_chicken", 1, "A Desi Delight classic. Serve it with naan.", "zenadesidelight:chili_pepper_seeds", 4),
        ("Mining Snacks", "minersdelight:copper_pot", 1, "Miner's Delight cooks cave food in cups.", "minersdelight:copper_cup", 4),
        ("From the Sea", "oceansdelight:guardian_soup", 1, "Ocean's Delight cooks guardians, squid and more.", "minecraft:kelp", 16),
        ("From the Nether", "mynethersdelight:hoglin_loin", 2, "My Nether's Delight turns hoglins and striders into dinner.", "mynethersdelight:bullet_pepper", 4),
        ("From the End", "ends_delight:shulker_meat", 1, "End's Delight cooks shulkers and dragons.", "minecraft:chorus_fruit", 8),
        ("Simple Sandwiches", "moredelight:toast_with_honey", 1, "More Delight adds quick toasts, pastas and rice bowls.", "moredelight:bread_slice", 8),
        ("Show It Off", "displaydelight:food_plate", 1, "Display Delight lets you place meals on plates.", "minecraft:item_frame", 4),
    ]),
    ("Farming and Food", "Bakery and Sweets", "bakery:strawberry_cake_slice", [
        ("Baker Station", "bakery:baker_station", 1, "Decorate blank cakes here.", "minecraft:sugar", 16),
        ("Yeast", "farm_and_charm:yeast", 4, "Cook it in the pot. Most breads need it.", "farm_and_charm:flour", 8),
        ("Fresh Bread", "bakery:crusty_bread", 1, "Bake it in a stove.", "minecraft:wheat", 16),
        ("Jam Session", "bakery:strawberry_jam", 1, "Jam cooks in the pot with fruit and sugar.", "bakery:jar", 4),
        ("Chocolate", "bakery:chocolate_truffle", 4, "Cocoa, sugar and milk in the pot.", "minecraft:cocoa_beans", 8),
    ]),
    ("Farming and Food", "Wine, Beer and Tea", "vinery:red_wine", [
        ("Find Grapes", "vinery:red_grape", 4, "Grape bushes grow in many biomes, each with its own kind.", "vinery:red_grape_seeds", 4),
        ("Press the Grapes", "vinery:apple_press", 1, "It turns apples into mash. Stomp grapes in a fermentation pot or press them for juice.", "minecraft:glass_bottle", 8),
        ("Ferment", "vinery:fermentation_barrel", 1, "Juice turns into wine here. Wine gets better with age.", "minecraft:sugar", 8),
        ("First Wine", "vinery:red_wine", 1, "Cheers.", "minecraft:glass_bottle", 8),
        ("Grow Hops", "brewery:hops", 4, "Hops climb ropes. Dry your barley for beer.", "farm_and_charm:rope", 8),
        ("Brewing Station", "brewery:wooden_brewingstation", 1, "Watch it while it brews and react when it whistles or boils.", "brewery:beer_mug", 4),
        ("Tea Kettle", "herbalbrews:tea_kettle", 1, "Brews tea and coffee from HerbalBrews plants.", "herbalbrews:green_tea_leaf", 8),
        ("Coffee Break", "herbalbrews:coffee", 1, "Find wild coffee, dry the beans and brew it.", "herbalbrews:coffee_beans", 8),
    ]),
    ("Farming and Food", "Dinner by Candlelight", "candlelight:wine_glass", [
        ("Set the Table", "candlelight:plate", 2, "Set plates, glasses and napkins on a table. Food eaten from a set table fills you more.", "candlelight:napkin", 4),
        ("Mozzarella", "candlelight:mozzarella", 1, "The start of many Candlelight dishes.", "minecraft:candle", 8),
        ("Beef Wellington", "candlelight:beef_wellington", 1, "A dish to impress a date.", "candlelight:rose", 4),
        ("Dress Up", "candlelight:dress", 1, "Or make the suit. Dinner is better in style.", "candlelight:jewelry_box", 1),
        ("Write a Letter", "candlelight:note_paper_writeable", 1, "Write a note, then seal it in an envelope.", "minecraft:paper", 8),
    ]),
    ("Farming and Food", "Meadow and Cheese", "meadow:cheese_wheel", [
        ("Alpine Salt", "meadow:alpine_salt", 4, "Mine it in meadows, or cook limestone in the pot.", "meadow:wooden_bucket", 1),
        ("Rennet", "meadow:rennet", 1, "Eggs and salt in the pot. Cheese needs it.", "minecraft:glass_bottle", 4),
        ("Cheese Press", "meadow:cheese_form", 1, "Add milk and rennet, then crank it down.", "meadow:wooden_milk_bucket", 1),
        ("Say Cheese", "meadow:cheese_wheel", 1, "Different animals give different milk and cheese.", "meadow:rennet", 2),
        ("Fondue Night", "meadow:fondue_pot", 1, "Melt cheese and dip bread in it with friends.", "minecraft:bread", 8),
    ]),
    ("Farming and Food", "Fishing", "aquaculture:tuna", [
        ("Rod Blank", "handson_fishing:rod", 1, "Craft it from three sticks. Hold it and press Shift and right click to fit a reel, line, float and hook.", "handson_fishing:cork_float", 1),
        ("Bait", "aquaculture:worm", 4, "Fish swim up to good bait. Bread thrown on the water brings them too.", "aquaculture:worm", 8),
        ("Fillet Knife", "aquaculture:iron_fillet_knife", 1, "Cuts fish into fillets.", "minecraft:iron_nugget", 9),
        ("Better Hooks", "aquaculture:iron_hook", 1, "Each hook changes how you fish. Look them all up.", "aquaculture:fishing_line", 1),
        ("Sushi", "aquaculture:sushi", 1, "Fresh from the water.", "minecraft:dried_kelp", 16),
        ("Hang It Up", "aquaculture:oak_fish_mount", 1, "Put your best catch on the wall.", "aquaculture:worm", 8),
    ]),

    # -------------------------------------------------------- Machines and Ships
    ("Machines and Ships", "Create: First Machines", "create:cogwheel", [
        ("Andesite Alloy", "create:andesite_alloy", 16, "The base of every Create machine. Hold W on an item to see how it works.", "create:andesite_alloy", 8),
        ("Water Power", "create:water_wheel", 1, "Turn flowing water into rotation.", "create:shaft", 8),
        ("Press", "create:mechanical_press", 1, "Makes metal sheets.", "create:iron_sheet", 8),
        ("Mixer", "create:mechanical_mixer", 1, "Mixes ingredients in a basin.", "create:basin", 1),
        ("Belts", "create:belt_connector", 4, "Move items around your factory.", "create:andesite_funnel", 2),
        ("Brass", "create:brass_ingot", 8, "Copper and zinc in a heated mixer.", "create:brass_nugget", 9),
        ("Deployer", "create:deployer", 1, "A machine hand that uses items for you.", "create:brass_casing", 2),
        ("Steam Engine", "create:steam_engine", 1, "Serious power for a serious factory.", "create:fluid_pipe", 8),
    ]),
    ("Machines and Ships", "More Create Parts", "create_connected:brass_gearbox", [
        ("Clever Gearboxes", "create_connected:parallel_gearbox", 1, "Create: Connected adds smaller, neater parts.", "create:shaft", 8),
        ("Store Rotation", "create_connected:kinetic_battery", 1, "Saves power for later.", "create:redstone_link", 1),
        ("Hide the Machines", "copycats:copycat_block", 4, "Copycats look like any block you put on them.", "copycats:copycat_slab", 4),
        ("Catwalks", "createdeco:iron_catwalk", 4, "Create Deco has catwalks, lamps and sheet metal.", "createdeco:yellow_iron_lamp", 2),
    ]),
    ("Machines and Ships", "Fuel and Power", "createdieselgenerators:diesel_engine", [
        ("Diesel Engine", "createdieselgenerators:diesel_engine", 1, "Burns fuel for rotation.", "createdieselgenerators:canister", 1),
        ("Strike Oil", "createdieselgenerators:pumpjack_bearing", 1, "Pump crude oil from the ground.", "create:fluid_pipe", 8),
        ("Refine It", "createdieselgenerators:distillation_controller", 1, "Split crude oil into diesel and gasoline.", "create:fluid_tank", 2),
        ("Geiger Counter", "sta:geiger_counter", 1, "Split the Atom adds nuclear power. Check for radiation first.", "sta:dosimeter", 1),
        ("Stay Safe", "sta:hazmat_suit", 1, "Wear the full hazmat set near a reactor.", "sta:decontamination_soap", 2),
        ("Control Rods", "sta:control_rod", 1, "They keep the reactor calm. Please use them.", "create:brass_ingot", 4),
    ]),
    ("Machines and Ships", "Trains", "create:track", [
        ("Lay Some Track", "create:track", 32, "Right click two pieces to join them.", "create:track", 16),
        ("Train Station", "create:track_station", 1, "Build your train on the track next to it.", "create:train_door", 1),
        ("Timetable", "create:schedule", 1, "Give it to a conductor so the train runs itself.", "create:schedule", 1),
        ("Navigator", "createrailwaysnavigator:navigator", 1, "Finds the next train to where you want to go.", "createrailwaysnavigator:advanced_display", 4),
        ("Steam Locomotive", "loconautics:locomotive_gauge", 1, "Loconautics adds real steam trains.", "minecraft:coal", 32),
    ]),
    ("Machines and Ships", "Airships", "aeronautics:propeller_bearing", [
        ("Envelopes", "aeronautics:white_envelope", 16, "Hot air inside lifts the ship.", "aeronautics:white_envelope", 8),
        ("Burner", "aeronautics:adjustable_burner", 1, "Heats the air in the envelope.", "minecraft:coal", 16),
        ("Propeller", "aeronautics:propeller_bearing", 1, "Pushes the ship where you point it.", "aeronautics:wooden_propeller", 1),
        ("Take the Wheel", "aeroworks:control_desk", 1, "Aeroworks adds cockpit parts like yokes and throttles.", "aeroworks:lever_module", 2),
        ("Claim Your Ship", "aeroclaims:claim_block", 1, "Claimed ships can still be damaged and looted in the Rogue Lands.", "create:super_glue", 1),
        ("Thrusters", "createpropulsion:thruster", 1, "For when propellers are too slow.", "createpropulsion:pine_resin", 8),
        ("Flight Computer", "create_flight_control:flight_control_computer", 1, "Helps heavy ships fly steady.", "create:electron_tube", 4),
    ]),
    ("Machines and Ships", "Weapons and Radar", "cgs:revolver", [
        ("Revolver", "cgs:revolver", 1, "Create: Gunsmithing guns are built from parts.", "cgs:round_revolver", 16),
        ("Nailgun", "cgs:nailgun", 1, "Rapid fire, if you have the nails.", "cgs:nail", 32),
        ("Cannon Mount", "createbigcannons:cannon_mount", 1, "Aim and fire big cannons from here.", "minecraft:gunpowder", 8),
        ("Solid Shot", "createbigcannons:solid_shot", 1, "Simple, heavy and loud.", "minecraft:gunpowder", 8),
        ("Radar", "create_radar:radar_bearing", 1, "See who is coming.", "create_radar:monitor", 1),
    ]),

    # ----------------------------------------------------------------- The World
    ("The World", "Explore", "minecraft:filled_map", [
        ("Find a Village", "structure:#minecraft:village", 1, "There are many kinds of village out here.", "minecraft:bread", 8),
        ("Old Mineshaft", "structure:#minecraft:mineshaft", 1, "Every player gets their own loot from chests in structures.", "minecraft:torch", 32),
        ("Zombie Dungeon", "structure:betterdungeons:zombie_dungeon", 1, "Bring a friend.", "minecraft:arrow", 16),
        ("Desert Temple", "structure:betterdeserttemples:desert_temple", 1, "It is much bigger than you remember.", "minecraft:gold_ingot", 4),
        ("Jungle Temple", "structure:betterjungletemples:jungle_temple", 1, "Watch your step.", "minecraft:emerald", 2),
        ("Ocean Monument", "structure:betteroceanmonuments:ocean_monument", 1, "You will want water breathing.", "minecraft:prismarine_shard", 8),
        ("Into the Nether", "dimension:minecraft:the_nether", 1, "New biomes, new ground, same heat.", "minecraft:gold_nugget", 9),
        ("Nether Fortress", "structure:betterfortresses:fortress", 1, "Blaze rods are in here.", "minecraft:nether_wart", 8),
        ("The End", "dimension:minecraft:the_end", 1, "The island has changed. Good luck.", "minecraft:ender_pearl", 2),
    ]),
    ("The World", "Wildlife", "naturalist:butterfly", [
        ("Capture Net", "naturalist:capture_net", 1, "Catches small animals like butterflies.", "minecraft:string", 8),
        ("Catch a Butterfly", "naturalist:butterfly", 1, "Look near flowers.", "minecraft:poppy", 8),
        ("Antler", "naturalist:antler", 1, "Deer leave them behind.", "minecraft:apple", 8),
        ("Duck Eggs", "naturalist:duck_egg", 1, "Ducks live near water.", "minecraft:wheat_seeds", 16),
    ]),
    ("The World", "Recruits", "minecraft:iron_sword", [
        ("Hire a Recruit", "check", 1, "Villager recruits show up around villages. Talk to one and pay in coins to hire it."),
        ("Pay Your People", "check", 1, "Recruits want regular pay. Without it their morale drops."),
        ("Arm Them", "minecraft:shield", 1, "Give your recruits better weapons, armor and food.", "minecraft:arrow", 16),
    ]),
    ("The World", "Art, Music and Film", "xercapaint:item_palette", [
        ("Paint Your Own", "xercapaint:item_palette", 1, "Joy of Painting lets you paint on canvas in the game.", "xercapaint:item_canvas", 2),
        ("Easel", "xercapaint:item_easel", 1, "Put a canvas on it to paint standing up.", "minecraft:white_dye", 8),
        ("Pictures on the Wall", "immersive_paintings:painting", 1, "Upload any picture and hang it at any size.", "minecraft:paper", 8),
        ("Make a Record", "etched:etching_table", 1, "Turn a music link into a disc.", "etched:blank_music_disc", 2),
        ("Portable Music", "etched:boombox", 1, "Take your discs with you.", "etched:music_label", 2),
        ("Television", "vista:television", 1, "Watch what your viewfinder sees.", "vista:hollow_cassette", 1),
    ]),
]

COLLECTIONS = [
    # (title, icon, text, items, trophy)
    ("Every Farm & Charm Dish", "farm_and_charm:goulash", "Cook every Farm & Charm dish.", "farm_and_charm", """
        strawberry_tea nettle_tea ribwort_tea oat_pancake roasted_corn potato_with_roast_meat
        baked_lamb_ham farmers_breakfast stuffed_chicken stuffed_rabbit grandmothers_strawberry_cake farmers_bread
        farmer_salad goulash simple_tomato_soup barley_soup potato_soup pasta_with_onion_sauce corn_grits
        oatmeal_with_strawberries sausage_with_oat_patty lamb_with_corn beef_patty_with_vegetables
        barley_patties_with_potatoes bacon_with_eggs chicken_wrapped_in_bacon cooked_salmon cooked_cod roasted_chicken
        """, "farm_and_charm:scarecrow"),
    ("Every Candlelight Dish", "candlelight:lasagne", "Cook every Candlelight dish.", "candlelight", """
        tomato_soup mushroom_soup pasta_with_mozzarella bolognese beef_with_mushroom_in_wine_and_potatoes
        pasta_with_bolognese roastbeef_with_glazed_carrots roasted_lamb_with_lettuce fillet_steak
        tropical_fish_supreme chicken_alfredo salmon_on_white_wine chicken_with_vegetables pork_ribs lasagne
        beef_wellington mozzarella potroast beetroot_salad chicken_teriyaki salad beef_tartare pasta_with_lettuce
        omelet harvest_plate chocolate_mousse fresh_garden_salad tomato_mozzarella_salad
        """, "candlelight:typewriter_gold"),
    ("Every Bakery Treat", "bakery:croissant", "Bake everything from the Bakery.", "bakery", """
        crusty_bread bread braided_bread bun baguette toast croissant waffle misslilitu_biscuit jam_roll cornet
        sandwich vegetable_sandwich grilled_salmon_sandwich grilled_bacon_sandwich bread_with_jam
        glowberry_tart chocolate_tart linzer_tart bundt_cake pudding strawberry_cake sweetberry_cake chocolate_cake
        chocolate_gateau strawberry_cupcake sweetberry_cupcake apple_cupcake strawberry_glazed_cookie
        sweetberry_glazed_cookie chocolate_glazed_cookie chocolate_truffle strawberry_jam sweetberry_jam apple_jam
        glowberry_jam chocolate_jam
        """, "bakery:cake_display"),
    ("Every Beer, Whiskey and Pub Meal", "brewery:beer_haley", "Brew and cook everything from the Brewery.", "brewery", """
        sausage pretzel pork_knuckle fried_chicken half_chicken mashed_potatoes potato_salad beer_wheat
        beer_hops beer_barley beer_oat beer_nettle beer_haley whiskey_maggoallan whiskey_carrasconlabel
        whiskey_lilitusinglemalt whiskey_jojannik whiskey_cristelwalker whiskey_ak whiskey_highland_hearth
        whiskey_jamesons_malt whiskey_smokey_reverie
        """, "brewery:brewfest_hat"),
    ("Every Wine", "vinery:chenet_wine", "Make every wine from the Vinery.", "vinery", """
        apple_cider apple_wine mead glowing_wine solaris_wine kelp_cider eiswein aegis_wine villagers_fright
        clark_wine jellie_wine noir_wine red_wine strad_wine cherry_wine cristel_wine lilitu_wine jo_special_mixture
        bolvar_wine magnetic_wine stal_wine chenet_wine bottle_mojang_noir chorus_wine creepers_crush mellohi_wine
        """, "vinery:straw_hat"),
    ("Every Tea and Coffee", "herbalbrews:green_tea", "Brew every HerbalBrews drink.", "herbalbrews", """
        green_tea black_tea lavender_tea yerba_mate_tea oolong_tea rooibos_tea hibiscus_tea milk_coffee coffee
        """, "herbalbrews:top_hat"),
    ("Every Cheese", "meadow:buffalo_cheese_slice", "Press every Meadow cheese.", "meadow", """
        cheese_wheel sheep_cheese_wheel grain_cheese_wheel amethyst_cheese_wheel buffalo_cheese_wheel
        goat_cheese_wheel warped_cheese_wheel cheese_sandwich cheese_roll sausage_with_cheese
        """, "meadow:camera"),
    ("Every Farmer's Delight Meal", "farmersdelight:roast_chicken_block", "Cook every Farmer's Delight meal.", "farmersdelight", """
        baked_cod_stew bone_broth beef_stew chicken_soup vegetable_soup fish_stew fried_rice pumpkin_soup noodle_soup
        onion_soup pasta_with_meatballs pasta_with_mutton_chop mushroom_rice roasted_mutton_chops vegetable_noodles
        steak_and_potatoes ratatouille squid_ink_pasta grilled_salmon bacon_and_eggs mixed_salad nether_salad
        fruit_salad barbecue_stick egg_sandwich chicken_sandwich hamburger bacon_sandwich mutton_wrap dumplings
        stuffed_potato cabbage_rolls salmon_roll cod_roll kelp_roll roast_chicken stuffed_pumpkin honey_glazed_ham
        shepherds_pie apple_pie sweet_berry_cheesecake chocolate_pie hot_cocoa apple_cider melon_juice
        """, "farmersdelight:netherite_knife"),
    ("Every Fish", "aquaculture:tuna", "Catch every Aquaculture fish. Many only live in certain places.", "aquaculture", """
        atlantic_cod blackfish pacific_halibut atlantic_halibut atlantic_herring pink_salmon pollock rainbow_trout
        bayad boulti capitaine synodontis smallmouth_bass bluegill brown_trout carp catfish gar minnow muskellunge
        perch arapaima piranha tambaqui brown_shrooma red_shrooma jellyfish red_grouper tuna goldfish
        """, "aquaculture:nether_star_hook"),
    ("Every Ube's Delight Dish", "ubesdelight:ube_cake", "Cook every Filipino dish from Ube's Delight.", "ubesdelight", """
        milk_tea_ube halo_halo sinangag kinilaw lumpia tocino chicken_inasal chicken_inasal_rice tosilog bangsilog
        sisig bulalo arroz_caldo mechado cookie_ube cookie_ginger leche_flan ube_cake polvorone polvorone_pinipig
        polvorone_ube polvorone_cc pandesal pandesal_ube ensaymada ensaymada_ube hopia_munggo hopia_ube
        """, "ubesdelight:rolling_pin_diamond"),
    ("Every Desi Delight Dish", "zenadesidelight:naan", "Cook every Desi Delight dish.", "zenadesidelight", """
        naan aloo_paratha tandoori_chicken butter_chicken biryani dahi mishti_doi cashew_butter garam_masala
        tandoori_masala
        """, "zenadesidelight:cinnamon_chest_boat"),
    ("Every Miner's Delight Meal", "minersdelight:cave_soup", "Cook everything you can find in a cave.", "minersdelight", """
        baked_cave_carrot copper_carrot pasta_with_veggieballs cave_soup vegan_hamburger vegan_wrap
        vegan_steak_and_potatoes plate_of_fake_meatloaf smoked_bat_wing bat_rolls cave_hamburger bat_soup
        improvised_barbecue_stick bat_cookie baked_spider_leg plate_of_glazed_arachnid_limbs weird_caviar
        cooked_arthropod insect_sandwich insect_wrap insect_stew seasoned_arthropods crunchy_bar nutritional_bar
        golden_nutritional_bar glow_ink_pasta baked_squid baked_tentacles squid_sandwich takoyaki tentacles_on_a_stick
        bowl_of_stuffed_squid
        """, "minecraft:spyglass"),
    ("Every Nether's Delight Meal", "mynethersdelight:hot_wings", "Cook every meal from My Nether's Delight.", "mynethersdelight", """
        boiled_egg deviled_egg scotch_eggs egg_soup bleeding_tartar strider_with_grilled_fungus strider_stew
        crimson_stroganoff plate_of_striderloaf roasted_sausage hotdog hotdog_with_mixed_salad hotdog_with_nether_salad
        sausage_and_potatoes breakfast_sampler cooked_loin nether_burger blue_tenderloin_steak red_loin_on_a_stick
        fried_hoglin_chop giant_takoyaki fries_ghasta spicy_noodle_soup spicy_cotton ghasmati ghast_salad
        dried_ghast_with_milk sizzling_pudding tear_popsicle plate_of_ghasta_with_cream stuffed_pepper spicy_skewer
        chilidog spicy_hoglin_stew hot_wings spicy_curry rock_soup burnt_roll magma_cake_slice hot_cream_cone
        plate_of_stuffed_hoglin
        """, "mynethersdelight:golden_trophy"),
    ("Every End's Delight Meal", "ends_delight:chorus_fruit_pie", "Cook every meal from the End.", "ends_delight", """
        fried_dragon_egg roasted_shulker_meat smoked_dragon_leg roasted_dragon_meat dried_endermite_meat shulker_omelette
        ender_sausage ender_bamboo_rice stuffed_rice_cake chorus_flower_pie chorus_cookie chorus_fruit_popsicle
        chorus_fruit_wine chorus_fruit_milk_tea bubble_tea dragon_breath_soda chorus_flower_tea chorus_fruit_pie
        ender_congee dragon_breath_and_chorus_soup shulker_soup ender_noodle enderman_gristle_stew
        stir_fried_shulker_meat roasted_dragon_steak end_mixed_salad assorted_salad end_barbecue_stick
        dragon_leg_with_sauce steamed_dragon_egg dragon_meat_stew grilled_shulker
        """, "ends_delight:non_hatchable_dragon_egg"),
    ("Every Ocean's Delight Meal", "oceansdelight:guardian_soup", "Cook every meal from the sea.", "oceansdelight", """
        baked_tentacle_on_a_stick cooked_stuffed_squid bowl_of_guardian_soup cooked_guardian_tail
        cooked_elder_guardian_slice elder_guardian_roll cabbage_wrapped_elder_guardian fugu_roll braised_sea_pickle
        cooked_stuffed_cod honey_fried_kelp seagrass_salad
        """, "minecraft:heart_of_the_sea"),
    # More Delight: if the mod goes, delete this and the "Simple Sandwiches" quest.
    ("Every More Delight Meal", "moredelight:loaded_hamburger", "Cook every More Delight meal.", "moredelight", """
        chocolate_popsicle omelette cooked_rice_with_chicken_cuts cooked_rice_with_beef cooked_rice_with_porkchop
        creamy_pasta_with_ham creamy_pasta_with_chicken_cuts diced_potatoes_with_chicken_cuts diced_potatoes_with_beef
        diced_potatoes_with_porkchop diced_potatoes_with_egg_and_tomato chicken_salad carrot_soup simple_hamburger
        hamburger_with_egg loaded_hamburger chicken_sandwich_with_egg_and_tomato steak_sandwich porkchop_sandwich
        egg_with_bacon_sandwich tomato_sandwich toast_with_egg toast_with_honey toast_with_sweet_berries
        toast_with_glow_berries toast_with_chocolate
        """, "minecraft:cake"),
]
