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

/** Recruits' prices, and what stands for each kind of recruit. */
public final class RecruitPrices {
    private static final int ITEM = 16;

    private RecruitPrices() {}

    /** "128 Plex" for this many of the coin the server uses for recruits, or null if it isn't a coin or costs nothing. */
    public static String worth(int cost) {
        return cost <= 0 || ClientManager.currency == null ? null : CoinValues.worth(ClientManager.currency.copyWithCount(cost));
    }

    /** How wide the coin and its two lines of text are. */
    static int width(Font font, int cost) {
        String worth = worth(cost);
        return ITEM + 5 + Math.max(font.width("" + cost), worth == null ? 0 : font.width(worth));
    }

    /** The coin, how many of them, and under that what they're worth. 18 high. */
    static void price(GuiGraphics g, Font font, int cost, int x, int y, boolean soldOut) {
        if (cost <= 0 || ClientManager.currency == null) return;
        g.renderFakeItem(ClientManager.currency.copyWithCount(1), x, y + 1);
        String worth = worth(cost);
        g.drawString(font, "" + cost, x + ITEM + 5, worth == null ? y + 5 : y, soldOut ? PanelStyle.HINT : PanelStyle.INK, false);
        if (worth != null) g.drawString(font, worth, x + ITEM + 5, y + 10, soldOut ? PanelStyle.HINT : PanelStyle.MUTED, false);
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

    /** One line on what a kind of recruit is good at, or null for a kind we don't know. */
    static String about(ResourceLocation recruit) {
        return switch (recruit.getPath()) {
            case "recruit" -> "Sword and Shield, Steady in Any Fight";
            case "recruit_shieldman" -> "Tough, and Quick to Block Again";
            case "bowman" -> "Fast, Accurate Arrows From Afar";
            case "crossbowman" -> "Powerful Bolts at Long Range";
            case "horseman" -> "Charges and Scatters Enemies";
            case "nomad" -> "Circles Enemies and Shoots on Horseback";
            case "messenger" -> "Carries Messages, Treaties and Gifts";
            case "scout" -> "Spots Enemies and Reports Their Strength";
            case "captain" -> "Good With Sword and Shield";
            case "patrol_leader" -> "Leads a Group on Patrol";
            default -> null;
        };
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
