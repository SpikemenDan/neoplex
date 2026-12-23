package dev.neoplex.core.bank;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Economy;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.gov.Government;
import dev.neoplex.core.gov.Role;
import dev.neoplex.core.market.Warehouse;
import dev.neoplex.core.opac.Opac;
import dev.neoplex.core.rules.CombatTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * ATMs and the government bank vault. Accounts are personal and can't be robbed; what can be robbed is the
 * physical coins in a cash drawer (the container under an ATM, or the vault behind a bank book).
 * <p>
 * Every move is balanced: withdrawing X gives the player X in coins from the drawer, takes X + fee from their
 * account and pays it to the drawer's owner (the treasury for government drawers). Depositing X puts the coins
 * in the drawer and moves X - fee from the owner's account to the player's. A share of each fee is tax.
 */
public final class AtmService {

    /** Where a bank menu's coins come from. drawer null = the old behaviour (coins turn straight into bank money). */
    public record Context(String drawer, UUID owner, boolean government, double fee, double taxShare, String label) {
        public static final Context PLAIN = new Context(null, null, true, 0, 0, "Bank");
        public static Context government(String vault, String label) { return new Context(vault, null, true, 0, 0, label); }
    }

    /** Fee cap where the ATM stands: plunder zones allow higher fees (the reward for the risk). */
    public static double feeCap(ServerLevel level, BlockPos pos) {
        return Opac.isSafeZone(level, pos) ? Config.ATM_FEE_MAX_SAFE.get() : Config.ATM_FEE_MAX.get();
    }

    private static double[] feeSteps() {
        return Config.ATM_FEE_STEPS.get().stream().mapToDouble(x -> {
            try { return Double.parseDouble(x.trim()) / 100.0; } catch (NumberFormatException e) { return -1; }
        }).filter(x -> x >= 0).sorted().toArray();
    }

