"""The food collections: every listed item once, then a trophy. paths.py has the step-by-step chapters."""

GROUPS = ["Start Here", "Farming and Food", "Machines and Ships", "The World", "Milestones and Fighting",
          "Food Collections", "Machine Collections", "Building Collections", "World Collections"]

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
