package dev.neoplex.core.rules;

import dev.neoplex.core.Config;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.economy.Payments;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;

/** The government market buys raw goods at fixed prices from the config. It never buys food. */
public final class MarketService {

    public static Map<String, Long> prices() {
        Map<String, Long> m = new LinkedHashMap<>();
        for (String line : Config.MARKET_BUY_PRICES.get()) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            try {
                m.put(line.substring(0, eq).trim(), Long.parseLong(line.substring(eq + 1).trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return m;
    }

    /** Sells the held stack, or every matching item in the inventory when {@code all} is true. */
    public static Component sell(ServerPlayer player, boolean all) {
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) return Component.literal("Hold the item you want to sell.");
        if (held.has(DataComponents.FOOD)) return Component.literal("The government market doesn't buy food. Sell it to players.");
        String id = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
        if (!prices().containsKey(id)) return Component.literal("The government market doesn't buy " + id + ".");

        int count = 0;
        if (all) {
            var inv = player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                // Plain items only: named or enchanted copies are left alone.
                if (s.is(held.getItem()) && s.getComponentsPatch().isEmpty()) {
                    count += s.getCount();
                    inv.setItem(i, ItemStack.EMPTY);
                }
            }
        } else {
            count = held.getCount();
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        if (count == 0) return Component.literal("Nothing to sell.");
        long total = dev.neoplex.core.market.PriceBook.sellToGovernment(player.getServer(), id, count);
        long toBank = Payments.pay(player.getServer(), player.getUUID(), total);
        String msg = "Sold " + count + " " + id + " for " + Economies.fmt(total) + ".";
        if (toBank < total) msg += " " + Economies.fmt(total - toBank) + " went to your debt.";
        return Component.literal(msg);
    }

    private MarketService() {}
}
