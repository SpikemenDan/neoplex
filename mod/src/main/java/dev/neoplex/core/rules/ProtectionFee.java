package dev.neoplex.core.rules;

import dev.neoplex.core.Config;
import dev.neoplex.core.Theme;
import dev.neoplex.core.bank.BankService;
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
 * player whose bank can't cover the daily fee has half an hour of play to put it in, then becomes a Rogue. By default the
 * fee is only charged for days the player logs in: in their first minute of the day, or at midnight if they're on.
 */
public final class ProtectionFee {

    public static long joinFee() {
        return Config.PROTECTION_DAILY_FEE.get() * Config.PROTECTION_JOIN_DAYS.get();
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
            if (r.status != Status.PROTECTED || r.feeDay == today && r.insuranceDue <= 0) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null && p.isSpectator()) p = null; // offline-mode login screen (MixAuth spectator) or an admin: not a day played
            if (p == null && loginOnly) continue;
            if (r.feeDay == today) { collect(server, e.getKey(), r, p); continue; } // still waiting for it
            if (r.freeDays > 0) { // a new Settler: insurance is free for their first few days played
                r.freeDays--;
                r.feeDay = today;
                d.setDirty();
                if (p != null) {
                    if (r.freeDays == 0) p.sendSystemMessage(Theme.msg("Today is your last day of free insurance. From tomorrow it costs "
                            + Economies.fmt(fee) + " a day from your bank, so put some coins in a bank to stay a Settler."));
                    else if (r.freeDays == Config.NEW_SETTLER_FREE_DAYS.get() - 1) p.sendSystemMessage(Theme.msg("Welcome! You start as a Settler: you're insured, "
                            + "and your first " + Config.NEW_SETTLER_FREE_DAYS.get() + " days of insurance are free."));
                }
                continue;
            }
            if (r.feeDay < 0) { r.feeDay = today; d.setDirty(); continue; } // just became Protected: the joining fee covers today
            r.feeDay = today;
            r.insuranceDue += fee; // on top of one still waiting from an earlier day, so none is skipped
            d.setDirty();
            collect(server, e.getKey(), r, p);
        }
    }

    /** Minutes left to put a due insurance in the bank. */
    public static int minutesLeft(PlayerRecord r) { return Math.max(0, Config.PROTECTION_CHANCE_MINUTES.get() - r.insuranceWait); }

    /**
     * Takes a due insurance from the bank. When the bank can't cover it: after a death it goes on what they owe, once;
     * otherwise they have a while (counted in time played) to put it in, and then they're a Drifter.
     */
    private static void collect(MinecraftServer server, UUID id, PlayerRecord r, ServerPlayer p) {
        long due = r.insuranceDue, fee = Config.PROTECTION_DAILY_FEE.get();
        if (Economies.get().bank(id) >= due) {
            Payments.chargeWithDebt(server, id, p, due, Treasury.PROTECTION);
            clear(r);
            r.diedSinceFee = r.passUsed = false;
            if (p == null) return;
            long left = BankService.balance(server, id);
            if (left < fee) p.sendSystemMessage(Theme.msg("Insurance: " + Economies.fmt(due) + " paid from your bank, which is at " + Economies.fmt(left) + " now. Have " + Economies.fmt(fee) + " in it for your next day, or you become a Drifter."));
            else dev.neoplex.core.Notify.bar(p, "Insurance paid: " + Economies.fmt(due) + " for today");
            return;
        }
        if (r.diedSinceFee && !r.passUsed) { // a death left them short: this one goes below zero instead of costing the insurance
            Payments.chargeWithDebt(server, id, p, due, Treasury.PROTECTION);
            clear(r);
            r.diedSinceFee = false;
            r.passUsed = true; // dying again doesn't put the next one off as well
            long at = BankService.balance(server, id);
            Warehouse.log(server, "[status] " + r.lastName + " couldn't pay the insurance after a death; the bank is at " + at);
            if (p != null) p.sendSystemMessage(Theme.msg("Your bank couldn't cover today's insurance, so it went below zero this once. It's at " + Economies.fmt(at)
                    + " now. Put in " + Economies.fmt(fee - at) + " before your next day, or you become a Drifter."));
            return;
        }
        int grace = Config.PROTECTION_CHANCE_MINUTES.get();
        if (p == null) {
            if (grace > 0) return; // keep the play-time grace window until they return
        } else {
            if (r.insuranceWait == 0 && grace > 0) {
                p.sendSystemMessage(Theme.msg("Your insurance of " + Economies.fmt(due) + " is due and your bank is at " + Economies.fmt(BankService.balance(server, id))
                        + ". Put in " + Economies.fmt(due - BankService.balance(server, id)) + " in the next " + grace + " minutes, or you become a Drifter."));
            }
            if (r.insuranceWait < grace) {
                r.insuranceWait++;
                PPData.get(server).setDirty();
                return;
            }
        }
        StatusService.forceSet(server, id, Status.PLUNDERER);
        Warehouse.log(server, "[status] " + r.lastName + " couldn't pay the insurance and became a Drifter");
        if (p != null) p.sendSystemMessage(Theme.msg("Your bank couldn't cover your insurance of " + Economies.fmt(due) + ", so you are now a Drifter."));
    }

    private static void clear(PlayerRecord r) { r.insuranceDue = 0; r.insuranceWait = 0; }

    /** A player stopped being a Settler, or started again: nothing is due. */
    static void onStatusChanged(PlayerRecord r) { clear(r); r.diedSinceFee = r.passUsed = false; }

    /** Called when a switch to Protected lands: the joining fee covers that day. */
    public static void onBecameProtected(PlayerRecord r) {
        r.feeDay = LocalDate.now().toEpochDay();
    }

    private ProtectionFee() {}
}
