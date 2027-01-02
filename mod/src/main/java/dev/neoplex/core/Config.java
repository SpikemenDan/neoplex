package dev.neoplex.core;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/**
 * Every tunable rule lives here. This is a SERVER config, so it is stored per world in
 * world/serverconfig/neoplexcore-server.toml and can be edited without rebuilding the jar.
 * Undecided values (fees, prices, warrant cost, bounty rewards) have placeholder defaults.
 * All money is in spurs, Numismatics' smallest coin (bevel 8, sprocket 16, cog 64, crown 512, sun 4096).
 */
public final class Config {
    public static final ModConfigSpec SPEC;

    // Economy
    public static final ModConfigSpec.ConfigValue<String> ECONOMY_BACKEND;
    public static final ModConfigSpec.ConfigValue<String> CURRENCY_NAME;

    // Bank and credit
    public static final ModConfigSpec.LongValue LAND_REPOSSESS_DEBT;
    public static final ModConfigSpec.IntValue TERMINAL_RANGE;
    public static final ModConfigSpec.BooleanValue TERMINALS_GOVERNMENT_ONLY;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> REMOVED_RECIPES;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> ATM_BLOCKS;
    public static final ModConfigSpec.DoubleValue ATM_FEE;
    public static final ModConfigSpec.DoubleValue ATM_FEE_MAX;
    public static final ModConfigSpec.DoubleValue ATM_FEE_MAX_SAFE;
    public static final ModConfigSpec.LongValue ATM_FEE_MIN;
    public static final ModConfigSpec.DoubleValue ATM_TAX_SHARE;
    public static final ModConfigSpec.IntValue ROBBERY_TAG_SECONDS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> LEDGER_TEST_COINS;

    // Status
    public static final ModConfigSpec.ConfigValue<String> DEFAULT_STATUS;
    public static final ModConfigSpec.IntValue SWITCH_DELAY_HOURS;
    public static final ModConfigSpec.IntValue NEW_SETTLER_FREE_DAYS;

    // Death penalty (Protected only)
    public static final ModConfigSpec.BooleanValue PROTECTED_KEEP_XP;
    public static final ModConfigSpec.BooleanValue DEBT_REVOKES_PROTECTION;
    public static final ModConfigSpec.LongValue DEBT_REVOKE_THRESHOLD;
    public static final ModConfigSpec.IntValue DEBT_GRACE_HOURS;

    // Combat
    public static final ModConfigSpec.IntValue COMBAT_TAG_SECONDS;
    public static final ModConfigSpec.IntValue GRACE_SECONDS;

    // Hoes
    public static final java.util.Map<net.minecraft.world.item.Tiers, ModConfigSpec.IntValue> HOE_AREA = new java.util.EnumMap<>(net.minecraft.world.item.Tiers.class),
            HOE_CROP_AREA = new java.util.EnumMap<>(net.minecraft.world.item.Tiers.class);

    // Land
    public static final ModConfigSpec.LongValue LAND_BASE_PRICE;
    public static final ModConfigSpec.IntValue OUTSKIRTS_SETTLER, OUTSKIRTS_GOVERNMENT;
    public static final ModConfigSpec.IntValue PLOTS_PER_PURCHASE;
    public static final ModConfigSpec.IntValue PLOTS_MAX_AWAY;
    public static final ModConfigSpec.BooleanValue PLOTS_NEARBY_ONLY;
    public static final ModConfigSpec.DoubleValue LAND_PERCENT_PER_OWNED;
    public static final ModConfigSpec.DoubleValue LAND_LOOT_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue LAND_DONATION_REFUND;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> WARRANT_DIMENSIONS;
    public static final ModConfigSpec.LongValue WARRANT_PRICE_PER_CHUNK;
    public static final ModConfigSpec.BooleanValue PLUNDERER_LAND_NEEDS_WARRANT;
    public static final ModConfigSpec.BooleanValue LAND_TITLES;
    public static final ModConfigSpec.BooleanValue NO_FOOD_TRADES;
    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> TRADE_REPLACEMENTS;
    public static final ModConfigSpec.BooleanValue ROGUE_SHIPS_UNPROTECTED;
    public static final ModConfigSpec.IntValue WARRANT_DEFAULT_HOURS;
    public static final ModConfigSpec.IntValue WARRANT_MAX_HOURS;
    public static final ModConfigSpec.DoubleValue ROGUE_KILL_KILLER_SHARE;
    public static final ModConfigSpec.BooleanValue LAND_COMPOUND, GOV_LAND_COUNT_FREE;
    public static final ModConfigSpec.LongValue GOV_LAND_PRICE, GOV_LAND_DAILY_PER_PLAYER;
    public static final ModConfigSpec.DoubleValue GOV_LAND_PERCENT;
    public static final ModConfigSpec.IntValue GOV_LAND_DAILY_MIN_PLAYERS;
    public static final ModConfigSpec.LongValue PLUNDERER_WARRANT_PRICE_PER_CHUNK;
    public static final ModConfigSpec.LongValue PLUNDERER_LAND_FEE_PER_CHUNK;
    public static final ModConfigSpec.BooleanValue PLUNDERER_LAND_REPOSSESS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> NEVER_CLAIMABLE_STRUCTURES;
    public static final ModConfigSpec.IntValue STRUCTURE_BUFFER_CHUNKS;
    public static final ModConfigSpec.IntValue DECOY_CHUNKS_PER_1000;
    public static final ModConfigSpec.ConfigValue<String> REFUSAL_MESSAGE;

    // Bounty
    public static final ModConfigSpec.BooleanValue BOUNTY_ENABLED;
    public static final ModConfigSpec.IntValue BOUNTY_MIN_ONLINE;
    public static final ModConfigSpec.IntValue BOUNTY_SURVIVE_MINUTES;
    public static final ModConfigSpec.LongValue BOUNTY_KILL_REWARD, PLACED_BOUNTY_MIN, GOV_BOUNTY_DAILY_MAX;
    public static final ModConfigSpec.IntValue PLACED_BOUNTY_HOURS, BOUNTY_ACTIVE_DAYS, BOUNTY_REROLL_HOURS;
    public static final ModConfigSpec.LongValue BOUNTY_SURVIVAL_REWARD;
    public static final ModConfigSpec.BooleanValue SAFE_ZONE_HOSTILE_MOBS, MOB_SURFACE_BALANCE;
    public static final ModConfigSpec.IntValue MOB_DEEP_Y, MOB_DEEP_SHARE_PERCENT;
    public static final ModConfigSpec.BooleanValue CONTRACTS_ENABLED, SHIPPING_ACCEPT_PACKAGES, MARKET_CREATE_LOGISTICS;
    public static final ModConfigSpec.IntValue CONTRACTS_ACTIVE_COUNT, CONTRACTS_REFRESH_DAYS;

    // Market
    public static final ModConfigSpec.LongValue STARTING_TREASURY;
    public static final ModConfigSpec.DoubleValue EMPTY_PRICE_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue TARGET_STOCK_VALUE;
    public static final ModConfigSpec.DoubleValue TARGET_STOCK_MIN;
    public static final ModConfigSpec.DoubleValue TARGET_STOCK_MAX;
    public static final ModConfigSpec.DoubleValue FOOD_SURCHARGE;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> RAW_GOODS, FARM_GOODS, FARM_CUTS, FARM_SLICED, FARM_IMPORTS, CROP_VALUES, MARKET_GROUPS;
    public static final ModConfigSpec.DoubleValue IMPORT_PRICE_MULTIPLIER, COOKING_MARKUP, DISH_STOCK_SHARE;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> RECIPE_TYPE_COSTS, PLAIN_COMPONENTS, PLAIN_DATA_KEYS;
    public static final ModConfigSpec.IntValue VINTAGE_DAYS, VINTAGE_EFFECT_MINUTES, VINTAGE_EFFECT_MAX_MINUTES;
    public static final ModConfigSpec.DoubleValue VINTAGE_BONUS, VINTAGE_MAX_BONUS, VINTAGE_BUY_SURCHARGE;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> VINTAGE_CHEESE, VINTAGE_CHEESE_EFFECTS, VINTAGE_NO_BONUS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> ITEM_TARGETS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> NOT_BOUGHT;
    public static final ModConfigSpec.IntValue STOCK_REFRESH_SECONDS, STOCK_HOLD_MINUTES;
    public static final ModConfigSpec.IntValue AUDIT_TOLERANCE;

    // Trading
    public static final ModConfigSpec.IntValue TRADE_MAX_DISTANCE;
    public static final ModConfigSpec.IntValue TRADE_REQUEST_SECONDS;
    public static final ModConfigSpec.BooleanValue QUEST_MONEY, QUESTS_PER_PLAYER, QUEST_HARVESTS;
    public static final ModConfigSpec.LongValue QUEST_MAX_REWARD;
    public static final ModConfigSpec.BooleanValue SHIP_BOUNTY_PLEX;
    public static final ModConfigSpec.IntValue SHIP_BOUNTY_NOTICE_PRICE, SHIP_BOUNTIES_PER_DAY;
    public static final ModConfigSpec.DoubleValue SHIP_BOUNTY_PER_POINT;

    // Display
    public static final ModConfigSpec.BooleanValue BALANCE_SIDEBAR;

