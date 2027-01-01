package dev.neoplex.core.economy;

import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Map;

/**
 * Coins a player carries without using a slot. Coins they pick up go in by themselves; markets, trades and shops
 * pay from it. It counts as carried money: Drifters drop it, and it is part of a Settler's death cost.
 */
public final class Purse {
    private Purse() {}

    /** Cash only exists where there are coins (Numismatics). Without them, everything is paid from the bank as before. */
    public static boolean enabled() { return !Economies.coins().isEmpty(); }

    /** What a player can pay in cash, or their whole net worth where there are no coins. */
    public static long cash(ServerPlayer p) {
        return enabled() ? Economies.get().carried(p) : Economies.get().netWorth(p);
    }

    static PlayerRecord rec(ServerPlayer p) {
        return PPData.get(p.getServer()).player(p.getUUID());
    }

    public static boolean isCoin(ItemStack st) {
        return !st.isEmpty() && Economies.coins().containsKey(BuiltInRegistries.ITEM.getKey(st.getItem()).toString());
    }

    /** Value in spurs. */
    public static long value(ServerPlayer p) {
        long v = 0;
        Map<String, Integer> coins = Economies.coins();
        for (var e : rec(p).purse.entrySet()) v += e.getValue() * coins.getOrDefault(e.getKey(), 0);
        return v;
    }

    /** How many of each coin, highest first, with zeros (consolidated top-down). */
    public static long[] counts(ServerPlayer p) {
        Map<String, Integer> coins = Economies.coins();
        Map<String, Long> normalized = PurseMath.consolidate(value(p), coins);
        long[] out = new long[coins.size()];
        int i = 0;
        for (String id : coins.keySet()) out[i++] = normalized.getOrDefault(id, 0L);
        return out;
    }

    /** Rebuilds the saved purse map into the fewest coins from highest denomination downward (no 64 cap). */
    public static void normalize(ServerPlayer p) {
        PlayerRecord r = rec(p);
        Map<String, Integer> coins = Economies.coins();
        long total = value(p);
        Map<String, Long> next = PurseMath.consolidate(total, coins);
        if (r.purse.equals(next)) return;
        r.purse.clear();
        r.purse.putAll(next);
        PPData.get(p.getServer()).setDirty();
    }

    public static void add(ServerPlayer p, ItemStack coin) {
        if (!isCoin(coin)) return;
        String id = BuiltInRegistries.ITEM.getKey(coin.getItem()).toString();
        rec(p).purse.merge(id, (long) coin.getCount(), Long::sum);
        normalize(p);
        PPData.get(p.getServer()).setDirty();
    }

    /** Puts an amount in the purse, filling from the highest coin downward (no 64 cap). */
    public static void addValue(ServerPlayer p, long amount) {
        if (amount <= 0) return;
        PlayerRecord r = rec(p);
        long nextTotal = value(p) + amount;
        Map<String, Long> next = PurseMath.consolidate(nextTotal, Economies.coins());
        r.purse.clear();
        r.purse.putAll(next);
        PPData.get(p.getServer()).setDirty();
    }

    /**
     * Takes up to amount from the purse and returns what was taken. Small coins go first where they fit; if only a
     * bigger coin is left, it is broken and the change goes back into the purse.
     */
    public static long take(ServerPlayer p, long amount) {
        if (amount <= 0) return 0;
        PlayerRecord r = rec(p);
        long have = value(p);
        long taken = Math.min(amount, have);
        if (taken <= 0) return 0;
        long left = have - taken;
        r.purse.clear(); // rebuild what's left as the fewest coins; the purse holds value, not particular coins
        addValue(p, left);
        PPData.get(p.getServer()).setDirty();
        return taken;
    }

    /** Gives a player coins: into the purse, or the inventory where there is no purse. */
    public static void give(ServerPlayer p, ItemStack st) {
        if (enabled() && isCoin(st)) { add(p, st); sync(p); return; }
        if (!p.getInventory().add(st)) p.drop(st, false);
    }

