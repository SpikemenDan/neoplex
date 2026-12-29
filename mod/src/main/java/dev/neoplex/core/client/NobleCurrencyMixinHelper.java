package dev.neoplex.core.client;

import dev.neoplex.core.economy.NumismaticsEconomy;
import dev.neoplex.core.net.ClientStatus;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;

/** How many of Recruits' currency coin the purse is worth, so its own screens count the purse too. */
public final class NobleCurrencyMixinHelper {
    public static int purseIn(ItemStack currency) {
        var counts = ClientStatus.purse;
        if (counts == null || currency == null || currency.isEmpty()) return 0;
        Integer unit = NumismaticsEconomy.COINS.get(BuiltInRegistries.ITEM.getKey(currency.getItem()).toString());
        if (unit == null || unit <= 0) return 0;
        var ids = new ArrayList<>(NumismaticsEconomy.COINS.keySet());
        long total = 0;
        for (int i = 0; i < ids.size() && i < counts.size(); i++) total += counts.get(i) * NumismaticsEconomy.COINS.get(ids.get(i));
        return (int) Math.min(Integer.MAX_VALUE, total / unit);
    }

    private NobleCurrencyMixinHelper() {}
}
