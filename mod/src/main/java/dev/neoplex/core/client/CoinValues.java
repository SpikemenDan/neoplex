package dev.neoplex.core.client;

import dev.neoplex.core.Config;
import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.economy.Economies;
import dev.neoplex.core.rules.PlexSign;
import dev.neoplex.core.economy.NumismaticsEconomy;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** What Numismatics' coins are worth in Plex, for tooltips and price labels on the player's side. */
@EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
public final class CoinValues {
    private CoinValues() {}

    /** The value of one coin of this kind, or 0 if it isn't a coin. */
    public static int each(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals("numismatics") || !ModList.get().isLoaded("numismatics")) return 0;
        return NumismaticsEconomy.COINS.getOrDefault(id.toString(), 0);
    }

    /** "128 Plex" for a stack of coins, or null if it isn't one. */
    public static String worth(ItemStack stack) {
        int each = each(stack);
        return each == 0 ? null : money((long) each * stack.getCount());
    }

    private static String raw(long amount) {
        // The currency's name is a server setting, so it isn't known outside a world.
        return Config.SPEC.isLoaded() ? Economies.fmt(amount) : String.format("%,d Plex", amount);
    }

    private static String money(long amount) {
        return PlexSign.in(raw(amount));
    }

    /** Swaps Numismatics' "Value: 2 Bevels (16¤)" for the value in Plex, and adds the whole stack's. */
    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent e) {
        int each = each(e.getItemStack());
        if (each == 0) return;
        var lines = e.getToolTip();
        lines.removeIf(l -> l.getContents() instanceof TranslatableContents t && t.getKey().startsWith("item.numismatics.coin.tooltip.value"));
        int count = e.getItemStack().getCount(), at = Math.min(1, lines.size());
        if (count > 1) lines.add(at, Component.literal(money((long) each * count) + " for All " + count).withStyle(ChatFormatting.GRAY));
        lines.add(at, Component.literal("Worth " + PlexSign.labeled(raw(each)) + (count > 1 ? " Each" : "")).withStyle(s -> s.withColor(0xFF8559)));
    }
}
