package dev.neoplex.core.market;

import dev.neoplex.core.Config;
import dev.neoplex.core.Theme;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.data.PlayerRecord;
import dev.neoplex.core.data.Status;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Treasury;
import dev.neoplex.core.rules.EconMath;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Once a day: counts active players, sets how much
 * stock counts as normal, moves the Mainland rate.
 */
public final class EconomyDaily {

    private static CompoundTag root(MinecraftServer server) {
        PPData d = PPData.get(server);
        if (!d.extra.contains("econ")) {
            CompoundTag t = new CompoundTag();
            t.putLong("start", PriceHistory.dayNow());
            t.putDouble("level", 1.0);
            t.putDouble("stock", 1.0);
            t.putDouble("mainland", 1.0);
            d.extra.put("econ", t);
            d.setDirty();
        }
        return d.extra.getCompound("econ");
    }

    /** One multiplier on every market price. */
    /** Multiplier on each item's target supply, from how many players are active. */
    public static double stockFactor(MinecraftServer server) { return root(server).getDouble("stock"); }
    /** Multiplier on what the Mainland pays for shipments. */
    public static double mainlandRate(MinecraftServer server) { return root(server).getDouble("mainland"); }
    public static int activePlayers(MinecraftServer server) { return root(server).getInt("active"); }

    public static void tick(MinecraftServer server) {
        CompoundTag r = root(server);
        long today = PriceHistory.dayNow();
        if (r.contains("day") && r.getLong("day") == today) return;
        boolean first = !r.contains("day");
        r.putLong("day", today);
        PPData.get(server).setDirty();
        if (first) { countActive(server, today); return; }
        newDay(server, today);
    }

    public static boolean activeFor(PlayerRecord rec, long today) {
        return rec.status == Status.PROTECTED && rec.activeLastDays(today, 7) >= Config.ACTIVE_MIN_HOURS.get() * 60;
    }

    /** Counts active players (market prices depend only on base value and stock; there is no price level). */
    private static int countActive(MinecraftServer server, long today) {
        PPData d = PPData.get(server);
        int n = 0;
        for (Map.Entry<UUID, PlayerRecord> e : d.players.entrySet()) if (activeFor(e.getValue(), today)) n++;
        root(server).putInt("active", n);
        d.setDirty();
        return n;
    }

    /** The day change, now (admin and tests). */
    public static String newDay(MinecraftServer server, long today) {
        CompoundTag r = root(server);
        int active = countActive(server, today);
        r.putDouble("stock", EconMath.clamp(active / Config.NORMAL_STOCK_PLAYERS.get(), Config.NORMAL_STOCK_MIN.get(), Config.NORMAL_STOCK_MAX.get()));
        double mainland = EconMath.step(r.getDouble("mainland"), EconMath.mainlandTarget(Treasury.savingsLimit(server), Treasury.balance(server)),
                Config.MAINLAND_RATE_DAILY.get(), 1.0, Config.MAINLAND_RATE_MAX.get());
        r.putDouble("mainland", mainland);
        PPData.get(server).setDirty();
        Warehouse.refresh(server);
        return String.format(Locale.ROOT, "Active players %d, normal stock x%.2f, %s rate %.2f.",
                active, r.getDouble("stock"), Config.MAINLAND_NAME.get(), mainland);
    }

    public static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    public static String describe(MinecraftServer server) {
        return String.format(Locale.ROOT, "Normal stock x%.2f (%d active players). %s rate %.2f. Treasury %s of a %s savings limit.",
                stockFactor(server), activePlayers(server), cap(Config.MAINLAND_NAME.get()), mainlandRate(server),
                Economies.fmt(Treasury.balance(server)), Economies.fmt(Treasury.savingsLimit(server)));
    }

    private EconomyDaily() {}
}