    // Government, wages and votes
    public static final ModConfigSpec.LongValue WAGE_BASE;
    public static final ModConfigSpec.IntValue WAGE_MAX_HOURS;
    public static final ModConfigSpec.IntValue AFK_MINUTES;
    // Price index
    public static final ModConfigSpec.ConfigValue<List<? extends String>> INDEX_BASKET;
    public static final ModConfigSpec.IntValue INDEX_AVERAGE_DAYS;
    public static final ModConfigSpec.DoubleValue PAY_MAX_DAILY_CHANGE;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> RECRUITS_BASE_COSTS;
    // Farm tax
    public static final ModConfigSpec.DoubleValue TAX_CROPS;
    public static final ModConfigSpec.DoubleValue TAX_MOBS;
    // Government services
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BASE_VALUES;
    public static final ModConfigSpec.DoubleValue CRAFT_MARKUP;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> IGNORED_RECIPE_TYPES;
    public static final ModConfigSpec.ConfigValue<List<? extends Double>> RARITY_VALUES;

    // ---- 0.11.0 ----
    public static final ModConfigSpec.ConfigValue<String> CURRENCY_SINGULAR;
    public static final ModConfigSpec.LongValue PROTECTION_DAILY_FEE;
    public static final ModConfigSpec.IntValue PROTECTION_JOIN_DAYS;
    public static final ModConfigSpec.BooleanValue PROTECTION_CHARGE_LOGIN_DAYS_ONLY;
    public static final ModConfigSpec.IntValue PROTECTION_CHANCE_MINUTES;
    public static final ModConfigSpec.DoubleValue DEATH_CARRIED_PERCENT, DEATH_CASH_PERCENT;
    public static final ModConfigSpec.BooleanValue DEATH_COUNTS_CONTAINERS;
    public static final ModConfigSpec.BooleanValue FINES_REVOKE_PROTECTION;
    public static final ModConfigSpec.IntValue FINES_GRACE_HOURS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> ROLE_SEATS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> HIRING_ROLES;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> ROLE_WAGES;
    public static final ModConfigSpec.IntValue BOUNTIES_PER_DAY;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> ATM_FEE_STEPS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> HANDLE_LOCKED;
    public static final ModConfigSpec.BooleanValue CLAIM_ONLY_WHERE_STANDING;
    public static final ModConfigSpec.IntValue DECOY_GROUP_SIZE;
    public static final ModConfigSpec.BooleanValue GOV_LAND_ACCESS;
    public static final ModConfigSpec.IntValue BOUNTY_PAUSE_MAX_HOURS;
    // Economy v2: money and shipping (design doc "Next version: money and shipping", approved 2026-12-23)
    public static final ModConfigSpec.IntValue ACTIVE_MIN_HOURS;
    public static final ModConfigSpec.DoubleValue NORMAL_STOCK_PLAYERS, NORMAL_STOCK_MIN, NORMAL_STOCK_MAX;
    public static final ModConfigSpec.LongValue SAVINGS_PER_PLAYER;
    public static final ModConfigSpec.IntValue SAVINGS_MIN_PLAYERS;
    public static final ModConfigSpec.DoubleValue AUTO_SHIP_SHARE, MAINLAND_PRICE_SHARE;
    public static final ModConfigSpec.ConfigValue<String> MAINLAND_NAME;
    public static final ModConfigSpec.DoubleValue SHIP_DAILY_SHARE, HAUL_PAY_MIN, HAUL_PAY_MAX;
    public static final ModConfigSpec.IntValue LAUNCH_BORDER, PORT_RETIRE_DAYS, PORT_RADIUS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("economy");
        ECONOMY_BACKEND = b.comment("auto = Numismatics if installed, otherwise the built-in ledger. Or force: numismatics | ledger")
                .define("backend", "auto");
        CURRENCY_NAME = b.comment("Currency name shown after amounts (plural). Numismatics coin items keep their own names.")
                .define("currencyName", "Plex");
        b.pop();

        b.push("bank");
        LAND_REPOSSESS_DEBT = b.comment("A Drifter whose bank is further below zero than this when land fees are billed loses one chunk a day (no refund)").defineInRange("landRepossessDebt", 1024L, 0L, Long.MAX_VALUE);
        TERMINAL_RANGE = b.comment("/bank can deposit or withdraw coins only within this many blocks of a Numismatics bank terminal. 0 = anywhere.")
                .defineInRange("terminalRange", 8, 0, 64);
        TERMINALS_GOVERNMENT_ONLY = b.comment("Only ops can place bank terminals. Off: anyone can place one they bought, and it becomes their ATM")
                .define("terminalsGovernmentOnly", false);
        REMOVED_RECIPES = b.comment("Recipes removed at server start, so these items can only be bought from the government")
                .defineListAllowEmpty("removedRecipes", List.of("numismatics:crafting/bank_terminal"), () -> "", o -> o instanceof String);
        ATM_BLOCKS = b.comment("Blocks that work as ATMs when placed (the container directly below is the cash drawer)")
                .defineListAllowEmpty("atmBlocks", List.of("numismatics:bank_terminal"), () -> "", o -> o instanceof String);
        ATM_FEE = b.comment("Default fee on ATM deposits and withdrawals, paid to the ATM's owner").defineInRange("atmFee", 0.02, 0.0, 1.0);
        ATM_FEE_MAX = b.comment("Highest fee an owner can set in the Rogue Lands (1 = no cap, the default: owners compete)").defineInRange("atmFeeMax", 1.0, 0.0, 1.0);
        ATM_FEE_MAX_SAFE = b.comment("Highest fee an owner can set in Safe Zones (1 = no cap, the default)").defineInRange("atmFeeMaxSafe", 1.0, 0.0, 1.0);
        ATM_FEE_MIN = b.comment("Smallest fee in currency units when the fee isn't 0%").defineInRange("atmFeeMin", 1L, 0L, 1_000_000L);
        ATM_TAX_SHARE = b.comment("Share of each safe-zone ATM fee that goes to the treasury as tax (Rogue Lands ATMs pay none)").defineInRange("atmTaxShare", 0.10, 0.0, 1.0);
        ROBBERY_TAG_SECONDS = b.comment("A robber counts as in a fight for this long (logging out kills them)").defineInRange("robberyTagSeconds", 60, 0, 3600);
        LEDGER_TEST_COINS = b.comment("Only for the ledger backend (tests): items that act as coins, as id=value")
                .defineListAllowEmpty("ledgerTestCoins", List.of(), () -> "", o -> o instanceof String);
        b.pop();

        b.push("status");
        DEFAULT_STATUS = b.comment("Status for new players: PROTECTED (Settler) or PLUNDERER (Drifter)").define("defaultStatus", "PROTECTED");
        NEW_SETTLER_FREE_DAYS = b.comment("Days of free insurance for a player who starts as a Settler (days they play). No joining fee.").defineInRange("newSettlerFreeDays", 3, 0, 60);
        SWITCH_DELAY_HOURS = b.comment("Real-time hours before a status switch takes effect").defineInRange("switchDelayHours", 24, 0, 24 * 14);
        b.pop();

        b.push("deathPenalty");
        PROTECTED_KEEP_XP = b.comment("Settlers also keep their XP").define("protectedKeepXp", true);
        DEBT_REVOKES_PROTECTION = b.comment("A Settler whose death penalty takes their bank below zero loses protection (they keep that death's items)")
                .define("debtRevokesProtection", false);
        DEBT_GRACE_HOURS = b.comment("Hours to bring the bank back up before protection is lost. Doing it in time keeps protection. 0 = instantly.")
                .defineInRange("debtGraceHours", 24, 0, 24 * 14);
        DEBT_REVOKE_THRESHOLD = b.comment("Only revoke when the bank is further below zero than this. 0 = anything below zero.")
                .defineInRange("debtRevokeThreshold", 0L, 0L, Long.MAX_VALUE);
        b.pop();

        b.push("combat");
        COMBAT_TAG_SECONDS = b.comment("Logging out within this many seconds of PvP damage counts as a death").defineInRange("combatTagSeconds", 15, 0, 300);
        GRACE_SECONDS = b.comment("No PvP damage for this long after leaving a safe zone").defineInRange("graceSeconds", 5, 0, 60);
        b.pop();

        b.push("hoes");
        for (var tier : net.minecraft.world.item.Tiers.values()) {
            String name = tier.name().charAt(0) + tier.name().substring(1).toLowerCase(java.util.Locale.ROOT);
            int size = switch (tier) { case NETHERITE -> 9; case DIAMOND -> 7; case IRON -> 5; default -> 3; };
            HOE_AREA.put(tier, b.comment("How many blocks wide, deep and high a " + name.toLowerCase(java.util.Locale.ROOT) + " hoe clears natural leaves or wild plants around the one it breaks. 1 = just that one; even numbers count as one less")
                    .defineInRange("hoeArea" + name, size, 1, 9));
            HOE_CROP_AREA.put(tier, b.comment("How many blocks wide and deep a " + name.toLowerCase(java.util.Locale.ROOT) + " hoe picks ripe crops around the one right-clicked. 1 = just that one")
                    .defineInRange("hoeCropArea" + name, size - 2, 1, 9));
        }
        b.pop();

