package dev.neoplex.core.client;

import dev.neoplex.core.Config;
import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.market.Vintage;
import dev.neoplex.core.rules.StockMath;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.List;
import java.util.Set;

/**
 * How old wine and cheese are, under their name: "Vintage 2" and "Next in 50 Minutes". It's worked out here each time, not
 * kept on the item, so bottles still stack. It stands in for Vinery's own lines and the one stored on cheese.
 */
@EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
public final class VintageTooltip {
    private static final Set<String> VINERY = Set.of("tooltip.vinery.age", "tooltip.vinery.next_upgrade", "hud.vinery.wine.fully_aged");
    private static final java.util.regex.Pattern VINTAGE_LINE = java.util.regex.Pattern.compile("Vintage \\d+");

    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent e) {
        var level = Minecraft.getInstance().level;
        if (level == null || !Config.SPEC.isLoaded() || e.getToolTip().isEmpty()) return;
        var stack = e.getItemStack();
        List<Component> lines = e.getToolTip();
        for (int i = lines.size() - 1; i > 0; i--) {
            if (!(lines.get(i).getContents() instanceof TranslatableContents t) || !VINERY.contains(t.getKey())) continue;
            lines.remove(i);
            if (i > 1 && lines.get(i - 1).getString().isEmpty()) lines.remove(--i); // the gap above it
        }
        if (!Vintage.aging(stack)) return;
        if (Vintage.made(stack) != Vintage.NONE) for (int i = 1; i < lines.size(); i++) if (VINTAGE_LINE.matcher(lines.get(i).getString()).matches()) { lines.remove(i); break; }
        int now = Vintage.of(stack, level), top = Vintage.top();
        String left = StockMath.span(Vintage.minutesLeft(stack, level));
        lines.add(1, Component.literal(now == 0 ? "Fresh" : "Vintage " + now).withStyle(ChatFormatting.GOLD));
        lines.add(2, Component.literal(top > 0 && now >= top ? "Fully Aged" : (now == 0 ? "Vintage 1 in " : "Next in ") + left).withStyle(ChatFormatting.GRAY));
    }

    private VintageTooltip() {}
}
