package dev.neoplex.core.rules;

import dev.neoplex.core.Config;
import dev.neoplex.core.bank.BankService;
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
 * Protected: pays a penalty from net worth (bank first, then carried coins, the rest takes the bank below zero) and keeps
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
        long[] parts = carriedParts(player);
        long penalty = Math.round(parts[0] * Config.DEATH_CASH_PERCENT.get() / 100.0 + parts[1] * Config.DEATH_CARRIED_PERCENT.get() / 100.0);
        // What the bank and coins can't cover takes the bank below zero. The next protection fee gets one pass for it (ProtectionFee).
        Payments.Charge c = Payments.chargeWithDebt(server, player.getUUID(), player, penalty, dev.neoplex.core.economy.Treasury.DEATH);
        r.diedSinceFee = true;
        if (rogueKill) {
            long paid = Math.round((c.fromBank() + c.fromCarried()) * Config.ROGUE_KILL_KILLER_SHARE.get());
            long got = Math.max(0, paid); // the killer grabs part of the recovery fee before the couriers take it (the rest leaves the economy)
            dev.neoplex.core.economy.Treasury.create(server, dev.neoplex.core.economy.Treasury.BOUNTY, killer, got, dev.neoplex.core.economy.Statement.Kind.ROBBED, player.getGameProfile().getName());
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
        var df = new java.text.DecimalFormat("0.##");
        String pct = df.format(Config.DEATH_CASH_PERCENT.get()) + "% of your cash and " + df.format(Config.DEATH_CARRIED_PERCENT.get()) + "% of your items";
        String msg = (rogueKill ? "A Drifter killed you and grabbed part of the fee. " : "") + "Your insurance kicked in: the government recovered your items and shipped them back to you. Recovery fee: "
                + Economies.fmt(penalty) + " (" + pct + ").";
        if (c.toDebt() > 0) msg += " You couldn't cover all of it, so your bank is at " + Economies.fmt(BankService.balance(server, player.getUUID())) + " now.";
        if (c.toDebt() > 0 && Config.DEBT_REVOKES_PROTECTION.get() && r.debt > Config.DEBT_REVOKE_THRESHOLD.get()) {
            int hours = Config.DEBT_GRACE_HOURS.get();
            if (hours == 0) {
                r.status = Status.PLUNDERER;
                ProtectionFee.onStatusChanged(r);
                r.freeDays = 0; // free insurance days end when someone stops being a Settler
                r.pendingStatus = null;
                r.debtRevocation = false;
                msg += " You can't afford insurance, so you are now a Drifter.";
            } else if (!r.debtRevocation) {
                r.pendingStatus = Status.PLUNDERER;
                r.switchAtMillis = System.currentTimeMillis() + hours * 3_600_000L;
                r.debtRevocation = true;
                msg += " Bring your bank back to 0 within " + hours + " hours or you become a Drifter.";
            }
        }
        data.setDirty();
        player.sendSystemMessage(dev.neoplex.core.Theme.msg(msg));
    }

    /** Value of what a player carries: coins at face value plus every other item at its base value. */
    static long carriedValue(ServerPlayer p) {
        long[] v = carriedParts(p);
        return v[0] + v[1];
    }

    /** {cash, items}: cash is the purse, loose coins and coins inside containers; items are everything else at base value. */
    static long[] carriedParts(ServerPlayer p) {
        double[] cash = {Economies.get().carried(p)};
        double v = 0;
        var inv = p.getInventory();
        var coins = Economies.coins();
        int[] budget = {CONTENTS_BUDGET};
        for (int i = 0; i < inv.getContainerSize(); i++) v += stackValue(inv.getItem(i), coins, 0, budget, true, cash);
        for (var st : dev.neoplex.core.CuriosCompat.worn(p)) v += stackValue(st, coins, 0, budget, false, cash);
        return new long[] {Math.round(cash[0]), Math.round(v)};
    }

    /** What one of an item counts for in the death cost: a coin's face value, anything else's base value (empty, for containers). */
    public static double unitValue(String id) {
        Integer coin = Economies.coins().get(id);
        return coin != null ? coin : dev.neoplex.core.market.BaseValues.of(id);
    }

    /** Whether what's inside this kind of item counts too, by the same rules as {@link #stackValue}. */
    public static boolean countsContents(net.minecraft.world.item.ItemStack st) {
        return Config.DEATH_COUNTS_CONTAINERS.get() && (st.has(net.minecraft.core.component.DataComponents.CONTAINER)
                || st.has(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS)
                || st.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM) != null);
    }

    static double stackValue(net.minecraft.world.item.ItemStack st, java.util.Map<String, Integer> coins, int depth, int[] budget, boolean topLevel) {
        double[] cash = {0};
        double v = stackValue(st, coins, depth, budget, topLevel, cash);
        return v + cash[0];
    }

    /** How deep containers inside containers are counted, and how many stacks at most, so a huge pile can't stall a death. */
    static final int CONTENTS_DEPTH = 4, CONTENTS_BUDGET = 4096;

    /**
     * A stack's value plus whatever it holds: shulker boxes, sacks, safes and other CONTAINER items, bundles, and
     * anything with an item handler (backpacks). Coins at the top level are already in carried(); coins inside a
     * container are added at their face value.
     */
    static double stackValue(net.minecraft.world.item.ItemStack st, java.util.Map<String, Integer> coins, int depth, int[] budget, boolean topLevel, double[] cash) {
        if (st.isEmpty() || budget[0]-- <= 0) return 0;
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
        Integer coin = coins.get(id);
        if (coin != null) { if (!topLevel) cash[0] += (double) coin * st.getCount(); return 0; }
        double v = dev.neoplex.core.market.BaseValues.of(id) * st.getCount();
        if (depth >= CONTENTS_DEPTH || !dev.neoplex.core.Config.DEATH_COUNTS_CONTAINERS.get()) return v;
        var handler = st.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
        if (handler != null) {
            for (int i = 0; i < handler.getSlots(); i++) v += stackValue(handler.getStackInSlot(i), coins, depth + 1, budget, false, cash);
            return v;
        }
        var box = st.get(net.minecraft.core.component.DataComponents.CONTAINER);
        if (box != null) for (var in : box.nonEmptyItems()) v += stackValue(in, coins, depth + 1, budget, false, cash);
        var bundle = st.get(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) for (var in : bundle.items()) v += stackValue(in, coins, depth + 1, budget, false, cash);
        return v;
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
