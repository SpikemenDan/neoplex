package dev.neoplex.core.economy;

import dev.neoplex.core.Config;
import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.rules.Series;
import net.minecraft.server.MinecraftServer;

import java.util.UUID;

/**
 * The government's money. The government is the market: it buys from and sells to players with this money, and only
 * pays out what it holds. New money arrives only from the Mainland (shipping to a trade port) and as the daily
 * bounty; land, protection fees, and death costs leave the economy. Every movement is logged with a
 * category, and the money check compares all money with everything created minus everything removed.
 */
public final class Treasury {

    // Ledger categories (daily totals). "in" = players to treasury, "out" = treasury to players.
    public static final String GOV_PURCHASE = "gov_purchase";   // out: government buys from players
    public static final String GOV_SALE = "gov_sale";           // in: government sells to players
    public static final String WAGES = "wages";                 // out
    public static final String BOUNTY = "bounty";               // out
    public static final String BOUNTY_HELD = "bounty_held";     // held: placed bounties, paid up front and kept until claimed or refunded
    public static final String REFUND = "refund";               // out: land refunds
    public static final String ADMIN_PAY = "admin_pay";         // out
    public static final String CREDIT_LENT = "credit_lent";     // out: card purchases on credit
    public static final String BANKING = "banking";             // in/out: coins in and out of the government bank vault
    public static final String FEES = "fees";                   // in: fares, passes, ATM fee tax
    public static final String LAND = "land";                   // in: land and warrants
    public static final String TAX = "tax";                     // in: farm tax
    public static final String PENALTY = "penalty";             // in: death penalties and court fines
    public static final String DEBT_REPAID = "debt_repaid";     // in: money in a bank below zero
    public static final String PRINTED = "printed";             // new money
    public static final String TRADE = "trade";                 // player to player (not a treasury flow)
    public static final String HAULING = "hauling";             // new money: pay for delivering shipments to a trade port
    public static final String SHIPPING = "shipping";           // new money: the government's share of goods shipped to the Mainland
    public static final String QUESTS = "quests";               // new money: the Mainland pays for finished quests
    public static final String SHIP_BOUNTY = "ship_bounty";    // new money: the Mainland pays for pirate ships brought down (AMBUSH)
    public static final String DONATION = "donation";           // in: gifts to the government
    public static final String PROTECTION = "protection";       // removed: insurance (joining and daily fees)
    public static final String DEATH = "death";                 // removed: the recovery fee on a Settler's death
    public static final String IMPORTS = "imports";             // removed: seeds, saplings and fertilizer bought from the Mainland
    public static final String RECRUITS = "recruits";           // removed: hiring and paying recruits

    /** Categories whose money leaves the economy instead of reaching the treasury. */
    public static boolean disappears(String category) {
        return LAND.equals(category) || PROTECTION.equals(category) || DEATH.equals(category) || IMPORTS.equals(category) || RECRUITS.equals(category);
    }

    public static long removed(MinecraftServer server) { return PPData.get(server).extra.getLong("removed"); }

    private static void remove(PPData d, long amount) {
        d.extra.putLong("removed", d.extra.getLong("removed") + amount);
    }

    /** Gives the treasury its starting money the first time the world runs. */
    public static void init(MinecraftServer server) {
        PPData d = PPData.get(server);
        if (d.treasuryStarted) return;
        d.treasuryStarted = true;
        long start = Config.STARTING_TREASURY.get();
        d.treasury += start;
        d.issued += start;
        flow(server, PRINTED, start);
        d.setDirty();
        NeoplexCore.LOGGER.info("Treasury started with {}", start);
    }

    public static long balance(MinecraftServer server) {
        return PPData.get(server).treasury;
    }

    /** Money paid to the government. */
    public static void receive(MinecraftServer server, String category, long amount) {
        if (amount <= 0) return;
        PPData d = PPData.get(server);
        if (disappears(category)) remove(d, amount);
        else d.treasury += amount;
        flow(server, category, amount);
        d.setDirty();
    }

    /** The government buys from a player and pays in coins, into their purse, also while their bank is below zero. Returns what it paid, which is less if the treasury ran short. */
    public static long payOutCash(MinecraftServer server, String category, net.minecraft.server.level.ServerPlayer player, long amount, int count, String note) {
        long paid = spare(server, category, amount);
        if (!Purse.enabled()) {
            long put = Statement.credit(server, player.getUUID(), Statement.income(category), paid, count, note);
            if (put < paid) {
                long back = paid - put;
                PPData d = PPData.get(server);
                d.treasury += back;
                flow(server, category, -back);
                d.setDirty();
            }
            return put;
        } else if (paid > 0) {
            Purse.addValue(player, paid);
            Purse.sync(player);
            Statement.add(server, player.getUUID(), Statement.income(category), paid, count, note);
        }
        return paid;
    }

    /** The government pays into a player's bank, from the treasury only. Returns what it paid, which is less if the treasury ran short or the bank was full. */
    public static long payOut(MinecraftServer server, String category, UUID player, long amount) {
        long paid = spare(server, category, amount);
        long put = Statement.credit(server, player, Statement.income(category), paid);
        if (put < paid) {
            long back = paid - put;
            PPData d = PPData.get(server);
            d.treasury += back;
            flow(server, category, -back);
            d.setDirty();
        }
        return put;
    }

