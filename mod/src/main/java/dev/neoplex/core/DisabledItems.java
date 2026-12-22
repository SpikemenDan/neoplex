package dev.neoplex.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Items the server doesn't allow (elytras by default). They're removed from player inventories, never spawn as
 * dropped items, are taken out of item frames (the End ship elytra), and the government market won't trade them.
 * Nobody can glide, whatever item they use.
 */
public final class DisabledItems {
    private static volatile Set<Item> items = Collections.emptySet();
    private static volatile boolean noGliding;

    public static void reload() {
        Set<Item> s = Collections.newSetFromMap(new IdentityHashMap<>());
        for (String id : Config.DISABLED_ITEMS.get()) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null) BuiltInRegistries.ITEM.getOptional(rl).ifPresent(s::add);
        }
        items = s;
        noGliding = s.contains(net.minecraft.world.item.Items.ELYTRA);
    }

    public static boolean disabled(ItemStack s) {
        return !s.isEmpty() && items.contains(s.getItem());
    }

    /** Every tick: no gliding. Every second: sweep the inventory. */
    public static void tick(ServerPlayer p) {
        if (noGliding && p.isFallFlying()) p.stopFallFlying();
        if (p.tickCount % 20 != 0 || items.isEmpty() || p.isCreative()) return;
        var inv = p.getInventory();
        boolean removed = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (disabled(inv.getItem(i))) {
                inv.setItem(i, ItemStack.EMPTY);
                removed = true;
            }
        }
        if (removed) p.sendSystemMessage(dev.neoplex.core.Theme.msg("A disabled item was removed from your inventory."));
    }

    public static void onJoin(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide() || items.isEmpty()) return;
        if (e.getEntity() instanceof ItemEntity ie && disabled(ie.getItem())) e.setCanceled(true);
        else if (e.getEntity() instanceof ItemFrame f && disabled(f.getItem())) f.setItem(ItemStack.EMPTY, false);
    }

    private DisabledItems() {}
}
