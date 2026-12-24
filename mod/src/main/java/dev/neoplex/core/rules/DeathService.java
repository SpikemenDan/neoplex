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
 *   back on respawn. The money goes to the treasury.
 * Plunderer: nothing here. Items and carried coins drop into a lootable corpse; the bank is untouched.
 */
public final class DeathService {

    public static void onDeath(ServerPlayer player, java.util.UUID killer) {
        MinecraftServer server = player.getServer();
        PPData data = PPData.get(server);
        PlayerRecord r = data.player(player.getUUID());
        if (r.status != Status.PROTECTED) return;

        // Every Protected death costs a share of what the player carries, paid bank first. A Rogue killer who isn't a
        // teammate gets part of what was actually paid (debt never creates money for the killer); the rest goes to
        // the treasury.
        ServerPlayer rogue = killer == null ? null : server.getPlayerList().getPlayer(killer);
        boolean rogueKill = rogue != null && rogue != player
                && data.player(killer).status == Status.PLUNDERER && !dev.neoplex.core.opac.Opac.sameParty(server, killer, player.getUUID());
        long penalty = Math.round(carriedValue(player) * Config.DEATH_CARRIED_PERCENT.get() / 100.0);
        // Leave the next protection fee in the bank (the rest becomes debt), so a death never makes someone a Rogue.
        Payments.Charge c = Payments.chargeWithDebt(server, player.getUUID(), player, penalty, dev.neoplex.core.economy.Treasury.DEATH, ProtectionFee.reserve());
        r.diedSinceFee = true;
        if (rogueKill) {
            long paid = Math.round((c.fromBank() + c.fromCarried()) * Config.ROGUE_KILL_KILLER_SHARE.get());
            long got = Math.max(0, paid); // the killer grabs part of the recovery fee before the couriers take it (the rest leaves the economy)
            dev.neoplex.core.economy.Treasury.create(server, dev.neoplex.core.economy.Treasury.BOUNTY, killer, got);
            rogue.sendSystemMessage(dev.neoplex.core.Theme.msg("You robbed " + player.getGameProfile().getName() + " of " + Economies.fmt(got) + "."));
        }

        // Keep everything that is left (coins used for the penalty are already gone).
        if (r.keptInventory == null) r.keptInventory = player.getInventory().save(new ListTag());
        player.getInventory().clearContent();
        if (Config.PROTECTED_KEEP_XP.get()) {
            r.keptXp = player.totalExperience;
            r.keptLevel = player.experienceLevel;
            r.keptProgress = player.experienceProgress;
        }
        String pct = new java.text.DecimalFormat("0.##").format(Config.DEATH_CARRIED_PERCENT.get());
        String msg = (rogueKill ? "A Drifter killed you and grabbed part of the fee. " : "") + "Your insurance kicked in: the government recovered your items and shipped them back to you. Recovery fee: "
                + Economies.fmt(penalty) + " (" + pct + "% of what you carried).";
        if (c.toDebt() > 0) msg += " You couldn't cover " + Economies.fmt(c.toDebt()) + ", so it was added to your debt.";
        if (c.toDebt() > 0 && Config.DEBT_REVOKES_PROTECTION.get() && r.debt > Config.DEBT_REVOKE_THRESHOLD.get()) {
            int hours = Config.DEBT_GRACE_HOURS.get();
            if (hours == 0) {
                r.status = Status.PLUNDERER;
                r.pendingStatus = null;
                r.debtRevocation = false;
                msg += " You can't afford insurance, so you are now a Drifter.";
            } else if (!r.debtRevocation) {
                r.pendingStatus = Status.PLUNDERER;
                r.switchAtMillis = System.currentTimeMillis() + hours * 3_600_000L;
                r.debtRevocation = true;
                msg += " Pay off your debt within " + hours + " hours or you become a Drifter.";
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
            var inv = player.getInventory();
            if (inv.isEmpty()) inv.load(r.keptInventory); // the usual respawn: every item back in its own slot
            else { // they already carry things (the rules were off for a while): never overwrite, add or drop
                var kept = new net.minecraft.world.entity.player.Inventory(player);
                kept.load(r.keptInventory);
                for (int i = 0; i < kept.getContainerSize(); i++) {
                    var st = kept.getItem(i);
                    if (st.isEmpty()) continue;
                    if (inv.getItem(i).isEmpty()) inv.setItem(i, st);
                    else if (!inv.add(st)) player.drop(st, false);
                }
            }
            r.keptInventory = null;
        }
        boolean fresh = player.experienceLevel == 0 && player.experienceProgress == 0;
        if (r.keptLevel >= 0 && fresh) { // level and bar exactly as they were (totalExperience isn't reliable after enchanting)
            player.setExperienceLevels(r.keptLevel);
            player.experienceProgress = r.keptProgress;
            player.totalExperience = Math.max(0, r.keptXp);
            player.setExperiencePoints((int) Math.floor(r.keptProgress * player.getXpNeededForNextLevel()));
            r.keptLevel = -1;
            r.keptXp = -1;
        } else if (r.keptXp >= 0) {
            player.giveExperiencePoints(r.keptXp);
            r.keptXp = -1;
            r.keptLevel = -1;
        }
        player.inventoryMenu.broadcastChanges();
        data.setDirty();
    }

    private DeathService() {}
}