    /** Takes up to this much out of the treasury to pay someone. */
    private static long spare(MinecraftServer server, String category, long amount) {
        PPData d = PPData.get(server);
        long paid = Math.min(amount, Math.max(0, d.treasury));
        if (paid <= 0) return 0;
        d.treasury -= paid;
        flow(server, category, paid);
        d.setDirty();
        return paid;
    }

    /** The most the government may hold before Mainland shipping stops paying it: per active player, counting at least a minimum. */
    public static long savingsLimit(MinecraftServer server) {
        int active = Math.max(Config.SAVINGS_MIN_PLAYERS.get(), dev.neoplex.core.market.EconomyDaily.activePlayers(server));
        return Config.SAVINGS_PER_PLAYER.get() * active;
    }

    /** New money from the Mainland for the government, up to the savings limit. Returns what was created. */
    public static long createForGovernment(MinecraftServer server, long amount) {
        if (amount <= 0) return 0;
        PPData d = PPData.get(server);
        long room = Math.max(0, savingsLimit(server) - d.treasury); // applied when a receipt is cashed
        long n = Math.min(amount, room);
        if (n <= 0) return 0;
        d.treasury += n;
        d.issued += n;
        flow(server, SHIPPING, n);
        d.setDirty();
        return n;
    }

    /** The government spends treasury money on something that takes it out of the economy (its land). */
    public static void spend(MinecraftServer server, String category, long amount) {
        if (amount <= 0) return;
        PPData d = PPData.get(server);
        d.treasury -= amount;
        remove(d, amount);
        flow(server, category, amount);
        d.setDirty();
    }

    /** A land refund to the government: new money, never more than was paid, as for players. */
    public static void refundToGovernment(MinecraftServer server, long amount) {
        if (amount <= 0) return;
        PPData d = PPData.get(server);
        d.treasury += amount;
        d.issued += amount;
        flow(server, REFUND, amount);
        d.setDirty();
    }

    /** New money for a player (hauling commission, the daily bounty, land refunds). Never from the treasury. */
    public static void create(MinecraftServer server, String category, UUID player, long amount) { create(server, category, player, amount, Statement.income(category), ""); }

    public static void create(MinecraftServer server, String category, UUID player, long amount, Statement.Kind kind, String note) {
        if (amount <= 0) return;
        long put = Statement.credit(server, player, kind, amount, 0, note);
        if (put <= 0) return;
        PPData d = PPData.get(server);
        d.issued += put;
        flow(server, category, put);
        d.setDirty();
    }

    /**
     * After {@code paid} of a player's debt reached the treasury: the part that came from death costs or insurance
     * disappears (it pays the Mainland couriers), the rest stays with the government (fines, fees, card credit).
     */
    public static void vanishRepaid(MinecraftServer server, PlayerRecord r, long paid) {
        long n = Math.min(Math.max(0, paid), r.vanishDebt);
        if (n <= 0) return;
        PPData d = PPData.get(server);
        r.vanishDebt -= n;
        d.treasury -= n;
        remove(d, n);
        flow(server, DEATH, n);
        d.setDirty();
    }

    /** Card credit: the treasury lends the shortfall. False if the treasury can't cover it. */
    public static boolean lend(MinecraftServer server, UUID player, long amount) {
        PPData d = PPData.get(server);
        if (amount <= 0) return true;
        if (d.treasury < amount) return false;
        d.treasury -= amount;
        d.player(player).debt += amount;
        flow(server, CREDIT_LENT, amount);
        d.setDirty();
        return true;
    }

    /** New money into the treasury (by vote or an admin). Logged. */
    public static void print(MinecraftServer server, long amount, String why) {
        if (amount <= 0) return;
        PPData d = PPData.get(server);
        d.treasury += amount;
        d.issued += amount;
        flow(server, PRINTED, amount);
        d.setDirty();
        NeoplexCore.LOGGER.info("[treasury] printed {} ({})", amount, why);
    }

    /** Adds to today's total for a ledger category. */
    public static void flow(MinecraftServer server, String category, long amount) {
        if (amount == 0) return;
        PPData d = PPData.get(server);
        d.flows.computeIfAbsent(category, k -> new Series()).add(System.currentTimeMillis() / 86_400_000L, amount);
        d.setDirty();
    }

    /** Total for a category over the last {@code days} days (today included). */
    public static long flowTotal(MinecraftServer server, String category, int days) {
        Series s = PPData.get(server).flows.get(category);
        if (s == null) return 0;
        long today = System.currentTimeMillis() / 86_400_000L, sum = 0;
        for (int i = 0; i < s.size(); i++) if (s.bucket(i) > today - days) sum += (long) s.value(i);
        return sum;
    }

    /** Where money sits: {treasury, banks, coins (worked out), debt owed}. */
    public static long[] positions(MinecraftServer server) {
        PPData d = PPData.get(server);
        long banks = Economies.get().totalBanks(server);
        long debt = 0;
        for (PlayerRecord r : d.players.values()) debt += r.debt;
        long held = dev.neoplex.core.rules.PlacedBounties.held(server);
        long coins = d.issued - removed(server) - d.treasury - banks - held;
        return new long[]{d.treasury, banks, coins, debt, held};
    }

    private Treasury() {}
}
