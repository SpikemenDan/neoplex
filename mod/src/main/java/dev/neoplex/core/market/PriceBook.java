package dev.neoplex.core.market;

import dev.neoplex.core.Config;
import dev.neoplex.core.data.PPData;
import dev.neoplex.core.rules.MarketMath;
import dev.neoplex.core.rules.MarketService;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/**
 * Market values. An item's value is what players have recently paid for it (learned from trades of items for
 * money); until players have traded it, the government market price is used. The government's own buy price
 * drops as an item is sold to it and recovers over time.
 */
public final class PriceBook {

    public static String id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }

    /** Estimated value of one unit: recent player prices, else the government's current price, else the base value. */
    public static double unitValue(MinecraftServer server, String itemId) {
        double[] p = PPData.get(server).playerPrices.get(itemId);
        if (p != null && p[1] >= 1) return p[0];
        double gov = governmentUnitPrice(server, itemId);
        return gov >= 0 ? gov : BaseValues.of(itemId);
    }

    public static int samples(MinecraftServer server, String itemId) {
        double[] p = PPData.get(server).playerPrices.get(itemId);
        return p == null ? 0 : (int) p[1];
    }

    /** Learns from a completed trade where one side paid only money for a single kind of item. */
    public static void recordTrade(MinecraftServer server, String itemId, int count, long money) {
        if (count <= 0 || money <= 0) return;
        PPData d = PPData.get(server);
        double unit = (double) money / count;
        double[] p = d.playerPrices.get(itemId);
        if (p == null) p = new double[]{0, 0, 0};
        p[0] = MarketMath.ema(p[0], unit, Config.PRICE_SMOOTHING.get(), p[1] < 1);
        p[1] += 1;
        p[2] = System.currentTimeMillis();
        d.playerPrices.put(itemId, p);
        d.setDirty();
        PriceHistory.note(server, itemId);
    }

    // ---- Government market ----

    private static double pressure(MinecraftServer server, String itemId) {
        double[] p = PPData.get(server).marketPressure.get(itemId);
        if (p == null) return 0;
        double hours = (System.currentTimeMillis() - p[1]) / 3_600_000.0;
        return MarketMath.decay(p[0], hours, Config.MARKET_RECOVERY_HOURS.get());
    }

    /** Current government unit price, or -1 if the government doesn't buy it. */
    public static double governmentUnitPrice(MinecraftServer server, String itemId) {
        Long base = MarketService.prices().get(itemId);
        if (base == null) return -1;
        return MarketMath.unitPrice(base, pressure(server, itemId), Config.MARKET_ELASTICITY.get(), Config.MARKET_FLOOR.get());
    }

    /** Sells n units to the government: returns the payout and adds the sales pressure. */
    public static long sellToGovernment(MinecraftServer server, String itemId, int n) {
        Long base = MarketService.prices().get(itemId);
        if (base == null || n <= 0) return 0;
        double pr = pressure(server, itemId);
        long pay = MarketMath.payout(base, pr, n, Config.MARKET_ELASTICITY.get(), Config.MARKET_FLOOR.get());
        PPData d = PPData.get(server);
        d.marketPressure.put(itemId, new double[]{pr + n, System.currentTimeMillis()});
        d.setDirty();
        PriceHistory.note(server, itemId);
        PriceHistory.addVolume(server, pay);
        return pay;
    }

    public static String fmtUnit(double v) {
        if (v < 0) return "no price yet";
        if (v < 1) return String.format("%.2f", v);
        return v >= 10 ? String.format("%,.0f", v) : String.format("%.1f", v);
    }

    private PriceBook() {}
}
