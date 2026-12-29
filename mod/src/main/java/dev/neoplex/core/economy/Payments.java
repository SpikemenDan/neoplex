package dev.neoplex.core.economy;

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
        return bankOnly(category) ? Economies.get().bank(player.getUUID()) >= amount : canAfford(server, player, amount);
    }

    /**
     * Bank first, then carried coins (if online), unless the player chose cash first at a bank. Any shortfall becomes
     * debt owed to the treasury.
     */
    public static Charge chargeWithDebt(MinecraftServer server, UUID id, ServerPlayer onlineOrNull, long amount, String category) {
        return chargeWithDebt(server, id, onlineOrNull, amount, category, 0);
    }

    /** Same, but never takes the last keepInBank from the bank: what can't be covered otherwise becomes debt. */
    public static Charge chargeWithDebt(MinecraftServer server, UUID id, ServerPlayer onlineOrNull, long amount, String category, long keepInBank) {
        Economy eco = Economies.get();
        if (cashOnly(category) && onlineOrNull != null) { // never touches the bank and never makes debt
            long cash = eco.takeCarried(onlineOrNull, amount);
            Treasury.receive(server, category, cash);
            return new Charge(0, cash, 0);
        }
        if (bankOnly(category)) onlineOrNull = null; // never takes carried coins
        boolean cashFirst = onlineOrNull != null && PPData.get(server).player(id).cashFirst;
        long usableBank = Math.max(0, eco.bank(id) - Math.max(0, keepInBank));
        long bank, carried;
        if (cashFirst) {
            carried = eco.takeCarried(onlineOrNull, amount);
            bank = eco.withdrawBank(id, Math.min(usableBank, amount - carried));
        } else {
            bank = eco.withdrawBank(id, Math.min(usableBank, amount));
            carried = onlineOrNull != null ? eco.takeCarried(onlineOrNull, amount - bank) : 0;
        }
        Treasury.receive(server, category, bank + carried);
        long shortfall = amount - bank - carried;
        if (shortfall > 0) {
            PPData d = PPData.get(server);
            d.player(id).debt += shortfall;
            if (Treasury.disappears(category)) d.player(id).vanishDebt += shortfall; // repaid later, it disappears too
            d.setDirty();
        }
        return new Charge(bank, carried, Math.max(0, shortfall));
    }

    /** Charge only if fully affordable. Returns false and takes nothing otherwise. */
    public static boolean tryCharge(MinecraftServer server, ServerPlayer player, long amount, String category) {
        if (amount <= 0) return true;
        if (!canAfford(server, player, amount, category)) return false;
        chargeWithDebt(server, player.getUUID(), player, amount, category);
        return true;
    }

    private Payments() {}
}
