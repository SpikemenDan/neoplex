package dev.neoplex.core.economy;

import dev.neoplex.core.data.MoneyLog;
import dev.neoplex.core.data.PPData;
import net.minecraft.server.MinecraftServer;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Writes each player's money log (the Money Log page of the Status tab, which only they see) wherever money moves.
 * A deposit isn't income and taking coins out isn't spending: those are MOVED.
 */
public final class Statement {
    public enum Side { EARNED, SPENT, LOST, MOVED }

    /** plain: what a list of totals calls it. label: how one line reads, with {} for what or who it was about. */
    public enum Kind {
        SALE(Side.EARNED, "Market Sales", "Sold {}"),
        TRADE_IN(Side.EARNED, "Trades", "Trade With {}"),
        SHOP_SALE(Side.EARNED, "Shop Sales", "Shop Sale"),
        WAGES(Side.EARNED, "Government Pay", "Government Pay"),
        PAID(Side.EARNED, "Paid by the Government", "Paid by the Government"),
        QUEST(Side.EARNED, "Quests", "Quest Reward"),
        BOUNTY(Side.EARNED, "Bounties", "Bounty"),
        ROBBED(Side.EARNED, "Robbery", "Robbed {}"),
        SHIP_BOUNTY(Side.EARNED, "Ship Bounties", "Ship Bounty"),
        HAULING(Side.EARNED, "Deliveries", "Delivery"),
        REFUND(Side.EARNED, "Refunds", "Refund for {}"),
        ATM_FEES(Side.EARNED, "Your ATM's Fees", "Your ATM's Fee"),
        FOUND(Side.EARNED, "Coins Picked Up", "Coins Picked Up"),

        BUY(Side.SPENT, "Market", "Bought {}"),
        TRADE_OUT(Side.SPENT, "Trades", "Trade With {}"),
        SHOP(Side.SPENT, "Shops", "Shop"),
        LAND(Side.SPENT, "Land", "Land: {}"),
        LAND_FEE(Side.SPENT, "Drifter Land Fees", "Drifter Land Fee"),
        INSURANCE(Side.SPENT, "Insurance", "Insurance"),
        RECRUITS(Side.SPENT, "Recruits", "Recruits"),
        BOUNTY_PLACED(Side.SPENT, "Bounties", "Bounty on {}"),
        DONATION(Side.SPENT, "Donations", "Donation"),
        BANK_FEE(Side.SPENT, "ATM Fees", "ATM Fee"),
        BILL(Side.SPENT, "Other Bills", "Bill"),

        DEATH(Side.LOST, "Deaths", "Death"),
        DROPPED(Side.LOST, "Dropped on Death", "Dropped on Death"),
        FINE(Side.LOST, "Fines", "Fine: {}"),

        DEPOSIT(Side.MOVED, "Deposits", "Put in the Bank"),
        WITHDRAWAL(Side.MOVED, "Withdrawals", "Taken Out of the Bank"),
        ATM_IN(Side.MOVED, "Your ATM", "Taken Out of Your ATM"),
        ATM_OUT(Side.MOVED, "Your ATM", "Put in Your ATM"),
        ADMIN_ADDED(Side.MOVED, "Admins", "Added by an Admin"),
        ADMIN_TOOK(Side.MOVED, "Admins", "Taken by an Admin");

        public final Side side;
        public final String plain, label;

        Kind(Side side, String plain, String label) { this.side = side; this.plain = plain; this.label = label; }

        String id() { return name().toLowerCase(java.util.Locale.ROOT); }

        public static Kind of(String id) {
            for (Kind k : values()) if (k.id().equals(id)) return k;
            return null; // from a newer version
        }

        /** Whether it adds to what a player has. */
        boolean plus() { return side == Side.EARNED || this == DEPOSIT || this == ATM_IN || this == ADMIN_ADDED; }
    }

    /** What a bill of the treasury's is called in the log. */
    static Kind bill(String category) {
        return switch (category) {
            case Treasury.LAND -> Kind.LAND;
            case Treasury.PROTECTION -> Kind.INSURANCE;
            case Treasury.DEATH -> Kind.DEATH;
            case Treasury.PENALTY -> Kind.FINE;
            case Treasury.GOV_SALE, Treasury.IMPORTS -> Kind.BUY;
            case Treasury.BOUNTY_HELD -> Kind.BOUNTY_PLACED;
            case Treasury.DONATION -> Kind.DONATION;
            case Treasury.FEES -> Kind.BANK_FEE;
            default -> Kind.BILL;
        };
    }

    /** What money from the treasury or the Mainland is called in the log. */
    static Kind income(String category) {
        return switch (category) {
            case Treasury.GOV_PURCHASE -> Kind.SALE;
            case Treasury.WAGES -> Kind.WAGES;
            case Treasury.QUESTS -> Kind.QUEST;
            case Treasury.BOUNTY -> Kind.BOUNTY;
            case Treasury.SHIP_BOUNTY -> Kind.SHIP_BOUNTY;
            case Treasury.HAULING -> Kind.HAULING;
            case Treasury.REFUND -> Kind.REFUND;
            default -> Kind.PAID;
        };
    }

    public static void add(MinecraftServer server, UUID id, Kind kind, long amount) { add(server, id, kind, amount, 0, ""); }

    /** Writes a line. amount is how much, without a sign: the kind says which way it went. */
    public static void add(MinecraftServer server, UUID id, Kind kind, long amount, int count, String note) {
        if (amount <= 0) return;
        long debt = dev.neoplex.core.bank.BankService.takeSettled(id);
        PPData d = PPData.get(server);
        d.player(id).log.add(System.currentTimeMillis(), LocalDate.now().toEpochDay(), kind.id(), kind.plus() ? amount : -amount,
                kind.plus() ? debt : 0, count, note, count > 0 && kind != Kind.LAND || kind.side == Side.MOVED || kind == Kind.SHOP_SALE || kind == Kind.SHOP || kind == Kind.RECRUITS);
        d.setDirty();
    }

    /** Puts money in a bank and writes it down, with how much of it brought the bank back up toward 0. Returns actual deposited amount. */
    public static long credit(MinecraftServer server, UUID id, Kind kind, long amount) { return credit(server, id, kind, amount, 0, ""); }

    public static long credit(MinecraftServer server, UUID id, Kind kind, long amount, int count, String note) {
        if (amount <= 0) return 0;
        dev.neoplex.core.bank.BankService.takeSettled(id);
        long put = Economies.get().depositBank(id, amount);
        if (put > 0) add(server, id, kind, put, count, note);
        return put;
    }

    /** Coins that Villager Recruits took: a line for whoever paid (nobody, if the recruit's owner is unknown), and out of the economy. */
    public static void recruits(MinecraftServer server, UUID payer, long amount) {
        if (amount <= 0) return;
        Treasury.receive(server, Treasury.RECRUITS, amount);
        if (payer != null) add(server, payer, Kind.RECRUITS, amount);
    }

    private Statement() {}
}