        b.push("land");
        LAND_BASE_PRICE = b.comment("Base price of one chunk").defineInRange("basePrice", 32L, 0L, Long.MAX_VALUE);
        OUTSKIRTS_SETTLER = b.comment("Outskirts around a Settler's land, in chunks (0 = none). Strangers can't build, break or buy there, and blocks can't be blown up or burnt; PvP stays on").defineInRange("outskirtsSettler", 1, 0, 2);
        OUTSKIRTS_GOVERNMENT = b.comment("Outskirts around government land, in chunks (0 = none)").defineInRange("outskirtsGovernment", 2, 0, 2);
        LAND_PERCENT_PER_OWNED = b.comment("Price rises by this percent for every chunk the buyer already owns").defineInRange("percentPerOwnedChunk", 3.56, 0.0, 1000.0);
        PLOTS_NEARBY_ONLY = b.comment("Chunks bought together must touch the chunk you stand in or land you own, as one connected group").define("buyNearbyOnly", true);
        PLOTS_PER_PURCHASE = b.comment("Most chunks one purchase can include").defineInRange("chunksPerPurchase", 64, 1, 256);
        PLOTS_MAX_AWAY = b.comment("Bought chunks must be within this many chunks of where the buyer stands or land they own").defineInRange("buyMaxChunksAway", 6, 1, 64);
        LAND_LOOT_MULTIPLIER = b.comment("Price multiplier for a chunk that still holds unopened loot chests (villages, temples)").defineInRange("unlootedMultiplier", 3.0, 1.0, 100.0);
        LAND_DONATION_REFUND = b.comment("Share of the price paid that is refunded when a chunk is unclaimed (government can change)").defineInRange("donationRefund", 0.5, 0.0, 1.0);
        WARRANT_DIMENSIONS = b.comment("Dimensions where claiming needs a government warrant")
                .defineListAllowEmpty("warrantDimensions", List.of("minecraft:the_nether", "minecraft:the_end"), () -> "", o -> o instanceof String);
        WARRANT_PRICE_PER_CHUNK = b.comment("Extra price per chunk claimed under a warrant (placeholder, undecided)").defineInRange("warrantPricePerChunk", 256L, 0L, Long.MAX_VALUE);
        ROGUE_SHIPS_UNPROTECTED = b.comment("Ships claimed with AeroClaims can be broken, shot and looted while they're in the Rogue Lands (safe-zone ships stay protected)").define("rogueShipsUnprotected", true);
        WARRANT_DEFAULT_HOURS = b.comment("How long a warrant lasts when the justice doesn't say").defineInRange("warrantDefaultHours", 24, 1, 720);
        WARRANT_MAX_HOURS = b.comment("Longest warrant a justice can issue").defineInRange("warrantMaxHours", 168, 1, 720);
        ROGUE_KILL_KILLER_SHARE = b.comment("Share of a Drifter kill's money that goes to the killer; the rest goes to the government treasury").defineInRange("rogueKillKillerShare", 0.5, 0.0, 1.0);
        NO_FOOD_TRADES = b.comment("Villagers never sell food or crops (all food is player-made). Wandering traders may: they're rare, so it's a gift").define("noFoodTrades", true);
        TRADE_REPLACEMENTS = b.comment("What a villager sells instead of food: \"item=count item\", first match wins. * matches any part of an id; alternatives are split by |. The emerald price and uses stay; food or crops it asked for are dropped.")
                .defineListAllowEmpty("tradeReplacements", java.util.List.of(
                        "minecraft:bread=8 minecraft:bone_meal", "minecraft:pumpkin_pie=4 minecraft:flower_pot", "minecraft:apple=4 farmersdelight:rope",
                        "minecraft:cookie=1 farm_and_charm:feeding_trough", "minecraft:cake=1 farmersdelight:canvas_rug", "minecraft:suspicious_stew=1 farmersdelight:basket",
                        "minecraft:golden_carrot=1 farm_and_charm:scarecrow", "farm_and_charm:farmer_salad=1 minecraft:composter",
                        "farm_and_charm:oat=8 farm_and_charm:oat_seeds", "farm_and_charm:barley=8 farm_and_charm:barley_seeds",
                        "minecraft:rabbit_stew=1 minecraft:campfire", "minecraft:cooked_porkchop=1 farmersdelight:cutting_board", "minecraft:cooked_chicken=1 minecraft:smoker",
                        "minecraft:cooked_cod=8 aquaculture:worm", "minecraft:cooked_salmon=2 aquaculture:fishing_line",
                        "meadow:*cheese_wheel=1 meadow:pine_cheese_rack|1 meadow:milk_can|1 meadow:wooden_flower_box", "meadow:cheese_sandwich=1 meadow:oil_lantern",
                        "vinery:*_wine=1 vinery:oak_wine_rack_small", "vinery:apple_mash=2 vinery:oak_lattice",
                        "*=4 minecraft:paper"), o -> o instanceof String s && s.contains("="));
        LAND_TITLES = b.comment("Show a title with the land's name and owner when a player walks into a different land").define("landTitles", true);
        GOV_LAND_PRICE = b.comment("What one chunk costs the government (/gov land buy). Paid from the treasury; the money leaves the economy")
                .defineInRange("govLandPrice", 128L, 0L, Long.MAX_VALUE);
        GOV_LAND_PERCENT = b.comment("Government land rises by this percent per chunk it has bought (players use percentPerOwnedChunk)")
                .defineInRange("govLandPercentPerChunk", 0.0, 0.0, 1000.0);
        GOV_LAND_COUNT_FREE = b.comment("Count the land the admin set up for free in the government's price rise").define("govLandCountFree", false);
        GOV_LAND_DAILY_PER_PLAYER = b.comment("Most the government may spend on land a day, per active player (0: no limit)")
                .defineInRange("govLandDailyPerPlayer", 0L, 0L, Long.MAX_VALUE);
        GOV_LAND_DAILY_MIN_PLAYERS = b.comment("The daily land limit counts at least this many active players").defineInRange("govLandDailyMinPlayers", 8, 1, 10000);
        LAND_COMPOUND = b.comment("true: each chunk costs percentPerOwnedChunk more than the last (exponential). false: the rise is linear").define("compoundPrice", true);
        PLUNDERER_LAND_NEEDS_WARRANT = b.comment("Drifters need a land warrant (one chunk each) to buy any chunk").define("plundererNeedsWarrant", true);
        PLUNDERER_WARRANT_PRICE_PER_CHUNK = b.comment("Extra one-time price per chunk a Drifter buys under a land warrant").defineInRange("plundererWarrantPricePerChunk", 64L, 0L, Long.MAX_VALUE);
        PLUNDERER_LAND_FEE_PER_CHUNK = b.comment("Daily fee per chunk owned by a Drifter (scaled by the price index's pay factor). Unpaid fees take the bank below zero.").defineInRange("plundererDailyFeePerChunk", 8L, 0L, Long.MAX_VALUE);
        PLUNDERER_LAND_REPOSSESS = b.comment("When a Drifter's bank is too far below zero at billing (landRepossessDebt), the government takes back one of their chunks per day (no refund)").define("plundererRepossess", true);
        NEVER_CLAIMABLE_STRUCTURES = b.comment("Structures whose chunks can never be claimed. Stronghold location stays hidden: refusals use the same message as decoys and warrant dimensions.")
                .defineListAllowEmpty("neverClaimableStructures", List.of("minecraft:stronghold", "betterstrongholds:stronghold"), () -> "", o -> o instanceof String);
        STRUCTURE_BUFFER_CHUNKS = b.comment("Also refuse this many chunks around those structures, so the edge cannot be mapped").defineInRange("structureBufferChunks", 2, 0, 16);
        DECOY_CHUNKS_PER_1000 = b.comment("Random unclaimable decoy chunks per 1000 chunks, fixed by world seed").defineInRange("decoyChunksPer1000", 4, 0, 100);
        REFUSAL_MESSAGE = b.comment("The one message every unclaimable chunk gives").define("refusalMessage", "This land is not for sale.");
        b.pop();

        b.push("bounty");
        BOUNTY_ENABLED = b.define("enabled", true);
        BOUNTY_MIN_ONLINE = b.comment("Players online before a bounty starts").defineInRange("minOnline", 3, 2, 100);
        BOUNTY_SURVIVE_MINUTES = b.comment("Online minutes the target must survive. The timer pauses while they are offline.").defineInRange("surviveMinutes", 60, 1, 24 * 60);
        BOUNTY_KILL_REWARD = b.comment("Paid to the killer (placeholder, undecided)").defineInRange("killReward", 512L, 0L, Long.MAX_VALUE);
        PLACED_BOUNTY_MIN = b.comment("Smallest bounty a player or the government can place (paid up front and held until claimed)").defineInRange("placedMin", 16L, 1L, Long.MAX_VALUE);
        PLACED_BOUNTY_HOURS = b.comment("Hours a placed bounty stays up; unclaimed, its money goes back to whoever paid").defineInRange("placedHours", 72, 1, 24 * 30);
        GOV_BOUNTY_DAILY_MAX = b.comment("Most the treasury can put into bounties each day").defineInRange("govDailyMax", 512L, 0L, Long.MAX_VALUE);
        BOUNTY_SURVIVAL_REWARD = b.comment("Paid to a target who survives (placeholder, undecided)").defineInRange("survivalReward", 256L, 0L, Long.MAX_VALUE);
        BOUNTY_ACTIVE_DAYS = b.comment("Daily bounty picks from whitelisted players who logged in within this many days (0 = online only)").defineInRange("activeDays", 7, 0, 90);
        BOUNTY_REROLL_HOURS = b.comment("Reroll the daily bounty if the picked player stays offline for this many real hours (0 = never)").defineInRange("rerollHours", 24, 0, 168);
        b.pop();

