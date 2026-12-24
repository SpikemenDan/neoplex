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

    private static long period(Level level) {
        Level l = level.getServer() != null ? level.getServer().overworld() : level;
        return l.getDayTime() / 24000L / Math.max(1, Config.VINTAGE_DAYS.get());
    }

    /** This stack's Vintage (0 when fresh or when it doesn't age). */
    public static int of(ItemStack s, Level level) {
        if (s.isEmpty()) return 0;
        String id = PriceBook.id(s);
        if (cheese(id)) {
            CompoundTag t = tag(s);
            if (t == null || !t.contains(KEY)) return 0;
            return (int) Math.max(0, period(level) - t.getLong(KEY));
        }
        if (!wine(s)) return 0;
        Integer days = (Integer) call("getWineAgeDays", new Class<?>[]{ItemStack.class, Level.class}, s, level);
        return days == null ? 0 : Math.max(0, days / Math.max(1, Config.VINTAGE_DAYS.get()));
    }

    /** Extra share of the sale price for this Vintage. */
    public static double bonus(int vintage) {
        return Math.min(Config.VINTAGE_MAX_BONUS.get(), vintage * Config.VINTAGE_BONUS.get());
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
        int v = (int) Math.max(0, period(level) - made);
        s.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Vintage " + v)
                .withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GOLD)))));
    }

    /** Stamps unstamped cheese with this Vintage period and brings its "Vintage N" line up to date. */
    public static void touch(ItemStack s, Level level) {
        if (s.isEmpty() || !cheese(PriceBook.id(s))) return;
        CompoundTag t = tag(s);
        if (t != null && !t.contains(KEY)) return; // someone else's data: leave it alone
        long made = t == null ? period(level) : t.getLong(KEY);
        String want = "Vintage " + Math.max(0, period(level) - made);
        ItemLore lore = s.get(DataComponents.LORE);
        if (t != null && lore != null && lore.lines().size() == 1 && lore.lines().get(0).getString().equals(want)) return;
        write(s, made, level);
    }

    /** The stamp period of a stack, or -1. */
    public static long made(ItemStack s) {
        CompoundTag t = tag(s);
        return t != null && t.contains(KEY) ? t.getLong(KEY) : -1;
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
        if (cheese(PriceBook.id(s))) { write(s, period(level), level); return; }
        DataComponentType<?> wy = wineYear();
        if (wy != null && s.has(wy)) call("setWineYear", new Class<?>[]{ItemStack.class, Level.class}, s, level);
    }

    // ---- Placed cheese wheels (a block keeps no item data, so the mod remembers it) ----

    public static void placed(ServerPlayer p, BlockPos pos, String blockId) {
        if (!cheese(blockId)) return;
        long made = -1;
        for (ItemStack h : List.of(p.getMainHandItem(), p.getOffhandItem()))
            if (PriceBook.id(h).equals(blockId)) { made = made(h); break; }
        if (made < 0) made = period(p.level());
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
        stamp(slice, t.contains(k) ? t.getLong(k) : period(level), level);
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

    // ---- Eating aged cheese ----

    private static List<? extends String> effectsFrom;
    private static final Map<String, String> EFFECTS = new HashMap<>();

    private static Map<String, String> cheeseEffects() {
        List<? extends String> list = Config.VINTAGE_CHEESE_EFFECTS.get();
        if (list != effectsFrom) {
            EFFECTS.clear();
            for (String e : list) { int i = e.indexOf('='); if (i > 0) EFFECTS.put(e.substring(0, i).trim(), e.substring(i + 1).trim()); }
            effectsFrom = list;
        }
        return EFFECTS;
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
    private static boolean wineLooked;
    private static Class<?> wineYears;
    private static final Map<String, Boolean> DRINK = new HashMap<>();

    private static DataComponentType<?> wineYear() {
        if (!wineLooked) {
            wineLooked = true;
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath("vinery", "wine_year");
            wineYear = BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(rl) ? BuiltInRegistries.DATA_COMPONENT_TYPE.get(rl) : null;
            try { wineYears = Class.forName("net.satisfy.vinery.core.wine.WineYears"); } catch (Throwable ignored) {}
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

}
