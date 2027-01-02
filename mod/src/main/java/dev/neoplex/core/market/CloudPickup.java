package dev.neoplex.core.market;

import dev.neoplex.core.data.PPData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Buyer-only "cloud" pickup queue for Market Lectern orders.
 * If a Pickup Chest is full, a player's inventory is full, or they walked away while Create
 * delivered their package, the items wait safely here until the buyer clicks "Ready for Pickup".
 * Note: {@link #store} is reserved for upcoming Create logistics delivery integration.
 */
public final class CloudPickup {
    private static final String KEY = "cloudPickups";

    private static CompoundTag root(MinecraftServer server) {
        PPData d = PPData.get(server);
        if (!d.extra.contains(KEY)) d.extra.put(KEY, new CompoundTag());
        return d.extra.getCompound(KEY);
    }

    public static void store(MinecraftServer server, UUID buyer, ItemStack stack) {
        if (buyer == null || stack.isEmpty()) return;
        CompoundTag r = root(server);
        String k = buyer.toString();
        ListTag list = r.contains(k, Tag.TAG_LIST) ? r.getList(k, Tag.TAG_COMPOUND) : new ListTag();
        Tag encoded = stack.save(server.registryAccess());
        if (encoded instanceof CompoundTag ct) {
            list.add(ct);
            r.put(k, list);
            PPData.get(server).setDirty();
        }
    }

    public static int pendingCount(MinecraftServer server, UUID buyer) {
        if (buyer == null) return 0;
        CompoundTag r = root(server);
        String k = buyer.toString();
        if (!r.contains(k, Tag.TAG_LIST)) return 0;
        return r.getList(k, Tag.TAG_COMPOUND).size();
    }

    /** Delivers as many queued stacks as fit into the player's inventory. Returns number of stacks delivered. */
    public static int claim(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return 0;
        CompoundTag r = root(server);
        String k = player.getUUID().toString();
        if (!r.contains(k, Tag.TAG_LIST)) return 0;
        ListTag list = r.getList(k, Tag.TAG_COMPOUND);
        List<ItemStack> remaining = new ArrayList<>();
        int delivered = 0;
        for (int i = 0; i < list.size(); i++) {
            ItemStack st = ItemStack.parseOptional(server.registryAccess(), list.getCompound(i));
            if (st.isEmpty()) continue;
            if (player.getInventory().add(st)) {
                delivered++;
            } else {
                remaining.add(st);
            }
        }
        if (remaining.isEmpty()) {
            r.remove(k);
        } else {
            ListTag next = new ListTag();
            for (ItemStack st : remaining) {
                Tag enc = st.save(server.registryAccess());
                if (enc instanceof CompoundTag ct) next.add(ct);
            }
            r.put(k, next);
        }
        PPData.get(server).setDirty();
        return delivered;
    }

    private CloudPickup() {}
}
