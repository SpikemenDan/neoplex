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
    public static final String ECONOMY = "neoplex:economy", VOLUME = "neoplex:volume";
    public static final int HOURS_KEPT = 7 * 24;

    public static long hourNow() { return System.currentTimeMillis() / 3_600_000L; }
    public static long dayNow() { return System.currentTimeMillis() / 86_400_000L; }

    /** Records an item's current value (call after anything that changes it). */
    public static void note(MinecraftServer server, String itemId) {
        PPData d = PPData.get(server);
        put(d, itemId, PriceBook.unitValue(server, itemId));
        put(d, ECONOMY, index(server));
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
            if (id.equals(VOLUME) || id.equals(ECONOMY)) continue;
            put(d, id, PriceBook.unitValue(server, id));
        }
        put(d, ECONOMY, index(server));
        d.setDirty();
    }

    /** Average of value / base value over every traded item, as a percentage. 100 when nothing has traded. */
    public static double index(MinecraftServer server) {
        PPData d = PPData.get(server);
        double sum = 0;
        int n = 0;
        for (String id : d.hourly.keySet()) {
            if (id.equals(VOLUME) || id.equals(ECONOMY)) continue;
            double base = BaseValues.of(id);
            if (base <= 0) continue;
            sum += PriceBook.unitValue(server, id) / base;
            n++;
        }
        return n == 0 ? 100 : 100 * sum / n;
    }

    /** Percentage change over the last 24 hours, or NaN if there's no history. */
    public static double change24h(MinecraftServer server, String id) {
        Series s = PPData.get(server).hourly.get(id);
        if (s == null || s.size() == 0) return Double.NaN;
        double then = s.at(hourNow() - 24);
        double now = id.equals(ECONOMY) ? index(server) : PriceBook.unitValue(server, id);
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
        if (value < 0) return;
        Series h = d.hourly.computeIfAbsent(id, k -> new Series());
        h.set(hourNow(), value);
        h.prune(hourNow() - HOURS_KEPT);
        d.daily.computeIfAbsent(id, k -> new Series()).set(dayNow(), value);
        d.setDirty();
    }

    private PriceHistory() {}
}
