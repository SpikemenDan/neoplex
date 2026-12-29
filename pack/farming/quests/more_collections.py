"""Collections for the machine, building and world mods. Same layout as COLLECTIONS in food_collections.py.

An item without a mod name belongs to the collection's mod.
"""

COLORS = ("white light_gray gray black brown red orange yellow lime green cyan light_blue blue purple "
          "magenta pink").split()
WOODS = "oak spruce birch jungle acacia dark_oak mangrove cherry bamboo crimson warped".split()


def each(names, *patterns):
    return " ".join(p.format(n) for p in patterns for n in names)


BUILDING = [
    ("Create Deco: Every Metal Piece", "createdeco:brass_catwalk", "Catwalks, hulls, bars and supports in every metal.", "createdeco",
     each("andesite brass iron copper industrial_iron zinc".split(),
          "{}_catwalk", "{}_catwalk_railing", "{}_hull", "{}_support", "{}_sheet_metal"),
     "createdeco:decal_creeper"),
    ("Create Deco: Every Brick", "createdeco:dusk_bricks", "Every brick color in four shapes.", "createdeco",
     each("pearl dean dusk umber scarlet verdant".split(),
          "{}_bricks", "short_{}_bricks", "tiled_{}_bricks", "long_{}_bricks")
     + " " + each("red blue".split(), "short_{}_bricks", "tiled_{}_bricks", "long_{}_bricks"),
     "createdeco:decal_warning"),
    ("Every Kitchen", "candlelight:quartz_counter", "A stove, sink and counter in every stone.", "candlelight",
     each("cobblestone sandstone stone_bricks deepslate granite mud quartz red_nether_bricks basalt".split(),
          "{}_stove", "{}_kitchen_sink", "{}_counter") + " end_kitchen_sink end_counter",
     "candlelight:candlelight_banner"),
    ("Every Table and Chair", "candlelight:cherry_chair", "Candlelight furniture in every wood.", "candlelight",
     each(WOODS, "{}_table", "{}_chair", "{}_shelf", "{}_big_table"),
     "candlelight:painting"),
    ("Every Cozy Meadow Thing", "meadow:pine_sofa_plaid", "Alpine furniture, beds and tools.", "meadow", """
        pine_cabinet pine_wall_cabinet pine_cheese_rack pine_chair pine_table pine_bench pine_sofa_rustic
        pine_sofa_linen pine_sofa_jacquard pine_sofa_plaid pine_sofa_chambray pine_sofa_tweed pine_sofa_warped
        pine_dresser pine_wardrobe pine_shutter stone_table stone_bench stove_tiles rustic_bed linen_bed jacquard_bed
        plaid_bed chambray_bed tweed_bed warped_bed straw_bed wheelbarrow milk_can watering_can oil_lantern camera doormat
        wooden_flower_pot_big wooden_flower_pot_small wooden_flower_box
        """, "meadow:meadow_banner"),
    ("Every Bakery, Bar and Cellar Piece", "brewery:bar_counter", "Everything to open your own place.", "bakery", """
        kitchen_sink baker_station brick_counter iron_bench iron_chair iron_table cake_stand cake_display cupcake_display
        breadbox tray bread_crate wall_display brewery:bench brewery:table brewery:bar_counter brewery:sideboard
        brewery:wooden_brewingstation brewery:copper_brewingstation brewery:netherite_brewingstation brewery:beer_mug
        vinery:fermentation_barrel vinery:apple_press vinery:dark_cherry_chair vinery:dark_cherry_table
        vinery:dark_cherry_wine_rack_big vinery:dark_cherry_barrel vinery:storage_pot vinery:wine_box
        herbalbrews:tea_kettle herbalbrews:copper_tea_kettle herbalbrews:cauldron herbalbrews:jug
        """, "vinery:vinery_standard"),
    ("Every Outfit", "candlelight:dress", "Dress for dinner, the brewfest, the vineyard or the snow.", "candlelight", """
        cooking_hat chefs_jacket chefs_pants chefs_boots flower_crown dress shirt formal_shirt trousers_and_vest necktie
        gold_ring brewery:brewfest_hat brewery:brewfest_hat_red brewery:brewfest_regalia brewery:brewfest_trousers
        brewery:brewfest_boots brewery:brewfest_dress brewery:brewfest_blouse brewery:brewfest_shoes vinery:straw_hat
        vinery:winemaker_apron vinery:winemaker_leggings vinery:winemaker_boots meadow:fur_helmet meadow:fur_chestplate
        meadow:fur_leggings meadow:fur_boots herbalbrews:witch_hat herbalbrews:top_hat
        """, "minecraft:armor_stand"),
    ("Every Art and Film Tool", "xercapaint:item_palette", "Paint, record, film and play it back.", "xercapaint", """
        item_palette item_easel item_canvas item_canvas_large item_canvas_long item_canvas_tall item_canvas_3x3
        item_canvas_4x4 item_canvas_glass item_canvas_glass_large immersive_paintings:painting
        immersive_paintings:glow_painting immersive_paintings:graffiti immersive_paintings:glow_graffiti
        etched:music_label etched:blank_music_disc etched:jukebox_minecart etched:boombox etched:album_cover
        etched:etching_table etched:album_jukebox etched:radio vista:television vista:viewfinder vista:projector
        vista:mirror vista:hollow_cassette vista:picture_tape
        """, "minecraft:jukebox"),
    ("Every Color", "minecraft:pink_wool", "Dye, wool, concrete and glazed terracotta in all 16 colors.", "minecraft",
     each(COLORS, "{}_dye", "{}_wool", "{}_concrete", "{}_glazed_terracotta"),
     "minecraft:loom"),
]

