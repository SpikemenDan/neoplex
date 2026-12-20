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
    public static final ModConfigSpec.LongValue CREDIT_LIMIT;
    public static final ModConfigSpec.DoubleValue INTEREST_PERCENT_PER_DAY;
    public static final ModConfigSpec.BooleanValue AUTO_REPAY_FROM_BANK;
    public static final ModConfigSpec.IntValue TERMINAL_RANGE;
    public static final ModConfigSpec.BooleanValue TERMINALS_GOVERNMENT_ONLY;

    // Status
    public static final ModConfigSpec.ConfigValue<String> DEFAULT_STATUS;
    public static final ModConfigSpec.IntValue SWITCH_DELAY_HOURS;
    public static final ModConfigSpec.LongValue PROTECTION_FEE;

    // Death penalty (Protected only)
    public static final ModConfigSpec.LongValue PENALTY_FLAT;
    public static final ModConfigSpec.DoubleValue PENALTY_PERCENT;
    public static final ModConfigSpec.LongValue PENALTY_CAP;
    public static final ModConfigSpec.BooleanValue PROTECTED_KEEP_XP;
    public static final ModConfigSpec.BooleanValue DEBT_REVOKES_PROTECTION;
    public static final ModConfigSpec.LongValue DEBT_REVOKE_THRESHOLD;
    public static final ModConfigSpec.IntValue DEBT_GRACE_HOURS;

    // Combat
    public static final ModConfigSpec.IntValue COMBAT_TAG_SECONDS;
    public static final ModConfigSpec.IntValue GRACE_SECONDS;

    // Land
    public static final ModConfigSpec.LongValue LAND_BASE_PRICE;
    public static final ModConfigSpec.DoubleValue LAND_PERCENT_PER_OWNED;
    public static final ModConfigSpec.DoubleValue LAND_TEAM_DISCOUNT_PER_MEMBER;
    public static final ModConfigSpec.DoubleValue LAND_TEAM_DISCOUNT_MAX;
    public static final ModConfigSpec.DoubleValue LAND_LOOT_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue LAND_DONATION_REFUND;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> WARRANT_DIMENSIONS;
    public static final ModConfigSpec.LongValue WARRANT_PRICE_PER_CHUNK;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> NEVER_CLAIMABLE_STRUCTURES;
    public static final ModConfigSpec.IntValue STRUCTURE_BUFFER_CHUNKS;
    public static final ModConfigSpec.IntValue DECOY_CHUNKS_PER_1000;
    public static final ModConfigSpec.ConfigValue<String> REFUSAL_MESSAGE;

    // Bounty
    public static final ModConfigSpec.BooleanValue BOUNTY_ENABLED;
    public static final ModConfigSpec.IntValue BOUNTY_MIN_ONLINE;
    public static final ModConfigSpec.IntValue BOUNTY_SURVIVE_MINUTES;
    public static final ModConfigSpec.LongValue BOUNTY_KILL_REWARD;
    public static final ModConfigSpec.LongValue BOUNTY_SURVIVAL_REWARD;

    // Market
    public static final ModConfigSpec.ConfigValue<List<? extends String>> MARKET_BUY_PRICES;
    public static final ModConfigSpec.BooleanValue MARKET_PAYS_DEBT_FIRST;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("economy");
        ECONOMY_BACKEND = b.comment("auto = Numismatics if installed, otherwise the built-in ledger. Or force: numismatics | ledger")
                .define("backend", "auto");
        CURRENCY_NAME = b.comment("Shown in chat after amounts. Placeholder until the currency is named.")
                .define("currencyName", "spurs");
        b.pop();

        b.push("bank");
        CREDIT_LIMIT = b.comment("How far into debt a Numismatics card or vendor purchase may go. Debt from death penalties counts against it. 0 = no credit.")
                .defineInRange("creditLimit", 1024L, 0L, Integer.MAX_VALUE);
        INTEREST_PERCENT_PER_DAY = b.comment("Interest added to debt once per real day (server time zone)").defineInRange("interestPercentPerDay", 1.0, 0.0, 100.0);
        AUTO_REPAY_FROM_BANK = b.comment("Money in a player's bank pays off their debt automatically (checked every minute)").define("autoRepayFromBank", true);
        TERMINAL_RANGE = b.comment("/bank can deposit or withdraw coins only within this many blocks of a Numismatics bank terminal. 0 = anywhere.")
                .defineInRange("terminalRange", 8, 0, 64);
        TERMINALS_GOVERNMENT_ONLY = b.comment("Only ops (permission level 2, e.g. a LuckPerms government group) can place bank terminals")
                .define("terminalsGovernmentOnly", true);
        b.pop();

        b.push("status");
        DEFAULT_STATUS = b.comment("Status for new players: PLUNDERER or PROTECTED").define("defaultStatus", "PLUNDERER");
        SWITCH_DELAY_HOURS = b.comment("Real-time hours before a status switch takes effect").defineInRange("switchDelayHours", 24, 0, 24 * 14);
        PROTECTION_FEE = b.comment("Charged when a player requests the switch to Protected (placeholder, undecided)")
                .defineInRange("protectionFee", 256L, 0L, Long.MAX_VALUE);
        b.pop();

        b.push("deathPenalty");
        PENALTY_FLAT = b.comment("Flat part of a Protected player's death penalty").defineInRange("flat", 64L, 0L, Long.MAX_VALUE);
        PENALTY_PERCENT = b.comment("Percent of net worth (bank + carried coins) added to the penalty").defineInRange("percentOfNetWorth", 5.0, 0.0, 100.0);
        PENALTY_CAP = b.comment("Maximum penalty per death, 0 = no cap").defineInRange("cap", 4096L, 0L, Long.MAX_VALUE);
        PROTECTED_KEEP_XP = b.comment("Protected players also keep their XP").define("protectedKeepXp", true);
        DEBT_REVOKES_PROTECTION = b.comment("A Protected player whose death penalty leaves them in debt loses protection (they keep that death's items)")
                .define("debtRevokesProtection", true);
        DEBT_GRACE_HOURS = b.comment("Hours to pay the debt off before protection is lost. Paying in time keeps protection. 0 = instantly.")
                .defineInRange("debtGraceHours", 24, 0, 24 * 14);
        DEBT_REVOKE_THRESHOLD = b.comment("Only revoke when total debt after the death is above this. 0 = any debt.")
                .defineInRange("debtRevokeThreshold", 0L, 0L, Long.MAX_VALUE);
        b.pop();

        b.push("combat");
        COMBAT_TAG_SECONDS = b.comment("Logging out within this many seconds of PvP damage counts as a death").defineInRange("combatTagSeconds", 15, 0, 300);
        GRACE_SECONDS = b.comment("No PvP damage for this long after leaving a safe zone").defineInRange("graceSeconds", 5, 0, 60);
        b.pop();

        b.push("land");
        LAND_BASE_PRICE = b.comment("Base price of one chunk").defineInRange("basePrice", 128L, 0L, Long.MAX_VALUE);
        LAND_PERCENT_PER_OWNED = b.comment("Price rises by this percent for every chunk the buyer already owns").defineInRange("percentPerOwnedChunk", 5.0, 0.0, 1000.0);
        LAND_TEAM_DISCOUNT_PER_MEMBER = b.comment("Percent off per other member of the buyer's party").defineInRange("teamDiscountPerMember", 2.0, 0.0, 100.0);
        LAND_TEAM_DISCOUNT_MAX = b.comment("Largest team discount, in percent").defineInRange("teamDiscountMax", 30.0, 0.0, 100.0);
        LAND_LOOT_MULTIPLIER = b.comment("Price multiplier for a chunk that still holds unopened loot chests (villages, temples)").defineInRange("unlootedMultiplier", 3.0, 1.0, 100.0);
        LAND_DONATION_REFUND = b.comment("Share of the price paid that is refunded when a chunk is unclaimed (government can change)").defineInRange("donationRefund", 0.5, 0.0, 1.0);
        WARRANT_DIMENSIONS = b.comment("Dimensions where claiming needs a government warrant")
                .defineListAllowEmpty("warrantDimensions", List.of("minecraft:the_nether", "minecraft:the_end"), () -> "", o -> o instanceof String);
        WARRANT_PRICE_PER_CHUNK = b.comment("Extra price per chunk claimed under a warrant (placeholder, undecided)").defineInRange("warrantPricePerChunk", 1024L, 0L, Long.MAX_VALUE);
        NEVER_CLAIMABLE_STRUCTURES = b.comment("Structures whose chunks can never be claimed. Stronghold location stays hidden: refusals use the same message as decoys and warrant dimensions.")
                .defineListAllowEmpty("neverClaimableStructures", List.of("minecraft:stronghold"), () -> "", o -> o instanceof String);
        STRUCTURE_BUFFER_CHUNKS = b.comment("Also refuse this many chunks around those structures, so the edge cannot be mapped").defineInRange("structureBufferChunks", 2, 0, 16);
        DECOY_CHUNKS_PER_1000 = b.comment("Random unclaimable decoy chunks per 1000 chunks, fixed by world seed").defineInRange("decoyChunksPer1000", 4, 0, 100);
        REFUSAL_MESSAGE = b.comment("The one message every unclaimable chunk gives").define("refusalMessage", "This land is not for sale.");
        b.pop();

        b.push("bounty");
        BOUNTY_ENABLED = b.define("enabled", true);
        BOUNTY_MIN_ONLINE = b.comment("Players online before a bounty starts").defineInRange("minOnline", 3, 2, 100);
        BOUNTY_SURVIVE_MINUTES = b.comment("Online minutes the target must survive. The timer pauses while they are offline.").defineInRange("surviveMinutes", 60, 1, 24 * 60);
        BOUNTY_KILL_REWARD = b.comment("Paid to the killer (placeholder, undecided)").defineInRange("killReward", 512L, 0L, Long.MAX_VALUE);
        BOUNTY_SURVIVAL_REWARD = b.comment("Paid to a target who survives (placeholder, undecided)").defineInRange("survivalReward", 256L, 0L, Long.MAX_VALUE);
        b.pop();

        b.push("market");
        MARKET_BUY_PRICES = b.comment("What the government market pays per item, as item_id=price. Food is never listed: all food is player-made and player-sold.")
                .defineListAllowEmpty("buyPrices", List.of(
                        "minecraft:iron_ingot=4", "minecraft:gold_ingot=8", "minecraft:diamond=64",
                        "minecraft:coal=1", "create:brass_ingot=6", "create:andesite_alloy=1"), () -> "", o -> o instanceof String s && s.contains("="));
        MARKET_PAYS_DEBT_FIRST = b.comment("Market income pays off debt before it reaches the bank").define("paysDebtFirst", true);
        b.pop();

        SPEC = b.build();
    }

    private Config() {}
}
