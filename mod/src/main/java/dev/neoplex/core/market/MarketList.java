package dev.neoplex.core.market;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Everything the two markets trade, for any screen that lists it: which market, what type of thing, its value, in
 * the order it's shown (by type, then most valuable first). Nothing here changes a price or a sale.
 */
public final class MarketList {
    public static final String GOV = "gov", FARM = "farm";

    /** The types, in the order they're listed. */
    public enum Type {
        ORES("Ores and Metals"), WOOD("Wood"), BLOCKS("Stone and Earth"), DROPS("Drops"), SPECIAL("Special"),
        MEALS("Meals"), DRINKS("Drinks"), MEAT("Meat and Fish"), CROPS("Crops"), SEEDS("Seeds and Saplings");
        public final String title;
        Type(String title) { this.title = title; }
    }

    /** One traded item. value = its worth at normal stock, which only a vote or a new pack changes. */
    public record Entry(String id, Type type, double value) {}

    private static List<Entry> gov = List.of(), farm = List.of();
    private static long madeAt;

    /** What a market trades ("gov" or "farm"), by type and then from most to least valuable. */
    public static synchronized List<Entry> of(String market) {
        long now = System.currentTimeMillis();
        if (madeAt == 0 || now - madeAt > 60_000) { // votes and /ppadmin values can change what's in it
            List<Entry> g = new ArrayList<>(), f = new ArrayList<>();
            for (Item item : BuiltInRegistries.ITEM) {
                String id = BuiltInRegistries.ITEM.getKey(item).toString(), m = market(id);
                if (m != null) (m.equals(FARM) ? f : g).add(new Entry(id, type(item, id, m), Warehouse.importGood(id) ? Warehouse.importPrice(id, 1) : Warehouse.targetPrice(id)));
            }
            Comparator<Entry> order = Comparator.comparing(Entry::type).thenComparing(Comparator.comparingDouble(Entry::value).reversed()).thenComparing(Entry::id);
            g.sort(order);
            f.sort(order);
            gov = List.copyOf(g);
            farm = List.copyOf(f);
            madeAt = now;
        }
        return FARM.equals(market) ? farm : gov;
    }

    /** Which market trades an item, or null when neither does. */
    public static String market(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        Item item = rl == null ? Items.AIR : BuiltInRegistries.ITEM.get(rl);
        if (item == Items.AIR || item.getDefaultMaxStackSize() <= 1) return null; // the counters only take things that stack
        if (Warehouse.importGood(id)) return FARM;
        if (Warehouse.farmGood(id)) return Warehouse.dish(id) && !BaseValues.derived(id) ? null : FARM; // no recipe, no price
        return Warehouse.rawGood(id) ? GOV : null;
    }

    private static Type type(Item item, String id, String market) {
        ItemStack s = new ItemStack(item);
        String path = id.substring(id.indexOf(':') + 1);
        if (market.equals(FARM)) {
            if (Warehouse.importGood(id)) return Type.SEEDS;
            if (is(s, "c:foods/raw_meat", "c:foods/raw_fish", "c:foods/cooked_meat", "c:foods/cooked_fish", "minecraft:meat", "minecraft:fishes")) return Type.MEAT;
            if (is(s, "c:crops", "c:foods/fruit", "c:foods/vegetable", "c:foods/berry")) return Type.CROPS;
            return s.getUseAnimation() == UseAnim.DRINK || is(s, "c:drinks") ? Type.DRINKS : Type.MEALS;
        }
        if (id.equals("numismatics:bank_terminal")) return Type.SPECIAL;
        if (is(s, "minecraft:logs") || path.equals("bamboo") || path.endsWith("_resin")) return Type.WOOD;
        if (is(s, "minecraft:coals", "c:ingots", "c:ores", "c:raw_materials") || path.endsWith("_ingot") || path.endsWith("_alloy")) return Type.ORES;
        if (is(s, "c:gems", "c:dusts") && !path.startsWith("prismarine") || path.equals("sulfur") || path.equals("niter") || path.equals("rose_quartz")) return Type.ORES;
        return item instanceof BlockItem && !path.equals("string") || path.equals("clay_ball") || path.equals("flint") ? Type.BLOCKS : Type.DROPS;
    }

    private static boolean is(ItemStack s, String... tags) {
        for (String t : tags) if (s.is(TagKey.create(Registries.ITEM, ResourceLocation.parse(t)))) return true;
        return false;
    }

    /** For a new world in the same game run. */
    public static synchronized void resetForNewWorld() { madeAt = 0; }

    private MarketList() {}
}
