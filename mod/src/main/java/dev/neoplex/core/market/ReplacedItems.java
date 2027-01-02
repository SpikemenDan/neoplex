package dev.neoplex.core.market;

import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.rules.OeiReplacements;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.io.Reader;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Tracks items replaced by OneEnoughItem ({@code data/<ns>/oei/replacements/*.json}) or hidden via
 * {@code #c:hidden_from_recipe_viewers}, so unobtainable duplicate items never appear in either market or imports.
 */
public final class ReplacedItems {
    private static volatile TagKey<Item> hiddenTag;
    private static volatile Set<String> replaced = Set.of();

    private static TagKey<Item> hiddenTag() {
        TagKey<Item> t = hiddenTag;
        if (t == null) {
            t = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:hidden_from_recipe_viewers"));
            hiddenTag = t;
        }
        return t;
    }

    /** Scans loaded datapacks for OEI replacement rules and clears market caches. */
    public static void reload(MinecraftServer server) {
        Set<String> found = new HashSet<>();
        try {
            Map<ResourceLocation, Resource> files = new java.util.LinkedHashMap<>();
            // Standard OneEnoughItem datapack path: data/oei/replacements/*.json
            files.putAll(server.getResourceManager().listResources(
                    "replacements", rl -> "oei".equals(rl.getNamespace()) && rl.getPath().endsWith(".json")));
            // Fallback custom namespace path: data/<ns>/oei/replacements/*.json
            files.putAll(server.getResourceManager().listResources(
                    "oei/replacements", rl -> rl.getPath().endsWith(".json")));
            for (var entry : files.entrySet()) {
                try (Reader r = entry.getValue().openAsReader()) {
                    OeiReplacements.collect(r, found);
                } catch (Exception e) {
                    NeoplexCore.LOGGER.warn("Couldn't read OEI replacement file {}: {}", entry.getKey(), e.toString());
                }
            }
        } catch (Throwable t) {
            NeoplexCore.LOGGER.warn("Couldn't scan OEI replacements: {}", t.toString());
        }
        replaced = Collections.unmodifiableSet(found);
        Warehouse.clearFilterCaches();
        MarketList.resetForNewWorld();
        if (!found.isEmpty()) NeoplexCore.LOGGER.info("Market filter: excluding {} OEI-replaced item(s)", found.size());
    }

    /** Pure JSON parser exposed for convenience; delegates to {@link OeiReplacements#parse(String)}. */
    public static Set<String> parse(String json) {
        return OeiReplacements.parse(json);
    }

    /** True when {@code id} is replaced by OEI or tagged {@code #c:hidden_from_recipe_viewers}. */
    public static boolean excluded(String id) {
        if (id == null || id.isEmpty()) return false;
        if (replaced.contains(id)) return true;
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) return false;
        Item item = BuiltInRegistries.ITEM.get(rl);
        return new ItemStack(item).is(hiddenTag());
    }

    public static void resetForNewWorld() { replaced = Set.of(); }

    private ReplacedItems() {}
}
