package dev.neoplex.core.economy;

import dev.neoplex.core.bank.BankService;
import dev.neoplex.core.data.PPData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/** Charging rules shared by death penalties, fees, land and warrants. Charged money goes to the treasury, or disappears for land, protection, death and hoarding (see Treasury). */
public final class Payments {

    /** Result of a charge: what came from the bank, from carried coins, and what became debt. */
    public record Charge(long fromBank, long fromCarried, long toDebt) {
        public long paid() { return fromBank + fromCarried; }
    }

    /** True if the player can pay now without going into debt. */
    public static boolean canAfford(MinecraftServer server, ServerPlayer player, long amount) {
        return Economies.get().netWorth(player) >= amount;
    }

    /** Land and insurance are paid from the bank only (user 2026-12-23); other bills use the bank first, then coins. */
    public static boolean bankOnly(String category) {
        return Treasury.LAND.equals(category) || Treasury.PROTECTION.equals(category) || Treasury.BOUNTY_HELD.equals(category);
    }

    /** Buying at the markets is paid in cash: the purse, then coins in the inventory. */
    public static boolean cashOnly(String category) {
        return Purse.enabled() && (Treasury.GOV_SALE.equals(category) || Treasury.IMPORTS.equals(category));
    }

    public static boolean canAfford(MinecraftServer server, ServerPlayer player, long amount, String category) {
        if (cashOnly(category)) return Economies.get().carried(player) >= amount;
        return bankOnly(category) ? Economies.get().bank(player.getUUID()) >= amount && !BankService.below(server, player.getUUID()) : canAfford(server, player, amount);
    }

    /**
     * Bank first, then carried coins (if online), unless the player chose cash first at a bank. Any shortfall takes the
     * bank below zero: debt owed to the treasury.
     */
    public static Charge chargeWithDebt(MinecraftServer server, UUID id, ServerPlayer onlineOrNull, long amount, String category) {
        return chargeWithDebt(server, id, onlineOrNull, amount, category, Statement.bill(category), 0, "");
    }

    /** Same, with what the player's money log says about it. */
    public static Charge chargeWithDebt(MinecraftServer server, UUID id, ServerPlayer onlineOrNull, long amount, String category, Statement.Kind kind, int count, String note) {
        Economy eco = Economies.get();
        if (cashOnly(category) && onlineOrNull != null) { // never touches the bank and never makes debt
            long cash = eco.takeCarried(onlineOrNull, amount);
            Treasury.receive(server, category, cash);
            Statement.add(server, id, kind, cash, count, note);
            return new Charge(0, cash, 0);
        }
        if (bankOnly(category)) onlineOrNull = null; // never takes carried coins
        boolean cashFirst = onlineOrNull != null && PPData.get(server).player(id).cashFirst;
        long bank, carried;
        if (cashFirst) {
            carried = eco.takeCarried(onlineOrNull, amount);
            bank = eco.withdrawBank(id, amount - carried);
        } else {
            bank = eco.withdrawBank(id, amount);
            carried = onlineOrNull != null ? eco.takeCarried(onlineOrNull, amount - bank) : 0;
        }
        Treasury.receive(server, category, bank + carried);
        long shortfall = amount - bank - carried;
        if (shortfall > 0) owe(server, id, shortfall, category);
        Statement.add(server, id, kind, amount, count, note);
        return new Charge(bank, carried, Math.max(0, shortfall));
    }

    /** Takes a bank below zero by this much. */
    private static void owe(MinecraftServer server, UUID id, long amount, String category) {
        PPData d = PPData.get(server);
        d.player(id).debt += amount;
        if (Treasury.disappears(category)) d.player(id).vanishDebt += amount; // repaid later, it disappears too
        d.setDirty();
    }

    /** Charge only if fully affordable. Returns false and takes nothing otherwise. */
    public static boolean tryCharge(MinecraftServer server, ServerPlayer player, long amount, String category) { return tryCharge(server, player, amount, category, ""); }

    public static boolean tryCharge(MinecraftServer server, ServerPlayer player, long amount, String category, String note) {
        if (amount <= 0) return true;
        if (!canAfford(server, player, amount, category)) return false;
        chargeWithDebt(server, player.getUUID(), player, amount, category, Statement.bill(category), 0, note);
        return true;
    }

    private Payments() {}
}
