package dev.neoplex.core.market;

import dev.neoplex.core.rules.StockMath;
import net.minecraft.core.component.DataComponents;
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
 * Everything the two markets trade, for any screen that lists it: which market, what type of thing, its price now, in
 * the order it's shown (by type, then the highest price for what trades at once, so the numbers run down). Nothing here changes a price or a sale.
 */
public final class MarketList {
    public static final String GOV = "gov", FARM = "farm";

    /** The types, in the order they're listed. */
    public enum Type {
        ORES("Ores and Metals"), BLOCKS("Stone and Earth"), DROPS("Drops"),
        MEALS("Meals"), DRINKS("Drinks"), MEAT("Meat and Fish"), CROPS("Farm Goods"), WOOD("Wood"), SEEDS("Seeds and Saplings"), OTHER("Other");
        public final String title;
        Type(String title) { this.title = title; }
    }

    /** One traded item or pooled group: what one costs now, and how many trade at once. The list is remade once a minute, so its order always fits its prices. */
    public record Entry(String id, Type type, double price, int bundle, String group, List<String> members) {
        public Entry(String id, Type type, double price, int bundle) { this(id, type, price, bundle, null, List.of(id)); }
        /** The price that goes beside the item with its bundle on the icon. */
        public double shown() { return StockMath.shown(price, bundle); }
        /** True when this entry represents a pooled multi-variant group. */
        public boolean isGroup() { return group != null && members != null && members.size() >= 2; }
    }

    private static List<Entry> gov = List.of(), farm = List.of();
    private static long madeAt;

    /** What a market trades ("gov" or "farm"), by type and then from most to least valuable. */
    public static synchronized List<Entry> of(String market) {
        long now = System.currentTimeMillis();
        if (madeAt == 0 || now - madeAt > 60_000) {
            List<Entry> g = new ArrayList<>(), f = new ArrayList<>();
            for (Item item : BuiltInRegistries.ITEM) {
                String id = BuiltInRegistries.ITEM.getKey(item).toString(), m = market(id);
                if (m == null) continue;
                var grp = Warehouse.groupOf(id);
                if (grp != null && !grp.canonical().equals(id)) continue; // pooled into the canonical group slot
                String gName = grp == null ? null : grp.name();
                List<String> members = grp == null ? List.of(id) : grp.members();
                (m.equals(FARM) ? f : g).add(new Entry(id, type(item, id, m), Warehouse.importGood(id) ? Warehouse.importPrice(id, 64) / 64.0 : Warehouse.price(id), bundle(id), gName, members));
            }
            Comparator<Entry> order = Comparator.comparing(Entry::type).thenComparing(Comparator.comparingDouble(Entry::shown).thenComparingDouble(Entry::price).reversed()).thenComparing(Entry::id);
            g.sort(order);
            f.sort(order);
            gov = List.copyOf(g);
            farm = List.copyOf(f);
            madeAt = now;
        }
        return FARM.equals(market) ? farm : gov;
    }

    /** How many of an item both markets buy and sell at once (1, 2, 4, 8, 16, 32 or 64). It follows the normal price, so it doesn't move with stock. */
    public static int bundle(String id) {
        int max = 64;
        for (String m : Warehouse.groupMembers(id)) {
            ResourceLocation rl = ResourceLocation.tryParse(m);
            if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) max = Math.min(max, BuiltInRegistries.ITEM.get(rl).getDefaultMaxStackSize());
        }
        return StockMath.bundle(Warehouse.importGood(id) ? Warehouse.importPrice(id, 64) / 64.0 : Warehouse.targetPrice(id), max);
    }

    /** The amounts on a shop's buttons for an item, smallest first. */
    public static int[] amounts(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return StockMath.amounts(bundle(id), rl == null ? 64 : BuiltInRegistries.ITEM.get(rl).getDefaultMaxStackSize());
    }

    /** Which market trades an item, or null when neither does. */
    public static String market(String id) {
        if (ReplacedItems.excluded(id)) return null;
        ResourceLocation rl = ResourceLocation.tryParse(id);
        Item item = rl == null ? Items.AIR : BuiltInRegistries.ITEM.get(rl);
        if (item == Items.AIR || item.getDefaultMaxStackSize() <= 1 && !Warehouse.farmGood(id)) return null; // things that don't stack trade only as food or drink
        if (Warehouse.importGood(id)) return FARM;
        if (Warehouse.farmGood(id)) return Warehouse.dish(id) && !BaseValues.derived(id) ? null : FARM; // no recipe, no price
        return Warehouse.rawGood(id) ? GOV : null;
    }

    private static Type type(Item item, String id, String market) {
        ItemStack s = new ItemStack(item);
        String path = id.substring(id.indexOf(':') + 1);
        if (market.equals(FARM)) {
            if (Warehouse.importGood(id)) return Type.SEEDS;
            if (is(s, "minecraft:logs") || path.endsWith("_log") || path.equals("bamboo") || path.equals("powdery_block") || path.equals("mangrove_roots")) return Type.WOOD;
            if (is(s, "c:foods/raw_meat", "c:foods/raw_fish", "c:foods/cooked_meat", "c:foods/cooked_fish", "minecraft:meat", "minecraft:fishes") || path.endsWith("_meat") || path.contains("tentacle") || path.endsWith("_gristle") || path.equals("silverfish_eggs") || path.equals("jellyfish") || path.equals("goldfish")) return Type.MEAT;
            // Cakes, pies and cheese wheels are blocks with no food component; Create's wheels only share the name.
            if (!s.has(DataComponents.FOOD) && path.contains("wheel") && !path.contains("cheese")) return Type.OTHER;
            if (path.equals("honeycomb") || path.equals("egg")) return Type.CROPS;
            if (path.contains("golden_") || path.contains("chocolate") || path.contains("honeyed")) return Type.MEALS;
            if (is(s, "c:crops", "c:foods/fruit", "c:foods/vegetable", "c:foods/berry")) return Type.CROPS;
            if (Warehouse.rawGood(id) && !s.has(DataComponents.FOOD)) return Type.CROPS; // rice, kelp, leather, feathers
            return s.getUseAnimation() == UseAnim.DRINK || is(s, "c:drinks") ? Type.DRINKS : Type.MEALS;
        }
        if (id.equals("numismatics:bank_terminal")) return Type.OTHER;
        if (path.endsWith("_resin")) return Type.DROPS;
        if (is(s, "minecraft:coals", "c:ingots", "c:ores", "c:raw_materials") || path.endsWith("_ingot") || path.endsWith("_alloy")) return Type.ORES;
        if (is(s, "c:gems", "c:dusts") && !path.startsWith("prismarine") || path.equals("sulfur") || path.equals("niter") || path.equals("rose_quartz") || path.equals("alpine_salt") || path.equals("echo_shard")) return Type.ORES;
        if (path.endsWith("kelp")) return Type.DROPS;
        if (path.contains("frogl") || path.equals("glow_goop") || path.equals("seagrass") || path.equals("poppy") || path.endsWith("_shell") || path.equals("wither_rose") || path.equals("heavy_core")) return Type.DROPS;
        return item instanceof BlockItem && !path.equals("string") || path.equals("clay_ball") || path.equals("flint") || path.equals("ash") ? Type.BLOCKS : Type.DROPS;
    }

    private static boolean is(ItemStack s, String... tags) {
        for (String t : tags) if (s.is(TagKey.create(Registries.ITEM, ResourceLocation.parse(t)))) return true;
        return false;
    }

    /** For a new world in the same game run. */
    public static synchronized void resetForNewWorld() { madeAt = 0; }

    private MarketList() {}
}
