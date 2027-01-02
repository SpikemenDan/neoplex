package dev.neoplex.core.economy;

import dev.ithundxr.createnumismatics.Numismatics;
import dev.ithundxr.createnumismatics.content.backend.BankAccount;
import dev.neoplex.core.bank.BalanceAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Uses Numismatics bank accounts and coin items. Only loaded when Numismatics is installed,
 * so nothing else in the mod may import Numismatics classes.
 * Bank balances are ints in Numismatics, so amounts are clamped to Integer.MAX_VALUE.
 */
public final class NumismaticsEconomy implements Economy {
    /** Coin item -> value in spurs, highest first (so payments use big coins before small ones). */
    public static final Map<String, Integer> COINS = new LinkedHashMap<>();
    static {
        COINS.put("numismatics:sun", 4096);
        COINS.put("numismatics:crown", 512);
        COINS.put("numismatics:cog", 64);
        COINS.put("numismatics:sprocket", 16);
        COINS.put("numismatics:bevel", 8);
        COINS.put("numismatics:spur", 1);
    }

    /** True while this mod makes a deposit, so the money log only adds a line of its own for the ones Numismatics makes. */
    public static boolean OURS;

    @Override public String name() { return "numismatics"; }

    private static BankAccount account(UUID player) {
        return Numismatics.BANK.getOrCreateAccount(player, BankAccount.Type.PLAYER);
    }

    /** Real money in the account. getMaxWithdrawal() can't be used: the credit mixin adds credit to it. */
    private static long real(BankAccount acc) {
        return acc instanceof BalanceAccess b ? b.neoplex$realBalance() : acc.getBalance();
    }

    @Override
    public long bank(UUID player) {
        return real(account(player));
    }

    @Override
    public long totalBanks(net.minecraft.server.MinecraftServer server) {
        long sum = 0;
        for (BankAccount acc : dev.ithundxr.createnumismatics.Numismatics.BANK.accounts.values()) sum += real(acc);
        return sum;
    }

    @Override
    public long withdrawBank(UUID player, long amount) {
        BankAccount acc = account(player);
        int taken = (int) Math.min(Math.min(Math.max(0, amount), real(acc)), Integer.MAX_VALUE);
        if (taken > 0 && acc.deduct(taken, false)) { // the boolean overload never uses credit
            acc.markDirty();
            return taken;
        }
        return 0;
    }

    @Override
    public long depositBank(UUID player, long amount) {
        if (amount <= 0) return 0;
        BankAccount acc = account(player);
        long room = Math.max(0, Integer.MAX_VALUE - (long) acc.getBalance());
        long put = Math.min(amount, room);
        if (put <= 0) return 0;
        OURS = true;
        try { acc.deposit((int) put); }
        finally { OURS = false; }
        acc.markDirty();
        return put;
    }

    @Override
    public long bankRoom(UUID player) {
        return Math.max(0, Integer.MAX_VALUE - (long) account(player).getBalance());
    }

    private static int valueOf(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        Integer v = COINS.get(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        return v == null ? 0 : v;
    }

    @Override
    public long carried(ServerPlayer player) {
        long total = Purse.value(player);
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            total += (long) valueOf(s) * s.getCount();
        }
        return total;
    }

    @Override
    public long takeCarried(ServerPlayer player, long amount) {
        if (amount <= 0) return 0;
        Inventory inv = player.getInventory();
        long taken = Purse.take(player, amount); // the purse pays first
        long owed = amount - taken;
        if (taken > 0) Purse.sync(player);
        if (owed <= 0) return taken;
        // Pass 1: biggest coins that fit without overpaying.
        for (Map.Entry<String, Integer> coin : COINS.entrySet()) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(coin.getKey()));
            int value = coin.getValue();
            for (int i = 0; i < inv.getContainerSize() && owed >= value; i++) {
                ItemStack s = inv.getItem(i);
                if (!s.is(item)) continue;
                int n = (int) Math.min(s.getCount(), owed / value);
                s.shrink(n);
                owed -= (long) n * value;
                taken += (long) n * value;
            }
        }
        // Pass 2: still owing but only bigger coins left: take the smallest coin that covers it, change to the purse.
        if (owed > 0) {
            boolean changedPurse = false;
            String[] ascending = COINS.keySet().toArray(new String[0]);
            for (int c = ascending.length - 1; c >= 0 && owed > 0; c--) {
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(ascending[c]));
                int value = COINS.get(ascending[c]);
                for (int i = 0; i < inv.getContainerSize() && owed > 0; i++) {
                    ItemStack s = inv.getItem(i);
                    if (!s.is(item)) continue;
                    s.shrink(1);
                    long change = value - Math.min(value, owed);
                    taken += value - change;
                    owed -= value - change;
                    if (change > 0) { Purse.addValue(player, change); changedPurse = true; } // change goes in the purse
                }
            }
            if (changedPurse) Purse.sync(player);
        }
        inv.setChanged();
        return taken;
    }
}