    /** Moves every coin in the inventory into the purse. */
    public static void sweep(ServerPlayer p) {
        Inventory inv = p.getInventory();
        boolean moved = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (isCoin(s)) { add(p, s); inv.setItem(i, ItemStack.EMPTY); moved = true; }
        }
        if (moved) { inv.setChanged(); Purse.sync(p); }
    }

    /** Moves up to max coins (or the whole stack when max <= 0) from the player's cursor into the purse. */
    public static void depositCarried(ServerPlayer p, int max) {
        ItemStack held = p.containerMenu.getCarried();
        if (!isCoin(held)) return;
        int n = max <= 0 ? held.getCount() : Math.min(max, held.getCount());
        if (n <= 0) return;
        add(p, held.copyWithCount(n));
        held.shrink(n);
        if (held.isEmpty()) p.containerMenu.setCarried(ItemStack.EMPTY);
        p.containerMenu.broadcastChanges();
        sync(p);
    }

    /** Moves the coin stack in one of the player's own inventory slots into the purse. */
    public static void depositSlot(ServerPlayer p, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= p.containerMenu.slots.size()) return;
        var slot = p.containerMenu.slots.get(slotIndex);
        if (slot.container != p.getInventory() || !slot.mayPickup(p)) return;
        ItemStack st = slot.getItem();
        if (!isCoin(st)) return;
        add(p, st);
        slot.set(ItemStack.EMPTY);
        slot.setChanged();
        p.containerMenu.broadcastChanges();
        sync(p);
    }

    /** Moves up to one stack of a coin into the inventory, for a chest or handing it over. Returns how many moved. */
    public static int takeOut(ServerPlayer p, String coinId, int n) {
        normalize(p);
        PlayerRecord r = rec(p);
        long have = r.purse.getOrDefault(coinId, 0L);
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(coinId));
        n = (int) Math.min(Math.min(n, have), item.getDefaultMaxStackSize());
        if (n <= 0) return 0;
        ItemStack st = new ItemStack(item, n);
        p.getInventory().add(st); // into the inventory, for a chest, a shop or handing over
        n -= st.getCount(); // whatever didn't fit stays in the purse
        if (n <= 0) return 0;
        r.purse.put(coinId, have - n);
        PPData.get(p.getServer()).setDirty();
        sync(p);
        return n;
    }

    /** Puts as many purse coins as fit into the inventory, biggest first (shops and bank terminals read coins there). */
    public static void spill(ServerPlayer p) {
        normalize(p);
        PlayerRecord r = rec(p);
        for (String id : Economies.coins().keySet()) {
            long have = r.purse.getOrDefault(id, 0L);
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
            while (have > 0) {
                int n = (int) Math.min(have, item.getDefaultMaxStackSize());
                ItemStack st = new ItemStack(item, n);
                p.getInventory().add(st);
                int put = n - st.getCount();
                if (put <= 0) break;
                have -= put;
            }
            r.purse.put(id, have);
        }
        PPData.get(p.getServer()).setDirty();
    }

    /** Everything in the purse as item stacks, emptying it (a Drifter's death). */
    public static java.util.List<ItemStack> empty(ServerPlayer p) {
        PlayerRecord r = rec(p);
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (var e : r.purse.entrySet()) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(e.getKey()));
            long have = e.getValue();
            while (have > 0) {
                int n = (int) Math.min(have, item.getDefaultMaxStackSize());
                out.add(new ItemStack(item, n));
                have -= n;
            }
        }
        r.purse.clear();
        PPData.get(p.getServer()).setDirty();
        return out;
    }

    /** Tells a player's client what's in the purse (only clients with Neoplex Core listen). */
    public static void sync(ServerPlayer p) {
        dev.neoplex.core.net.PursePayload.send(p, counts(p));
    }
}
