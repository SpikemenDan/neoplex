package dev.neoplex.core.compat;

import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Purse;
import net.minecraft.core.registries.BuiltInRegistries;

/** Villager Recruits' currency coin. Only used from the Recruits mixins, so only loaded with that mod. */
public final class RecruitsCoins {
    /** What one of Recruits' currency items is worth, or 0 when it isn't one of our coins (or the rules are off). */
    public static long unit() {
        if (!dev.neoplex.core.Gate.on || !Purse.enabled()) return 0;
        var cur = com.talhanation.recruits.FactionEvents.getCurrency();
        if (cur == null || cur.isEmpty()) return 0;
        Integer v = Economies.coins().get(BuiltInRegistries.ITEM.getKey(cur.getItem()).toString());
        return v == null ? 0 : v;
    }

    private RecruitsCoins() {}
}