        b.push("mobs");
        SAFE_ZONE_HOSTILE_MOBS = b.comment("Allow hostile mobs to spawn naturally and from spawners inside Safe Zones (admin-only override; creeper/enderman griefing stays blocked by claims)").define("safeZoneHostileMobs", true);
        MOB_SURFACE_BALANCE = b.comment("Reserve part of the Overworld hostile mob cap for surface and upper caves (Y >= deepCaveY) so deep Tectonic/YUNG caverns cannot steal 100% of spawns").define("surfaceBalance", true);
        MOB_DEEP_Y = b.comment("Y level below which caves count as deep caverns for hostile mob balancing").defineInRange("deepCaveY", 0, -64, 64);
        MOB_DEEP_SHARE_PERCENT = b.comment("Max percent of each player's Overworld hostile mob cap (70) that deep caverns may use while a player is above deepCaveY").defineInRange("deepSharePercent", 50, 10, 100);
        b.pop();

        b.push("market");
        STARTING_TREASURY = b.comment("Money the treasury starts with on a new world. After that, new money only comes from shipping to the Mainland,",
                        "so the market can buy from the first players.").defineInRange("startingTreasury", 8_000L, 0L, Long.MAX_VALUE);
        EMPTY_PRICE_MULTIPLIER = b.comment("Price of an item when the warehouse holds none, as a multiple of its base value.",
                        "At the target stock the price is the base value; above it the price keeps falling toward zero (no floor).")
                .defineInRange("emptyPriceMultiplier", 2.0, 1.01, 100.0);
        TARGET_STOCK_VALUE = b.comment("Target stock of each item: this much money's worth of it (so cheap goods need big piles)")
                .defineInRange("targetStockValue", 4096.0, 1.0, 1e9);
        TARGET_STOCK_MIN = b.comment("Smallest target stock for any item").defineInRange("targetStockMin", 1.0, 1.0, 1e9);
        TARGET_STOCK_MAX = b.comment("Largest target stock for any item").defineInRange("targetStockMax", 16384.0, 1.0, 1e9);
        FOOD_SURCHARGE = b.comment("Extra charged when the government sells food, as a share of the price (goes to the treasury)")
                .defineInRange("foodSurcharge", 0.1, 0.0, 10.0);
        FARM_GOODS = b.comment("The farmer's market buys and sells every food and drink (anything with a food component) and every crop",
                        "(item tag c:crops), plus anything listed here (cakes and cheese wheels are blocks with no food component; wood, water plants and farm animals' hides are farmed too).",
                        "'*' matches anything and a leading '-' takes items back out.")
                .defineListAllowEmpty("farmGoods", List.of("minecraft:cake", "*:*cake", "*:*_pie", "*:*cheese_wheel*", "minecraft:sugar_cane",
                        "minecraft:pumpkin", "minecraft:melon", "minecraft:wheat", "minecraft:egg", "naturalist:duck_egg", "minecraft:honeycomb", "minecraft:white_wool",
                        "*:*_log", "-*:stripped_*", "minecraft:crimson_stem", "minecraft:warped_stem", "minecraft:bamboo", "mynethersdelight:powdery_block", "minecraft:mangrove_roots",
                        "farmersdelight:rice_panicle", "minecraft:kelp", "minecraft:seagrass", "minecraft:poppy", "minecraft:leather", "minecraft:feather", "minecraft:rabbit_hide",
                        "minecraft:brown_mushroom", "minecraft:red_mushroom", "minecraft:crimson_fungus", "minecraft:warped_fungus",
                        "farmersdelight:straw", "supplementaries:flax", "minecraft:vine", "minecraft:glow_lichen", "minecraft:sea_pickle", "aquaculture:worm", "aquaculture:jellyfish", "aquaculture:goldfish",
                        "bakery:chocolate_gateau", "bakery:chocolate_tart", "bakery:linzer_tart", "bakery:glowberry_tart", "bakery:pudding", "meadow:cheese_tart", "mynethersdelight:bread_loaf",
                        "-minecraft:rotten_flesh", "-minecraft:spider_eye", "-minecraft:poisonous_potato", "-solonion:*", "-supplementaries:lumisene_bottle",
                        "-*:*knife*", "-*:*_block_entity", "-displaydelight:*", "-*:*creative*"), () -> "", o -> o instanceof String);
        FARM_CUTS = b.comment("Each food trades in one form, the one that stacks. These are slices and cuts, raw or cooked, of foods that trade whole:",
                        "neither market trades them. They keep their value, so dishes made with them cost the same.",
                        "'*' matches anything and a leading '-' takes items back out.")
                .defineListAllowEmpty("farmCuts", List.of("farmersdelight:*_slice", "bakery:*_slice", "meadow:*_slice",
                        "minecraft:melon_slice", "aquaculture:fish_fillet_raw", "aquaculture:fish_fillet_cooked",
                        "ubesdelight:ube_cake_slice", "ends_delight:chorus_fruit_pie_slice", "ends_delight:raw_dragon_meat_cuts", "ends_delight:roasted_dragon_meat_cuts", "mynethersdelight:magma_cake_slice",
                        "moredelight:bread_slice", "mynethersdelight:slices_of_bread",
                        "farmersdelight:bacon", "farmersdelight:cooked_bacon", "farm_and_charm:bacon", "farmersdelight:minced_beef", "farmersdelight:beef_patty",
                        "farm_and_charm:minced_beef", "farmersdelight:chicken_cuts", "farmersdelight:cooked_chicken_cuts", "farm_and_charm:chicken_parts", "brewery:half_chicken",
                        "farmersdelight:mutton_chops", "farmersdelight:cooked_mutton_chops", "farm_and_charm:lamb_ham", "farm_and_charm:cooked_lamb_ham",
                        "mynethersdelight:hoglin_sausage", "mynethersdelight:roasted_sausage", "mynethersdelight:minced_strider",
                        "ends_delight:shulker_meat_slice", "ends_delight:roasted_shulker_meat_slice", "oceansdelight:fugu_slice", "oceansdelight:cut_tentacles",
                        "farmersdelight:cabbage_leaf", "moredelight:diced_potatoes", "ubesdelight:garlic_chop", "ubesdelight:ginger_chop",
                        "minersdelight:vegan_patty", "ends_delight:chorus_fruit_grain"), () -> "", o -> o instanceof String);
        FARM_SLICED = b.comment("Whole foods that don't stack, so their slices trade instead of them")
                .defineListAllowEmpty("farmSliced", List.of(), () -> "", o -> o instanceof String);
        RECIPE_TYPE_COSTS = b.comment("Extra cost added to every recipe of a type, as recipe_type=value, for ingredients the recipe doesn't list",
                        "(Vinery pours grape juice into the barrel, so its wines would otherwise look almost free).")
                .defineListAllowEmpty("recipeTypeCosts", List.of("vinery:wine_fermentation=4.0"), () -> "", o -> o instanceof String);
        PLAIN_COMPONENTS = b.comment("Item data the markets ignore, so these items still trade as plain goods (Vinery stamps every wine's year)")
                .defineListAllowEmpty("plainComponents", List.of("vinery:wine_year"), () -> "", o -> o instanceof String);
        PLAIN_DATA_KEYS = b.comment("Custom data keys the markets ignore (Brewery stamps a beer's quality)")
                .defineListAllowEmpty("plainDataKeys", List.of("brewery.beer_quality"), () -> "", o -> o instanceof String);
        DISH_STOCK_SHARE = b.comment("A dish or drink's normal stock, as a share of a raw good's (crops keep the full amount). Small, so a few huge",
                        "kitchens can't drain the treasury.").defineInRange("dishStockShare", 0.10, 0.001, 1.0);
        VINTAGE_DAYS = b.comment("Minecraft days per Vintage, for wine and cheese (6 = 2 hours of the server running). Vinery's wine follows this too")
                .defineInRange("vintageDays", 6, 1, 100000);
        VINTAGE_BONUS = b.comment("The farmer's market pays this much more per Vintage, as a share of the current price (that sale only)")
                .defineInRange("vintageBonus", 0.10, 0.0, 10.0);
        VINTAGE_MAX_BONUS = b.comment("The most the age bonus can add (2.0 = +200%, 3x base price at Vintage 20)").defineInRange("vintageMaxBonus", 2.00, 0.0, 10.0);
        VINTAGE_BUY_SURCHARGE = b.comment("Extra charged when the market sells wine or cheese (it comes out fresh). Always kept above",
                        "vintageMaxBonus, so buying, aging and reselling never pays.").defineInRange("vintageBuySurcharge", 2.10, 0.0, 100.0);
        VINTAGE_CHEESE = b.comment("Cheese that ages: stamped with the Vintage it was made in, shown as a \"Vintage N\" line")
                .defineListAllowEmpty("vintageCheese", List.of("meadow:cheese_wheel", "meadow:sheep_cheese_wheel", "meadow:buffalo_cheese_wheel",
                        "meadow:grain_cheese_wheel", "meadow:goat_cheese_wheel", "meadow:amethyst_cheese_wheel", "meadow:warped_cheese_wheel"),
                        () -> "", o -> o instanceof String);
        VINTAGE_CHEESE_EFFECTS = b.comment("Aged cheese slices (they age too) and the effect eating one gives, as item=effect")
                .defineListAllowEmpty("vintageCheeseEffects", List.of("meadow:cheese_slice=farmersdelight:nourishment",
                        "meadow:sheep_cheese_slice=farmersdelight:comfort", "meadow:buffalo_cheese_slice=minecraft:haste",
                        "meadow:grain_cheese_slice=minecraft:speed", "meadow:goat_cheese_slice=minecraft:jump_boost",
                        "meadow:amethyst_cheese_slice=minecraft:luck", "meadow:warped_cheese_slice=minecraft:fire_resistance"),
                        () -> "", o -> o instanceof String);
        VINTAGE_EFFECT_MINUTES = b.comment("Minutes of the cheese effect per Vintage (level I)").defineInRange("vintageEffectMinutes", 4, 0, 1000);
        VINTAGE_EFFECT_MAX_MINUTES = b.comment("Longest cheese effect, in minutes").defineInRange("vintageEffectMaxMinutes", 20, 0, 10000);
        VINTAGE_NO_BONUS = b.comment("Wines whose age does nothing, so they get no age bonus")
                .defineListAllowEmpty("vintageNoBonus", List.of("vinery:chorus_wine", "vinery:creepers_crush", "vinery:mellohi_wine"),
                        () -> "", o -> o instanceof String);
        FARM_IMPORTS = b.comment("What the farmer's market sells from the Mainland, never runs out of, and never buys back. The money",
                        "leaves the server (it pays the Mainland), so nothing is created.")
                .defineListAllowEmpty("farmImports", List.of("*:*_seeds", "*:*_seed", "*:*_seeds_red", "*:*_seeds_white", "-*:*_seeds_block",
                        "farm_and_charm:kernels", "*:*_sapling", "minecraft:mangrove_propagule", "minecraft:bone_meal",
                        "*:*fertilizer*", "*:*fertiliser*", "-minecraft:torchflower_seeds", "-*:*_bucket"),
                        () -> "", o -> o instanceof String);
        IMPORT_PRICE_MULTIPLIER = b.comment("Mainland imports cost this many times their base value (always above the highest market price, so nobody",
                        "can buy an import and sell it to the market for a profit)").defineInRange("importPriceMultiplier", 3.0, 0.0, 1000.0);
        MARKET_GROUPS = b.comment("Interchangeable goods pooled into one shared stock, price and JEI-style cycling slot in price lists (shop buy still lists each in-stock variant).",
                        "Format: \"Group Name=item1,item2,...\" (first active item anchors stock and history).")
                .defineListAllowEmpty("marketGroups", List.of(
                        "Eggs=minecraft:egg,naturalist:duck_egg",
                        "Mushrooms=minecraft:brown_mushroom,minecraft:red_mushroom",
                        "Red Grapes=vinery:red_grape,vinery:taiga_grapes_red,vinery:savanna_grapes_red,vinery:jungle_grapes_red",
                        "White Grapes=vinery:white_grape,vinery:taiga_grapes_white,vinery:savanna_grapes_white,vinery:jungle_grapes_white",
                        "Common Fish=aquaculture:bluegill,aquaculture:atlantic_herring,aquaculture:blackfish,aquaculture:pink_salmon,aquaculture:pollock,aquaculture:rainbow_trout,aquaculture:smallmouth_bass,aquaculture:brown_trout,aquaculture:carp,aquaculture:minnow,aquaculture:perch,aquaculture:piranha,aquaculture:boulti,aquaculture:synodontis",
                        "Medium Fish=aquaculture:atlantic_cod,aquaculture:catfish,aquaculture:gar,aquaculture:bayad,aquaculture:tambaqui,aquaculture:red_grouper",
                        "Shrooma Fish=aquaculture:brown_shrooma,aquaculture:red_shrooma",
                        "Trophy Fish=aquaculture:tuna,aquaculture:pacific_halibut,aquaculture:atlantic_halibut,aquaculture:arapaima,aquaculture:capitaine,aquaculture:muskellunge"),
                        () -> "", o -> o instanceof String s && dev.neoplex.core.rules.MarketGroups.valid(s));
        RAW_GOODS = b.comment("The only items the government market buys and sells: raw materials, not things players craft.",
                        "'*' matches anything and a leading '-' takes items back out. Metals trade as ingots only, so nobody can",
                        "profit by turning one form into another. Bank terminals are here because the government is their only source.")
                .defineListAllowEmpty("rawGoods", List.of(
                        "*:*_log", "-*:stripped_*", "minecraft:crimson_stem", "minecraft:warped_stem", "minecraft:bamboo", "mynethersdelight:powdery_block", "minecraft:mangrove_roots", "*:*_sapling",
                        "minecraft:dirt", "minecraft:cobblestone", "minecraft:cobbled_deepslate", "minecraft:sand", "minecraft:red_sand",
                        "minecraft:gravel", "minecraft:clay_ball", "minecraft:flint", "minecraft:netherrack", "minecraft:end_stone",
                        "minecraft:blackstone", "minecraft:basalt", "minecraft:tuff", "minecraft:calcite", "minecraft:granite", "minecraft:diorite", "minecraft:andesite", "minecraft:soul_sand",
                        "minecraft:mud", "minecraft:moss_block", "minecraft:grass_block", "minecraft:deepslate", "minecraft:stone", "minecraft:terracotta", "minecraft:dripstone_block", "minecraft:rooted_dirt", "minecraft:podzol", "minecraft:mycelium",
                        "minecraft:sponge", "minecraft:shroomlight", "minecraft:cobweb", "minecraft:sculk", "minecraft:crimson_nylium", "minecraft:warped_nylium",
                        "create:limestone", "create:scoria", "create:scorchia", "meadow:limestone", "meadow:cobbled_limestone",
                        "yungscavebiomes:ancient_sand", "yungscavebiomes:ancient_sandstone", "yungscavebiomes:rare_ice", "supplementaries:ash",
                        "minecraft:soul_soil", "minecraft:obsidian", "minecraft:crying_obsidian", "minecraft:ice",
                        "minecraft:coal", "minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:copper_ingot", "create:zinc_ingot",
                        "minecraft:diamond", "minecraft:lapis_lazuli", "minecraft:redstone", "minecraft:quartz",
                        "minecraft:amethyst_shard", "minecraft:ancient_debris", "minecraft:glowstone_dust", "meadow:alpine_salt", "minecraft:echo_shard",
                        "minecraft:string", "minecraft:bone", "minecraft:gunpowder", "minecraft:rotten_flesh", "minecraft:spider_eye",
                        "minecraft:ender_pearl", "minecraft:blaze_rod", "minecraft:slime_ball", "minecraft:leather", "minecraft:feather",
                        "minecraft:ink_sac", "minecraft:glow_ink_sac", "minecraft:ghast_tear", "minecraft:phantom_membrane",
                        "minecraft:shulker_shell", "minecraft:nether_star", "minecraft:heart_of_the_sea", "minecraft:nautilus_shell",
                        "minecraft:prismarine_shard", "minecraft:prismarine_crystals", "minecraft:egg", "naturalist:duck_egg", "minecraft:honeycomb", "minecraft:white_wool",
                        "minecraft:wheat", "minecraft:wheat_seeds", "minecraft:carrot", "minecraft:potato", "minecraft:beetroot",
                        "minecraft:sugar_cane", "minecraft:pumpkin", "minecraft:melon", "minecraft:apple", "minecraft:cocoa_beans",
                        "minecraft:sweet_berries", "minecraft:cactus", "minecraft:kelp", "minecraft:nether_wart", "minecraft:chorus_fruit",
                        "minecraft:brown_mushroom", "minecraft:red_mushroom", "minecraft:crimson_fungus", "minecraft:warped_fungus",
                        "farmersdelight:straw", "supplementaries:flax", "minecraft:vine", "minecraft:glow_lichen", "minecraft:sea_pickle", "aquaculture:worm", "aquaculture:jellyfish", "aquaculture:goldfish",
                        "minecraft:beef", "minecraft:porkchop", "minecraft:chicken", "minecraft:mutton", "minecraft:rabbit",
                        "minecraft:cod", "minecraft:salmon", "farmersdelight:tomato", "farmersdelight:onion", "farmersdelight:cabbage",
                        "farmersdelight:rice_panicle", "ubesdelight:garlic", "ubesdelight:ginger", "ubesdelight:lemongrass", "ubesdelight:ube",
                        "numismatics:bank_terminal",
                        "create:ochrum", "create:crimsite", "create:asurine", "create:veridium", "cgs:lead_ingot", "cgs:sulfur", "cgs:guano", "createpropulsion:platinum_ingot", "createpropulsion:pine_resin", "aquaculture:neptunium_ingot", "mynethersdelight:hoglin_hide",
                        "minecraft:dragon_breath", "ends_delight:dragon_tooth", "minecraft:wither_rose", "minecraft:heavy_core",
                        "minecraft:rabbit_hide", "minecraft:rabbit_foot", "minecraft:magma_cream", "minecraft:breeze_rod", "minecraft:turtle_scute", "minecraft:armadillo_scute", "minecraft:ochre_froglight", "minecraft:pearlescent_froglight", "minecraft:verdant_froglight", "minecraft:snowball", "minecraft:seagrass", "minecraft:poppy", "naturalist:antler", "naturalist:fur", "naturalist:hide", "naturalist:tooth", "naturalist:snail_shell", "naturalist:scorpion_poison_gland", "naturalist:fat", "naturalist:glow_goop", "naturalist:azure_froglass", "naturalist:crimson_froglass", "naturalist:verdant_froglass", "mynethersdelight:strider_rock", "aquaculture:arrau_turtle", "aquaculture:box_turtle"), () -> "", o -> o instanceof String);
        ITEM_TARGETS = b.comment("Per-item targets, as item_id=price/supply. The target price is what the item costs at normal stock; the target",
                        "supply is how much stock is normal (bigger = the price moves more slowly). 'auto' keeps the worked-out value.",
                        "The treasurer changes these by vote (targetPrice and targetSupply).")
                .defineListAllowEmpty("itemTargets", List.of(
                        "minecraft:gunpowder=auto/20000", "minecraft:cobblestone=auto/16384",
                        "minecraft:gravel=auto/16384", "minecraft:sand=auto/16384",
                        "minecraft:iron_ingot=auto/12000", "minecraft:gold_ingot=auto/8192"), () -> "",
                        o -> o instanceof String s && dev.neoplex.core.rules.ItemTargets.valid(s));
        NOT_BOUGHT = b.comment("Items the government won't buy (e.g. floods from automated farms). The treasurer changes this by vote.")
                .defineListAllowEmpty("notBought", List.of(), () -> "", o -> o instanceof String);
        STOCK_REFRESH_SECONDS = b.comment("How often the warehouse vaults are counted").defineInRange("stockRefreshSeconds", 5, 1, 600);
        STOCK_HOLD_MINUTES = b.comment("What players sell to a market can't be bought until this many real minutes have passed, so staff can move it to Storage first. 0 = on sale at once (default)")
                .defineInRange("stockHoldMinutes", 0, 0, 10080);
        AUDIT_TOLERANCE = b.comment("Stock gaps up to this many items (e.g. items in transit on belts) aren't flagged by the audit")
                .defineInRange("auditTolerance", 64, 0, 1_000_000);
        BASE_VALUES = b.comment("Starting value of raw materials, as item_id=value; '*' matches anything (e.g. *:*_log=1).",
                        "Every other item's base value is worked out from its recipes. Base values set each item's target stock and price scale.")
                .defineListAllowEmpty("baseValues", List.of(
                        "*:*_log=1", "*:*_stem=1", "create:ochrum=1.8", "create:crimsite=1.8", "create:asurine=0.8", "create:veridium=1.3",
                        "create:brass_ingot=6", "create:rose_quartz=4", "create:electron_tube=8",
                        "create:precision_mechanism=24", "create:sturdy_sheet=12", "create:blaze_burner=16",
                        "create:blaze_cake=18", "createbigcannons:steel_ingot=10", "createbigcannons:cast_iron_ingot=4",
                        "createdieselgenerators:diesel_bucket=16", "createdieselgenerators:biodiesel_bucket=14",
                        "createdieselgenerators:gasoline_bucket=18", "aeronautics:levitite=16", "cgs:lead_ingot=3", "cgs:sulfur=1", "cgs:guano=0.5", "createbigcannons:bronze_ingot=2", "createpropulsion:platinum_ingot=10", "createpropulsion:pine_resin=0.5", "aquaculture:neptunium_ingot=40", "mynethersdelight:hoglin_hide=3", "minecraft:rabbit_hide=1.5", "minecraft:rabbit_foot=4", "minecraft:magma_cream=0.8", "minecraft:breeze_rod=8", "minecraft:turtle_scute=4", "minecraft:armadillo_scute=4", "minecraft:ochre_froglight=2", "minecraft:pearlescent_froglight=2", "minecraft:verdant_froglight=2", "minecraft:seagrass=0.25", "minecraft:poppy=0.25", "minecraft:pufferfish=2", "meadow:raw_buffalo_meat=2", "naturalist:antler=2", "naturalist:fur=1.5", "naturalist:hide=3", "naturalist:tooth=1", "naturalist:snail_shell=1", "naturalist:scorpion_poison_gland=2", "naturalist:fat=1", "naturalist:glow_goop=0.12", "naturalist:azure_froglass=0.5", "naturalist:crimson_froglass=0.5", "naturalist:verdant_froglass=0.5", "mynethersdelight:strider_rock=1", "aquaculture:arrau_turtle=2", "aquaculture:box_turtle=1", "aquaculture:worm=0.5", "aquaculture:jellyfish=5", "aquaculture:goldfish=6",
                        "aquaculture:bluegill=2", "aquaculture:atlantic_cod=4", "aquaculture:catfish=4", "aquaculture:gar=4", "aquaculture:bayad=4", "aquaculture:tambaqui=4", "aquaculture:red_grouper=4", "aquaculture:brown_shrooma=5", "aquaculture:red_shrooma=5", "aquaculture:tuna=10", "aquaculture:pacific_halibut=10", "aquaculture:atlantic_halibut=10", "aquaculture:arapaima=10", "aquaculture:capitaine=10", "aquaculture:muskellunge=10",
                        "farmersdelight:ham=8", "minersdelight:squid=5", "minersdelight:glow_squid=12", "minersdelight:tentacles=0.5", "minersdelight:silverfish_eggs=0.5", "ends_delight:shulker_meat=2", "ends_delight:raw_ender_mite_meat=1", "ends_delight:enderman_gristle=1", "*:stripped_*=1", "minecraft:bamboo=0.25", "mynethersdelight:powdery_block=1", "minecraft:mangrove_roots=0.4", "*:*_sapling=0.1", "minecraft:mangrove_propagule=0.1", "*:*_seeds=0.05", "*:*_seed=0.05", "*:*_seeds_*=0.05", "farm_and_charm:kernels=0.05", "*:*_leaves=0.05",
                        "minecraft:dirt=0.05", "minecraft:grass_block=0.1", "minecraft:cobblestone=0.1", "minecraft:cobbled_deepslate=0.1",
                        "minecraft:sand=0.1", "minecraft:red_sand=0.1", "minecraft:gravel=0.1", "minecraft:clay_ball=0.25", "minecraft:flint=0.2",
                        "minecraft:netherrack=0.05", "minecraft:end_stone=0.2", "minecraft:blackstone=0.1", "minecraft:basalt=0.1",
                        "minecraft:tuff=0.1", "minecraft:calcite=0.2", "minecraft:granite=0.1", "minecraft:diorite=0.1", "minecraft:andesite=0.1",
                        "minecraft:soul_sand=0.2", "minecraft:soul_soil=0.2", "minecraft:obsidian=4", "minecraft:crying_obsidian=6",
                        "minecraft:ice=0.2", "minecraft:snowball=0.05", "minecraft:mud=0.1", "minecraft:moss_block=0.3",
                        "minecraft:deepslate=0.1", "minecraft:dripstone_block=0.15", "minecraft:rooted_dirt=0.1", "minecraft:podzol=0.2", "minecraft:mycelium=0.3",
                        "minecraft:sponge=4", "minecraft:shroomlight=1", "minecraft:cobweb=0.5", "minecraft:sculk=0.25", "minecraft:crimson_nylium=0.2", "minecraft:warped_nylium=0.2",
                        "create:limestone=0.15", "create:scoria=0.15", "create:scorchia=0.15", "meadow:limestone=0.15", "meadow:cobbled_limestone=0.15",
                        "yungscavebiomes:ancient_sand=0.15", "yungscavebiomes:ancient_sandstone=0.2", "yungscavebiomes:rare_ice=0.4", "supplementaries:ash=0.1",
                        "minecraft:coal=1", "minecraft:iron_ingot=4", "minecraft:iron_nugget=0.45", "minecraft:gold_ingot=8",
                        "minecraft:gold_nugget=0.9", "minecraft:copper_ingot=1.5", "create:zinc_ingot=2.5", "minecraft:raw_iron=3", "minecraft:raw_copper=1", "minecraft:raw_gold=6", "create:raw_zinc=2",
                        "minecraft:diamond=64", "numismatics:bank_terminal=2048", "minecraft:emerald=32", "minecraft:lapis_lazuli=1.5", "minecraft:redstone=1",
                        "minecraft:quartz=1.5", "minecraft:amethyst_shard=1", "minecraft:ancient_debris=256", "minecraft:glowstone_dust=1", "meadow:alpine_salt=0.5", "minecraft:echo_shard=16",
                        "minecraft:string=0.5", "minecraft:bone=0.5", "minecraft:gunpowder=2", "minecraft:rotten_flesh=0.1",
                        "minecraft:spider_eye=1", "minecraft:ender_pearl=8", "minecraft:blaze_rod=8", "minecraft:slime_ball=2",
                        "minecraft:leather=3", "minecraft:feather=0.5", "minecraft:ink_sac=0.5", "minecraft:glow_ink_sac=2",
                        "minecraft:ghast_tear=16", "minecraft:phantom_membrane=6", "minecraft:shulker_shell=64", "minecraft:nether_star=2048",
                        "minecraft:dragon_breath=4", "ends_delight:dragon_tooth=4", "minecraft:wither_rose=4", "minecraft:heavy_core=256",
                        "minecraft:dragon_egg=8192", "minecraft:elytra=1024", "minecraft:trident=256", "minecraft:totem_of_undying=256",
                        "minecraft:heart_of_the_sea=128", "minecraft:nautilus_shell=16", "minecraft:prismarine_shard=1",
                        "minecraft:prismarine_crystals=1.5", "minecraft:egg=0.5", "naturalist:duck_egg=0.5", "minecraft:honeycomb=2", "minecraft:white_wool=2",
                        "minecraft:wheat=1", "minecraft:wheat_seeds=0.05", "minecraft:carrot=1", "minecraft:potato=1",
                        "minecraft:beetroot=1", "minecraft:sugar_cane=0.5", "minecraft:pumpkin=2", "minecraft:melon=2", "minecraft:melon_slice=0.3",
                        "minecraft:brown_mushroom=1", "minecraft:red_mushroom=1", "minecraft:crimson_fungus=1", "minecraft:warped_fungus=1",
                        "farmersdelight:rice_panicle=1", "farmersdelight:straw=0.3", "supplementaries:flax=1", "minecraft:vine=0.25", "minecraft:glow_lichen=0.3", "minecraft:sea_pickle=0.5",
                        "minecraft:apple=1", "minecraft:cocoa_beans=1", "minecraft:sweet_berries=0.5", "minecraft:cactus=0.25",
                        "minecraft:kelp=0.25", "minecraft:nether_wart=1", "minecraft:chorus_fruit=1", "minecraft:beef=2",
                        "minecraft:porkchop=2", "minecraft:chicken=2", "minecraft:mutton=2", "minecraft:rabbit=2", "minecraft:cod=2",
                        "minecraft:salmon=2", "minecraft:milk_bucket=12", "minecraft:water_bucket=11", "minecraft:lava_bucket=12",
                        "*:*_smithing_template=32", "minecraft:netherite_upgrade_smithing_template=256", "minecraft:experience_bottle=4", "minecraft:enchanted_book=32",
                        "numismatics:spur=1", "numismatics:bevel=8", "numismatics:sprocket=16", "numismatics:cog=64",
                        "numismatics:crown=512", "numismatics:sun=4096",
                        // Food made in ways recipes can't show (Meadow's wooden buckets, Bakery's cakes decorated on a blank cake)
                        "meadow:wooden_*milk_bucket=1.5", "meadow:wooden_water_bucket=0.5",
                        "bakery:chocolate_cake=6", "bakery:chocolate_gateau=7", "bakery:strawberry_cake=6", "bakery:sweetberry_cake=6",
                        "bakery:chocolate_tart=6", "bakery:linzer_tart=6", "bakery:glowberry_tart=6", "bakery:pudding=6",
                        "bakery:*_cake_slice=1.5", "bakery:chocolate_gateau_slice=1.8", "bakery:apple_pie_slice=1.5", "bakery:bundt_cake_slice=1.5",
                        "bakery:chocolate_tart_slice=1.5", "bakery:glowberry_pie_slice=1.5", "bakery:linzer_tart_slice=1.5", "bakery:pudding_slice=1",
                        "bakery:*_cupcake=1.6", "bakery:*_glazed_cookie=0.8", "bakery:jam_roll=3", "bakery:cornet=0.6"), () -> "", o -> o instanceof String s && s.contains("="));
        IGNORED_RECIPE_TYPES = b.comment("Recipe types left out when working out base values, because their output is random or",
                        "their ingredient list doesn't show the whole cost (washing, crushing, sequenced assembly, molds, fermenting)")
                .defineListAllowEmpty("ignoredRecipeTypes", List.of("create:splashing", "create:crushing", "create:milling", "create:haunting",
                        "create:sequenced_assembly", "createdieselgenerators:compression_molding",
                        "createdieselgenerators:basin_fermenting", "createdieselgenerators:hammering"), () -> "", o -> o instanceof String);
        COOKING_MARKUP = b.comment("A dish is worth its ingredients plus craftMarkup plus this share, for the cooking").defineInRange("cookingMarkup", 0.2, 0.0, 10.0);
        CROP_VALUES = b.comment("Starting base values for whole item tags, used for crops and raw foods that baseValues doesn't list:",
                        "\"tag=value\". Modded crops get a value this way, so dishes made from them can be priced from their recipes.")
                .defineListAllowEmpty("tagBaseValues", List.of("c:crops=1", "c:mushrooms=1", "c:foods/vegetable=1", "c:foods/fruit=1",
                        "c:foods/berry=0.5", "c:foods/raw_meat=2", "c:foods/raw_fish=2", "c:foods/raw_meats=2", "c:foods/raw_fishes=2"),
                        () -> "", o -> o instanceof String);
        CRAFT_MARKUP = b.comment("A crafted item is worth its ingredients plus this share, for the work").defineInRange("craftMarkup", 0.05, 0.0, 10.0);
        RARITY_VALUES = b.comment("Base value of items with no listed value and no recipe, by rarity: common, uncommon, rare, epic")
                .defineList("rarityValues", List.of(1.0, 16.0, 64.0, 256.0), () -> 1.0, o -> o instanceof Double d && d >= 0);
        b.pop();

