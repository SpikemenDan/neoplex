package dev.neoplex.core.rules;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Payments;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;

/** Protected vs Plunderer, with a fee to go Protected and a real-time delay before any switch lands. */
public final class StatusService {

    public static Status status(MinecraftServer server, UUID id) {
        return PPData.get(server).player(id).status;
    }

    /** Returns the message to show the player. */
    public static Component request(MinecraftServer server, ServerPlayer player, Status target) {
        PPData data = PPData.get(server);
        PlayerRecord r = data.player(player.getUUID());
        if (CombatTracker.isTagged(player.getUUID())) {
            return Component.literal("You can't change status during a fight.");
        }
        if (r.debtRevocation) {
            return Component.literal("You're about to lose your insurance because your bank is below zero. Bring it back to 0 to keep it.");
        }
        if (r.status == target && r.pendingStatus == null) {
            return Component.literal("You're already " + target.pretty() + ".");
        }
        if (r.pendingStatus != null && (r.pendingStatus == target || r.status == target)) { // asking again, or switching back: cancel
            Status stay = r.status;
            long refund = r.pendingFeePaid;
            r.pendingStatus = null;
            r.pendingFeePaid = 0;
            data.setDirty();
            if (refund > 0) dev.neoplex.core.economy.Treasury.create(server, dev.neoplex.core.economy.Treasury.REFUND, player.getUUID(), refund, dev.neoplex.core.economy.Statement.Kind.REFUND, "Insurance");
            return Component.literal("Switch cancelled. You stay " + stay.pretty() + "." + (refund > 0 ? " Your " + Economies.fmt(refund) + " joining fee is back in your bank." : ""));
        }
        long fee = target == Status.PROTECTED ? ProtectionFee.joinFee() : 0;
        if (!Payments.tryCharge(server, player, fee, dev.neoplex.core.economy.Treasury.PROTECTION)) {
            return Component.literal("Insurance costs " + Economies.fmt(fee) + " to join, then " + Economies.fmt(Config.PROTECTION_DAILY_FEE.get()) + " a day, paid from your bank. Your bank doesn't have enough.");
        }
        int hours = Config.SWITCH_DELAY_HOURS.get();
        r.pendingStatus = target;
        r.pendingFeePaid = fee;
        r.switchAtMillis = System.currentTimeMillis() + hours * 3_600_000L;
        data.setDirty();
        String paid = fee > 0 ? " Paid " + Economies.fmt(fee) + "." : "";
        if (hours == 0) {
            applyDue(server);
            return Component.literal("You are now " + target.pretty() + "." + paid);
        }
        return Component.literal("You'll become " + target.pretty() + " in " + hours + " hours." + paid);
    }

    /** Called about once a second: applies switches whose delay has passed. */
    public static void applyDue(MinecraftServer server) {
        PPData data = PPData.get(server);
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, PlayerRecord> e : data.players.entrySet()) {
            PlayerRecord r = e.getValue();
            if (r.debtRevocation && r.debt <= Config.DEBT_REVOKE_THRESHOLD.get()) { // paid in time
                r.debtRevocation = false;
                r.pendingStatus = null;
                data.setDirty();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                dev.neoplex.core.Notify.bar(p, "Your bank is back up. You stay insured.");
                continue;
            }
            if (r.pendingStatus == null || now < r.switchAtMillis) continue;
            // Never flip mid-fight; it lands as soon as the fight ends.
            if (CombatTracker.isTagged(e.getKey())) continue;
            r.status = r.pendingStatus;
            ProtectionFee.onStatusChanged(r);
            if (r.status != Status.PROTECTED) r.freeDays = 0; // free insurance days end when someone stops being a Settler
            if (r.status == Status.PROTECTED) ProtectionFee.onBecameProtected(r);
            r.pendingStatus = null;
            r.pendingFeePaid = 0;
            r.debtRevocation = false;
            data.setDirty();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null) p.sendSystemMessage(dev.neoplex.core.Theme.msg("You are now " + r.status.pretty() + "."));
            dev.neoplex.core.gov.Government.onStatusChanged(server, e.getKey(), r.status);
            dev.neoplex.core.land.PlundererLand.onStatusChanged(server, e.getKey(), r.status);
        }
    }

    public static void forceSet(MinecraftServer server, UUID id, Status s) {
        PPData data = PPData.get(server);
        PlayerRecord r = data.player(id);
        if (s == Status.PROTECTED && r.status != Status.PROTECTED) ProtectionFee.onBecameProtected(r);
        if (r.status != s) ProtectionFee.onStatusChanged(r);
        r.status = s;
        if (s != Status.PROTECTED) r.freeDays = 0; // free insurance days end when someone stops being a Settler
        r.pendingStatus = null;
        r.pendingFeePaid = 0;
        r.debtRevocation = false;
        data.setDirty();
        dev.neoplex.core.gov.Government.onStatusChanged(server, id, s);
        dev.neoplex.core.land.PlundererLand.onStatusChanged(server, id, s);
    }

    /**
     * Unpaid fines: a Protected player whose bank went below zero from one gets a countdown to becoming a Rogue.
     * Bringing it back up (to debtRevokeThreshold or less below) stops it.
     */
    public static void startDebtCountdown(MinecraftServer server, UUID id, String why) {
        if (!Config.FINES_REVOKE_PROTECTION.get()) return;
        PPData data = PPData.get(server);
        PlayerRecord r = data.player(id);
        if (r.status != Status.PROTECTED || r.debtRevocation || r.debt <= Config.DEBT_REVOKE_THRESHOLD.get()) return;
        int hours = Config.FINES_GRACE_HOURS.get();
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (hours == 0) {
            forceSet(server, id, Status.PLUNDERER);
            if (p != null) p.sendSystemMessage(dev.neoplex.core.Theme.msg("You couldn't pay " + why + ", so you are now a Drifter."));
            return;
        }
        r.pendingStatus = Status.PLUNDERER;
        r.switchAtMillis = System.currentTimeMillis() + hours * 3_600_000L;
        r.debtRevocation = true;
        data.setDirty();
        if (p != null) p.sendSystemMessage(dev.neoplex.core.Theme.msg("You couldn't pay " + why + ", so your bank is at " + Economies.fmt(dev.neoplex.core.bank.BankService.balance(server, id)) + ". Bring it back to 0 within " + hours + " hours or you become a Drifter."));
    }

    private StatusService() {}
}
