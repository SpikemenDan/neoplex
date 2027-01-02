package dev.neoplex.core.market;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

/**
 * Mainland Industrial Contracts: rotating bulk export orders for Create-manufactured goods
 * (Brass, Steel, Precision Mechanisms, Electron Tubes, Sturdy Sheets, Train Tracks, etc.).
 * Delivered through Trade Port Docks (loose or inside Create Cardboard Packages) for new Mainland Plex.
 */
public final class Contracts {
    private static final String KEY = "contracts";

    public record Order(String id, String itemId, long needed, long delivered, long payPerUnit, long expiresAt) {
        public long remaining() { return Math.max(0, needed - delivered); }
        public boolean complete() { return remaining() == 0; }
    }

    /** Pool of Create-manufactured goods: {itemId, minQty, maxQty, payPerUnit}. */
    private static final Object[][] POOL = {
            {"create:brass_ingot", 128L, 384L, 6L},
            {"create:andesite_alloy", 256L, 512L, 1L},
            {"create:precision_mechanism", 16L, 48L, 28L},
            {"create:electron_tube", 32L, 96L, 10L},
            {"create:sturdy_sheet", 32L, 96L, 14L},
            {"create:track", 128L, 384L, 3L},
            {"create:blaze_cake", 16L, 48L, 20L},
            {"create:rose_quartz", 64L, 192L, 5L},
            {"createbigcannons:steel_ingot", 64L, 192L, 12L},
            {"createbigcannons:cast_iron_ingot", 64L, 192L, 5L},
            {"createbigcannons:bronze_ingot", 64L, 192L, 4L},
            {"createdieselgenerators:diesel_bucket", 16L, 48L, 18L},
            {"createdieselgenerators:biodiesel_bucket", 16L, 48L, 16L},
            {"createdieselgenerators:gasoline_bucket", 16L, 48L, 20L}
    };

    private static CompoundTag root(MinecraftServer server) {
        PPData d = PPData.get(server);
        if (!d.extra.contains(KEY)) d.extra.put(KEY, new CompoundTag());
        return d.extra.getCompound(KEY);
    }

    public static void tick(MinecraftServer server) {
        if (!Config.CONTRACTS_ENABLED.get()) return;
        CompoundTag r = root(server);
        long now = System.currentTimeMillis();
        long refreshAt = r.getLong("refreshAt");
        if (refreshAt == 0 || now >= refreshAt || !r.contains("orders", Tag.TAG_LIST)) {
            rotate(server, now);
        }
    }

    public static void rotate(MinecraftServer server, long now) {
        int count = Math.max(1, Math.min(POOL.length, Config.CONTRACTS_ACTIVE_COUNT.get()));
        long expires = now + Config.CONTRACTS_REFRESH_DAYS.get() * 86_400_000L;
        List<Object[]> candidates = new ArrayList<>();
        for (Object[] row : POOL) {
            ResourceLocation rl = ResourceLocation.tryParse((String) row[0]);
            if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) candidates.add(row);
        }
        if (candidates.isEmpty()) return;
        Collections.shuffle(candidates, new Random(now ^ server.overworld().getSeed()));
        ListTag list = new ListTag();
        for (int i = 0; i < Math.min(count, candidates.size()); i++) {
            Object[] row = candidates.get(i);
            long min = (Long) row[1], max = (Long) row[2], pay = (Long) row[3];
            long qty = min + (Math.abs(new Random(now + i * 31L).nextLong()) % Math.max(1L, (max - min) / 16L + 1L)) * 16L;
            CompoundTag t = new CompoundTag();
            t.putString("id", "C" + (i + 1));
            t.putString("item", (String) row[0]);
            t.putLong("needed", qty);
            t.putLong("delivered", 0L);
            t.putLong("pay", pay);
            t.putLong("expires", expires);
            list.add(t);
        }
        CompoundTag r = root(server);
        r.put("orders", list);
        r.putLong("refreshAt", expires);
        PPData.get(server).setDirty();
    }

    public static List<Order> active(MinecraftServer server) {
        if (!Config.CONTRACTS_ENABLED.get()) return List.of();
        CompoundTag r = root(server);
        if (!r.contains("orders", Tag.TAG_LIST)) return List.of();
        ListTag list = r.getList("orders", Tag.TAG_COMPOUND);
        List<Order> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            out.add(new Order(t.getString("id"), t.getString("item"), t.getLong("needed"), t.getLong("delivered"), t.getLong("pay"), t.getLong("expires")));
        }
        return out;
    }

    /** True when at least one active contract still needs items. */
    public static boolean hasRemaining(MinecraftServer server) {
        if (!Config.CONTRACTS_ENABLED.get()) return false;
        for (Order o : active(server)) {
            if (!o.complete()) return true;
        }
        return false;
    }

    /**
     * Tries to consume matching contract items from a stack. Returns {consumedCount, totalValue}.
     */
    public static long[] consume(MinecraftServer server, String itemId, long available) {
        if (!Config.CONTRACTS_ENABLED.get() || available <= 0) return new long[]{0, 0};
        CompoundTag r = root(server);
        if (!r.contains("orders", Tag.TAG_LIST)) return new long[]{0, 0};
        ListTag list = r.getList("orders", Tag.TAG_COMPOUND);
        long totalTaken = 0, totalValue = 0;
        for (int i = 0; i < list.size() && available > 0; i++) {
            CompoundTag t = list.getCompound(i);
            if (!t.getString("item").equals(itemId)) continue;
            long rem = Math.max(0, t.getLong("needed") - t.getLong("delivered"));
            if (rem <= 0) continue;
            long take = Math.min(rem, available);
            t.putLong("delivered", t.getLong("delivered") + take);
            available -= take;
            totalTaken += take;
            totalValue += take * t.getLong("pay");
            PPData.get(server).setDirty();
        }
        return new long[]{totalTaken, totalValue};
    }

    /** Pure summary string for Create Display Links and menus. */
    public static String summary(MinecraftServer server) {
        List<Order> orders = active(server);
        if (orders.isEmpty()) return "No active contracts.";
        StringBuilder b = new StringBuilder();
        for (Order o : orders) {
            if (!b.isEmpty()) b.append(" | ");
            String shortName = o.itemId.substring(o.itemId.indexOf(':') + 1).replace('_', ' ');
            b.append(shortName).append(" ").append(o.delivered).append("/").append(o.needed)
                    .append(" (").append(Economies.fmt(o.payPerUnit)).append(" ea)");
        }
        return b.toString();
    }

    public static long payout(long qty, long payPerUnit) {
        return dev.neoplex.core.rules.ContractMath.payout(qty, payPerUnit);
    }

    private Contracts() {}
}