        b.push("government");
        WAGE_BASE = b.comment("Government employee wage per active hour at price index 100 (scaled by the index)").defineInRange("wageBase", 48L, 0L, 1_000_000L);
        WAGE_MAX_HOURS = b.comment("Paid hours per employee per day").defineInRange("wageMaxHoursPerDay", 8, 0, 24);
        AFK_MINUTES = b.comment("Minutes without moving before a player stops counting as active").defineInRange("afkMinutes", 5, 1, 60);
        b.pop();

        b.push("priceIndex");
        INDEX_BASKET = b.comment("Everyday goods in the price index (their government price vs base value; 100 = at base)")
                .defineListAllowEmpty("basket", List.of("minecraft:oak_log", "minecraft:iron_ingot", "minecraft:coal", "minecraft:redstone",
                        "minecraft:wheat", "minecraft:cobblestone", "minecraft:copper_ingot", "minecraft:string", "minecraft:beef",
                        "minecraft:leather"), () -> "", o -> o instanceof String);
        INDEX_AVERAGE_DAYS = b.comment("Wages and hire costs follow the average index over this many days").defineInRange("averageDays", 7, 1, 60);
        PAY_MAX_DAILY_CHANGE = b.comment("Wages and hire costs move at most this much a day, up or down").defineInRange("maxDailyChange", 0.05, 0.0, 1.0);
        RECRUITS_BASE_COSTS = b.comment("Villager Recruits hire costs at index 100 (setting=amount), scaled by the index each day",
                        "Upkeep (RecruitsPaymentAmount) is scaled too.")
                .defineListAllowEmpty("recruitsBaseCosts", List.of("RecruitCost=8", "BowmanCost=12", "CrossbowmanCost=16", "ShieldmanCost=20",
                        "HorsemanCost=40", "NomadCost=38", "RecruitsPaymentAmount=1"), () -> "", o -> o instanceof String s && s.contains("="));
        b.pop();

