package dev.neoplex.core.market;

import dev.neoplex.core.Config;
import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.rules.EconMath;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.NumismaticsEconomy;
import dev.neoplex.core.economy.Payments;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.rules.ItemTargets;
import dev.neoplex.core.rules.StockMath;
import dev.neoplex.core.rules.ValueSolver;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * The government warehouse: registered Create Item Vaults (any block with an item inventory works) plus the Stock
 * chests of every certified counter. Stock is the total across all of them, and the government price of
 * each item comes only from that stock. The government sells only what players sold it: nothing is created.
 */
public final class Warehouse {
    private static Map<String, Long> stock = Map.of();
    private static boolean open;
    private static int slotsUsed, slotsTotal;
    private static long lastRefresh = -1;

    // ---- Positions ----

    public static String key(Level level, BlockPos pos) {
        return level.dimension().location() + "|" + pos.getX() + "|" + pos.getY() + "|" + pos.getZ();
    }

    public static ServerLevel level(MinecraftServer server, String key) {
        String[] p = key.split("\\|");
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(p[0])));
    }

    public static BlockPos pos(String key) {
        String[] p = key.split("\\|");
        return new BlockPos(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
    }

    /** The item inventory at a registered position, or null if it's gone or not loaded. */
    public static IItemHandler handler(MinecraftServer server, String key) {
        if (key == null) return null;
        if (key.indexOf(';') >= 0) { // a counter with several intake or shelf chests: they act as one
            List<IItemHandler> parts = new ArrayList<>();
            for (String k : split(key)) { IItemHandler h = handler(server, k); if (h != null) parts.add(h); }
            return parts.isEmpty() ? null : parts.size() == 1 ? parts.get(0) : new MultiHandler(parts);
        }
        ServerLevel l = level(server, key);
        if (l == null) return null;
        BlockPos p = pos(key);
        if (!l.isLoaded(p)) return null;
        return l.getCapability(Capabilities.ItemHandler.BLOCK, p, null);
    }

    /** A counter's intake or shelf: one storage key, or several joined with ";". */
    public static List<String> split(String keys) {
        List<String> out = new ArrayList<>();
        if (keys == null) return out;
        for (String k : keys.split(";")) if (!k.isEmpty()) out.add(k);
        return out;
    }

    public static boolean contains(String keys, String key) { return split(keys).contains(key); }

    public static String with(String keys, String key) {
        List<String> l = split(keys);
        if (!l.contains(key)) l.add(key);
        return String.join(";", l);
    }

    /** Null when nothing is left, as an empty intake or shelf always was. */
    public static String without(String keys, String key) {
        List<String> l = split(keys);
        l.remove(key);
        return l.isEmpty() ? null : String.join(";", l);
    }

    /**
     * A market counter's Stock: every chest linked to it, where players both sell and buy. Shops set up with an intake and
     * a shelf keep both, saved as they were, so an older version still reads them. (A bank's intake is its coin vault.)
     */
    public static List<String> stockKeys(PPData.Counter c) {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>(split(c.shelf));
        out.addAll(split(c.intake));
        return new ArrayList<>(out);
    }

    private static IItemHandler stockOf(MinecraftServer server, PPData.Counter c) { return handler(server, String.join(";", stockKeys(c))); }

    /** Counters that share a Stock chest with this one, itself included. */
    private static List<PPData.Counter> sharing(MinecraftServer server, PPData.Counter c) {
        Set<String> mine = new java.util.HashSet<>(stockKeys(c));
        List<PPData.Counter> out = new ArrayList<>();
        for (PPData.Counter o : PPData.get(server).counters.values())
            if (!"bank".equals(o.kind) && (o == c || stockKeys(o).stream().anyMatch(mine::contains))) out.add(o);
        return out;
    }

    /** Drops holds that ran out, or whose goods staff took. Waits while a chest can't be read, so a restart loses nothing. */
    private static void lookAtHolds(MinecraftServer server, PPData.Counter c) {
        if (c.hold.isEmpty()) return;
        for (String k : stockKeys(c)) if (handler(server, k) == null) return;
        long now = System.currentTimeMillis(), longest = Config.STOCK_HOLD_MINUTES.get() * 60_000L;
        for (String id : new ArrayList<>(c.hold.goods.keySet())) if (c.hold.look(id, count(stockOf(server, c), id), now, longest)) PPData.get(server).setDirty();
    }

    private static int count(IItemHandler h, String id) {
        int n = 0;
        if (h != null) for (int i = 0; i < h.getSlots(); i++) {
            ItemStack st = h.getStackInSlot(i);
            if (!st.isEmpty() && tradable(st) && PriceBook.id(st).equals(id)) n += st.getCount();
        }
        return n;
    }

    /** What players sold into a counter's Stock and can't be bought yet: item id and how many. */
    public static Map<String, Integer> held(MinecraftServer server, PPData.Counter c) {
        Map<String, Integer> out = new HashMap<>();
        for (PPData.Counter o : sharing(server, c)) {
            lookAtHolds(server, o);
            for (String id : o.hold.goods.keySet()) out.merge(id, o.hold.held(id), Integer::sum);
        }
        return out;
    }

    /** Keeps the warehouse and counter storage chunks loaded so stock can always be counted. */
    public static void forceLoad(MinecraftServer server, String key, boolean on) {
        ServerLevel l = level(server, key);
        if (l == null) return;
        ChunkPos c = new ChunkPos(pos(key));
        if (!on) {
            PPData d = PPData.get(server);
            for (String other : allStorage(d)) {
                if (!other.equals(key) && level(server, other) == l && new ChunkPos(pos(other)).equals(c)) return;
            }
        }
        l.setChunkForced(c.x, c.z, on);
    }

    public static void forceLoadAll(MinecraftServer server) {
        for (String k : allStorage(PPData.get(server))) forceLoad(server, k, true);
    }

    private static List<String> allStorage(PPData d) {
        List<String> all = new ArrayList<>(d.vaults);
        for (PPData.Counter c : d.counters.values()) {
            all.addAll(split(c.intake));
            all.addAll(split(c.shelf));
        }
        return all;
    }

    // ---- Stock ----

    /** Recounts every vault and every counter's Stock. Called every few seconds and after each trade. */
    public static void refresh(MinecraftServer server) {
        PPData d = PPData.get(server);
        Map<String, Long> s = new HashMap<>();
        Set<IItemHandler> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<String> keys = new java.util.HashSet<>(d.vaults);
        boolean anyStock = false;
        int used = 0, total = 0;
        for (String k : d.vaults) {
            IItemHandler h = handler(server, k);
            if (h == null || !seen.add(h)) continue;
            for (int i = 0; i < h.getSlots(); i++) {
                total++;
                ItemStack st = h.getStackInSlot(i);
                if (st.isEmpty()) continue;
                used++;
                if (tradable(st)) s.merge(pool(PriceBook.id(st)), (long) st.getCount(), Long::sum);
            }
        }
        for (PPData.Counter c : d.counters.values()) {
            boolean market = !"bank".equals(c.kind);
            for (String k : stockKeys(c)) {
                if (!keys.add(k)) continue;
                IItemHandler h = handler(server, k);
                if (h == null || !seen.add(h)) continue;
                anyStock |= market;
                for (int i = 0; i < h.getSlots(); i++) {
                    ItemStack st = h.getStackInSlot(i);
                    if (!st.isEmpty() && tradable(st)) s.merge(pool(PriceBook.id(st)), (long) st.getCount(), Long::sum);
                }
            }
        }
        stock = s;
        open = anyStock; // Storage is optional
        for (PPData.Counter c : d.counters.values()) lookAtHolds(server, c);
        slotsUsed = used;
        slotsTotal = total;
        lastRefresh = server.getTickCount();
    }

    /** Re-counts only if the last count is older than {@code ticks}. For screens and books, where a second-old count is fine. */
    public static void refreshIfOlder(MinecraftServer server, int ticks) {
        if (lastRefresh < 0 || server.getTickCount() - lastRefresh >= ticks) refresh(server);
    }

    public static void tick(MinecraftServer server) {
        if (lastRefresh < 0 || server.getTickCount() - lastRefresh >= Config.STOCK_REFRESH_SECONDS.get() * 20L) refresh(server);
    }

    public static long stock(String id) { return stock.getOrDefault(pool(id), 0L); }
    public static Map<String, Long> allStock() { return stock; }
    public static boolean isOpen() { return open; }
    public static int slotsUsed() { return slotsUsed; }
    public static int slotsTotal() { return slotsTotal; }

    private static List<? extends String> goodsFrom, groupsFrom;
    private static final Map<String, Boolean> GOODS = new HashMap<>();
    private static dev.neoplex.core.rules.MarketGroups.Table groupsTable = dev.neoplex.core.rules.MarketGroups.Table.EMPTY;

    /** Clears cached item/group filter results (called after datapack reload or config migration). */
    public static void clearFilterCaches() {
        goodsFrom = null;
        farmFrom = null;
        cutsFrom = null;
        slicedFrom = null;
        importsFrom = null;
        groupsFrom = null;
        GOODS.clear();
        FARM.clear();
        IMPORTS.clear();
        FORMS.clear();
        groupsTable = dev.neoplex.core.rules.MarketGroups.Table.EMPTY;
    }

    /** Active pooled market groups (filtered to installed, non-replaced, non-import items listed in the same market with 2+ members). */
    public static dev.neoplex.core.rules.MarketGroups.Table groups() {
        List<? extends String> list = Config.MARKET_GROUPS.get();
        if (list != groupsFrom) {
            var base = dev.neoplex.core.rules.MarketGroups.parse(list).filter(id -> {
                ResourceLocation rl = ResourceLocation.tryParse(id);
                return rl != null && BuiltInRegistries.ITEM.containsKey(rl) && !ReplacedItems.excluded(id)
                        && !importGood(id) && MarketList.market(id) != null;
            });
            List<dev.neoplex.core.rules.MarketGroups.Group> sameMarket = new ArrayList<>();
            for (var g : base.groups()) {
                String mkt = MarketList.market(g.canonical());
                List<String> kept = new ArrayList<>();
                for (String id : g.members()) if (mkt != null && mkt.equals(MarketList.market(id))) kept.add(id);
                if (kept.size() >= 2) sameMarket.add(new dev.neoplex.core.rules.MarketGroups.Group(g.name(), kept.get(0), List.copyOf(kept)));
            }
            groupsTable = sameMarket.isEmpty() ? dev.neoplex.core.rules.MarketGroups.Table.EMPTY : new dev.neoplex.core.rules.MarketGroups.Table(sameMarket);
            groupsFrom = list;
        }
        return groupsTable;
    }

    /** Canonical pool key for stock, pricing, history and shipping; returns {@code id} when ungrouped. */
    public static String pool(String id) { return groups().canonical(id); }

    public static dev.neoplex.core.rules.MarketGroups.Group groupOf(String id) { return groups().groupOf(id); }
    public static String groupName(String id) { return groups().nameOf(id); }
    public static List<String> groupMembers(String id) { return groups().membersOf(id); }

    /** Whether the government market deals in this item at all (config rawGoods). Everything else is left to players. */
    public static boolean rawGood(String id) {
        List<? extends String> list = Config.RAW_GOODS.get();
        if (list != goodsFrom) {
            GOODS.clear();
            goodsFrom = list;
        }
        return GOODS.computeIfAbsent(id, k -> !ReplacedItems.excluded(k) && ValueSolver.listed(list, k));
    }

    private static List<? extends String> farmFrom, cutsFrom, slicedFrom, importsFrom;
    private static final Map<String, Boolean> FARM = new HashMap<>(), IMPORTS = new HashMap<>();
    private static final Map<String, String> FORMS = new HashMap<>();
    private static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> CROPS =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.parse("c:crops"));

    /** Whether the farmer's market deals in this item: food and drink, crops, and the farmGoods list (minus its '-' entries), each food in one form. */
    public static boolean farmGood(String id) { return otherForm(id).isEmpty() && farmed(id); }

    /** How a food sells instead of like this: "Whole" for a slice or cut (farmCuts), "as Slices" for a whole food that doesn't stack (farmSliced), else empty. */
    public static String otherForm(String id) {
        List<? extends String> cuts = Config.FARM_CUTS.get(), sliced = Config.FARM_SLICED.get();
        if (cuts != cutsFrom || sliced != slicedFrom) { FORMS.clear(); cutsFrom = cuts; slicedFrom = sliced; }
        return FORMS.computeIfAbsent(id, k -> ValueSolver.listed(cuts, k) ? "Whole" : ValueSolver.listed(sliced, k) ? "as Slices" : "");
    }

    /** Farm goods in every form, which are all priced the same way. */
    static boolean farmed(String id) {
        List<? extends String> list = Config.FARM_GOODS.get();
        if (list != farmFrom) { FARM.clear(); farmFrom = list; }
        return FARM.computeIfAbsent(id, k -> {
            boolean excluded = list.stream().anyMatch(p -> p.startsWith("-") && ValueSolver.glob(p.substring(1), k));
            if (ReplacedItems.excluded(k) || excluded || importGood(k)) return false;
            if (ValueSolver.listed(list, k)) return true;
            net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(k));
            if (item == null || item == net.minecraft.world.item.Items.AIR) return false;
            ItemStack s = new ItemStack(item);
            return s.has(DataComponents.FOOD) || s.is(CROPS);
        });
    }

    /** What the farmer's market imports from the Mainland (seeds, saplings, fertilizer): sold, never bought. */
    public static boolean importGood(String id) {
        List<? extends String> list = Config.FARM_IMPORTS.get();
        if (list != importsFrom) { IMPORTS.clear(); importsFrom = list; }
        return IMPORTS.computeIfAbsent(id, k -> !ReplacedItems.excluded(k) && ValueSolver.listed(list, k) && BuiltInRegistries.ITEM.containsKey(ResourceLocation.tryParse(k)));
    }

    /** Every import the farmer's market offers, sorted. */
    public static List<String> imports() {
        List<String> out = new ArrayList<>();
        for (ResourceLocation k : BuiltInRegistries.ITEM.keySet()) if (importGood(k.toString())) out.add(k.toString());
        java.util.Collections.sort(out);
        return out;
    }

    /** Price of one import: always above the highest market price, so an import can't be sold on at a profit. */
    public static long importPrice(String id, long n) {
        double mult = Math.max(Config.IMPORT_PRICE_MULTIPLIER.get(), Config.EMPTY_PRICE_MULTIPLIER.get() + 0.5);
        return (long) Math.ceil(n * BaseValues.of(id) * mult - 1e-9);
    }

    /** A dish or drink: a farmer's market good that isn't a crop or a raw good. */
    public static boolean dish(String id) {
        if (!farmGood(id) || rawGood(id)) return false;
        net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(id));
        return item != null && !new ItemStack(item).is(CROPS);
    }

    /** Traded by either market (never Mainland imports, which are sold only and never bought back). */
    public static boolean traded(String id) { return !importGood(id) && (rawGood(id) || farmGood(id)); }

    /** Whether a counter of this kind deals in the item: market = raw goods, farm = food and crops (never Mainland imports). */
    public static boolean dealsIn(PPData.Counter c, String id) {
        if (importGood(id)) return false;
        return "farm".equals(c.kind) ? farmGood(id) : rawGood(id) && !farmGood(id); // food and wood belong to the farmer's market
    }

    /**
     * What lies in a counter's Stock though the other market trades it: item id and how many. It isn't sold there,
     * and nothing moves it but staff. A chest that a counter of the other kind also uses holds both on purpose.
     */
    public static Map<String, Integer> misplaced(MinecraftServer server, PPData.Counter c) {
        boolean farm = "farm".equals(c.kind);
        Set<String> shared = new java.util.HashSet<>();
        for (PPData.Counter o : PPData.get(server).counters.values()) if (!"bank".equals(o.kind) && "farm".equals(o.kind) != farm) shared.addAll(stockKeys(o));
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String k : stockKeys(c)) {
            IItemHandler h = shared.contains(k) ? null : handler(server, k);
            if (h == null) continue;
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack st = h.getStackInSlot(i);
                if (!st.isEmpty() && (farm ? MarketList.GOV : MarketList.FARM).equals(MarketList.market(PriceBook.id(st)))) out.merge(PriceBook.id(st), st.getCount(), Integer::sum);
            }
        }
        return out;
    }

    /** Only traded goods; and only plain, undamaged items that hold nothing else; never money itself. */
    public static boolean tradable(ItemStack s) {
        if (s.isEmpty() || s.isDamaged() || s.getMaxStackSize() <= 1 && !farmGood(PriceBook.id(s))) return false; // things that don't stack trade only as food or drink
        if (!s.getComponentsPatch().isEmpty() && !plainData(s) && !Vintage.onlyAge(s)) return false; // a cheese's Vintage is fine too
        if (s.has(DataComponents.CONTAINER) || s.has(DataComponents.BUNDLE_CONTENTS)) return false;
        String id = PriceBook.id(s);
        return traded(id) && !NumismaticsEconomy.COINS.containsKey(id);
    }

    /** Item data the markets ignore: a wine's year (Vinery) and the plainDataKeys in custom data (a beer's quality). */
    public static boolean plainData(ItemStack s) {
        for (var e : s.getComponentsPatch().entrySet()) {
            if (e.getValue().isEmpty()) return false;
            var type = e.getKey();
            var key = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
            if (key != null && Config.PLAIN_COMPONENTS.get().contains(key.toString())) continue;
            if (type == DataComponents.CUSTOM_DATA) {
                var tag = ((net.minecraft.world.item.component.CustomData) e.getValue().get()).copyTag();
                if (Config.PLAIN_DATA_KEYS.get().containsAll(tag.getAllKeys())) continue;
            }
            return false;
        }
        return true;
    }

    public static boolean bought(String id) {
        List<? extends String> list = Config.NOT_BOUGHT.get();
        String k = pool(id);
        return !list.contains(id) && !list.contains(k);
    }

    /** What one unit costs at normal stock: set by vote for this item, else its base value. */
    public static double targetPrice(String id) {
        String k = pool(id);
        Double v = ItemTargets.get(Config.ITEM_TARGETS.get(), k).price();
        return (v != null ? v : BaseValues.of(k)) * level();
    }

    /** The price level (one multiplier on every market price) and normal-stock factor, set once a day. */
    /** Prices depend only on base value and stock (the price level was dropped, user 2026-12-23). */
    private static double level() { return 1.0; }

    private static double stockFactor() {
        var s = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return s == null ? 1.0 : EconomyDaily.stockFactor(s);
    }

    /** The stock that counts as normal: set by vote for this item, else worked out from its target price. */
    public static double target(String id) {
        String k = pool(id);
        Double v = ItemTargets.get(Config.ITEM_TARGETS.get(), k).supply();
        double value = Config.TARGET_STOCK_VALUE.get() * (dish(k) ? Config.DISH_STOCK_SHARE.get() : 1.0); // a dish's normal stock is smaller
        double base = v != null ? v : StockMath.target(targetPrice(k) / level(), value, Config.TARGET_STOCK_MIN.get(), Config.TARGET_STOCK_MAX.get());
        return base * stockFactor();
    }

    /** The government price of one unit right now (the only price the mod shows). */
    public static double price(String id) {
        String k = pool(id);
        return StockMath.price(targetPrice(k), target(k), Config.EMPTY_PRICE_MULTIPLIER.get(), stock(k));
    }

    public static long sellQuote(String id, long n) {
        String k = pool(id);
        return StockMath.payout(StockMath.sellValue(targetPrice(k), target(k), Config.EMPTY_PRICE_MULTIPLIER.get(), stock(k), n));
    }

    /** The most of n, in whole bundles, where every bundle still brings 1 Plex or more. At least one bundle. */
    public static int worthSelling(String id, int n) {
        String k = pool(id);
        int bundle = MarketList.bundle(k);
        double base = targetPrice(k), target = target(k), mult = Config.EMPTY_PRICE_MULTIPLIER.get();
        long stock = stock(k);
        while (n > bundle && StockMath.payout(StockMath.sellValue(base, target, mult, stock + n - bundle, bundle)) < 1) n -= bundle;
        return n;
    }

    public static long buyQuote(String id, long n, boolean food) {
        String k = pool(id);
        double exact = StockMath.buyValue(targetPrice(k), target(k), Config.EMPTY_PRICE_MULTIPLIER.get(), stock(k), n);
        if (Vintage.ages(id)) exact *= 1 + Vintage.buySurcharge(); // aged goods: more than the biggest age bonus
        else if (food) exact *= 1 + Config.FOOD_SURCHARGE.get();
        return StockMath.charge(exact);
    }

    // ---- Selling to the government ----

    /** Sells up to the whole {@code stack} at a counter. The stack is shrunk by what was sold. */
    public static Component sell(ServerPlayer player, PPData.Counter counter, ItemStack stack) {
        MinecraftServer server = player.getServer();
        if (stack.isEmpty()) return Component.literal("Nothing to sell.");
        String id = PriceBook.id(stack);
        String name = stack.getHoverName().getString();
        boolean farm = "farm".equals(counter.kind);
        if (importGood(id)) return Component.literal(name + " comes from " + Config.MAINLAND_NAME.get() + ". The farmer's market sells it but doesn't buy it.");
        if (farm && !otherForm(id).isEmpty()) return Component.literal(name + " sells " + otherForm(id).toLowerCase(java.util.Locale.ROOT) + ".");
        if (!dealsIn(counter, id)) return Component.literal(farm ? "The farmer's market only buys farm goods, wood, food and drinks, so it doesn't buy " + name + "."
                : "The government market only trades raw materials, so it doesn't buy " + name + "." + (farmGood(id) ? " Try the farmer's market." : " Sell it to players."));
        if (!tradable(stack)) return Component.literal("The government only buys plain, stackable, undamaged items.");
        if (farm && dish(id) && !BaseValues.derived(id)) return Component.literal("The farmer's market can't price " + name + " from a recipe, so it doesn't buy it.");
        if (!bought(id)) return Component.literal("The government isn't buying " + name + " right now.");
        refresh(server);
        if (!open) return Component.literal("The market is closed: its Stock isn't set up or loaded.");
        java.util.LinkedHashSet<String> order = new java.util.LinkedHashSet<>(split(counter.intake)); // in shops set up with both, sold goods still land in the old intake first
        order.addAll(stockKeys(counter));
        IItemHandler into = handler(server, String.join(";", order));
        if (into == null) return Component.literal("This counter has no Stock chest, so it can't buy.");

        int bundle = MarketList.bundle(id), want = stack.getCount() / bundle * bundle;
        if (want == 0) return Component.literal(name + " sells " + bundle + " at a time.");
        if (sellQuote(id, bundle) < 1) return Component.literal(targetPrice(id) * bundle < 1 ? name + " is worth less than 1 Plex." : "The market has too much " + name + " to pay for more right now.");
        ItemStack rest = ItemHandlerHelper.insertItemStacked(into, stack.copyWithCount(want), true);
        int k = (want - rest.getCount()) / bundle * bundle;
        if (k <= 0) return Component.literal("This counter's Stock is full for " + name + ". Ask a government employee to make room.");
        // The treasury can only pay what it has.
        long treasury = Treasury.balance(server);
        int vintage = farm ? Vintage.of(stack, player.level()) : 0;
        double bonus = Vintage.bonus(vintage);
        int most = k / bundle;
        for (int few = 0; few < most; ) { // the most bundles it can pay for
            int mid = (few + most + 1) / 2;
            long cost = sellQuote(id, (long) mid * bundle);
            if (cost + Vintage.bonusPay(cost, bonus) > treasury) most = mid - 1; else few = mid;
        }
        k = most * bundle;
        if (k <= 0) return Component.literal("The treasury can't pay for this right now.");

        long full = sellQuote(id, k);
        ItemStack moved = stack.copyWithCount(k);
        ItemStack left = ItemHandlerHelper.insertItemStacked(into, moved, false);
        int stored = k - left.getCount();
        int holdMinutes = Config.STOCK_HOLD_MINUTES.get();
        if (holdMinutes > 0) {
            for (PPData.Counter o : sharing(server, counter)) if (o != counter) o.hold.traded(id, stored);
            counter.hold.sold(id, stored, count(into, id), System.currentTimeMillis() + holdMinutes * 60_000L);
        } else {
            for (PPData.Counter o : sharing(server, counter)) o.hold.traded(id, stored);
        }
        if (stored < k) { full = sellQuote(id, stored); k = stored; }
        stack.shrink(k);
        long pay = full + Vintage.bonusPay(full, bonus); // the age bonus is paid on this sale only: price and stock ignore it
        long credited = Treasury.payOutCash(server, Treasury.GOV_PURCHASE, player, pay, k, name); // paid in coins, into the purse
        afterTrade(server, pool(id), k, full);
        log(server, player.getGameProfile().getName() + " sold " + k + " " + id + " for " + pay);
        dev.neoplex.core.building.Buildings.counterLog(server, counter, player.getGameProfile().getName() + " sold " + k + " " + name + " for " + Economies.fmt(pay));
        String msg = "Sold " + k + " " + name + Vintage.saleNote(vintage) + " for " + Economies.fmt(pay) + ".";
        if (k < want) msg += " (" + (want - k) + " kept: not enough room or money.)";
        return Component.literal(msg);
    }

    /** Why a counter won't buy this stack, in a few words, or null if it does. Only for showing: sell() decides. */
    public static String refuses(PPData.Counter counter, ItemStack stack) {
        String id = PriceBook.id(stack);
        boolean farm = "farm".equals(counter.kind);
        if (importGood(id)) return farm ? "Sold here, not bought" : "Sold in Farmer's Market";
        if (farm && !otherForm(id).isEmpty()) return "Sold " + otherForm(id);
        if (!dealsIn(counter, id)) return MarketList.market(id) == null ? "Not Sold" : farm ? "Sold in Government Market" : "Sold in Farmer's Market";
        if (!tradable(stack)) return "Plain, undamaged items only";
        if (farm && dish(id) && !BaseValues.derived(id)) return "Not Sold"; // no recipe, no price
        if (!bought(id)) return "Not bought right now";
        return null;
    }

    /** What a counter would pay for the whole stack now, a vintage's bonus included. */
    public static long offer(ServerPlayer player, PPData.Counter counter, ItemStack stack) {
        long full = sellQuote(PriceBook.id(stack), stack.getCount());
        return full + ("farm".equals(counter.kind) ? Vintage.bonusPay(full, Vintage.bonus(Vintage.of(stack, player.level()))) : 0);
    }

    // ---- Buying from the government ----

    /** What's on a counter's shelf: item id -> {count, a sample stack}. */
    public static Map<String, ItemStack> shelf(MinecraftServer server, PPData.Counter counter) {
        Map<String, ItemStack> out = new LinkedHashMap<>();
        // When linked to a Create Stock Ticker/Link network, list Storage directly so the Buy page stays populated
        // even when the Stock intake chest is completely empty.
        if (Config.MARKET_CREATE_LOGISTICS.get()) {
            java.util.UUID netId = findCreateNetwork(server, counter);
            if (netId != null) {
                List<ItemStack> netStacks = dev.neoplex.core.compat.CreateMarketBridge.networkSummaryStacks(netId);
                if (netStacks != null) {
                    for (ItemStack st : netStacks) {
                        if (st.isEmpty() || !tradable(st)) continue;
                        String id = PriceBook.id(st);
                        if (!dealsIn(counter, id)) continue;
                        ItemStack acc = out.get(id);
                        if (acc == null) out.put(id, st.copy());
                        else acc.grow(st.getCount());
                    }
                    held(server, counter).forEach((id, n) -> { // sold to the market less than stockHoldMinutes ago
                        ItemStack all = out.get(id);
                        if (all == null) return;
                        if (all.getCount() <= n) out.remove(id); else all.shrink(n);
                    });
                    return out;
                }
            }
        }
        IItemHandler h = stockOf(server, counter);
        if (h == null) return out;
        for (int i = 0; i < h.getSlots(); i++) {
            ItemStack st = h.getStackInSlot(i);
            if (st.isEmpty() || !tradable(st)) continue;
            String id = PriceBook.id(st);
            if (!dealsIn(counter, id)) continue; // food sits on the farmer's market's shelves, raw goods on the market's
            ItemStack acc = out.get(id);
            if (acc == null) out.put(id, st.copy());
            else acc.grow(st.getCount());
        }
        held(server, counter).forEach((id, n) -> { // sold to the market less than an hour ago
            ItemStack all = out.get(id);
            if (all == null) return;
            if (all.getCount() <= n) out.remove(id); else all.shrink(n);
        });
        return out;
    }

    /** Buys Mainland imports at the farmer's market. The money leaves the server (it pays the Mainland). */
    public static Component buyImport(ServerPlayer player, PPData.Counter counter, String id, int n) {
        MinecraftServer server = player.getServer();
        if (!"farm".equals(counter.kind) || !importGood(id)) return Component.literal("That isn't sold here.");
        net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        int bundle = MarketList.bundle(id);
        n = n / bundle * bundle;
        long worth = dev.neoplex.core.economy.Purse.cash(player); // markets are paid in cash
        long cost = importPrice(id, n);
        while (n > 0 && cost > worth) { n -= bundle; cost = importPrice(id, n); }
        if (n <= 0) return Component.literal("You don't have enough cash for that. Take coins out of the bank first.");
        Payments.chargeWithDebt(server, player.getUUID(), player, cost, Treasury.IMPORTS, dev.neoplex.core.economy.Statement.Kind.BUY, n, item.getDescription().getString());
        ItemStack got = new ItemStack(item, n);
        String name = got.getHoverName().getString();
        int queued = 0;
        if (!player.getInventory().add(got) && !got.isEmpty()) {
            queued = got.getCount();
            CloudPickup.store(server, player.getUUID(), got);
        }
        log(server, player.getGameProfile().getName() + " bought " + n + " " + id + " (Mainland import) for " + cost);
        return Component.literal("Bought " + n + " " + name + " from " + Config.MAINLAND_NAME.get() + " for " + Economies.fmt(cost)
                + (queued > 0 ? " (" + queued + " sent to Ready for Pickup)." : "."));
    }

    /** The farmer's market stays open to a player whose bank is below zero, so they can always eat. */
    public static boolean closedTo(ServerPlayer player, PPData.Counter counter) {
        return !"farm".equals(counter.kind) && dev.neoplex.core.bank.BankService.below(player.getServer(), player.getUUID());
    }

    public static Component buy(ServerPlayer player, PPData.Counter counter, String id, int n) {
        MinecraftServer server = player.getServer();
        if (closedTo(player, counter)) return Component.literal(dev.neoplex.core.bank.BankService.refuse(server, player.getUUID(), "buy here"));
        refresh(server);
        java.util.UUID createNet = Config.MARKET_CREATE_LOGISTICS.get() ? findCreateNetwork(server, counter) : null;
        IItemHandler h = stockOf(server, counter);
        if (createNet == null && h == null) return Component.literal("This counter has no Stock chest.");
        ItemStack sample = shelf(server, counter).get(id);
        if (sample == null) return Component.literal(createNet != null ? "Storage doesn't have that right now." : "That's sold out here.");
        int bundle = MarketList.bundle(id);
        n = Math.min(n, sample.getCount()) / bundle * bundle;
        if (n <= 0) return Component.literal(sample.getHoverName().getString() + " sells " + bundle + " at a time, and only " + sample.getCount() + " are left.");
        boolean food = sample.has(DataComponents.FOOD);
        long cost = buyQuote(id, n, food);
        long worth = dev.neoplex.core.economy.Purse.cash(player); // markets are paid in cash
        while (n > 0 && cost > worth) { n -= bundle; cost = buyQuote(id, n, food); }
        if (n <= 0) return Component.literal("You don't have enough cash for that. Take coins out of the bank first.");

        // Strict Create logistics mode for any building/counter linked to a Stock Ticker or Stock Link:
        // buys ALWAYS request a package from Storage on that frequency and NEVER pull from the Stock chest.
        if (createNet != null) {
            int netStock = dev.neoplex.core.compat.CreateMarketBridge.networkStockCount(createNet, sample);
            int heldCount = held(server, counter).getOrDefault(id, 0);
            int availNet = Math.max(0, netStock - heldCount);
            if (availNet < bundle) {
                return Component.literal("Storage doesn't have enough " + sample.getHoverName().getString() + " available yet (newly sold items are held for " + Config.STOCK_HOLD_MINUTES.get() + " minutes). Nothing was charged.");
            }
            int orderQty = Math.min(n, availNet) / bundle * bundle;
            if (orderQty <= 0 || !dev.neoplex.core.compat.CreateMarketBridge.requestPackage(createNet, sample, orderQty, player.getGameProfile().getName())) {
                return Component.literal("Storage couldn't send that package right now. Nothing was charged.");
            }
            long orderCost = buyQuote(id, orderQty, food);
            Payments.chargeWithDebt(server, player.getUUID(), player, orderCost, Treasury.GOV_SALE,
                    dev.neoplex.core.economy.Statement.Kind.BUY, orderQty, sample.getHoverName().getString());
            for (PPData.Counter o : sharing(server, counter)) o.hold.traded(id, -orderQty);
            afterTrade(server, pool(id), -orderQty, orderCost);
            PriceHistory.bought(server, pool(id), orderQty);
            log(server, player.getGameProfile().getName() + " ordered " + orderQty + " " + id + " from Storage (Create package) for " + orderCost);
            dev.neoplex.core.building.Buildings.counterLog(server, counter,
                    player.getGameProfile().getName() + " ordered " + orderQty + " " + sample.getHoverName().getString() + " (Create package) for " + Economies.fmt(orderCost));
            return Component.literal("Ordered " + orderQty + " " + sample.getHoverName().getString()
                    + " for " + Economies.fmt(orderCost) + " from Storage (addressed to " + player.getGameProfile().getName() + ").");
        }

        int taken = 0;
        List<ItemStack> got = new ArrayList<>();
        for (int i = 0; i < h.getSlots() && taken < n; i++) {
            ItemStack st = h.getStackInSlot(i);
            if (st.isEmpty() || !tradable(st) || !PriceBook.id(st).equals(id)) continue;
            ItemStack ex = h.extractItem(i, n - taken, false);
            taken += ex.getCount();
            if (!ex.isEmpty()) got.add(ex);
        }
        if (taken <= 0) return Component.literal("The Stock chest couldn't hand that over.");
        for (PPData.Counter o : sharing(server, counter)) o.hold.traded(id, -taken);
        if (taken < n) cost = buyQuote(id, taken, food);
        Payments.chargeWithDebt(server, player.getUUID(), player, cost, Treasury.GOV_SALE, dev.neoplex.core.economy.Statement.Kind.BUY, taken, sample.getHoverName().getString());
        int queued = 0;
        for (ItemStack g : got) {
            Vintage.fresh(g, player.level());
            if (!player.getInventory().add(g) && !g.isEmpty()) {
                queued += g.getCount();
                CloudPickup.store(server, player.getUUID(), g);
            }
        }
        afterTrade(server, pool(id), -taken, cost);
        PriceHistory.bought(server, pool(id), taken);
        log(server, player.getGameProfile().getName() + " bought " + taken + " " + id + " for " + cost);
        dev.neoplex.core.building.Buildings.counterLog(server, counter, player.getGameProfile().getName() + " bought " + taken + " " + sample.getHoverName().getString() + " for " + Economies.fmt(cost));
        return Component.literal("Bought " + taken + " " + sample.getHoverName().getString() + " for " + Economies.fmt(cost)
                + (Vintage.ages(id) ? " (includes the aged-goods surcharge; it comes out fresh)" : food ? " (includes the food surcharge)" : "")
                + (queued > 0 ? " (" + queued + " sent to Ready for Pickup)." : "."));
    }

    /**
     * Finds the Create logistics network UUID linked to this counter/building:
     * checks within 2 blocks of the lectern, then within 2 blocks of any marked Stock container.
     */
    public static java.util.UUID findCreateNetwork(MinecraftServer server, PPData.Counter counter) {
        if (counter == null) return null;
        if (counter.pos != null && !counter.pos.isEmpty()) {
            ServerLevel lvl = level(server, counter.pos);
            if (lvl != null) {
                java.util.UUID id = dev.neoplex.core.compat.CreateMarketBridge.findNearbyStockNetwork(lvl, pos(counter.pos));
                if (id != null) return id;
            }
        }
        for (String key : stockKeys(counter)) {
            ServerLevel lvl = level(server, key);
            if (lvl != null) {
                java.util.UUID id = dev.neoplex.core.compat.CreateMarketBridge.findNearbyStockNetwork(lvl, pos(key));
                if (id != null) return id;
            }
        }
        return null;
    }

    /** Takes up to n of an item out of the vaults, then the counters' Stock. Returns what was taken (not merged). */
    public static List<ItemStack> extract(MinecraftServer server, String id, long n) {
        PPData d = PPData.get(server);
        List<String> order = new ArrayList<>(d.vaults);
        for (PPData.Counter c : d.counters.values()) if (!"bank".equals(c.kind)) for (String k : stockKeys(c)) if (!order.contains(k)) order.add(k);
        return extractFrom(server, order, id, n);
    }

    /** Takes up to n of an item out of the given storage, in order. */
    public static List<ItemStack> extractFrom(MinecraftServer server, List<String> keys, String id, long n) {
        List<ItemStack> out = new ArrayList<>();
        Set<IItemHandler> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        long left = n;
        String targetPool = pool(id);
        for (String k : keys) {
            IItemHandler h = handler(server, k);
            if (h == null || !seen.add(h)) continue;
            for (int i = 0; i < h.getSlots() && left > 0; i++) {
                ItemStack st = h.getStackInSlot(i);
                if (st.isEmpty() || !tradable(st) || !pool(PriceBook.id(st)).equals(targetPool)) continue;
                ItemStack ex = h.extractItem(i, (int) Math.min(left, st.getMaxStackSize()), false);
                if (ex.isEmpty()) continue;
                left -= ex.getCount();
                out.add(ex);
                i--; // the slot may still hold more
            }
            if (left <= 0) break;
        }
        return out;
    }

    /** Puts items straight into the vaults (farm tax goods). Returns how many went in; nothing if there's no room. */
    public static int depositToVaults(MinecraftServer server, ItemStack stack) {
        PPData d = PPData.get(server);
        Set<IItemHandler> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        ItemStack rest = stack.copy();
        for (String k : d.vaults) {
            IItemHandler h = handler(server, k);
            if (h == null || !seen.add(h)) continue;
            rest = ItemHandlerHelper.insertItemStacked(h, rest, false);
            if (rest.isEmpty()) break;
        }
        return stack.getCount() - rest.getCount();
    }

    /** Records stock leaving or entering by something other than a trade (shipping), so the theft audit stays right. */
    public static void stockMoved(MinecraftServer server, String id, long change) {
        String k = pool(id);
        PPData d = PPData.get(server);
        d.expectedStock.merge(k, change, Long::sum);
        d.setDirty();
        refresh(server);
        PriceHistory.note(server, k);
    }

    private static void afterTrade(MinecraftServer server, String id, long change, long money) {
        PPData d = PPData.get(server);
        d.expectedStock.merge(id, change, Long::sum);
        d.setDirty();
        refresh(server);
        PriceHistory.note(server, id);
        PriceHistory.addVolume(server, money);
    }

    // ---- Theft audit ----

    /**
     * Compares the stock the warehouse should hold (from its own sales and purchases) with what is really in the
     * vaults and the counters' Stock. A gap bigger than the tolerance three checks in a row is flagged for the court.
     * Returns the gaps found now.
     */
    public static Map<String, Long> audit(MinecraftServer server, boolean report) {
        PPData d = PPData.get(server);
        refresh(server);
        // Consolidate any non-canonical pooled member keys in expectedStock (e.g. after marketGroups config edits)
        for (String k : new ArrayList<>(d.expectedStock.keySet())) {
            String p = pool(k);
            if (!p.equals(k)) {
                long amt = d.expectedStock.remove(k);
                d.expectedStock.merge(p, amt, Long::sum);
                d.auditStrikes.remove(k);
            }
        }
        Map<String, Long> gaps = new HashMap<>();
        java.util.Set<String> ids = new java.util.HashSet<>(d.expectedStock.keySet());
        ids.addAll(stock.keySet());
        int tol = Config.AUDIT_TOLERANCE.get();
        for (String id : ids) {
            if (!traded(id)) { d.auditStrikes.remove(id); continue; } // no longer traded, so no longer counted
            long gap = stock(id) - d.expectedStock.getOrDefault(id, 0L);
            if (gap < 0) gap = Math.min(0, gap + Shipping.remaining(server, id)); // loaded for today's shipment, on its way to a dock
            if (gap != 0) gaps.put(id, gap);
            if (!report) continue; // a look at it isn't one of the hourly checks
            if (Math.abs(gap) > tol) {
                int strikes = d.auditStrikes.merge(id, 1, Integer::sum);
                if (strikes == 3) {
                    String msg = "[Audit] Warehouse stock of " + id + " is " + (gap < 0 ? "missing " + (-gap) : gap + " more than expected")
                            + " (expected " + d.expectedStock.getOrDefault(id, 0L) + ", counted " + stock(id) + ").";
                    log(server, msg);
                    NeoplexCore.LOGGER.warn(msg);
                    // admins read it in the server log (no chat)
                }
            } else {
                d.auditStrikes.remove(id);
            }
        }
        d.setDirty();
        return gaps;
    }

    /** Admin: accept the current stock as correct (e.g. after the government stocks the warehouse directly). */
    public static void acceptStock(MinecraftServer server) {
        PPData d = PPData.get(server);
        refresh(server);
        d.expectedStock.clear();
        d.expectedStock.putAll(stock);
        d.auditStrikes.clear();
        d.setDirty();
    }

    private static final ExecutorService LOG_IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "neoplexcore-court-log");
        t.setDaemon(true);
        return t;
    });
    private static Path logPath;
    private static BufferedWriter logWriter;

    /** Appends to the court log in the server folder off the server thread (every market sale, purchase and audit flag). */
    public static void log(MinecraftServer server, String line) {
        Path f = server.getServerDirectory().resolve("neoplexcore-court.log");
        String entry = LocalDateTime.now().withNano(0) + " " + line + System.lineSeparator();
        LOG_IO.execute(() -> writeLog(f, entry));
    }

    private static void writeLog(Path f, String entry) {
        try {
            if (!f.equals(logPath) || logWriter == null) {
                closeLog();
                logPath = f;
                logWriter = Files.newBufferedWriter(f, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            }
            logWriter.write(entry);
            logWriter.flush();
        } catch (Exception e) {
            closeLog();
            NeoplexCore.LOGGER.warn("Couldn't write the court log: {}", e.toString());
        }
    }

    private static void closeLog() {
        if (logWriter != null) {
            try { logWriter.close(); } catch (Exception ignored) {}
            logWriter = null;
        }
        logPath = null;
    }

    private Warehouse() {}

    /** Forgets this world's state when the server stops (one game run can open several worlds). */
    public static void resetForNewWorld() {
        try {
            LOG_IO.submit(Warehouse::closeLog).get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            NeoplexCore.LOGGER.warn("Timed out flushing the court log: {}", e.toString());
        }
        stock = Map.of();
        slotsUsed = 0;
        slotsTotal = 0;
        lastRefresh = -1;
        open = false;
        clearFilterCaches();
    }
}
