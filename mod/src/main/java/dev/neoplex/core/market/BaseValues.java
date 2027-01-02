package dev.neoplex.core.market;

import dev.neoplex.core.Config;
import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.rules.ValueSolver;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The starting value of every item in the game. Raw materials come from the config's baseValues list; everything
 * else is worked out from recipes (including other mods' recipe types, as far as they expose ingredients).
 * Items with neither get a value by rarity. Worked out once at server start and on /ppadmin values recompute.
 */
public final class BaseValues {
    private static volatile Map<String, Double> values = Map.of();
    private static volatile Map<String, String> sources = Map.of();

    public static void resetForNewWorld() { values = Map.of(); sources = Map.of(); }
    private static final net.minecraft.tags.TagKey<Item> GOLDEN = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.parse("c:foods/golden"));

    public static void compute(MinecraftServer server) {
        long t0 = System.currentTimeMillis();
        List<String> ids = new ArrayList<>();
        for (ResourceLocation k : BuiltInRegistries.ITEM.keySet()) ids.add(k.toString());
        Map<String, Double> seeds = new HashMap<>(ValueSolver.seeds(Config.BASE_VALUES.get(), ids));
        Map<String, Double> starting = new HashMap<>();
        int fromTags = seedTags(seeds, starting);

        List<ValueSolver.Recipe> recipes = new ArrayList<>();
        java.util.Set<String> ignored = new java.util.HashSet<>(Config.IGNORED_RECIPE_TYPES.get());
        int skipped = 0;
        Map<String, Double> typeCosts = new HashMap<>(); // ingredients a recipe doesn't list, like juice poured into a wine barrel
        for (String line : Config.RECIPE_TYPE_COSTS.get()) {
            String[] kv = line.split("=", 2);
            try { if (kv.length == 2) typeCosts.put(kv[0].trim(), Double.parseDouble(kv[1].trim())); } catch (NumberFormatException e) { }
        }
        for (RecipeHolder<?> h : server.getRecipeManager().getRecipes()) {
            try {
                Recipe<?> r = h.value();
                var type = BuiltInRegistries.RECIPE_TYPE.getKey(r.getType());
                if (type != null && ignored.contains(type.toString())) continue;
                ItemStack out = r.getResultItem(server.registryAccess());
                if (out == null || out.isEmpty()) continue;
                List<List<String>> slots = new ArrayList<>();
                List<Ingredient> ings = new ArrayList<>(r.getIngredients());
                if (ings.isEmpty()) ings.addAll(hiddenIngredients(r)); // e.g. smithing recipes don't list theirs
                for (Ingredient ing : ings) {
                    if (ing == null || ing.isEmpty()) continue;
                    List<String> opts = new ArrayList<>();
                    for (ItemStack s : ing.getItems()) if (!s.isEmpty()) opts.add(PriceBook.id(s));
                    if (!opts.isEmpty()) slots.add(opts);
                }
                double extra = r instanceof AbstractCookingRecipe ? 0.125 : 0; // fuel: an eighth of a coal
                if (type != null) extra += typeCosts.getOrDefault(type.toString(), 0.0);
                double cooking = Warehouse.farmed(PriceBook.id(out)) ? Config.COOKING_MARKUP.get() : 0; // dishes pay for the cooking
                recipes.add(new ValueSolver.Recipe(h.id().toString(), PriceBook.id(out), out.getCount(), slots, extra, cooking));
            } catch (Throwable t) {
                skipped++;
            }
        }
        Map<String, String> remainders = new HashMap<>(); // a milk bucket gives its bucket back
        for (var item : BuiltInRegistries.ITEM) {
            try {
                ItemStack back = new ItemStack(item).getCraftingRemainingItem();
                if (!back.isEmpty() && back.getItem() != item) remainders.put(BuiltInRegistries.ITEM.getKey(item).toString(), PriceBook.id(back));
            } catch (Throwable skip) {
            }
        }
        Map<String, String> via = new HashMap<>();
        Map<String, Double> solved = ValueSolver.solve(seeds, starting, recipes, Config.CRAFT_MARKUP.get(), 40, 1e9, via, remainders);
        solved.replaceAll((k, v) -> seeds.containsKey(k) ? v : Math.max(0.01, v)); // nothing made is free
        for (String id : seeds.keySet()) via.put(id, "config");
        for (String id : starting.keySet()) via.putIfAbsent(id, "tag");
        values = new HashMap<>(solved);
        sources = via;
        NeoplexCore.LOGGER.info("Base values: {} items priced from {} raw values ({} from tags) and {} recipes ({} skipped), the rest by rarity, in {} ms",
                solved.size(), seeds.size(), fromTags, recipes.size(), skipped, System.currentTimeMillis() - t0);
    }

    /** Adds tagBaseValues for items no baseValues entry covers (modded crops and raw foods). Returns how many. */
    private static int seedTags(Map<String, Double> seeds, Map<String, Double> starting) {
        int n = 0;
        for (String line : Config.CROP_VALUES.get()) {
            String[] kv = line.split("=", 2);
            if (kv.length != 2) continue;
            double v;
            try { v = Double.parseDouble(kv[1].trim()); } catch (NumberFormatException e) { continue; }
            ResourceLocation tag = ResourceLocation.tryParse(kv[0].trim().replaceFirst("^#", ""));
            if (tag == null) continue;
            var set = BuiltInRegistries.ITEM.getTag(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, tag));
            if (set.isEmpty()) continue;
            for (var holder : set.get()) {
                String id = BuiltInRegistries.ITEM.getKey(holder.value()).toString();
                if (holder.is(GOLDEN)) continue; // worth what goes into them, not what a plain fruit or vegetable is
                if (!seeds.containsKey(id) && starting.putIfAbsent(id, v) == null) n++;
            }
        }
        return n;
    }

    /** Ingredient fields of recipes whose getIngredients() is empty (vanilla smithing recipes). */
    private static List<Ingredient> hiddenIngredients(Recipe<?> r) {
        List<Ingredient> out = new ArrayList<>();
        for (Class<?> c = r.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (f.getType() != Ingredient.class || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                try {
                    f.setAccessible(true);
                    Object o = f.get(r);
                    if (o instanceof Ingredient i) out.add(i);
                } catch (Exception ignored) {
                }
            }
        }
        return out;
    }

    /** Base value of one unit: listed or recipe-derived, else by rarity. */
    public static double of(String itemId) {
        Double v = values.get(itemId);
        if (v != null) return v;
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(itemId));
        int rarity = item == null ? 0 : new ItemStack(item).getRarity().ordinal();
        List<? extends Double> byRarity = Config.RARITY_VALUES.get();
        return byRarity.isEmpty() ? 1 : byRarity.get(Math.min(rarity, byRarity.size() - 1));
    }

    /** True when the value came from the config list or a recipe (not the rarity fallback). */
    public static boolean derived(String itemId) {
        return values.containsKey(itemId);
    }

    /** Writes every item's base value to a CSV in the server folder, for admins tuning the config. */
    public static java.nio.file.Path export(MinecraftServer server) throws java.io.IOException {
        StringBuilder sb = new StringBuilder("item,base_value,from\n");
        List<String> ids = new ArrayList<>();
        for (ResourceLocation k : BuiltInRegistries.ITEM.keySet()) ids.add(k.toString());
        java.util.Collections.sort(ids);
        for (String id : ids) sb.append(id).append(',').append(String.format(java.util.Locale.ROOT, "%.3f", of(id)))
                .append(',').append(sources.getOrDefault(id, "rarity")).append('\n');
        java.nio.file.Path out = server.getServerDirectory().resolve("neoplexcore-base-values.csv");
        java.nio.file.Files.writeString(out, sb.toString());
        return out;
    }

    private BaseValues() {}
}
