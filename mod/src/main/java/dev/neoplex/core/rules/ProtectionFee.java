package dev.neoplex.core.rules;

import dev.neoplex.core.Config;
import dev.neoplex.core.Theme;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Payments;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.market.Warehouse;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * Protection costs a one-time joining fee (protectionJoinDays days of the daily fee) and then a daily fee. A Protected
 * player who can't pay the daily fee from bank plus carried coins becomes a Rogue straight away. By default the fee
 * is only charged for days the player logs in.
 */
public final class ProtectionFee {

    public static long joinFee() {
        return Config.PROTECTION_DAILY_FEE.get() * Config.PROTECTION_JOIN_DAYS.get();
    }

    public static long reserve() {
        return Config.PROTECTION_DAILY_FEE.get() * Config.PROTECTION_RESERVE_DAYS.get();
    }

    /** Once a minute. */
    public static void tick(MinecraftServer server) {
        long fee = Config.PROTECTION_DAILY_FEE.get();
        if (fee <= 0) return;
        PPData d = PPData.get(server);
        long today = LocalDate.now().toEpochDay();
        boolean loginOnly = Config.PROTECTION_CHARGE_LOGIN_DAYS_ONLY.get();
        for (Map.Entry<UUID, PlayerRecord> e : d.players.entrySet()) {
            PlayerRecord r = e.getValue();
            if (r.status != Status.PROTECTED || r.feeDay == today) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null && p.isSpectator()) p = null; // offline-mode login screen (MixAuth spectator) or an admin: not a day played
            if (p == null && loginOnly) continue;
            if (r.feeDay < 0) { r.feeDay = today; d.setDirty(); continue; } // just became Protected: the joining fee covers today
            r.feeDay = today;
            d.setDirty();
            boolean paid;
            if (p != null) paid = Payments.tryCharge(server, p, fee, Treasury.FEES);
            else if (Economies.get().bank(e.getKey()) >= fee) {
                Economies.get().withdrawBank(e.getKey(), fee);
                Treasury.receive(server, Treasury.FEES, fee);
                paid = true;
            } else paid = false;
            if (!paid && r.diedSinceFee) { // a death left them short: this one fee becomes debt instead of costing protection
                r.diedSinceFee = false;
                r.debt += fee;
                d.setDirty();
                Warehouse.log(server, "[status] " + r.lastName + " couldn't pay the protection fee after a death; " + fee + " added to debt");
                if (p != null) p.sendSystemMessage(Theme.msg("You couldn't pay today's protection fee of " + Economies.fmt(fee)
                        + " after your death, so it was added to your debt. Next time you can't pay, you become a Rogue."));
                continue;
            }
            if (paid) r.diedSinceFee = false;
            if (!paid) {
                StatusService.forceSet(server, e.getKey(), Status.PLUNDERER);
                Warehouse.log(server, "[status] " + r.lastName + " couldn't pay the protection fee and became a Rogue");
                if (p != null) p.sendSystemMessage(Theme.msg("You couldn't pay today's protection fee of " + Economies.fmt(fee) + ", so you are now a Rogue."));
                continue;
            }
            if (p != null) {
                long left = Economies.get().bank(e.getKey()) + Economies.get().carried(p);
                p.sendSystemMessage(Theme.msg("Protection fee: " + Economies.fmt(fee) + " for today."
                        + (left < fee ? " You can't afford tomorrow's fee yet. If you can't pay it, you become a Rogue." : "")));
            }
        }
    }

    /** Called when a switch to Protected lands: the joining fee covers that day. */
    public static void onBecameProtected(PlayerRecord r) {
        r.feeDay = LocalDate.now().toEpochDay();
    }

    private ProtectionFee() {}
}
