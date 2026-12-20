package dev.plunderprotect.economy;

import dev.plunderprotect.Config;
import dev.plunderprotect.data.PPData;
import dev.plunderprotect.data.PlayerRecord;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/** Charging and paying rules shared by death penalties, land, warrants, bounties and the market. */
public final class Payments {

    /** Result of a charge: what came from the bank, from carried coins, and what became debt. */
    public record Charge(long fromBank, long fromCarried, long toDebt) {
        public long paid() { return fromBank + fromCarried; }
    }

    /** True if the player can pay now without going into debt. */
    public static boolean canAfford(MinecraftServer server, ServerPlayer player, long amount) {
        return Economies.get().netWorth(player) >= amount;
    }

    /** Bank first, then carried coins (if online), then any shortfall becomes debt. Money taken vanishes. */
    public static Charge chargeWithDebt(MinecraftServer server, UUID id, ServerPlayer onlineOrNull, long amount) {
        Economy eco = Economies.get();
        long bank = eco.withdrawBank(id, amount);
        long carried = onlineOrNull != null ? eco.takeCarried(onlineOrNull, amount - bank) : 0;
        long shortfall = amount - bank - carried;
        if (shortfall > 0) {
            PPData d = PPData.get(server);
            d.player(id).debt += shortfall;
            d.setDirty();
        }
        return new Charge(bank, carried, Math.max(0, shortfall));
    }

    /** Charge only if fully affordable. Returns false and takes nothing otherwise. */
    public static boolean tryCharge(MinecraftServer server, ServerPlayer player, long amount) {
        if (amount <= 0) return true;
        if (!canAfford(server, player, amount)) return false;
        chargeWithDebt(server, player.getUUID(), player, amount);
        return true;
    }

    /** Government pays a player: debt first (if configured), the rest into the bank. Returns the amount that reached the bank. */
    public static long pay(MinecraftServer server, UUID id, long amount) {
        if (amount <= 0) return 0;
        long rest = amount;
        if (Config.MARKET_PAYS_DEBT_FIRST.get()) {
            PPData d = PPData.get(server);
            PlayerRecord r = d.player(id);
            long toDebt = Math.min(r.debt, rest);
            r.debt -= toDebt;
            rest -= toDebt;
            if (toDebt > 0) d.setDirty();
        }
        Economies.get().depositBank(id, rest);
        return rest;
    }

    private Payments() {}
}
