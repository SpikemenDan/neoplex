package dev.neoplex.core.bank;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Economy;
import dev.neoplex.core.economy.Statement;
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
 * account and pays it to the drawer's owner. Depositing X puts the coins in the drawer and moves X - fee from the
 * owner's account to the player's. A share of each fee is tax.
 * <p>
 * The government bank is different (0.13.0): it is the mint, so the treasury is never involved. Depositing turns
 * coins into bank money (they go into the vault, or are melted down if it's full); withdrawing turns bank money
 * into coins, taken from the vault first and minted if the vault runs short. Money is only changing form.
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

    /** Returns the saved record for an ATM, or null if it has no saved owner yet. */
    public static PPData.Atm savedAtm(MinecraftServer server, String key) {
        return PPData.get(server).atms.get(key);
    }

    /** True only when this block is inside a government-owned claim. */
    public static boolean onGovernmentLand(ServerLevel level, BlockPos pos) {
        return dev.neoplex.core.land.Outskirts.GOVERNMENT.equals(Opac.owner(level, pos));
    }

    /**
     * The record for an ATM. Missing records only auto-register as government ATMs when standing on
     * government-claimed land; otherwise returns null so a moved or unconfigured terminal can never mint money.
     */
    public static PPData.Atm atm(ServerLevel level, BlockPos pos) {
        MinecraftServer server = level.getServer();
        String key = Warehouse.key(level, pos);
        PPData d = PPData.get(server);
        PPData.Atm existing = d.atms.get(key);
        if (existing != null) return existing;
        if (!onGovernmentLand(level, pos)) return null;
        PPData.Atm gov = new PPData.Atm(null, 0);
        d.atms.put(key, gov);
        d.setDirty();
        return gov;
    }

    public static Context context(ServerLevel level, BlockPos pos) {
        MinecraftServer server = level.getServer();
        PPData.Atm a = atm(level, pos);
        if (a == null) return null;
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
        return Math.min(amount, Math.max(Config.ATM_FEE_MIN.get(), Math.round(amount * c.fee())));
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
        return c.government() ? Long.MAX_VALUE : Economies.get().bank(c.owner());
    }

    /** Owner's account pays the player (deposit). Returns any excess that didn't fit in the player's bank. */
    private static long ownerPays(MinecraftServer server, Context c, UUID player, long amount) {
        if (amount <= 0) return 0;
        long put = Statement.credit(server, player, Statement.Kind.DEPOSIT, amount);
        if (!c.government() && put > 0) Economies.get().withdrawBank(c.owner(), put); // at the government's, coins became bank money
        return amount - put;
    }

    /** Player's account pays the owner (withdrawal). */
    private static void playerPays(MinecraftServer server, Context c, UUID player, long amount, long fee) {
        Economy eco = Economies.get();
        long taken = eco.withdrawBank(player, amount + fee);
        long actualAmount = Math.min(amount, taken);
        long actualFee = Math.max(0, taken - actualAmount);
        Statement.add(server, player, Statement.Kind.WITHDRAWAL, actualAmount);
        Statement.add(server, player, Statement.Kind.BANK_FEE, actualFee);
        if (c.government()) {
            if (actualFee > 0) Treasury.receive(server, Treasury.FEES, actualFee); // the government bank charges no fee today
        } else {
            long tax = Math.round(actualFee * c.taxShare());
            long put1 = Statement.credit(server, c.owner(), Statement.Kind.ATM_IN, actualAmount);
            long put2 = Statement.credit(server, c.owner(), Statement.Kind.ATM_FEES, actualFee - tax);
            long overflow = (actualAmount - put1) + (actualFee - tax - put2);
            if (overflow > 0) Treasury.receive(server, Treasury.FEES, overflow);
            if (tax > 0) Treasury.receive(server, Treasury.FEES, tax);
        }
    }

    /** Deposits every coin the player carries into the drawer. */
    public static String deposit(ServerPlayer p, Context c) {
        String msg = depositCoins(p, c); // the inventory's coins, then the purse's, straight into the drawer
        dev.neoplex.core.economy.Purse.sync(p);
        return msg;
    }

    private static String depositCoins(ServerPlayer p, Context c) {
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
        java.util.Map<String, Long> purse = dev.neoplex.core.economy.Purse.enabled()
                ? PPData.get(server).player(p.getUUID()).purse : java.util.Map.of();
        for (var e : purse.entrySet()) {
            Integer v = coins.get(e.getKey());
            if (v == null || e.getValue() <= 0) continue;
            planned += (long) v * intoDrawer(h, e.getKey(), e.getValue(), true);
        }
        if (c.government()) planned = coinValue(p) + dev.neoplex.core.economy.Purse.value(p);
        if (planned == 0) return Economies.get().carried(p) > 0 || hasCoins(p) ? "The cash drawer is full." : "You have no coins to deposit.";
        long fee = feeOn(c, planned);
        long tax = c.government() ? 0 : Math.round(fee * c.taxShare());
        long room = Economies.get().bankRoom(p.getUUID());
        if (room <= 0) return "Your bank account is full.";
        if (planned - fee > room) return "Your bank account doesn't have room for that much.";
        if (ownerBank(server, c) < planned - fee + tax) return c.government() ? "The treasury can't take deposits right now." : "This ATM can't take that much right now.";
        long moved = 0;
        boolean invChanged = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            Integer v = coins.get(BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
            if (v == null) continue;
            int before = s.getCount();
            ItemStack left = ItemHandlerHelper.insertItemStacked(h, s.copy(), false);
            int put = c.government() ? before : before - left.getCount(); // the mint takes coins even when the vault is full
            if (put > 0) {
                s.shrink(put);
                invChanged = true;
            }
            moved += (long) v * put;
        }
        if (invChanged) inv.setChanged();
        for (var e : purse.entrySet()) {
            Integer v = coins.get(e.getKey());
            if (v == null || e.getValue() <= 0) continue;
            long put = intoDrawer(h, e.getKey(), e.getValue(), false);
            if (c.government()) put = e.getValue(); // the mint takes coins even when the vault is full
            e.setValue(e.getValue() - put);
            moved += (long) v * put;
        }
        PPData.get(server).setDirty();
        fee = feeOn(c, moved);
        tax = c.government() ? 0 : Math.round(fee * c.taxShare());
        long excess = ownerPays(server, c, p.getUUID(), moved - fee);
        if (excess > 0) {
            if (c.government()) dev.neoplex.core.economy.Purse.addValue(p, excess);
            else {
                long paidExcess = Economies.get().withdrawBank(c.owner(), excess);
                if (paidExcess > 0) Treasury.receive(server, Treasury.FEES, paidExcess); // never mint free money
            }
        }
        if (tax > 0) {
            long paidTax = Economies.get().withdrawBank(c.owner(), tax);
            if (paidTax > 0) Treasury.receive(server, Treasury.FEES, paidTax);
        }
        Statement.add(server, p.getUUID(), Statement.Kind.BANK_FEE, fee);
        if (!c.government()) { // the coins are in the owner's drawer now
            Statement.add(server, c.owner(), Statement.Kind.ATM_OUT, Math.max(0, moved - excess));
            Statement.add(server, c.owner(), Statement.Kind.ATM_FEES, fee - tax);
        }
        Warehouse.log(server, "[bank] " + p.getGameProfile().getName() + " deposited " + moved + " at " + c.drawer() + " fee " + fee);
        noteDrawer(server, c.drawer());
        String excessNote = excess <= 0 ? "." : c.government()
                ? " (" + Economies.fmt(excess) + " returned: bank is full)."
                : " (" + Economies.fmt(excess) + " sent to treasury: bank is full).";
        return "Deposited " + Economies.fmt(moved - excess) + (fee > 0 ? " (fee " + Economies.fmt(fee) + ")" : "") + excessNote;
    }

    /** How many of a coin fit in the drawer (simulate) or went in, in stacks. */
    private static long intoDrawer(IItemHandler h, String id, long count, boolean simulate) {
        net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id));
        long put = 0;
        while (count - put > 0) {
            int n = (int) Math.min(count - put, item.getDefaultMaxStackSize());
            ItemStack left = ItemHandlerHelper.insertItemStacked(h, new ItemStack(item, n), simulate);
            int in = n - left.getCount();
            put += in;
            if (in < n || simulate && in == n && put >= count) break;
        }
        return put;
    }

    private static long coinValue(ServerPlayer p) {
        Map<String, Integer> coins = Economies.coins();
        Inventory inv = p.getInventory();
        long v = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            Integer c = coins.get(BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
            if (c != null) v += (long) c * s.getCount();
        }
        return v;
    }

    private static boolean hasCoins(ServerPlayer p) {
        Map<String, Integer> coins = Economies.coins();
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (coins.containsKey(BuiltInRegistries.ITEM.getKey(inv.getItem(i).getItem()).toString())) return true;
        }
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
        if (!c.government()) {
            if (have == 0) return "Out of cash: the drawer has no " + new ItemStack(item).getHoverName().getString() + ".";
            n = Math.min(n, have);
        }
        long amount = (long) value * n;
        long fee = feeOn(c, amount);
        String below = BankService.refuse(server, p.getUUID(), "take money out");
        if (below != null) return below;
        if (Economies.get().bank(p.getUUID()) < amount + fee) return "Not enough money in your account (" + Economies.fmt(amount + fee) + " with the fees).";
        int left = n;
        for (int i = 0; i < h.getSlots() && left > 0; i++) {
            if (!h.getStackInSlot(i).is(item)) continue;
            left -= h.extractItem(i, left, false).getCount();
        }
        int got = n - left;
        if (c.government() && got < n) got = n; // the mint makes the rest
        amount = (long) value * got;
        fee = feeOn(c, amount);
        playerPays(server, c, p.getUUID(), amount, fee);
        ItemStack stack = new ItemStack(item, got);
        String coinName = stack.getHoverName().getString();
        dev.neoplex.core.economy.Purse.give(p, stack); // withdrawn coins go into the purse
        Warehouse.log(server, "[bank] " + p.getGameProfile().getName() + " withdrew " + amount + " at " + c.drawer() + " fee " + fee);
        noteDrawer(server, c.drawer());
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
     * taken > 0: logs what was taken. There's no treasury-paid bounty.
     */
    public static void robbery(ServerPlayer robber, ServerLevel level, BlockPos atmPos, long value, long taken) {
        MinecraftServer server = robber.getServer();
        PPData d = PPData.get(server);
        PPData.Atm a = atm(level, atmPos);
        if (a == null) return;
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
        if (taken > 0) Warehouse.log(server, "[robbery] " + name + " took " + taken + " from ATM " + Warehouse.key(level, atmPos));
    }

    private static final Map<String, Long> SEEN = new java.util.HashMap<>(); // drawer key -> coins last seen there

    /** Remembers what a drawer holds now (after a menu deposit or withdrawal, or its owner closing it). */
    public static void noteDrawer(MinecraftServer server, String drawerKey) {
        SEEN.put(drawerKey, drawerValue(server, drawerKey));
    }

    public static void forgetDrawer(String drawerKey) { SEEN.remove(drawerKey); }

    /** After a player closes a container: if it was an ATM drawer, its new count is the one to compare against. */
    public static void noteDrawersIn(ServerPlayer p, net.minecraft.world.inventory.AbstractContainerMenu menu) {
        PPData d = PPData.get(p.getServer());
        for (String k : d.atms.keySet()) {
            BlockPos pos = Warehouse.pos(k);
            if (Warehouse.level(p.getServer(), k) != p.level() || !pos.closerToCenterThan(p.position(), 9)) continue;
            if (shows(menu, p.level().getBlockEntity(pos.below()))) noteDrawer(p.getServer(), Warehouse.key(p.level(), pos.below()));
        }
    }

    /** Whether a menu shows this block's inventory (a double chest counts when it includes it). */
    private static boolean shows(net.minecraft.world.inventory.AbstractContainerMenu menu, net.minecraft.world.level.block.entity.BlockEntity be) {
        if (menu == null || !(be instanceof net.minecraft.world.Container c)) return false;
        for (net.minecraft.world.inventory.Slot s : menu.slots) {
            if (s.container == c) return true;
            if (s.container instanceof net.minecraft.world.CompoundContainer cc && cc.contains(c)) return true;
        }
        return false;
    }

    /**
     * Every few seconds: a player ATM's drawer in the Rogue Lands that lost coins without the menu or a player
     * opening it (hoppers, funnels, drills, explosions) raises the same alarm for the owner and the Sheriff.
     */
    public static void watchDrawers(MinecraftServer server) {
        PPData d = PPData.get(server);
        for (Map.Entry<String, PPData.Atm> e : d.atms.entrySet()) {
            if (e.getValue().owner == null) continue;
            ServerLevel level = Warehouse.level(server, e.getKey());
            BlockPos atmPos = Warehouse.pos(e.getKey());
            if (level == null || !level.isLoaded(atmPos.below())) continue;
            String dk = Warehouse.key(level, atmPos.below());
            if (browsing(level, atmPos)) continue; // a player has this drawer open: closing it refreshes the count
            boolean gone = drawer(server, dk) == null;
            long now = gone ? 0 : drawerValue(server, dk);
            Long before = SEEN.put(dk, now);
            if (before == null || now >= before || dev.neoplex.core.opac.Opac.isSafeZone(level, atmPos)) continue;
            long lost = before - now;
            String where = atmPos.getX() + " " + atmPos.getY() + " " + atmPos.getZ();
            Component alarm = Component.literal("[Alarm] " + Economies.fmt(lost) + " left the cash drawer of "
                    + "your ATM at " + where + (gone ? " (the drawer was destroyed)." : " without anyone opening it.")).withStyle(ChatFormatting.RED);
            ServerPlayer o = server.getPlayerList().getPlayer(e.getValue().owner);
            if (o != null) o.sendSystemMessage(alarm);
            Component sheriff = Component.literal("[Alarm] " + Economies.fmt(lost) + " left the cash drawer of an ATM at " + where + ".").withStyle(ChatFormatting.RED);
            for (UUID s : Government.holdersWith(server, Role.Perm.ENFORCE)) {
                ServerPlayer sp = server.getPlayerList().getPlayer(s);
                if (sp != null && sp != o) sp.sendSystemMessage(sheriff);
            }
            Warehouse.log(server, "[robbery] " + lost + " left drawer " + dk + " without a player opening it" + (gone ? " (drawer destroyed)" : ""));
        }
    }

    private static boolean browsing(ServerLevel level, BlockPos pos) {
        net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(pos.below());
        for (ServerPlayer p : level.players())
            if (p.containerMenu != p.inventoryMenu && pos.closerToCenterThan(p.position(), 9) && shows(p.containerMenu, be)) return true;
        return false;
    }

    /** Robbery bounties were dropped (user 2026-12-23): the alarm and fight tag stay. Old saved bounties are cleared. */
    public static void onDeath(MinecraftServer server, ServerPlayer victim, UUID killer) {
        PPData d = PPData.get(server);
        if (!d.wanted.isEmpty()) { d.wanted.clear(); d.setDirty(); }
    }

    /** Removes the government-only items' recipes (bank terminals). */
    public static void removeRecipes(MinecraftServer server) {
        var rm = server.getRecipeManager();
        var drop = Config.REMOVED_RECIPES.get();
        var keep = rm.getRecipes().stream().filter(r -> !drop.contains(r.id().toString())).toList();
        int removed = rm.getRecipes().size() - keep.size();
        if (removed > 0) {
            rm.replaceRecipes(keep);
            dev.neoplex.core.NeoplexCore.LOGGER.info("Removed {} recipe(s): {}", removed, drop);
        }
    }

    private AtmService() {}

    /** Forgets this world's state when the server stops (one game run can open several worlds). */
    public static void resetForNewWorld() {
        OPEN_DRAWERS.clear();
        SEEN.clear();
    }
}