    public static boolean isAtm(BlockState s) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        return Config.ATM_BLOCKS.get().contains(id.toString());
    }

    /** The record for an ATM, creating a government one for terminals placed before ATMs existed. */
    public static PPData.Atm atm(MinecraftServer server, String key) {
        PPData d = PPData.get(server);
        return d.atms.computeIfAbsent(key, k -> { d.setDirty(); return new PPData.Atm(null, 0); });
    }

    public static Context context(ServerLevel level, BlockPos pos) {
        MinecraftServer server = level.getServer();
        PPData.Atm a = atm(server, Warehouse.key(level, pos));
        String owner = a.owner == null ? "Government" : PPData.get(server).player(a.owner).lastName;
        boolean safe = Opac.isSafeZone(level, pos);
        double fee = Math.min(a.fee, feeCap(level, pos));
        String label = String.format(Locale.ROOT, "ATM: %s, fee %.0f%%", owner, fee * 100);
        return new Context(Warehouse.key(level, pos.below()), a.owner, a.owner == null, fee, safe ? Config.ATM_TAX_SHARE.get() : 0, label);
    }

    public static void onPlaced(ServerPlayer p, ServerLevel level, BlockPos pos) {
        PPData d = PPData.get(p.getServer());
        double fee = Math.min(Config.ATM_FEE.get(), feeCap(level, pos));
        d.atms.put(Warehouse.key(level, pos), new PPData.Atm(p.getUUID(), fee));
        d.setDirty();
        boolean safe = Opac.isSafeZone(level, pos);
        p.sendSystemMessage(dev.neoplex.core.Theme.msg(String.format(Locale.ROOT,
                "Your ATM is set up. Put a chest or vault under it and fill it with coins: that's the cash drawer. Fee %.0f%% (up to %.0f%% here%s). Sneak-right-click it to change the fee.",
                fee * 100, feeCap(level, pos) * 100, safe ? ", 10% of fees are tax, and it can't be robbed" : ", no tax, but it can be robbed")));
    }

    /** Owner sneak-click: next fee step. */
    public static void cycleFee(ServerPlayer p, PPData.Atm a, ServerLevel level, BlockPos pos) {
        double max = feeCap(level, pos);
        double next = 0;
        for (double f : feeSteps()) if (f > a.fee + 1e-9 && f <= max + 1e-9) { next = f; break; }
        a.fee = next;
        PPData.get(p.getServer()).setDirty();
        p.displayClientMessage(Component.literal(String.format(Locale.ROOT, "ATM fee set to %.0f%%.", next * 100)), true);
    }

    public static long feeOn(Context c, long amount) {
        if (c.fee() <= 0 || amount <= 0) return 0;
        return Math.max(Config.ATM_FEE_MIN.get(), Math.round(amount * c.fee()));
    }

    static IItemHandler drawer(MinecraftServer server, String key) {
        ServerLevel level = Warehouse.level(server, key);
        if (level == null) return null;
        return level.getCapability(Capabilities.ItemHandler.BLOCK, Warehouse.pos(key), null);
    }

    public static long drawerValue(MinecraftServer server, String key) {
        IItemHandler h = drawer(server, key);
        if (h == null) return 0;
        Map<String, Integer> coins = Economies.coins();
        long v = 0;
        for (int i = 0; i < h.getSlots(); i++) {
            ItemStack s = h.getStackInSlot(i);
            Integer c = coins.get(BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
            if (c != null) v += (long) c * s.getCount();
        }
        return v;
    }

    private static long ownerBank(MinecraftServer server, Context c) {
        return c.government() ? Treasury.balance(server) : Economies.get().bank(c.owner());
    }

    /** Owner's account pays the player (deposit). */
    private static void ownerPays(MinecraftServer server, Context c, UUID player, long amount) {
        if (amount <= 0) return;
        if (c.government()) Treasury.payOut(server, Treasury.BANKING, player, amount);
        else { Economies.get().withdrawBank(c.owner(), amount); Economies.get().depositBank(player, amount); }
    }

    /** Player's account pays the owner (withdrawal). */
    private static void playerPays(MinecraftServer server, Context c, UUID player, long amount, long fee) {
        Economy eco = Economies.get();
        eco.withdrawBank(player, amount + fee);
        if (c.government()) {
            Treasury.receive(server, Treasury.BANKING, amount + fee);
        } else {
            long tax = Math.round(fee * c.taxShare());
            eco.depositBank(c.owner(), amount + fee - tax);
            if (tax > 0) Treasury.receive(server, Treasury.FEES, tax);
        }
    }

    /** Deposits every coin the player carries into the drawer. */
    public static String deposit(ServerPlayer p, Context c) {
        MinecraftServer server = p.getServer();
        IItemHandler h = drawer(server, c.drawer());
        if (h == null) return "This ATM has no cash drawer under it.";
        Map<String, Integer> coins = Economies.coins();
        Inventory inv = p.getInventory();
        long planned = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            Integer v = coins.get(BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
            if (v == null) continue;
            ItemStack left = ItemHandlerHelper.insertItemStacked(h, s.copy(), true);
            planned += (long) v * (s.getCount() - left.getCount());
        }
        if (planned == 0) return Economies.get().carried(p) > 0 || hasCoins(p) ? "The cash drawer is full." : "You have no coins to deposit.";
        long fee = feeOn(c, planned);
        long tax = c.government() ? 0 : Math.round(fee * c.taxShare());
        if (ownerBank(server, c) < planned - fee + tax) return c.government() ? "The treasury can't take deposits right now." : "This ATM can't take that much right now.";
        long moved = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            Integer v = coins.get(BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
            if (v == null) continue;
            int before = s.getCount();
            ItemStack left = ItemHandlerHelper.insertItemStacked(h, s.copy(), false);
            int put = before - left.getCount();
            s.shrink(put);
            moved += (long) v * put;
        }
        fee = feeOn(c, moved);
        tax = c.government() ? 0 : Math.round(fee * c.taxShare());
        ownerPays(server, c, p.getUUID(), moved - fee);
        if (tax > 0) { Economies.get().withdrawBank(c.owner(), tax); Treasury.receive(server, Treasury.FEES, tax); }
        Warehouse.log(server, "[bank] " + p.getGameProfile().getName() + " deposited " + moved + " at " + c.drawer() + " fee " + fee);
        return "Deposited " + Economies.fmt(moved) + (fee > 0 ? " (fee " + Economies.fmt(fee) + ")." : ".");
    }

    private static boolean hasCoins(ServerPlayer p) {
        Map<String, Integer> coins = Economies.coins();
        for (ItemStack s : p.getInventory().items) if (coins.containsKey(BuiltInRegistries.ITEM.getKey(s.getItem()).toString())) return true;
        return false;
    }

    /** Withdraws n coins of one kind from the drawer. */
    public static String withdraw(ServerPlayer p, Context c, String coinId, int n) {
        MinecraftServer server = p.getServer();
        IItemHandler h = drawer(server, c.drawer());
        if (h == null) return "This ATM has no cash drawer under it.";
        Integer value = Economies.coins().get(coinId);
        if (value == null) return "Unknown coin.";
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(coinId));
        int have = 0;
        for (int i = 0; i < h.getSlots(); i++) if (h.getStackInSlot(i).is(item)) have += h.getStackInSlot(i).getCount();
        if (have == 0) return "Out of cash: the drawer has no " + new ItemStack(item).getHoverName().getString() + ".";
        n = Math.min(n, have);
        long amount = (long) value * n;
        long fee = feeOn(c, amount);
        if (Economies.get().bank(p.getUUID()) < amount + fee) return "Not enough money in your account (" + Economies.fmt(amount + fee) + " with the fees).";
        int left = n;
        for (int i = 0; i < h.getSlots() && left > 0; i++) {
            if (!h.getStackInSlot(i).is(item)) continue;
            left -= h.extractItem(i, left, false).getCount();
        }
        int got = n - left;
        amount = (long) value * got;
        fee = feeOn(c, amount);
        playerPays(server, c, p.getUUID(), amount, fee);
        ItemStack stack = new ItemStack(item, got);
        String coinName = stack.getHoverName().getString();
        if (!p.getInventory().add(stack)) p.drop(stack, false);
        Warehouse.log(server, "[bank] " + p.getGameProfile().getName() + " withdrew " + amount + " at " + c.drawer() + " fee " + fee);
        return "Withdrew " + got + " x " + coinName + (fee > 0 ? " (fee " + Economies.fmt(fee) + ")" : "")
                + ".";
    }

    // ---- Robbery ----

    /** The ATM a drawer belongs to, if this position is a drawer under an ATM. */
    public static String atmAbove(ServerLevel level, BlockPos pos) {
        if (!isAtm(level.getBlockState(pos.above()))) return null;
        return Warehouse.key(level, pos.above());
    }

    public static boolean isOwnerOrGov(MinecraftServer server, PPData.Atm a, ServerPlayer p) {
        if (a.owner != null) return a.owner.equals(p.getUUID());
        return p.hasPermissions(2) || Government.can(server, p.getUUID(), Role.Perm.BANK)
                || PPData.get(server).employees.containsKey(p.getUUID());
    }

    /** Government ATMs and the government bank's vaults can never be robbed. */
    public static boolean isGovernmentCash(MinecraftServer server, String containerKey) {
        for (PPData.Counter c : PPData.get(server).counters.values())
            if (c.kind.equals("bank") && containerKey.equals(c.intake)) return true;
        return false;
    }

    /** Drawers a robber has open: what was in them when opened, so the bounty is set on what they actually take. */
    private static final java.util.Map<UUID, Object[]> OPEN_DRAWERS = new java.util.HashMap<>();

    /** A robber opened a drawer: alarm and fight tag now, the bounty when they close it, on the coins taken. */
    public static void robberyOpened(ServerPlayer robber, ServerLevel level, BlockPos atmPos, String drawerKey, boolean alarm) {
        long value = drawerValue(robber.getServer(), drawerKey);
        if (alarm) robbery(robber, level, atmPos, value, 0);
        OPEN_DRAWERS.put(robber.getUUID(), new Object[]{level, atmPos, drawerKey, value});
    }

    /** Called when the robber closes any container. */
    public static void robberyClosed(ServerPlayer robber) {
        Object[] o = OPEN_DRAWERS.remove(robber.getUUID());
        if (o == null) return;
        long before = (Long) o[3];
        long taken = Math.max(0, before - drawerValue(robber.getServer(), (String) o[2]));
        if (taken > 0) robbery(robber, (ServerLevel) o[0], (BlockPos) o[1], -1, taken);
    }

    /**
     * A non-owner robbed a drawer. value >= 0: alarm, combat tag and court log (value = coins in the drawer).
     * taken > 0: a bounty of robberyBountyShare of the coins actually taken.
     */
    public static void robbery(ServerPlayer robber, ServerLevel level, BlockPos atmPos, long value, long taken) {
        MinecraftServer server = robber.getServer();
        PPData d = PPData.get(server);
        PPData.Atm a = atm(server, Warehouse.key(level, atmPos));
        String where = atmPos.getX() + " " + atmPos.getY() + " " + atmPos.getZ();
        String name = robber.getGameProfile().getName();
        if (value >= 0) {
        Component alarm = Component.literal("[Alarm] " + name + " is robbing " + (a.owner == null ? "a government" : "your")
                + " ATM at " + where + " (" + Economies.fmt(value) + " in the drawer).").withStyle(ChatFormatting.RED);
        if (a.owner != null) {
            ServerPlayer o = server.getPlayerList().getPlayer(a.owner);
            if (o != null && o != robber) o.sendSystemMessage(alarm);
        }
        for (UUID s : Government.holdersWith(server, Role.Perm.ENFORCE)) {
            ServerPlayer sp = server.getPlayerList().getPlayer(s);
            if (sp != null && sp != robber) sp.sendSystemMessage(alarm);
        }
        CombatTracker.tag(robber.getUUID(), Config.ROBBERY_TAG_SECONDS.get());
        Warehouse.log(server, "[robbery] " + name + " robbed ATM " + Warehouse.key(level, atmPos) + " owner "
                + (a.owner == null ? "government" : d.player(a.owner).lastName) + " drawer " + value);
        }
        long reward = Math.min(Math.round(taken * Config.ROBBERY_BOUNTY_SHARE.get()), Config.ROBBERY_BOUNTY_MAX.get());
        if (reward > 0) { // treasury-paid robbery bounties are limited per robber and per ATM owner each day
            long day = java.time.LocalDate.now().toEpochDay();
            net.minecraft.nbt.CompoundTag lim = d.extra.getCompound("robberyBounties");
            if (lim.getLong("day") != day) { lim = new net.minecraft.nbt.CompoundTag(); lim.putLong("day", day); }
            String rk = "r" + robber.getUUID(), ok = "o" + (a.owner == null ? "gov" : a.owner.toString());
            int max = Config.ROBBERY_BOUNTIES_PER_DAY.get();
            if (lim.getInt(rk) >= max || lim.getInt(ok) >= max) reward = 0;
            else { lim.putInt(rk, lim.getInt(rk) + 1); lim.putInt(ok, lim.getInt(ok) + 1); }
            d.extra.put("robberyBounties", lim);
            d.setDirty();
        }
        if (reward > 0) {
            d.wanted.merge(robber.getUUID(), reward, Long::sum);
            d.setDirty();
            server.getPlayerList().broadcastSystemMessage(Component.literal("Wanted: " + name + " robbed an ATM near " + atmPos.getX() + " " + atmPos.getZ()
                    + ". Kill them for " + Economies.fmt(d.wanted.get(robber.getUUID())) + ".").withStyle(dev.neoplex.core.Theme.ACCENT), false);
            Warehouse.log(server, "[robbery] " + name + " took " + taken + " from ATM " + Warehouse.key(level, atmPos) + ", bounty " + reward);
        }
    }

    /** On any player death: pays a robber's bounty to a non-teammate killer. */
    public static void onDeath(MinecraftServer server, ServerPlayer victim, UUID killer) {
        PPData d = PPData.get(server);
        Long reward = d.wanted.get(victim.getUUID());
        if (reward == null || killer == null || killer.equals(victim.getUUID()) || Opac.sameParty(server, killer, victim.getUUID())) return;
        d.wanted.remove(victim.getUUID());
        d.setDirty();
        long paid = Treasury.payOut(server, Treasury.BOUNTY, killer, reward);
        ServerPlayer k = server.getPlayerList().getPlayer(killer);
        server.getPlayerList().broadcastSystemMessage(Component.literal((k != null ? k.getGameProfile().getName() : "Someone")
                + " collected the robbery bounty on " + victim.getGameProfile().getName() + " for " + Economies.fmt(paid) + ".").withStyle(dev.neoplex.core.Theme.ACCENT), false);
    }

    /** Removes the government-only items' recipes (bank terminals). */
    public static void removeRecipes(MinecraftServer server) {
        var rm = server.getRecipeManager();
        var drop = Config.REMOVED_RECIPES.get();
        var machineTypes = Config.HANDMADE_FOOD.get() ? Config.HANDMADE_MACHINE_RECIPE_TYPES.get() : java.util.List.<String>of();
        var access = server.registryAccess();
        java.util.List<String> food = new java.util.ArrayList<>();
        var keep = rm.getRecipes().stream().filter(r -> {
            if (drop.contains(r.id().toString())) return false;
            var type = net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.getKey(r.value().getType());
            if (type != null && machineTypes.contains(type.toString())) {
                net.minecraft.world.item.ItemStack out;
                try { out = r.value().getResultItem(access); } catch (RuntimeException ex) { out = net.minecraft.world.item.ItemStack.EMPTY; }
                if (!out.isEmpty() && out.has(net.minecraft.core.component.DataComponents.FOOD)) { food.add(r.id().toString()); return false; }
            }
            return true;
        }).toList();
        int removed = rm.getRecipes().size() - keep.size();
        if (removed > 0) {
            rm.replaceRecipes(keep);
            dev.neoplex.core.NeoplexCore.LOGGER.info("Removed {} recipe(s): {} plus {} machine food recipe(s): {}", removed - food.size(), drop, food.size(), food);
        }
    }

    private AtmService() {}
}
