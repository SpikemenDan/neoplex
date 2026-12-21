package dev.neoplex.core.gov;

import dev.neoplex.core.Config;
import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.market.PriceHistory;
import dev.neoplex.core.rules.Series;
import dev.neoplex.core.rules.VoteMath;
import net.minecraft.server.MinecraftServer;

import java.lang.reflect.Field;
import java.util.Locale;

/**
 * Once a day: moves the pay factor toward the 7-day average of the price index (at most 5% a day), which scales
 * government wages and Villager Recruits' hire and upkeep costs. So when prices rise, pay rises with them.
 */
public final class PriceIndex {

    public static double average(MinecraftServer server) {
        Series s = PPData.get(server).daily.get(PriceHistory.ECONOMY);
        long today = PriceHistory.dayNow();
        int days = Config.INDEX_AVERAGE_DAYS.get();
        double sum = 0;
        int n = 0;
        if (s != null) for (int i = 0; i < s.size(); i++) if (s.bucket(i) > today - days) { sum += s.value(i); n++; }
        return n == 0 ? PriceHistory.index(server) : sum / n;
    }

    public static void tick(MinecraftServer server) {
        PPData d = PPData.get(server);
        long today = PriceHistory.dayNow();
        if (d.lastIndexDay == today) return;
        boolean first = d.lastIndexDay == 0;
        d.lastIndexDay = today;
        if (!first) d.payFactor = VoteMath.nextPayFactor(d.payFactor, average(server), Config.PAY_MAX_DAILY_CHANGE.get());
        d.setDirty();
        applyRecruits(server);
    }

    /** Sets Recruits' cost settings to base x pay factor. Returns how many were set (0 if Recruits isn't installed). */
    public static int applyRecruits(MinecraftServer server) {
        double f = PPData.get(server).payFactor;
        int set = 0;
        try {
            Class<?> c = Class.forName("com.talhanation.recruits.config.RecruitsServerConfig");
            for (String entry : Config.RECRUITS_BASE_COSTS.get()) {
                String[] kv = entry.split("=");
                if (kv.length != 2) continue;
                Field fl = c.getField(kv[0].trim());
                Object v = fl.get(null);
                if (v instanceof net.neoforged.neoforge.common.ModConfigSpec.IntValue iv) {
                    int want = Math.max(1, (int) Math.round(Integer.parseInt(kv[1].trim()) * f));
                    if (iv.get() != want) iv.set(want);
                    set++;
                }
            }
        } catch (ClassNotFoundException e) {
            return 0;
        } catch (Exception e) {
            NeoplexCore.LOGGER.warn("Couldn't scale Recruits costs: {}", e.toString());
        }
        return set;
    }

    public static String describe(MinecraftServer server) {
        PPData d = PPData.get(server);
        return String.format(Locale.ROOT, "Price index %.0f now, %.0f over %d days. Pay factor %.2f (wage %s an hour).",
                PriceHistory.index(server), average(server), Config.INDEX_AVERAGE_DAYS.get(), d.payFactor,
                dev.neoplex.core.economy.Economies.fmt(Government.wageNow(server)));
    }

    private PriceIndex() {}
}
