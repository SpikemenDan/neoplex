package dev.neoplex.core;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.event.village.WandererTradesEvent;

import java.util.List;

/**
 * All food is player-made: villagers and wandering traders never sell food. New trades are filtered as they're
 * rolled, and any food trade a merchant already has is removed when a player opens it.
 */
public final class FoodTrades {
    /** Items a data pack puts in this tag are never sold by villagers or traders either (e.g. cheese wheels, which are blocks). */
    static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> NO_SALES = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.ITEM, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("neoplexcore", "no_villager_sales"));

    static boolean isFood(ItemStack s) {
        return !s.isEmpty() && (s.has(DataComponents.FOOD) || s.getItem() == net.minecraft.world.item.Items.CAKE || s.is(NO_SALES));
    }

    private static VillagerTrades.ItemListing wrap(VillagerTrades.ItemListing l) {
        return (trader, random) -> {
            MerchantOffer o = l.getOffer(trader, random);
            return o != null && Gate.on && Config.NO_FOOD_TRADES.get() && isFood(o.getResult()) ? null : o;
        };
    }

    private static void wrapAll(List<VillagerTrades.ItemListing> list) {
        list.replaceAll(FoodTrades::wrap);
    }

    public static void onVillagerTrades(VillagerTradesEvent e) {
        e.getTrades().values().forEach(FoodTrades::wrapAll);
    }

    public static void onWandererTrades(WandererTradesEvent e) {
        wrapAll(e.getGenericTrades());
        wrapAll(e.getRareTrades());
    }

    /** Before a player sees a merchant's offers, drop any food ones (villagers that existed before this rule). */
    public static void onInteract(PlayerInteractEvent.EntityInteract e) {
        if (e.getLevel().isClientSide() || !Gate.on || !Config.NO_FOOD_TRADES.get() || !(e.getTarget() instanceof AbstractVillager v)) return;
        MerchantOffers offers = v.getOffers();
        offers.removeIf(o -> isFood(o.getResult()));
    }

    private FoodTrades() {}
}