        b.push("farmTax");
        TAX_CROPS = b.comment("Share of crops harvested on players' claims taken as goods into the government storehouse").defineInRange("crops", 0.05, 0.0, 1.0);
        TAX_MOBS = b.comment("Share of mob drops from kills on players' claims taken into the storehouse").defineInRange("mobDrops", 0.10, 0.0, 1.0);
        b.pop();

        b.push("quests");
        QUEST_MONEY = b.comment("Finished quests pay their neoplex_plex_<amount> reward as new Mainland money into the claimer's bank, once per player per quest").define("questMoney", true);
        QUESTS_PER_PLAYER = b.comment("Each player keeps their own quest book: no FTB quest teams (parties) can be made, and any that exist are closed, with their quest progress copied to every member. Land teams are separate and unaffected").define("questsPerPlayer", true);
        QUEST_HARVESTS = b.comment("Quest steps tagged neoplex_gather count what a player harvests, catches or kills, and what machines gather on their land. If false, holding the items finishes them").define("questsCountHarvests", true);
        QUEST_MAX_REWARD = b.comment("The most one quest reward can pay").defineInRange("questMaxReward", 200L, 1L, 100000L);
        b.pop();

        b.push("shipBounties");
        SHIP_BOUNTY_PLEX = b.comment("AMBUSH's ship bounties cost coins and pay new Mainland money instead of emeralds").define("shipBountyPlex", true);
        SHIP_BOUNTY_NOTICE_PRICE = b.comment("What a cartographer charges for a ship bounty notice. Trades a villager already offers keep their old price.").defineInRange("shipBountyNoticePrice", 16, 1, 100000);
        SHIP_BOUNTY_PER_POINT = b.comment("Reward for each point of AMBUSH's difficulty rating (14 for the easiest ship, 64 for the hardest)").defineInRange("shipBountyPlexPerPoint", 4.0, 0.0, 1000.0);
        SHIP_BOUNTIES_PER_DAY = b.comment("Ship bounties each player can start a day (0: no limit)").defineInRange("shipBountiesPerDay", 3, 0, 1000);
        b.pop();
        b.push("trading");
        TRADE_MAX_DISTANCE = b.comment("Players must be within this many blocks, in the same dimension, to trade. 0 = anywhere.")
                .defineInRange("maxDistance", 16, 0, 100_000);
        TRADE_REQUEST_SECONDS = b.comment("How long a /trade request stays open").defineInRange("requestSeconds", 60, 5, 600);
        b.pop();

