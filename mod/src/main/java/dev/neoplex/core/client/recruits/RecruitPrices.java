package dev.neoplex.core.client.recruits;

import com.talhanation.recruits.client.ClientManager;
import dev.neoplex.core.client.CoinValues;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The Plex value of the prices Recruits shows as a number of coins. */
public final class RecruitPrices {
    private RecruitPrices() {}

    /** "128 Plex" for this many of the coin the server uses for recruits, or null if it isn't a coin or costs nothing. */
    public static String worth(int cost) {
        return cost <= 0 || ClientManager.currency == null ? null : CoinValues.worth(ClientManager.currency.copyWithCount(cost));
    }

    /** The coin's own tooltip while the mouse is on the coin drawn at x, y. */
    public static void tooltip(GuiGraphics g, int cost, int x, int y, int mouseX, int mouseY) {
        if (cost <= 0 || ClientManager.currency == null) return;
        if (mouseX < x || mouseY < y || mouseX >= x + 16 || mouseY >= y + 16) return;
        ItemStack price = ClientManager.currency.copyWithCount(cost);
        g.renderTooltip(Minecraft.getInstance().font, price, mouseX, mouseY);
    }

    /** The same tooltip, drawn by the open screen once it's done with everything else. */
    public static void tooltipLater(int cost) {
        Minecraft mc = Minecraft.getInstance();
        if (cost <= 0 || ClientManager.currency == null || mc.screen == null) return;
        ItemStack price = ClientManager.currency.copyWithCount(cost);
        mc.screen.setTooltipForNextRenderPass(Screen.getTooltipFromItem(mc, price).stream().map(Component::getVisualOrderText).toList());
    }
}
