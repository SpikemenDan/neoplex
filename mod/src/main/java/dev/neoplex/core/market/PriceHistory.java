package dev.neoplex.core.market;

import dev.neoplex.core.data.PPData;
import dev.neoplex.core.rules.Series;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;

/**
 * Keeps each traded item's value over time: hourly points for the last 7 days and one point per day forever.
 * The current hour's and day's point always hold the latest value. Two extra series describe the whole economy:
 * "neoplex:economy" (average price of traded items against their base values, 100 = at base) and
 * "neoplex:volume" (money that changed hands, summed per hour/day).
 */
public final class PriceHistory {
    public static final String ECONOMY = "neoplex:economy", VOLUME = "neoplex:volume", MONEY = "neoplex:money_";
    /** Per item: how much the warehouse held each hour (supply), and how much players bought in it (demand). Kept 7 days. */
    public static final String SUPPLY = "neoplex:supply/", DEMAND = "neoplex:demand/";
    public static final int HOURS_KEPT = 7 * 24;

    public static long hourNow() { return System.currentTimeMillis() / 3_600_000L; }
    public static long dayNow() { return System.currentTimeMillis() / 86_400_000L; }

    /** Records an item's current value (call after anything that changes it). */
    public static void note(MinecraftServer server, String itemId) {
        String key = special(itemId) ? itemId : Warehouse.pool(itemId);
        PPData d = PPData.get(server);
        put(d, key, PriceBook.unitValue(server, key));
        hour(d, SUPPLY + key).set(hourNow(), Warehouse.stock(key));
        put(d, ECONOMY, index(server));
    }

    /** Players bought n of an item at a market. */
    public static void bought(MinecraftServer server, String itemId, long n) {
        String key = special(itemId) ? itemId : Warehouse.pool(itemId);
        PPData d = PPData.get(server);
        hour(d, DEMAND + key).add(hourNow(), n);
        d.setDirty();
    }

    private static Series hour(PPData d, String key) {
        Series s = d.hourly.computeIfAbsent(key, k -> new Series());
        s.prune(hourNow() - HOURS_KEPT);
        return s;
    }

    public static void addVolume(MinecraftServer server, long money) {
        if (money <= 0) return;
        PPData d = PPData.get(server);
        d.hourly.computeIfAbsent(VOLUME, k -> new Series()).add(hourNow(), money);
        d.hourly.get(VOLUME).prune(hourNow() - HOURS_KEPT);
        d.daily.computeIfAbsent(VOLUME, k -> new Series()).add(dayNow(), money);
        d.setDirty();
    }

    /** Once a minute: at each new hour, carry every tracked item's value forward (government prices recover over time). */
    public static void tick(MinecraftServer server) {
        PPData d = PPData.get(server);
        long hour = hourNow();
        if (hour == d.lastHistoryHour) return;
        d.lastHistoryHour = hour;
        for (String id : new ArrayList<>(d.hourly.keySet())) {
            if (id.startsWith(SUPPLY) || id.startsWith(DEMAND)) { if (hour(d, id).size() == 0) d.hourly.remove(id); continue; }
            if (special(id)) continue;
            put(d, id, PriceBook.unitValue(server, id));
            hour(d, SUPPLY + id).set(hour, Warehouse.stock(id));
        }
        put(d, ECONOMY, index(server));
        recordMoney(server);
        Warehouse.audit(server, true);
        dev.neoplex.core.rules.PlacedBounties.expire(server);
        d.setDirty();
    }

    public static boolean special(String id) {
        return id.equals(VOLUME) || id.equals(ECONOMY) || id.startsWith(MONEY) || id.startsWith(SUPPLY) || id.startsWith(DEMAND);
    }

    /** Where money sits right now, for /chart money. */
    public static void recordMoney(MinecraftServer server) {
        PPData d = PPData.get(server);
        long[] m = dev.neoplex.core.economy.Treasury.positions(server);
        String[] names = {"treasury", "banks", "coins", "debt"};
        for (int i = 0; i < 4; i++) put(d, MONEY + names[i], m[i]);
    }

    public static double moneyNow(MinecraftServer server, String key) {
        long[] m = dev.neoplex.core.economy.Treasury.positions(server);
        return switch (key.substring(MONEY.length())) { case "banks" -> m[1]; case "coins" -> m[2]; case "debt" -> m[3]; default -> m[0]; };
    }

    /**
     * Price index: the government price of a fixed basket (config indexBasket) against base value, as a percentage.
     * Only basket items the warehouse actually stocks count, so an empty warehouse reads 100 rather than 200.
     */
    public static double index(MinecraftServer server) {
        double sum = 0;
        int n = 0;
        for (String id : dev.neoplex.core.Config.INDEX_BASKET.get()) {
            double base = BaseValues.of(id);
            if (base <= 0 || !Warehouse.traded(id) || Warehouse.stock(id) <= 0) continue;
            sum += PriceBook.unitValue(server, id) / base;
            n++;
        }
        return n == 0 ? 100 : 100 * sum / n;
    }

    /** Percentage change over the last 24 hours, or NaN if there's no history. */
    public static double change24h(MinecraftServer server, String id) {
        String key = special(id) ? id : Warehouse.pool(id);
        Series s = PPData.get(server).hourly.get(key);
        if (s == null || s.size() == 0) return Double.NaN;
        double then = s.at(hourNow() - 24);
        double now = key.equals(ECONOMY) ? index(server) : key.startsWith(MONEY) ? moneyNow(server, key) : PriceBook.unitValue(server, key);
        return then > 0 ? 100 * (now - then) / then : Double.NaN;
    }

    public static long volume24h(MinecraftServer server) {
        Series s = PPData.get(server).hourly.get(VOLUME);
        if (s == null) return 0;
        long hour = hourNow(), sum = 0;
        for (int i = 0; i < s.size(); i++) if (s.bucket(i) > hour - 24) sum += (long) s.value(i);
        return sum;
    }

    private static void put(PPData d, String id, double value) {
        if (value < 0 && !id.startsWith(MONEY)) return;
        Series h = d.hourly.computeIfAbsent(id, k -> new Series());
        h.set(hourNow(), value);
        h.prune(hourNow() - HOURS_KEPT);
        d.daily.computeIfAbsent(id, k -> new Series()).set(dayNow(), value);
        d.setDirty();
    }

    private PriceHistory() {}
}
