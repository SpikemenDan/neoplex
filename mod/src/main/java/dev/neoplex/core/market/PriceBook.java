package dev.neoplex.core.market;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/** The one market price: the government price, which comes only from warehouse stock (see {@link Warehouse}). */
public final class PriceBook {

    public static String id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }

    /** Government price of one unit right now. */
    public static double unitValue(MinecraftServer server, String itemId) {
        return Warehouse.price(itemId);
    }

    public static String fmtUnit(double v) {
        if (v < 0) return "no price yet";
        return dev.neoplex.core.rules.StockMath.each(v);
    }

    private PriceBook() {}
}
