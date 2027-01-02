package dev.neoplex.core.market;

import dev.neoplex.core.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Vintage: wine (Vinery) and cheese (Meadow) gain a Vintage every few days. Aged goods sell for more at the farmer's market,
 * and aged cheese slices give an effect. Neither mod is required: everything here does nothing when they're missing.
 */
public final class Vintage {
    public static final String KEY = "neoplexVintage";

    private Vintage() {}

    // ---- Which items age ----

    private static List<? extends String> cheeseFrom;
    private static List<? extends String> cheeseEffectsKey;
    private static java.util.Set<net.minecraft.world.item.Item> cheeseItems = java.util.Set.of();

    private static java.util.Set<net.minecraft.world.item.Item> cheeseItems() {
        List<? extends String> c = Config.VINTAGE_CHEESE.get();
        List<? extends String> ef = Config.VINTAGE_CHEESE_EFFECTS.get();
        if (c != cheeseFrom || ef != cheeseEffectsKey) {
            java.util.Set<net.minecraft.world.item.Item> s = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (String id : c) addItem(s, id);
            for (String id : cheeseEffects().keySet()) addItem(s, id);
            cheeseItems = s;
            cheeseFrom = c;
            cheeseEffectsKey = ef;
        }
        return cheeseItems;
    }

    private static void addItem(java.util.Set<net.minecraft.world.item.Item> out, String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) out.add(BuiltInRegistries.ITEM.get(rl));
    }

    public static boolean cheese(ItemStack s) { return !s.isEmpty() && cheeseItems().contains(s.getItem()); }

    public static boolean cheese(String id) { return Config.VINTAGE_CHEESE.get().contains(id) || cheeseEffects().containsKey(id); }

    /** A wine whose age counts (it carries Vinery's year and isn't on the no-bonus list). */
    public static boolean wine(ItemStack s) {
        DataComponentType<?> t = wineYear();
        return t != null && s.has(t) && !Config.VINTAGE_NO_BONUS.get().contains(PriceBook.id(s));
    }

    /** Goods that can age, so the market charges the aged-goods surcharge when it sells them. */
    public static boolean ages(String id) {
        if (cheese(id)) return true;
        if (Config.VINTAGE_NO_BONUS.get().contains(id)) return false;
        return id.startsWith("vinery:") && drinkItem(id);
    }

    // ---- How old ----

    public static final long NONE = Long.MIN_VALUE;

    /** Days since the world began, on the clock that doesn't jump when players sleep (the one Vinery uses). */
    private static long today(Level level) {
        Level l = level.getServer() != null ? level.getServer().overworld() : level;
        return Math.floorDiv(l.getGameTime(), 24000L);
    }

    private static int days() { return Math.max(1, Config.VINTAGE_DAYS.get()); }

    /** The length of Vinery's year: the same as a Vintage in worlds with Neoplex rules on, otherwise the bottle's own. */
    public static int wineDays(int own) { return dev.neoplex.core.Gate.on && Config.SPEC.isLoaded() ? days() : own; }

    /** The day a cheese made now is stamped with: the first day of this Vintage, so cheese from the same Vintage stacks. */
    private static long stampDay(Level level) { return Math.floorDiv(today(level), days()) * days(); }

    private static int age(long made, Level level) { return (int) Math.max(0, Math.floorDiv(today(level) - made, days())); }

    /** This stack's Vintage (0 when fresh or when it doesn't age). */
    public static int of(ItemStack s, Level level) {
        if (s.isEmpty()) return 0;
        String id = PriceBook.id(s);
        if (cheese(id)) {
            CompoundTag t = tag(s);
            if (t == null || !t.contains(KEY)) return 0;
            return age(t.getLong(KEY), level);
        }
        if (!wine(s)) return 0;
        Integer days = (Integer) call("getWineAgeDays", new Class<?>[]{ItemStack.class, Level.class}, s, level);
        return days == null ? 0 : Math.max(0, days / Math.max(1, Config.VINTAGE_DAYS.get()));
    }

    /** Whether this very stack is getting older: cheese with its stamp, or a wine whose age counts. */
    public static boolean aging(ItemStack s) { return !s.isEmpty() && (cheese(PriceBook.id(s)) ? made(s) != NONE : wine(s)); }

    /** Minutes until this stack's next Vintage, at the game's full speed. */
    public static long minutesLeft(ItemStack s, Level level) {
        Level l = level.getServer() != null ? level.getServer().overworld() : level;
        long old = today(level) - made(s);
        if (!cheese(PriceBook.id(s))) {
            Integer days = (Integer) call("getWineAgeDays", new Class<?>[]{ItemStack.class, Level.class}, s, level);
            old = days == null ? 0 : days;
        }
        long ticks = (days() - Math.max(0, old) % days()) * 24000L - Math.floorMod(l.getGameTime(), 24000L);
        return Math.max(1, (ticks + 1199) / 1200);
    }

    /** The Vintage where the age bonus stops growing, or 0 when age pays nothing. */
    public static int top() { return dev.neoplex.core.rules.StockMath.topVintage(Config.VINTAGE_BONUS.get(), Config.VINTAGE_MAX_BONUS.get()); }

    /** What a Vintage is, from this server's settings, for the ? beside the prices. */
    public static String about() {
        String each = dev.neoplex.core.rules.StockMath.span(days() * 20L).toLowerCase(java.util.Locale.ROOT);
        return "Vintage\nWine and cheese gain a Vintage\nevery " + (each.equals("1 hour") ? "hour" : each) + " the server runs.\nEach one sells for " + percent(Config.VINTAGE_BONUS.get())
                + " more,\nup to " + percent(Config.VINTAGE_MAX_BONUS.get()) + ".";
    }

    private static String percent(double share) { return dev.neoplex.core.rules.StockMath.each(share * 100) + "%"; }

    /** Extra share of the sale price for this Vintage. */
    public static double bonus(int vintage) {
        return Math.min(Config.VINTAGE_MAX_BONUS.get(), vintage * Config.VINTAGE_BONUS.get());
    }

    /** The Vintages an item's prices are listed for, or none when its age pays nothing or the farmer's market isn't buying it. */
    public static int[] listed(String id) {
        if (!ages(id) || !MarketList.FARM.equals(MarketList.market(id)) || !Warehouse.bought(id) || Warehouse.sellQuote(id, MarketList.bundle(id)) < 1) return new int[0];
        return dev.neoplex.core.rules.StockMath.vintages(Config.VINTAGE_BONUS.get(), Config.VINTAGE_MAX_BONUS.get(), 6);
    }

    /** What a farmer's market pays now for one bundle at each of these Vintages, the same sums as a sale. */
    public static long[] pays(String id, int[] vintages) {
        long full = Warehouse.sellQuote(id, MarketList.bundle(id));
        return java.util.Arrays.stream(vintages).mapToLong(v -> full + bonusPay(full, bonus(v))).toArray();
    }

    /** What the market adds when it sells aged goods: always above the biggest age bonus, so aging bought goods never pays. */
    public static double buySurcharge() {
        return Math.max(Config.VINTAGE_BUY_SURCHARGE.get(), Config.VINTAGE_MAX_BONUS.get() + 0.05);
    }

    // ---- Cheese stamps ----

    private static CompoundTag tag(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d == null ? null : d.copyTag();
    }

    private static void write(ItemStack s, long made, Level level) {
        CompoundTag t = new CompoundTag();
        t.putLong(KEY, made);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        int v = age(made, level);
        s.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Vintage " + v)
                .withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GOLD)))));
    }

    /** Stamps unstamped cheese with this Vintage period and brings its "Vintage N" line up to date. */
    public static void touch(ItemStack s, Level level) {
        if (s.isEmpty() || !cheese(s)) return;
        CompoundTag t = tag(s);
        if (t != null && !t.contains(KEY)) return; // someone else's data: leave it alone
        long made = t == null ? stampDay(level) : t.getLong(KEY);
        String want = "Vintage " + age(made, level);
        ItemLore lore = s.get(DataComponents.LORE);
        if (t != null && lore != null && lore.lines().size() == 1 && lore.lines().get(0).getString().equals(want)) return;
        write(s, made, level);
    }

    /** The day a stack's cheese was stamped with, or NONE. */
    public static long made(ItemStack s) {
        CompoundTag t = tag(s);
        return t != null && t.contains(KEY) ? t.getLong(KEY) : NONE;
    }

    public static void stamp(ItemStack s, long made, Level level) {
        if (!s.isEmpty() && cheese(PriceBook.id(s))) write(s, made, level);
    }

    /** Whether the only data on this stack is its age (so the market still treats it as a plain item). */
    public static boolean onlyAge(ItemStack s) {
        DataComponentType<?> wy = wineYear();
        CompoundTag t = tag(s);
        boolean ours = t != null && t.contains(KEY);
        boolean plain = t == null || t.getAllKeys().stream().allMatch(k -> k.equals(KEY) || Config.PLAIN_DATA_KEYS.get().contains(k));
        for (var e : s.getComponentsPatch().entrySet()) {
            if (e.getValue().isEmpty()) return false;
            DataComponentType<?> type = e.getKey();
            if (type == wy) continue;
            if (type == DataComponents.CUSTOM_DATA && plain) continue;
            if (type == DataComponents.LORE && ours) continue;
            return false;
        }
        return true;
    }

    /** Goods the market sells come out fresh, so nobody buys old stock cheap and sells it straight back. */
    public static void fresh(ItemStack s, Level level) {
        if (s.isEmpty()) return;
        if (cheese(PriceBook.id(s))) { write(s, stampDay(level), level); return; }
        DataComponentType<?> wy = wineYear();
        if (wy != null && s.has(wy)) call("setWineYear", new Class<?>[]{ItemStack.class, Level.class}, s, level);
    }

    // ---- Placed cheese wheels (a block keeps no item data, so the mod remembers it) ----

    public static void placed(ServerPlayer p, BlockPos pos, String blockId) {
        if (!cheese(blockId)) return;
        long made = NONE;
        for (ItemStack h : List.of(p.getMainHandItem(), p.getOffhandItem()))
            if (PriceBook.id(h).equals(blockId)) { made = made(h); break; }
        if (made == NONE) made = stampDay(p.level());
        var d = dev.neoplex.core.data.PPData.get(p.getServer());
        CompoundTag t = d.extra.getCompound("cheesePlaced");
        t.putLong(Warehouse.key(p.level(), pos), made);
        d.extra.put("cheesePlaced", t);
        d.setDirty();
    }

    /** A slice cut from a placed wheel carries the wheel's age. */
    public static ItemStack fromPlaced(Level level, BlockPos pos, ItemStack slice) {
        if (!(level instanceof ServerLevel sl)) return slice;
        CompoundTag t = dev.neoplex.core.data.PPData.get(sl.getServer()).extra.getCompound("cheesePlaced");
        String k = Warehouse.key(level, pos);
        stamp(slice, t.contains(k) ? t.getLong(k) : stampDay(level), level);
        return slice;
    }

    /** A placed wheel broken back into an item keeps its age; the record goes. */
    public static void broken(ServerLevel level, BlockPos pos, java.util.Collection<net.minecraft.world.entity.item.ItemEntity> drops) {
        var d = dev.neoplex.core.data.PPData.get(level.getServer());
        CompoundTag t = d.extra.getCompound("cheesePlaced");
        String k = Warehouse.key(level, pos);
        if (!t.contains(k)) return;
        long made = t.getLong(k);
        for (var e : drops) { ItemStack s = e.getItem().copy(); stamp(s, made, level); e.setItem(s); }
        t.remove(k);
        d.extra.put("cheesePlaced", t);
        d.setDirty();
    }

    /** After a bite: a wheel that's gone leaves no record behind (eating the last slice removes the block without drops). */
    public static void afterBite(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel sl) || cheese(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString())) return;
        var d = dev.neoplex.core.data.PPData.get(sl.getServer());
        CompoundTag t = d.extra.getCompound("cheesePlaced");
        if (t.contains(Warehouse.key(level, pos))) { t.remove(Warehouse.key(level, pos)); d.extra.put("cheesePlaced", t); d.setDirty(); }
    }

    // ---- Crafting: shift-click hands out copies, so the crafter's next tick stamps fresh slices with the wheel's day ----

    private record Pending(long made, String id, int count, int unstampedBefore) {}
    private static final Map<java.util.UUID, Pending> PENDING = new HashMap<>();

    private static int unstamped(ServerPlayer p, String id) {
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && PriceBook.id(s).equals(id) && tag(s) == null) n += s.getCount();
        }
        return n;
    }

    /** Remembers a craft: only slices of this kind that reach the inventory right after it, at most the number crafted, take the wheel's day. */
    public static void crafted(ServerPlayer p, long made, ItemStack out) {
        if (made == NONE || out.isEmpty()) return;
        String id = PriceBook.id(out);
        Pending old = PENDING.get(p.getUUID());
        int count = out.getCount() + (old != null && old.id.equals(id) && old.made == made ? old.count : 0);
        int before = old != null && old.id.equals(id) && old.made == made ? old.unstampedBefore : unstamped(p, id);
        PENDING.put(p.getUUID(), new Pending(made, id, count, before));
    }

    public static void pending(ServerPlayer p) {
        if (PENDING.isEmpty()) return;
        Pending pd = PENDING.remove(p.getUUID());
        if (pd == null) return;
        int left = Math.min(pd.count, unstamped(p, pd.id) - pd.unstampedBefore);
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty() || !PriceBook.id(s).equals(pd.id) || tag(s) != null) continue;
            if (s.getCount() > left) { ItemStack part = s.split(left); stamp(part, pd.made, p.level()); if (!inv.add(part)) p.drop(part, false); left = 0; }
            else { left -= s.getCount(); stamp(s, pd.made, p.level()); }
        }
    }

    /** Admin tool: makes the held cheese this many days older. */
    public static boolean ageHeld(ServerPlayer p, int days) {
        ItemStack s = p.getMainHandItem();
        long made = made(s);
        if (made == NONE) return false;
        write(s, made - days, p.level());
        return true;
    }

    /** What the age bonus adds to a sale. Rounded down, so selling one at a time never earns more than selling a stack. */
    public static long bonusPay(long full, double bonus) {
        return dev.neoplex.core.rules.StockMath.agedBonus(full, bonus);
    }

    // ---- Eating aged cheese ----

    private static volatile List<? extends String> effectsFrom;
    private static volatile Map<String, String> effects = Map.of(); // replaced whole: tooltips read it while the server runs

    private static Map<String, String> cheeseEffects() {
        List<? extends String> list = Config.VINTAGE_CHEESE_EFFECTS.get();
        if (list != effectsFrom) {
            Map<String, String> m = new HashMap<>();
            for (String e : list) { int i = e.indexOf('='); if (i > 0) m.put(e.substring(0, i).trim(), e.substring(i + 1).trim()); }
            effects = m;
            effectsFrom = list;
        }
        return effects;
    }

    public static void eaten(LivingEntity who, ItemStack food) {
        if (!(who instanceof ServerPlayer p)) return;
        String effect = cheeseEffects().get(PriceBook.id(food));
        if (effect == null) return;
        int v = of(food, p.level());
        if (v <= 0) return;
        int minutes = Math.min(Config.VINTAGE_EFFECT_MAX_MINUTES.get(), v * Config.VINTAGE_EFFECT_MINUTES.get());
        var holder = BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.tryParse(effect));
        if (holder.isEmpty() || minutes <= 0) return;
        p.addEffect(new MobEffectInstance(holder.get(), minutes * 1200, 0));
    }

    // ---- Vinery, by reflection ----

    private static DataComponentType<?> wineYear;
    private static volatile boolean wineLooked;
    private static Class<?> wineYears;
    private static final Map<String, Boolean> DRINK = new java.util.concurrent.ConcurrentHashMap<>();

    private static DataComponentType<?> wineYear() {
        if (!wineLooked) {
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath("vinery", "wine_year");
            wineYear = BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(rl) ? BuiltInRegistries.DATA_COMPONENT_TYPE.get(rl) : null;
            try { wineYears = Class.forName("net.satisfy.vinery.core.wine.WineYears"); } catch (Throwable ignored) {}
            wineLooked = true;
        }
        return wineYear;
    }

    private static boolean drinkItem(String id) {
        return DRINK.computeIfAbsent(id, k -> {
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(k));
            for (Class<?> c = item.getClass(); c != null; c = c.getSuperclass())
                if (c.getName().equals("net.satisfy.vinery.core.item.DrinkBlockItem")) return true;
            return false;
        });
    }

    private static Object call(String name, Class<?>[] types, Object... args) {
        wineYear();
        if (wineYears == null) return null;
        try {
            Method m = wineYears.getMethod(name, types);
            return m.invoke(null, args);
        } catch (Throwable t) { return null; }
    }

    /** Words for a sale: " (Vintage 3, +30%)", or nothing. */
    public static String saleNote(int vintage) {
        if (vintage <= 0) return "";
        return " (Vintage " + vintage + ", +" + Math.round(bonus(vintage) * 100) + "%)";
    }

    public static void tickPlayer(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) touch(inv.getItem(i), p.level());
    }


    /** Forgets this world's state when the server stops (one game run can open several worlds). */
    public static void resetForNewWorld() {
        PENDING.clear();
        effectsFrom = null;
        effects = Map.of();
        cheeseFrom = null;
        cheeseEffectsKey = null;
        cheeseItems = java.util.Set.of();
        DRINK.clear();
    }
}
