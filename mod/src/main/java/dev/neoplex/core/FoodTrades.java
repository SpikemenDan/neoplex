package dev.neoplex.core;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * All food is player-made: villagers never sell food or crops. Each such offer becomes a replacement from
 * tradeReplacements (same emerald price and uses), both when trades are rolled and, for villagers that already had
 * them, when a player opens the trade screen. Wandering traders keep their food: they're rare, so it's a gift.
 */
public final class FoodTrades {
    /** Items a data pack puts in this tag are never sold by villagers either (e.g. cheese wheels, which are blocks). */
    static final TagKey<Item> NO_SALES = TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.fromNamespaceAndPath("neoplexcore", "no_villager_sales"));
    static final TagKey<Item> CROPS = TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "crops"));

    static boolean isFood(ItemStack s) {
        return !s.isEmpty() && (s.has(DataComponents.FOOD) || s.getItem() == Items.CAKE || s.is(NO_SALES) || s.is(CROPS));
    }

    private static boolean on() {
        return Gate.on && Config.NO_FOOD_TRADES.get();
    }

    private static VillagerTrades.ItemListing wrap(VillagerTrades.ItemListing l) {
        return (trader, random) -> {
            MerchantOffer o = l.getOffer(trader, random);
            if (o == null || !on() || trader instanceof WanderingTrader || !isFood(o.getResult())) return o;
            return replace(o, random);
        };
    }

    public static void onVillagerTrades(VillagerTradesEvent e) {
        e.getTrades().values().forEach(list -> list.replaceAll(FoodTrades::wrap));
    }

    /** Before a player sees a merchant's offers, swap any food ones (villagers that existed before this rule). */
    public static void onInteract(PlayerInteractEvent.EntityInteract e) {
        if (e.getLevel().isClientSide() || !on() || !(e.getTarget() instanceof AbstractVillager v) || v instanceof WanderingTrader) return;
        MerchantOffers offers = v.getOffers();
        for (int i = 0; i < offers.size(); i++) {
            MerchantOffer o = offers.get(i);
            if (isFood(o.getResult())) offers.set(i, replace(o, v.getRandom()));
            else if (explosivePresent(o.getResult())) offers.set(i, defused(o));
        }
    }

    /** The replacement offer: the configured item, the emerald (non-food) price, the same uses and experience. */
    static MerchantOffer replace(MerchantOffer o, RandomSource random) {
        ItemStack result = replacementFor(BuiltInRegistries.ITEM.getKey(o.getResult().getItem()).toString(), random);
        List<ItemCost> costs = new ArrayList<>();
        costs.add(o.getItemCostA());
        o.getItemCostB().ifPresent(costs::add);
        costs.removeIf(c -> isFood(c.itemStack()));
        if (costs.isEmpty()) costs.add(new ItemCost(Items.EMERALD, 1));
        return new MerchantOffer(costs.get(0), costs.size() > 1 ? Optional.of(costs.get(1)) : Optional.empty(), result,
                o.getUses(), o.getMaxUses(), o.getXp(), o.getPriceMultiplier(), o.getDemand());
    }

    static ItemStack replacementFor(String id, RandomSource random) {
        for (String line : Config.TRADE_REPLACEMENTS.get()) {
            int eq = line.indexOf('=');
            if (eq < 0 || !matches(line.substring(0, eq).trim(), id)) continue;
            String[] options = line.substring(eq + 1).split("\\|");
            ItemStack s = parse(options[random.nextInt(options.length)].trim());
            if (!s.isEmpty()) return s;
        }
        return new ItemStack(Items.PAPER, 4);
    }

    static boolean matches(String pattern, String id) {
        if (pattern.equals("*")) return true;
        String regex = java.util.regex.Pattern.quote(pattern).replace("*", "\\E.*\\Q");
        return id.matches(regex);
    }

    private static ItemStack parse(String s) {
        String[] p = s.split("\\s+");
        int count = 1;
        String item = p[p.length - 1];
        if (p.length > 1) try { count = Integer.parseInt(p[0]); } catch (NumberFormatException ignored) {}
        ResourceLocation rl = ResourceLocation.tryParse(item);
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) return ItemStack.EMPTY; // that mod isn't installed: next line
        return new ItemStack(BuiltInRegistries.ITEM.get(rl), Math.max(1, Math.min(64, count)));
    }

    // ---- Supplementaries' red merchant sells presents; never with explosives inside

    static boolean explosivePresent(ItemStack s) {
        ItemContainerContents c = s.get(DataComponents.CONTAINER);
        if (c == null) return false;
        for (ItemStack in : c.nonEmptyItems()) if (in.is(Items.GUNPOWDER) || in.is(Items.TNT)) return true;
        return false;
    }

    /** Gunpowder becomes a red candle holder and TNT a bubble blower; anything else in the present stays. */
    static MerchantOffer defused(MerchantOffer o) {
        ItemStack present = o.getResult().copy();
        List<ItemStack> inside = new ArrayList<>();
        for (ItemStack in : present.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems()) {
            if (in.is(Items.GUNPOWDER)) inside.add(item("supplementaries:candle_holder_red", Items.CANDLE));
            else if (in.is(Items.TNT)) inside.add(item("supplementaries:bubble_blower", Items.CANDLE));
            else inside.add(in.copy());
        }
        present.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(inside));
        return new MerchantOffer(o.getItemCostA(), o.getItemCostB(), present, o.getUses(), o.getMaxUses(), o.getXp(), o.getPriceMultiplier(), o.getDemand());
    }

    private static ItemStack item(String id, Item fallback) {
        ResourceLocation rl = ResourceLocation.parse(id);
        return new ItemStack(BuiltInRegistries.ITEM.containsKey(rl) ? BuiltInRegistries.ITEM.get(rl) : fallback);
    }

    private FoodTrades() {}
}
