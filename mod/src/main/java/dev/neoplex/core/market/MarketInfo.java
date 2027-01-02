package dev.neoplex.core.market;

import dev.neoplex.core.data.PPData;
import dev.neoplex.core.rules.Series;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;

/** The All Items tab's numbers: both markets' lists, and one item's price, supply and demand over the last 7 days. */
final class MarketInfo {
    /** Points on the price and supply lines (one every two hours), and bars of demand (one every six). */
    static final int POINTS = 84, BARS = 28;

    static CompoundTag list() {
        CompoundTag t = new CompoundTag();
        ListTag types = new ListTag();
        for (MarketList.Type y : MarketList.Type.values()) types.add(StringTag.valueOf(y.title));
        t.put("types", types);
        for (String m : new String[] {MarketList.GOV, MarketList.FARM}) {
            ListTag l = new ListTag();
            for (MarketList.Entry e : MarketList.of(m)) {
                CompoundTag i = new CompoundTag();
                i.putString("id", e.id());
                i.putByte("t", (byte) e.type().ordinal());
                i.putFloat("p", (float) e.price());
                i.putByte("n", (byte) e.bundle());
                if (e.isGroup()) {
                    i.putString("g", e.group());
                    ListTag ms = new ListTag();
                    for (String mid : e.members()) ms.add(StringTag.valueOf(mid));
                    i.put("m", ms);
                }
                l.add(i);
            }
            t.put(m, l);
        }
        return t;
    }

    static CompoundTag item(MinecraftServer server, String id) {
        String pool = Warehouse.pool(id);
        String m = MarketList.market(pool);
        if (m == null) return null;
        CompoundTag t = new CompoundTag();
        t.putString("item", id);
        var grp = Warehouse.groupOf(pool);
        if (grp != null) {
            t.putString("g", grp.name());
            ListTag ms = new ListTag();
            for (String mid : grp.members()) ms.add(StringTag.valueOf(mid));
            t.put("m", ms);
        }
        t.putInt("bundle", MarketList.bundle(pool));
        boolean imported = Warehouse.importGood(pool);
        t.putFloat("price", (float) (imported ? Warehouse.importPrice(pool, 64) / 64.0 : Warehouse.price(pool)));
        t.putBoolean("imported", imported);
        if (imported) return t; // it never runs out and its price doesn't move
        int[] vintages = Vintage.listed(pool);
        if (vintages.length > 0) { t.putIntArray("vintages", vintages); t.putLongArray("pays", Vintage.pays(pool, vintages)); t.putString("about", Vintage.about()); }
        t.putLong("stock", Warehouse.stock(pool));
        t.putLong("normal", Math.max(1, Math.round(Warehouse.target(pool))));
        var hourly = PPData.get(server).hourly;
        t.put("prices", line(hourly.get(pool)));
        t.put("supply", line(hourly.get(PriceHistory.SUPPLY + pool)));
        Series d = hourly.get(PriceHistory.DEMAND + pool);
        long now = PriceHistory.hourNow(), week = 0;
        float[] bars = new float[BARS];
        int each = PriceHistory.HOURS_KEPT / BARS;
        if (d != null) for (int i = 0; i < d.size(); i++) {
            long back = now - d.bucket(i);
            if (back < 0 || back >= PriceHistory.HOURS_KEPT) continue;
            bars[BARS - 1 - (int) (back / each)] += (float) d.value(i);
            week += (long) d.value(i);
        }
        ListTag b = new ListTag();
        for (float f : bars) b.add(FloatTag.valueOf(f));
        t.put("demand", b);
        t.putLong("bought", week);
        return t;
    }

    /** The last 7 days as evenly spaced points; -1 before the first one known. */
    private static ListTag line(Series s) {
        ListTag l = new ListTag();
        if (s == null || s.size() == 0) return l;
        long now = PriceHistory.hourNow(), step = PriceHistory.HOURS_KEPT / POINTS;
        for (int i = 0; i < POINTS; i++) {
            long h = now - (POINTS - 1 - i) * step;
            l.add(FloatTag.valueOf(h < s.bucket(0) ? -1 : (float) s.at(h)));
        }
        return l;
    }

    private MarketInfo() {}
}