WORLD = [
    ("Every Crop", "farm_and_charm:corn", "Grow or gather every crop there is.", "minecraft", """
        wheat carrot potato beetroot melon_slice pumpkin sugar_cane cocoa_beans sweet_berries glow_berries nether_wart
        apple farmersdelight:cabbage farmersdelight:tomato farmersdelight:onion farmersdelight:rice farm_and_charm:corn
        farm_and_charm:barley farm_and_charm:oat farm_and_charm:strawberry farm_and_charm:lettuce ubesdelight:ube
        ubesdelight:garlic ubesdelight:ginger ubesdelight:lemongrass zenadesidelight:fennel zenadesidelight:cloves
        zenadesidelight:cumin zenadesidelight:star_anise zenadesidelight:peppercorn zenadesidelight:coriander
        zenadesidelight:red_chili zenadesidelight:green_chili zenadesidelight:cinnamon zenadesidelight:raw_cashew
        minersdelight:cave_carrot mynethersdelight:bullet_pepper brewery:hops vinery:red_grape vinery:white_grape
        vinery:savanna_grapes_red vinery:savanna_grapes_white vinery:taiga_grapes_red vinery:taiga_grapes_white
        vinery:jungle_grapes_red vinery:jungle_grapes_white vinery:cherry herbalbrews:green_tea_leaf
        herbalbrews:yerba_mate_leaf herbalbrews:rooibos_leaf herbalbrews:coffee_beans
        """, "sereneseasons:calendar"),
    ("Every Flower and Sapling", "minecraft:sunflower", "Travel every biome with an eye on the ground.", "minecraft", """
        dandelion poppy blue_orchid allium azure_bluet red_tulip orange_tulip white_tulip pink_tulip oxeye_daisy
        cornflower lily_of_the_valley torchflower wither_rose pink_petals spore_blossom sunflower lilac rose_bush peony
        pitcher_plant oak_sapling spruce_sapling birch_sapling jungle_sapling acacia_sapling cherry_sapling
        dark_oak_sapling mangrove_propagule azalea flowering_azalea meadow:alpine_poppy meadow:delphinium
        meadow:saxifrage meadow:enzian meadow:fire_lily meadow:eriophorum meadow:pine_sapling meadow:yellow_pine_sapling
        meadow:alpine_birch_sapling vinery:dark_cherry_sapling vinery:apple_tree_sapling herbalbrews:hibiscus
        herbalbrews:lavender zenadesidelight:cinnamon_sapling
        """, "minecraft:bee_nest"),
    ("Every Little Creature", "naturalist:butterfly", "Catch them with a net or a bucket. Be gentle.", "naturalist", """
        butterfly caterpillar ant snail crab rat hedgehog scorpion red_starfish orange_starfish blue_starfish
        purple_starfish starfish_bucket catfish_bucket bass_bucket anglerfish_bucket jellyfish_bucket ray_bucket
        blobfish_bucket piranha_bucket giant_isopod_bucket duck_bucket minecraft:cod_bucket minecraft:salmon_bucket
        minecraft:pufferfish_bucket minecraft:tropical_fish_bucket minecraft:tadpole_bucket minecraft:axolotl_bucket
        """, "naturalist:plush_bear"),
    ("Every Rod Part and Fish Mount", "handson_fishing:rod", "Build every kind of rod, then show off the catch.", "handson_fishing", """
        rod angler_journal wooden_reel copper_reel iron_reel golden_reel prismarine_reel neptunium_reel silk_line
        braided_line glow_line quill_float cork_float glow_float duck_float toadstool_float puffer_float bone_hook
        iron_spoon copper_spoon golden_spoon aquaculture:iron_hook aquaculture:gold_hook
        aquaculture:diamond_hook aquaculture:light_hook aquaculture:heavy_hook aquaculture:double_hook
        aquaculture:redstone_hook aquaculture:note_hook aquaculture:nether_star_hook aquaculture:oak_fish_mount
        aquaculture:spruce_fish_mount aquaculture:birch_fish_mount aquaculture:jungle_fish_mount
        aquaculture:acacia_fish_mount aquaculture:dark_oak_fish_mount aquaculture:tackle_box
        """, "aquaculture:treasure_chest"),
    ("Every Mob Drop", "minecraft:blaze_rod", "One from everything that fights back.", "minecraft", """
        rotten_flesh bone string spider_eye gunpowder ender_pearl slime_ball blaze_rod magma_cream ghast_tear
        phantom_membrane prismarine_shard prismarine_crystals shulker_shell breeze_rod rabbit_foot rabbit_hide leather
        feather ink_sac glow_ink_sac turtle_scute armadillo_scute honeycomb nether_star naturalist:fur naturalist:tooth
        naturalist:hide naturalist:antler mynethersdelight:hoglin_hide ends_delight:dragon_tooth
        """, "minecraft:zombie_head"),
    ("Every Music Disc", "minecraft:music_disc_cat", "Search chests, vaults and suspicious sand. Skeletons that shoot creepers help too.", "minecraft",
     each("13 cat blocks chirp creator creator_music_box far mall mellohi stal strad ward 11 wait otherside relic 5 "
          "pigstep precipice".split(), "music_disc_{}"),
     "minecraft:note_block"),
    ("Every Pottery Sherd", "minecraft:heart_pottery_sherd", "Brush suspicious sand and gravel, and break the pots in trial chambers.", "minecraft",
     each("angler archer arms_up blade brewer burn danger explorer flow friend guster heart heartbreak howl miner "
          "mourner plenty prize scrape sheaf shelter skull snort".split(), "{}_pottery_sherd")
     + " yungscavebiomes:clock_pottery_sherd yungscavebiomes:hourglass_pottery_sherd",
     "minecraft:decorated_pot"),
    ("Every Armor Trim", "minecraft:silence_armor_trim_smithing_template", "One hides in almost every kind of structure.", "minecraft",
     each("sentry dune coast wild ward eye vex tide snout rib spire wayfinder shaper silence raiser host flow bolt".split(),
          "{}_armor_trim_smithing_template")
     + " netherite_upgrade_smithing_template yungscavebiomes:ancient_armor_trim_smithing_template",
     "minecraft:smithing_table"),
    ("Every Great Treasure", "minecraft:totem_of_undying", "The rarest things in the world. This one takes a while.", "minecraft", """
        totem_of_undying elytra trident heart_of_the_sea nautilus_shell conduit beacon enchanted_golden_apple
        heavy_core mace echo_shard recovery_compass sniffer_egg dragon_breath end_crystal goat_horn saddle name_tag
        wither_skeleton_skull dragon_head ochre_froglight verdant_froglight pearlescent_froglight iron_horse_armor
        golden_horse_armor diamond_horse_armor globe_banner_pattern piglin_banner_pattern flow_banner_pattern
        guster_banner_pattern ancient_debris ominous_bottle aquaculture:neptunium_ingot
        """, "minecraft:lodestone"),
]

# (group in the book, its collections)
MORE_COLLECTIONS = [
    ("Building Collections", BUILDING),
    ("World Collections", WORLD),
]
