package dev.neoplex.core.client.recruits;

import com.talhanation.recruits.client.ClientManager;
import dev.neoplex.core.client.CoinValues;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Recruits' prices, drawn like a villager's trade: the coins, their value in Plex, an arrow and what you get. */
public final class RecruitPrices {
    private static final ResourceLocation ARROW = ResourceLocation.withDefaultNamespace("container/villager/trade_arrow"),
            NO_ARROW = ResourceLocation.withDefaultNamespace("container/villager/trade_arrow_out_of_stock");
    private static final int ITEM = 16, GAP = 6, ARROW_WIDTH = 10, ARROW_HEIGHT = 9;

    private RecruitPrices() {}

    /** "128 Plex" for this many of the coin the server uses for recruits, or null if it isn't a coin or costs nothing. */
    public static String worth(int cost) {
        return cost <= 0 || ClientManager.currency == null ? null : CoinValues.worth(ClientManager.currency.copyWithCount(cost));
    }

    /** How wide trade() draws. */
    static int width(Font font, int cost, boolean showWorth) {
        String worth = showWorth ? worth(cost) : null;
        return ITEM + (worth == null ? 0 : GAP + font.width(worth)) + GAP + ARROW_WIDTH + GAP + ITEM;
    }

    /** The coins, their value, an arrow and an item that stands for the recruit (null leaves its place empty), 16 high. */
    static void trade(GuiGraphics g, Font font, int cost, boolean showWorth, ItemStack icon, boolean soldOut, int x, int y) {
        if (cost > 0 && ClientManager.currency != null) {
            ItemStack price = ClientManager.currency.copyWithCount(cost);
            g.renderFakeItem(price, x, y);
            g.renderItemDecorations(font, price, x, y);
        }
        x += ITEM + GAP;
        String worth = showWorth ? worth(cost) : null;
        if (worth != null) {
            g.drawString(font, worth, x, y + 4, soldOut ? RecruitsLook.DIM : 0xFFFFFFFF, false);
            x += font.width(worth) + GAP;
        }
        g.blitSprite(soldOut ? NO_ARROW : ARROW, x, y + 4, ARROW_WIDTH, ARROW_HEIGHT);
        if (icon != null) g.renderFakeItem(icon, x + ARROW_WIDTH + GAP, y);
    }

    /** What a kind of recruit fights or works with. */
    static ItemStack icon(ResourceLocation recruit) {
        Item item = switch (recruit.getPath()) {
            case "recruit" -> Items.IRON_SWORD;
            case "recruit_shieldman" -> Items.SHIELD;
            case "bowman" -> Items.BOW;
            case "crossbowman" -> Items.CROSSBOW;
            case "horseman" -> Items.IRON_HORSE_ARMOR;
            case "nomad" -> Items.LEATHER_HORSE_ARMOR;
            case "messenger" -> Items.WRITABLE_BOOK;
            case "scout" -> Items.SPYGLASS;
            case "captain" -> Items.OAK_BOAT;
            case "patrol_leader" -> Items.GOAT_HORN;
            case "siege_engineer" -> Items.ANVIL;
            default -> Items.IRON_HELMET;
        };
        return new ItemStack(item);
    }

    static boolean over(int x, int y, int mouseX, int mouseY) {
        return mouseX >= x && mouseY >= y && mouseX < x + ITEM && mouseY < y + ITEM;
    }

    /** The coin's own tooltip while the mouse is on the coin drawn at x, y. */
    public static void tooltip(GuiGraphics g, int cost, int x, int y, int mouseX, int mouseY) {
        if (cost > 0 && ClientManager.currency != null && over(x, y, mouseX, mouseY))
            g.renderTooltip(Minecraft.getInstance().font, ClientManager.currency.copyWithCount(cost), mouseX, mouseY);
    }

    /** The same tooltip, drawn by the open screen once it's done with everything else. */
    static void tooltipLater(int cost) {
        Minecraft mc = Minecraft.getInstance();
        if (cost <= 0 || ClientManager.currency == null || mc.screen == null) return;
        ItemStack price = ClientManager.currency.copyWithCount(cost);
        mc.screen.setTooltipForNextRenderPass(Screen.getTooltipFromItem(mc, price).stream().map(Component::getVisualOrderText).toList());
    }
}
