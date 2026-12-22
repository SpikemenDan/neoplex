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
        if (r.pendingStatus == target) {
            return Component.literal("You're already switching to " + target.pretty() + ".");
        }
        if (r.status == target && r.pendingStatus == null) {
            return Component.literal("You're already " + target.pretty() + ".");
        }
        if (r.debtRevocation) {
            return Component.literal("You're losing protection over debt. Pay it off to keep it.");
        }
        if (r.status == target) { // switching back: just cancel the queued switch
            r.pendingStatus = null;
            data.setDirty();
            return Component.literal("Switch cancelled. You stay " + target.pretty() + ".");
        }
        long fee = target == Status.PROTECTED ? Config.PROTECTION_FEE.get() : 0;
        if (!Payments.tryCharge(server, player, fee, dev.neoplex.core.economy.Treasury.FEES)) {
            return Component.literal("Protection costs " + Economies.fmt(fee) + ". You don't have enough.");
        }
        int hours = Config.SWITCH_DELAY_HOURS.get();
        r.pendingStatus = target;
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
                if (p != null) p.sendSystemMessage(dev.neoplex.core.Theme.msg("Debt paid. You stay Protected."));
                continue;
            }
            if (r.pendingStatus == null || now < r.switchAtMillis) continue;
            // Never flip mid-fight; it lands as soon as the fight ends.
            if (CombatTracker.isTagged(e.getKey())) continue;
            r.status = r.pendingStatus;
            r.pendingStatus = null;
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
        r.status = s;
        r.pendingStatus = null;
        r.debtRevocation = false;
        data.setDirty();
        dev.neoplex.core.gov.Government.onStatusChanged(server, id, s);
        dev.neoplex.core.land.PlundererLand.onStatusChanged(server, id, s);
    }

    private StatusService() {}
}
