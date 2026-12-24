"""Collections for the machine, building and world mods. Same layout as COLLECTIONS in chapters.py.

An item without a mod name belongs to the collection's mod.
"""

COLORS = ("white light_gray gray black brown red orange yellow lime green cyan light_blue blue purple "
          "magenta pink").split()
WOODS = "oak spruce birch jungle acacia dark_oak mangrove cherry bamboo crimson warped".split()


def each(names, *patterns):
    return " ".join(p.format(n) for p in patterns for n in names)


MACHINES = [
    ("Create: Every Moving Part", "create:large_cogwheel", "Everything that carries or changes rotation.", "create", """
        shaft cogwheel large_cogwheel gearbox vertical_gearbox clutch gearshift encased_chain_drive
        adjustable_chain_gearshift chain_conveyor belt_connector sequenced_gearshift rotation_speed_controller
        speedometer stressometer hand_crank water_wheel large_water_wheel windmill_bearing steam_engine flywheel
        goggles wrench
        """, "create:cuckoo_clock"),
    ("Create: Every Machine", "create:mechanical_press", "Everything that makes, moves or packs items.", "create", """
        millstone crushing_wheel mechanical_press mechanical_mixer basin empty_blaze_burner depot weighted_ejector
        encased_fan nozzle turntable deployer mechanical_crafter mechanical_arm mechanical_drill mechanical_saw
        mechanical_harvester mechanical_plough mechanical_roller chute smart_chute andesite_funnel brass_funnel
        andesite_tunnel brass_tunnel item_vault item_hatch packager repackager package_frogport stock_link stock_ticker
        redstone_requester factory_gauge filter attribute_filter package_filter
        """, "create:desk_bell"),
    ("Create: Fluids and Contraptions", "create:mechanical_pump", "Pipes, tanks and everything that makes a build move.", "create", """
        fluid_pipe mechanical_pump smart_fluid_pipe fluid_valve copper_valve_handle fluid_tank hose_pulley item_drain
        spout portable_fluid_interface steam_whistle mechanical_piston sticky_mechanical_piston piston_extension_pole
        gantry_carriage gantry_shaft mechanical_bearing clockwork_bearing rope_pulley elevator_pulley cart_assembler
        controller_rail linear_chassis secondary_linear_chassis radial_chassis sticker contraption_controls
        portable_storage_interface redstone_contact sail_frame white_sail super_glue
        """, "create:peculiar_bell"),
    ("Create: Every Signal and Display", "create:nixie_tube", "Everything that senses, signals or shows.", "create", """
        content_observer stockpile_switch display_link display_board nixie_tube rose_quartz_lamp redstone_link
        analog_lever placard pulse_repeater pulse_extender pulse_timer powered_latch powered_toggle_latch
        linked_controller electron_tube transmitter clipboard
        """, "create:haunted_bell"),
    ("Create: Every Tool and Gadget", "create:potato_cannon", "Gear for engineers.", "create", """
        copper_backtank netherite_backtank copper_diving_helmet netherite_diving_helmet copper_diving_boots
        netherite_diving_boots cardboard_helmet cardboard_chestplate cardboard_leggings cardboard_boots cardboard_sword
        sand_paper potato_cannon extendo_grip wand_of_symmetry tree_fertilizer crafting_blueprint minecart_coupling
        empty_schematic schematic_and_quill schematicannon schematic_table brown_toolbox
        """, "create:pink_toolbox"),
    ("Create: Every Material and Treat", "create:precision_mechanism", "From alloys to chocolate.", "create", """
        andesite_alloy zinc_ingot brass_ingot copper_sheet brass_sheet iron_sheet golden_sheet sturdy_sheet cinder_flour
        rose_quartz polished_rose_quartz powdered_obsidian propeller whisk brass_hand pulp cardboard precision_mechanism
        experience_nugget andesite_casing brass_casing copper_casing railway_casing blaze_cake bar_of_chocolate
        sweet_roll chocolate_glazed_berries honeyed_apple builders_tea chocolate_bucket honey_bucket
        """, "create:experience_block"),
    ("Create: Connected", "create_connected:brass_gearbox", "Every extra part from Create: Connected.", "create_connected", """
        encased_chain_cogwheel crank_wheel large_crank_wheel parallel_gearbox six_way_gearbox cross_connector
        overstress_clutch shear_pin inverted_clutch inverted_gearshift centrifugal_clutch freewheel_clutch kinetic_bridge
        brass_gearbox brake kinetic_battery sequenced_pulse_generator item_silo fluid_vessel inventory_access_port
        inventory_bridge brass_chute dashboard control_chip redstone_link_wildcard linked_transmitter empty_fan_catalyst
        fan_blasting_catalyst fan_smoking_catalyst fan_splashing_catalyst fan_haunting_catalyst
        """, "create:mysterious_cuckoo_clock"),
    ("Every Copycat", "copycats:copycat_block", "Blocks that look like any other block.", "copycats", """
        copycat_block copycat_beam copycat_board copycat_byte copycat_byte_panel copycat_fence copycat_fence_gate
        copycat_ghost_block copycat_half_layer copycat_vertical_half_layer copycat_stacked_half_layer copycat_half_panel
        copycat_ladder copycat_layer copycat_slice copycat_corner_slice copycat_trapdoor copycat_iron_trapdoor
        copycat_vertical_slice copycat_vertical_step copycat_slope copycat_vertical_slope copycat_slope_layer
        copycat_shaft copycat_cogwheel copycat_large_cogwheel copycat_fluid_pipe copycat_pane copycat_flat_pane
        copycat_box copycat_catwalk
        """, "minecraft:painting"),
    ("Diesel Generators", "createdieselgenerators:diesel_engine", "Strike oil, refine it and burn it.", "createdieselgenerators", """
        engine_piston engine_silencer engine_turbocharger distillation_controller lighter chemical_sprayer
        chemical_sprayer_lighter oil_scanner mold hammer wire_cutters entity_filter burner chemical_turret diesel_engine
        large_diesel_engine huge_diesel_engine basin_lid pumpjack_bearing pumpjack_head pumpjack_hole pumpjack_crank
        canister bulk_fermenter oil_barrel asphalt_block plant_oil_bucket crude_oil_bucket biodiesel_bucket
        diesel_bucket gasoline_bucket ethanol_bucket
        """, "minecraft:campfire"),
    ("Every Train Part", "create:track", "Create trains, station displays and Loconautics steam engines.", "create", """
        track track_station track_signal track_observer controls schedule train_door train_trapdoor
        createrailwaysnavigator:navigator createrailwaysnavigator:advanced_display
        createrailwaysnavigator:advanced_display_block createrailwaysnavigator:advanced_display_small
        createrailwaysnavigator:advanced_display_panel createrailwaysnavigator:advanced_display_half_panel
        createrailwaysnavigator:advanced_display_sloped createrailwaysnavigator:train_station_clock
        loconautics:bearing_axle loconautics:turntable_bearing loconautics:knuckle
        loconautics:transmission loconautics:hose_winch loconautics:hose_nozzle loconautics:hose
        loconautics:locomotive_gauge loconautics:locomotive_valve loconautics:gauge_lever loconautics:gauge_switch
        """, "minecraft:bell"),
    ("Every Airship Part", "aeronautics:propeller_bearing", "Lift, steering and sensors for ships that fly.", "aeronautics", """
        white_envelope adjustable_burner steam_vent propeller_bearing gyroscopic_propeller_bearing smart_propeller
        andesite_propeller wooden_propeller mounted_potato_cannon levitite_blend_bucket aviators_goggles
        simulated:physics_assembler simulated:swivel_bearing simulated:rope_winch simulated:rope_connector
        simulated:rope_coupling simulated:iron_handle simulated:copper_handle simulated:directional_gearshift
        simulated:torsion_spring simulated:auger_shaft simulated:auger_cog simulated:red_portable_engine
        simulated:laser_pointer simulated:laser_sensor simulated:velocity_sensor simulated:altitude_sensor
        simulated:gimbal_sensor simulated:navigation_table simulated:optical_sensor simulated:docking_connector
        simulated:analog_transmission simulated:steering_wheel simulated:throttle_lever simulated:linked_typewriter
        simulated:directional_linked_receiver simulated:modulating_linked_receiver simulated:redstone_accumulator
        simulated:redstone_inductor simulated:redstone_magnet simulated:contraption_diagram simulated:spring
        simulated:gyroscopic_mechanism simulated:engine_assembly simulated:honey_glue simulated:plunger_launcher
        """, "aeronautics:end_stone_powder"),
    ("Every Cockpit Control", "aeroworks:control_desk", "Aeroworks controls and Create Flight Control computers.", "aeroworks", """
        gyroscope joystick mechanical_servo stepper_servo control_desk control_stand lever_module button_panel_module
        button_keypad_module joystick_module button_module wheel_module throttle_quadrant_module yoke_module pedal_module
        create_flight_control:attitude_hold create_flight_control:mouse_flight_controller
        create_flight_control:altitude_hold create_flight_control:attitude_display create_flight_control:hud_projector
        create_flight_control:forward_indicator create_flight_control:velocity_coupler
        create_flight_control:distance_coupler create_flight_control:angular_velocity_coupler
        create_flight_control:control_unit create_flight_control:flight_control_computer
        create_flight_control:navigation_profile_builder create_flight_control:navigation_terminal
        create_flight_control:locator create_flight_control:navigation_profile
        create_flight_control:aerodynamic_trail_creator create_flight_control:arrester_hook
        create_flight_control:arrester_wire
        """, "minecraft:clock"),
    ("Thrusters and Off-Road", "createpropulsion:thruster", "For builds that go fast, in the air or on wheels.", "createpropulsion", """
        hydropump rcs_thruster single_rcs_thruster thruster ion_thruster vector_thruster liquid_vector_thruster
        solid_fuel_thruster redstone_converter redstone_transmission solid_burner liquid_burner stirling_engine
        platinum_ingot platinum_sheet platinum_casing platinum_pipe platinum_fluid_tank platinum_fluid_vessel
        coral_generator cable cable_relay lidar pine_resin vector_core hush_kit turpentine_bucket oxidizer_bucket
        hydrazine_bucket offroad:borehead_bearing offroad:rockcutting_wheel offroad:wheel_mount offroad:small_tire
        offroad:tire offroad:large_tire offroad:monstrous_tire
        """, "minecraft:firework_rocket"),
    ("Every Gun and Upgrade", "cgs:revolver", "Create: Gunsmithing weapons, parts and ammo.", "cgs", """
        flintlock revolver shotgun nailgun gatling blazegun launcher hammer spear frag_grenade tank_empty scope stock
        bayonet big_bayonet flintlock_long_barrel blunderbuss_barrel blunderbuss_barrel_long flintlock_chambers
        long_barrel round_belt auto_fire shotgun_drum shotgun_pump shotgun_long_barrel shotgun_spread_barrel gatling_drum
        nailgun_splitter launcher_auto ballistazooka hammer_chamber paper_shot round_gatling round_gatling_piercing
        round_revolver round_revolver_piercing round_shotgun round_shotgun_incendiary round_shotgun_flechette nail
        nail_steel rocket rocket_small
        """, "minecraft:target"),
    ("Every Cannon and Shell", "createbigcannons:cannon_mount", "Cast, bore and load your way through Big Cannons.", "createbigcannons", """
        log_cannon_chamber log_cannon_end wrought_iron_cannon_chamber wrought_iron_cannon_end
        wrought_iron_drop_mortar_end cast_iron_cannon_barrel cast_iron_cannon_chamber cast_iron_cannon_end
        cast_iron_sliding_breech bronze_cannon_barrel bronze_cannon_chamber bronze_cannon_end bronze_sliding_breech
        steel_cannon_barrel steel_cannon_chamber steel_screw_breech cast_iron_autocannon_barrel
        cast_iron_autocannon_breech bronze_autocannon_barrel bronze_autocannon_breech steel_autocannon_barrel
        steel_autocannon_breech cannon_loader ram_head worm_head cannon_mount cannon_mount_extension fixed_cannon_mount
        cannon_carriage cannon_drill cannon_builder solid_shot he_shell shrapnel_shell ap_shot ap_shell fluid_shell
        smoke_shell bag_of_grapeshot mortar_stone drop_mortar_shell powder_charge big_cartridge impact_fuze timed_fuze
        proximity_fuze delayed_impact_fuze wired_fuze inertia_fuze
        """, "minecraft:tnt"),
    ("Every Radar Part", "create_radar:radar_bearing", "See everything before it sees you.", "create_radar", """
        binoculars monitor data_link radar_bearing directional_jammer radar_receiver_block radar_dish_block
        radar_plate_block radar_filter_item ident_filter_item target_filter_item radar_safe_zone_designator
        auto_yaw_controller auto_pitch_controller fire_controller network_filterer plane_radar identification_transponder
        radar_warning_receiver sky_radar sonar_bearing sonar_sensor
        """, "minecraft:lightning_rod"),
    ("Every Backpack and Upgrade", "sophisticatedbackpacks:diamond_backpack", "Carry everything, everywhere.", "sophisticatedbackpacks", """
        backpack copper_backpack iron_backpack gold_backpack diamond_backpack netherite_backpack pickup_upgrade
        advanced_pickup_upgrade filter_upgrade advanced_filter_upgrade magnet_upgrade advanced_magnet_upgrade
        feeding_upgrade advanced_feeding_upgrade compacting_upgrade advanced_compacting_upgrade void_upgrade
        advanced_void_upgrade restock_upgrade advanced_restock_upgrade deposit_upgrade advanced_deposit_upgrade
        refill_upgrade advanced_refill_upgrade everlasting_upgrade smelting_upgrade auto_smelting_upgrade smoking_upgrade
        blasting_upgrade crafting_upgrade stonecutter_upgrade stack_upgrade_tier_1 stack_upgrade_tier_2
        stack_upgrade_tier_3 stack_upgrade_tier_4 jukebox_upgrade tool_swapper_upgrade tank_upgrade battery_upgrade
        pump_upgrade xp_pump_upgrade anvil_upgrade smithing_upgrade
        """, "minecraft:ender_chest"),
]

BUILDING = [
    ("Every Coin and Shop Block", "numismatics:vendor", "One of each coin, and what you need to run a shop.", "numismatics", """
        spur bevel sprocket cog crown sun banking_guide andesite_depositor brass_depositor vendor salepoint
        white_card white_id_card white_authorized_card
        """, "numismatics:orange_card"),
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
    ("Machine Collections", MACHINES),
    ("Building Collections", BUILDING),
    ("World Collections", WORLD),
]
