package dev.neoplex.core.economy;

import dev.neoplex.core.Config;
import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.rules.Series;
import net.minecraft.server.MinecraftServer;

import java.util.UUID;

/**
 * The government's money. Money is conserved: the government only pays out what it has collected, so every spur
 * is in the treasury, a bank account or someone's pocket. The only way new money appears is printing (by vote or
 * an admin), and every payment is logged with a category so the money cycle can be charted.
 */
public final class Treasury {

    // Ledger categories (daily totals). "in" = players to treasury, "out" = treasury to players.
    public static final String GOV_PURCHASE = "gov_purchase";   // out: government buys from players
    public static final String GOV_SALE = "gov_sale";           // in: government sells to players
    public static final String WAGES = "wages";                 // out
    public static final String BOUNTY = "bounty";               // out
    public static final String REFUND = "refund";               // out: land refunds
    public static final String ADMIN_PAY = "admin_pay";         // out
    public static final String CREDIT_LENT = "credit_lent";     // out: card purchases on credit
    public static final String BANKING = "banking";             // in/out: coins in and out of the government bank vault
    public static final String FEES = "fees";                   // in: protection fee, fares, passes
    public static final String LAND = "land";                   // in: land and warrants
    public static final String TAX = "tax";                     // in: farm tax
    public static final String PENALTY = "penalty";             // in: death penalties and court fines
    public static final String DEBT_REPAID = "debt_repaid";     // in
    public static final String PRINTED = "printed";             // new money
    public static final String TRADE = "trade";                 // player to player (not a treasury flow)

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
        d.treasury += amount;
        flow(server, category, amount);
        d.setDirty();
    }

    /**
     * The government pays a player, from the treasury only. Debt is settled first (that part never leaves the
     * treasury). Returns how much the player was credited in total (debt settled + bank), which is less than asked
     * if the treasury ran short.
     */
    public static long payOut(MinecraftServer server, String category, UUID player, long amount) {
        if (amount <= 0) return 0;
        PPData d = PPData.get(server);
        long paid = Math.min(amount, Math.max(0, d.treasury));
        if (paid <= 0) return 0;
        long rest = paid;
        PlayerRecord r = d.player(player);
        if (Config.PAY_DEBT_FIRST.get() && r.debt > 0) {
            long toDebt = Math.min(r.debt, rest);
            r.debt -= toDebt;
            rest -= toDebt;
            flow(server, DEBT_REPAID, toDebt);
        }
        d.treasury -= rest;
        if (rest > 0) Economies.get().depositBank(player, rest);
        flow(server, category, paid);
        d.setDirty();
        return paid;
    }

    /** Debt settled from money that is already the government's (no money moves). */
    public static long settleDebt(MinecraftServer server, UUID player, long amount) {
        PPData d = PPData.get(server);
        PlayerRecord r = d.player(player);
        long n = Math.min(r.debt, Math.max(0, amount));
        r.debt -= n;
        d.setDirty();
        return n;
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
        if (amount <= 0) return;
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
        long coins = d.issued - d.treasury - banks;
        return new long[]{d.treasury, banks, coins, debt};
    }

    private Treasury() {}
}
