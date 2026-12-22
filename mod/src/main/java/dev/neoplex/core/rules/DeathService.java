package dev.neoplex.core.rules;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Payments;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Same rules for every cause of death.
 * Protected: pays a penalty from net worth (bank first, then carried coins, the rest becomes debt) and keeps
 *   items and XP. The inventory is cleared before Ragdoll Corpse sees it, so no corpse spawns, and it is given
 *   back on respawn. The penalty money vanishes.
 * Plunderer: nothing here. Items and carried coins drop into a lootable corpse; the bank is untouched.
 */
public final class DeathService {

    public static void onDeath(ServerPlayer player, java.util.UUID killer) {
        MinecraftServer server = player.getServer();
        PPData data = PPData.get(server);
        PlayerRecord r = data.player(player.getUUID());
        if (r.status != Status.PROTECTED) return;

        // Killed by a Rogue (not a teammate): instead of the normal penalty, the victim pays a share of what they
        // carry, and the Rogue gets whatever was actually paid. Debt never creates money for the killer.
        ServerPlayer rogue = killer == null ? null : server.getPlayerList().getPlayer(killer);
        boolean rogueKill = rogue != null && rogue != player && Config.ROGUE_KILL_PERCENT.get() > 0
                && data.player(killer).status == Status.PLUNDERER && !dev.neoplex.core.opac.Opac.sameParty(server, killer, player.getUUID());
        long penalty;
        if (rogueKill) {
            penalty = Math.round(carriedValue(player) * Config.ROGUE_KILL_PERCENT.get() / 100.0);
        } else {
            long worth = Config.PENALTY_COUNTS_CASH.get() ? Economies.get().netWorth(player) : Economies.get().bank(player.getUUID());
            penalty = PenaltyMath.penalty(worth, Config.PENALTY_FLAT.get(), Config.PENALTY_PERCENT.get(), Config.PENALTY_CAP.get());
        }
        Payments.Charge c = Payments.chargeWithDebt(server, player.getUUID(), player, penalty, dev.neoplex.core.economy.Treasury.PENALTY);
        if (rogueKill) {
            long paid = Math.round((c.fromBank() + c.fromCarried()) * Config.ROGUE_KILL_KILLER_SHARE.get()); // the rest stays with the treasury
            long got = paid > 0 ? dev.neoplex.core.economy.Treasury.payOut(server, dev.neoplex.core.economy.Treasury.BOUNTY, killer, paid) : 0;
            rogue.sendSystemMessage(dev.neoplex.core.Theme.msg("You robbed " + player.getGameProfile().getName() + " of " + Economies.fmt(got) + "."));
        }

        // Keep everything that is left (coins used for the penalty are already gone).
        if (r.keptInventory == null) r.keptInventory = player.getInventory().save(new ListTag());
        player.getInventory().clearContent();
        if (Config.PROTECTED_KEEP_XP.get()) {
            r.keptXp = player.totalExperience;
        }
        String msg = rogueKill ? "A Rogue killed you and took " + Economies.fmt(penalty) + " (" + Config.ROGUE_KILL_PERCENT.get().intValue() + "% of what you carried)."
                : "Death penalty: " + Economies.fmt(penalty) + ".";
        if (c.toDebt() > 0) msg += " You couldn't cover " + Economies.fmt(c.toDebt()) + ", so it was added to your debt.";
        if (c.toDebt() > 0 && Config.DEBT_REVOKES_PROTECTION.get() && r.debt > Config.DEBT_REVOKE_THRESHOLD.get()) {
            int hours = Config.DEBT_GRACE_HOURS.get();
            if (hours == 0) {
                r.status = Status.PLUNDERER;
                r.pendingStatus = null;
                r.debtRevocation = false;
                msg += " You can't afford protection, so you are now a Rogue.";
            } else if (!r.debtRevocation) {
                r.pendingStatus = Status.PLUNDERER;
                r.switchAtMillis = System.currentTimeMillis() + hours * 3_600_000L;
                r.debtRevocation = true;
                msg += " Pay off your debt within " + hours + " hours or you become a Rogue.";
            }
        }
        data.setDirty();
        player.sendSystemMessage(dev.neoplex.core.Theme.msg(msg));
    }

    /** Value of what a player carries: coins at face value plus every other item at its base value. */
    static long carriedValue(ServerPlayer p) {
        double v = Economies.get().carried(p);
        var inv = p.getInventory();
        var coins = Economies.coins();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var st = inv.getItem(i);
            if (st.isEmpty()) continue;
            String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
            if (coins.containsKey(id)) continue;
            v += dev.neoplex.core.market.BaseValues.of(id) * st.getCount();
        }
        return Math.round(v);
    }

    public static boolean keepsXp(ServerPlayer player) {
        PlayerRecord r = PPData.get(player.getServer()).player(player.getUUID());
        return r.status == Status.PROTECTED && Config.PROTECTED_KEEP_XP.get();
    }

    /** On respawn (or on login after dying offline): give back what a Protected death kept. */
    public static void restore(ServerPlayer player) {
        PPData data = PPData.get(player.getServer());
        PlayerRecord r = data.player(player.getUUID());
        if (r.keptInventory == null && r.keptXp < 0) return;
        if (r.keptInventory != null) {
            player.getInventory().load(r.keptInventory);
            r.keptInventory = null;
        }
        if (r.keptXp >= 0) {
            player.giveExperiencePoints(r.keptXp); // a respawned player starts at 0 XP
            r.keptXp = -1;
        }
        player.inventoryMenu.broadcastChanges();
        data.setDirty();
    }

    private DeathService() {}
}