        b.push("display");
        BALANCE_SIDEBAR = b.comment("Show each player without Neoplex Core their own bank balance in the scoreboard sidebar. Players with Core get the status display instead, whatever this says (they hide it with J)").define("balanceSidebar", true);
        b.pop();

        b.push("protection_fee");
        PROTECTION_DAILY_FEE = b.comment("Daily fee for being Settler. It comes from the bank only. A Settler whose bank can't cover it becomes a Drifter.").defineInRange("protectionDailyFee", 36L, 0L, 1_000_000L);
        PROTECTION_JOIN_DAYS = b.comment("The one-time fee to become Settler is this many days of the daily fee").defineInRange("protectionJoinDays", 7, 0, 365);
        PROTECTION_CHARGE_LOGIN_DAYS_ONLY = b.comment("Charge the daily fee only for days the player logs in (false = every day, offline too, from the bank)").define("protectionChargeLoginDaysOnly", true);
        PROTECTION_CHANCE_MINUTES = b.comment("Minutes of play a Settler whose bank can't cover a due fee has to put it in before they become a Drifter. 0 = at once.").defineInRange("protectionChanceMinutes", 30, 0, 24 * 60);
        b.pop();

        b.push("death_cost");
        DEATH_CARRIED_PERCENT = b.comment("Every Settler death costs this percent of the items the player carries (at base value), plus deathCashPercent of their cash, bank first. A Drifter killer who isn't a teammate gets rogueKillKillerShare of it; the rest goes to the treasury.").defineInRange("deathCarriedPercent", 10.0, 0.0, 100.0);
        DEATH_CASH_PERCENT = b.comment("Every Settler death also costs this percent of the cash they carry: the purse, loose coins and coins inside containers (deathCarriedPercent then covers items only).").defineInRange("deathCashPercent", 35.0, 0.0, 100.0);
        DEATH_COUNTS_CONTAINERS = b.comment("Whether the death cost also counts what's inside backpacks, shulker boxes, sacks and bundles (off: they count as the empty item)").define("deathCountsContainers", true);
        b.pop();

