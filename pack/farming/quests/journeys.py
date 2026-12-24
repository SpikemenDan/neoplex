"""Places to find and monsters to beat.

Set: (title, icon, text, kind, needed for the trophy or None for all, entries, trophy item)
kind is "biome", "structure" or "kill". Entry: id, or id=Name, or for kills id*count. The world border hides
some places, so sets of places only need part of the list.
"""


def each(names, pattern):
    return " ".join(pattern.format(n) for n in names.split())


T = "terralith:"
OUTPOST = "towns_and_towers:pillager_outpost_{0}={0}_outpost"

JOURNEYS = [
    ("Every Forest and Field", "minecraft:oak_sapling", "Walk through the green parts of the Overworld.", "biome", 30,
     each("plains sunflower_plains meadow forest flower_forest birch_forest old_growth_birch_forest dark_forest "
          "cherry_grove taiga old_growth_pine_taiga old_growth_spruce_taiga jungle sparse_jungle bamboo_jungle swamp "
          "mangrove_swamp savanna savanna_plateau windswept_forest windswept_savanna mushroom_fields", "minecraft:{}")
     + " " + each("amethyst_rainforest birch_taiga blooming_plateau blooming_valley brushland cloud_forest "
                  "forested_highlands highlands jungle_mountains lavender_forest lavender_valley lush_valley "
                  "moonlight_grove moonlight_valley orchid_swamp rocky_jungle sakura_grove sakura_valley shield "
                  "shield_clearing shrubland steppe temperate_highlands tropical_jungle valley_clearing yellowstone "
                  "yosemite_lowlands", T + "{}"),
     "minecraft:flowering_azalea"),
    ("Every Desert and Peak", "minecraft:red_sandstone", "Sand, stone, lava and long climbs.", "biome", 25,
     each("desert badlands eroded_badlands wooded_badlands stony_peaks jagged_peaks frozen_peaks windswept_hills "
          "windswept_gravelly_hills stony_shore", "minecraft:{}")
     + " " + each("alpine_highlands amethyst_canyon ancient_sands arid_highlands ashen_savanna basalt_cliffs "
                  "bryce_canyon caldera desert_canyon desert_oasis desert_spires emerald_peaks fractured_savanna "
                  "granite_cliffs gravel_desert haze_mountain hot_shrubland lush_desert painted_mountains red_oasis "
                  "rocky_mountains rocky_shrubland sandstone_valley savanna_badlands savanna_slopes scarlet_mountains "
                  "stony_spires volcanic_crater volcanic_peaks warped_mesa white_cliffs white_mesa windswept_spires "
                  "yosemite_cliffs", T + "{}"),
     "minecraft:campfire"),
    ("Every Cold Place", "minecraft:blue_ice", "Pack a coat.", "biome", 12,
     each("snowy_plains ice_spikes snowy_taiga snowy_slopes snowy_beach grove frozen_river", "minecraft:{}")
     + " " + each("alpine_grove cold_shrubland frozen_cliffs glacial_chasm ice_marsh siberian_grove siberian_taiga "
                  "snowy_badlands snowy_cherry_grove snowy_maple_forest snowy_shield wintry_forest wintry_lowlands",
                  T + "{}"),
     "minecraft:packed_ice"),
    ("Every Sea, Shore and Sky Island", "minecraft:heart_of_the_sea", "By boat, by airship or by swimming.", "biome", 11,
     each("river beach ocean deep_ocean cold_ocean deep_cold_ocean frozen_ocean deep_frozen_ocean lukewarm_ocean "
          "deep_lukewarm_ocean warm_ocean", "minecraft:{}")
     + " " + each("deep_warm_ocean gravel_beach warm_river alpha_islands alpha_islands_winter mirage_isles skylands_autumn "
                  "skylands_spring skylands_summer skylands_winter", T + "{}"),
     "minecraft:sea_lantern"),
    ("Every Cave", "minecraft:glow_lichen", "Bring torches, food and a friend.", "biome", 9,
     "minecraft:lush_caves minecraft:dripstone_caves minecraft:deep_dark yungscavebiomes:frosted_caves "
     "yungscavebiomes:lost_caves "
     + each("andesite_caves deep_caves diorite_caves frostfire_caves fungal_caves granite_caves infested_caves "
            "mantle_caves thermal_caves tuff_caves underground_jungle", T + "cave/{}"),
     "minecraft:lantern"),
    ("The Nether and the End, End to End", "minecraft:crimson_nylium", "Every biome in both other dimensions.", "biome", 15,
     each("nether_wastes soul_sand_valley crimson_forest warped_forest basalt_deltas the_end end_highlands "
          "small_end_islands", "minecraft:{}")
     + " " + each("ash_barrens infernal_dunes inverted_forest quartz_flats toxic_heap volcanic_deltas weeping_valley "
                  "withered_forest", "incendium:{}")
     + " " + each("crystal_peaks shadowlands void_barrens", "nullscape:{}"),
     "minecraft:respawn_anchor"),
    ("Every Village", "minecraft:bell", "Each one is built its own way. Be a good guest.", "structure", 15,
     each("plains desert savanna snowy taiga", "minecraft:village_{0}={0}_village")
     + " " + each("badlands beach birch_forest flower_forest forest grove jungle meadow mushroom_fields ocean "
                  "old_growth_taiga savanna_plateau snowy_slopes snowy_taiga sparse_jungle sunflower_plains swamp "
                  "wooded_badlands", "towns_and_towers:village_{0}={0}_village")
     + " " + each("classic iberian mediterranean nilotic piglin rustic swedish tudor",
                  "towns_and_towers:exclusives/village_{0}={0}_village")
     + " terralith:fortified_village terralith:fortified_desert_village",
     "minecraft:lectern"),
    ("Every Outpost", "minecraft:crossbow", "Pillagers live here. Knock first, or don't.", "structure", 10,
     "minecraft:pillager_outpost=Pillager_outpost "
     + each("badlands beach birch_forest desert flower_forest forest grove jungle meadow mushroom_fields ocean "
            "old_growth_taiga savanna savanna_plateau snowy_beach snowy_plains snowy_slopes snowy_taiga sparse_jungle "
            "sunflower_plains swamp taiga wooded_badlands", OUTPOST)
     + " " + each("classic iberian mediterranean nilotic oriental rustic swedish tudor",
                  "towns_and_towers:exclusives/pillager_outpost_{0}={0}_outpost"),
     "minecraft:goat_horn"),
    ("Every Ruin and Tower", "minecraft:mossy_stone_bricks", "Old places with stories, and sometimes chests.", "structure", 25,
     each("abandoned_camp abandoned_chapel boat dense_forest_ruin firetower graveyard jungle_ruin northern_ruin "
          "old_manor outcast_villager_desert outcast_villager_grassy ruin_grassy swamp_ruin taiga_ruin_surface "
          "taiga_ruin_underground", "structory:{}")
     + " " + each("ancient_temple engineer_tower farmer_outpost foraging_outpost great_toadstool lighthouse "
                  "mirage_outpost nomad_outpost ocean_pillar overgrown_mangrove pillager_lookout quarter_outpost "
                  "sacred_relic_temple small_firetower taiga_outpost warped_greatsword wizard_tower",
                  "structory_towers:{}")
     + " " + each("desert_outpost glacial_hut igloo mage_complex mage_tower mage_tower_autumn mage_tower_spring "
                  "mage_tower_summer mage_tower_winter spire valley_lodge", T + "{}")
     + " meadow:chalet meadow:chapel meadow:logging_camp meadow:monument meadow:observation_post bakery:bakery "
       "brewery:brewfest_tent minecraft:trail_ruins",
     "minecraft:chiseled_bookshelf"),
    ("Every Dungeon", "minecraft:mossy_cobblestone", "The dangerous places. Go in groups.", "structure", 24,
     "minecraft:ancient_city minecraft:trial_chambers minecraft:mansion=Woodland_mansion minecraft:shipwreck "
     "minecraft:buried_treasure minecraft:ocean_ruin_cold=Cold_ocean_ruin minecraft:ocean_ruin_warm=Warm_ocean_ruin "
     + each("skeleton small spider zombie", "betterdungeons:{}_dungeon")
     + " betterdeserttemples:desert_temple betterjungletemples:jungle_temple betteroceanmonuments:ocean_monument "
       "betterstrongholds:stronghold betterwitchhuts:witch_hut betterwitchhuts:witch_circle "
     + each("oak spruce jungle acacia desert mesa ice lush dripstone mushroom overgrown",
            "bettermineshafts:mineshaft_{0}={0}_mineshaft")
     + " " + each("frosted_dungeon giant_bee_hive mining_outpost oak_cabin old_refinery sunken_tower",
                  T + "underground/{}"),
     "minecraft:chiseled_deepslate"),
    ("Every Nether and End Structure", "minecraft:nether_bricks", "Far from home.", "structure", 11,
     "betterfortresses:fortress=Nether_fortress minecraft:bastion_remnant betterdungeons:small_nether_dungeon "
     + each("abandoned_tower forbidden_castle infernal_altar nether_reactor piglin_village pipeline quartz_kitchen "
            "ruined_lab sanctum", "incendium:{}")
     + " structory_towers:nether/fortress_tower structory_towers:nether/strange_outpost "
       "structory_towers:nether/warped_outpost structory_towers:end/end_tower minecraft:end_city "
       "nullscape:dragon_skeleton nullscape:rift",
     "minecraft:crying_obsidian"),
    ("Every Boss", "minecraft:wither_skeleton_skull", "The fights people will talk about. Bring everyone.", "kill", None,
     each("ender_dragon wither warden elder_guardian*3 ravager*3 evoker*3 breeze*5 piglin_brute*5", "minecraft:{}"),
     "minecraft:skeleton_skull"),
    ("Monster Hunter", "minecraft:iron_sword", "Keep the roads safe. Each monster has its own count.", "kill", None,
     each("zombie*50 skeleton*50 creeper*50 spider*50 enderman*25 witch*10 slime*25 drowned*25 husk*25 stray*25 "
          "bogged*15 cave_spider*15 silverfish*15 phantom*15 guardian*25 pillager*25 vindicator*10 vex*10 blaze*25 "
          "ghast*10 magma_cube*25 wither_skeleton*25 hoglin*15 zoglin piglin*25 shulker*15 endermite*3 "
          "zombie_villager*5", "minecraft:{}"),
     "minecraft:creeper_head"),
]