        b.push("court");
        FINES_REVOKE_PROTECTION = b.comment("A court fine that takes a bank below zero starts a countdown to becoming a Drifter (bringing it back to 0 stops it)").define("finesRevokeProtection", true);
        FINES_GRACE_HOURS = b.comment("Hours to pay an unpaid fine or tax before becoming a Drifter").defineInRange("finesGraceHours", 24, 0, 24 * 14);
        b.pop();

        b.push("government_terms");
        ROLE_SEATS = b.comment("Seats per role: \"ROLE=n\" (roles not listed have 1)").defineListAllowEmpty("roleSeats", List.of("JUSTICE=3"), () -> "", o -> o instanceof String);
        HIRING_ROLES = b.comment("Roles that can hire government employees").defineListAllowEmpty("hiringRoles", List.of("PRESIDENT", "MINISTER", "TREASURER", "SHERIFF"), () -> "", o -> o instanceof String);
        ROLE_WAGES = b.comment("Automatic treasury pay per active hour for each elected role: \"ROLE=amount\" (scaled by the price index). Employees are paid by whoever hired them, with /gov payroll.").defineListAllowEmpty("roleWages",
                List.of("PRESIDENT=96", "TREASURER=72", "MINISTER=72", "SHERIFF=72", "JUSTICE=64"), () -> "", o -> o instanceof String);
        b.pop();

        b.push("economy_v2");
        ACTIVE_MIN_HOURS = b.comment("Active hours in the last 7 days for a Settler to count as active").defineInRange("activeMinHours", 3, 0, 168);
        NORMAL_STOCK_PLAYERS = b.comment("Normal stock = target supply x (active players / this)").defineInRange("normalStockPlayers", 20.0, 1.0, 1000.0);
        NORMAL_STOCK_MIN = b.comment("Lowest normal-stock multiplier").defineInRange("normalStockMin", 0.4, 0.01, 1.0);
        NORMAL_STOCK_MAX = b.comment("Highest normal-stock multiplier").defineInRange("normalStockMax", 5.0, 1.0, 100.0);
        SAVINGS_PER_PLAYER = b.comment("Government savings limit per active player: at or above it, the Mainland pays the government nothing for shipments").defineInRange("savingsPerPlayer", 1000L, 0L, Long.MAX_VALUE);
        SAVINGS_MIN_PLAYERS = b.comment("The savings limit counts at least this many active players").defineInRange("savingsMinPlayers", 8, 0, 10_000);
        MAINLAND_PRICE_SHARE = b.comment("The Mainland takes extra stock off the market and pays this share of the current market price for it (falling step by step like a sale). Never depends on the treasury.").defineInRange("mainlandPriceShare", 0.75, 0.0, 10.0);
        AUTO_SHIP_SHARE = b.comment("Share of the value the government gets for goods nobody hauled (they ship by themselves)").defineInRange("autoShipShare", 0.5, 0.0, 1.0);
        MAINLAND_NAME = b.comment("Story name of the outside world beyond the border").define("mainlandName", "the Mainland");
        SHIP_DAILY_SHARE = b.comment("Share of each item's market stock shipped to the outside market each day").defineInRange("dailyShipmentShare", 0.10, 0.0, 1.0);
        HAUL_PAY_MIN = b.comment("Hauling pay (and the government-shipment commission) at the launch border").defineInRange("haulPayMin", 0.20, 0.0, 1.0);
        HAUL_PAY_MAX = b.comment("Hauling pay at most, for ports further out").defineInRange("haulPayMax", 0.30, 0.0, 1.0);
        LAUNCH_BORDER = b.comment("World border radius at launch; ports at this distance pay haulPayMin, further out pays more").defineInRange("launchBorder", 8000, 1, 30_000_000);
        PORT_RETIRE_DAYS = b.comment("Days a retired trade port keeps working").defineInRange("portRetireDays", 7, 0, 365);
        PORT_RADIUS = b.comment("Default radius of a trade port").defineInRange("portRadius", 16, 1, 512);
        SHIPPING_ACCEPT_PACKAGES = b.comment("Trade Port Docks unpack Create Cardboard Packages for daily shipment and Industrial Contract items").define("shippingAcceptPackages", true);
        MARKET_CREATE_LOGISTICS = b.comment("Strict Create logistics mode: any market/building linked to a Create Stock Ticker or Stock Link (within 2 blocks of the lectern or its Stock containers) fulfills buys ONLY from Storage via Cardboard Packages and never pulls from the Stock chest").define("marketCreateLogistics", true);
        CONTRACTS_ENABLED = b.comment("Enable rotating Mainland Industrial Contracts for Create-manufactured goods delivered to Trade Port Docks").define("contractsEnabled", true);
        CONTRACTS_ACTIVE_COUNT = b.comment("How many Industrial Contracts are active at once").defineInRange("contractsActiveCount", 4, 1, 14);
        CONTRACTS_REFRESH_DAYS = b.comment("Real days between Industrial Contract rotations").defineInRange("contractsRefreshDays", 3, 1, 30);
        b.pop();

        b.push("misc_rules");
        CURRENCY_SINGULAR = b.comment("Currency name for an amount of exactly 1").define("currencySingular", "Plex");
        BOUNTIES_PER_DAY = b.comment("Daily bounties started per real day").defineInRange("bountiesPerDay", 1, 0, 24);
        ATM_FEE_STEPS = b.comment("ATM fee choices in percent, in order, for sneak-right-clicking an ATM").defineListAllowEmpty("atmFeeSteps", List.of("0", "1", "2", "3", "5", "10", "15", "20", "25"), () -> "", o -> o instanceof String);
        CLAIM_ONLY_WHERE_STANDING = b.comment("Land can only be claimed in the chunk the player stands in (stops map probing and area claims)").define("claimOnlyWhereStanding", true);
        DECOY_GROUP_SIZE = b.comment("Decoy refused chunks come in square groups this wide, like a stronghold's buffer").defineInRange("decoyGroupSize", 3, 1, 9);
        GOV_LAND_ACCESS = b.comment("Officials and government employees can build and open containers on government land (server claims) without op").define("govLandAccess", true);
        BOUNTY_PAUSE_MAX_HOURS = b.comment("The daily bounty is permanent, but the Sheriff can pause it with /gov bounty pause <hours>, up to this many hours at a time").defineInRange("bountyPauseMaxHours", 72, 0, 720);
        HANDLE_LOCKED = b.comment("Settings /handle votes can't change (admins still can with /ppadmin config)").defineListAllowEmpty("handleLocked",
                List.of("handleLocked", "bountyEnabled", "bountiesPerDay", "currencyName", "currencySingular", "roleSeats", "hiringRoles", "termDays", "termDaysDefault", "firstMonthTermDays", "vacateOnTermEnd", "warrantMaxHours"), () -> "", o -> o instanceof String);
        b.pop();

        SPEC = b.build();
    }

    private Config() {}
}
