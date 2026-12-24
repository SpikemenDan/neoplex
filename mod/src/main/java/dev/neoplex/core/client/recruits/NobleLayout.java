package dev.neoplex.core.client.recruits;

import com.talhanation.recruits.client.ClientManager;
import com.talhanation.recruits.client.gui.component.RecruitsMultiLineEditBox;
import com.talhanation.recruits.entities.VillagerNobleEntity;
import com.talhanation.recruits.world.RecruitsHireTrade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/** The noble's screen: its offers as a list of trades on the left, the picked recruit on the right. */
public final class NobleLayout {
    public static final int ROW = 38; // a row is 4 lower than this, the rest is the gap between rows
    private static final int PAD = 10, TOP = 22, BUTTONS = 108, TEXT = 138;

    /** The offer shown on the right. The mod forgets which row is picked every tick, so this marks it instead. */
    private static ResourceLocation picked;
    private static LivingEntity model;
    private static ResourceLocation modelOf;

    private static int height;

    private NobleLayout() {}

    /** Taller where there's room, so the text about a recruit fits without scrolling. */
    public static int height(int screenHeight) { return height = Mth.clamp(screenHeight - 28, 212, 242); }

    public static int width(int screenWidth) { return Math.min(screenWidth - 10, 416); }

    private static int list(int width) { return Math.max(168, Math.min(206, width / 2)); }

    /** Runs after the mod has made its widgets. The message box is a new one, because its text can't be rewrapped. */
    public static void apply(int left, int top, int width, AbstractWidget offers, AbstractWidget hire, AbstractWidget group, AbstractWidget inventory) {
        int list = list(width), x = left + list + 2 * PAD, w = width - list - 3 * PAD, half = (w - 6) / 2;
        place(offers, left + PAD, top + TOP, list, height - TOP - PAD);
        place(group, x + 1, top + BUTTONS, half - 2, 20);
        place(hire, x + w - half, top + BUTTONS - 1, half, 22);
        hire.setMessage(Component.literal("Hire"));
        if (inventory != null) place(inventory, left + PAD + list - 60, top + 4, 60, 15);
    }

    public static RecruitsMultiLineEditBox text(int left, int top, int width) {
        int list = list(width);
        return new RecruitsMultiLineEditBox(Minecraft.getInstance().font, left + list + 2 * PAD, top + TEXT, width - list - 3 * PAD,
                height - TEXT - PAD, Component.empty(), Component.empty());
    }

    private static void place(AbstractWidget w, int x, int y, int width, int height) {
        w.setX(x);
        w.setY(y);
        w.setWidth(width);
        w.setHeight(height);
    }

    public static void draw(GuiGraphics g, VillagerNobleEntity noble, RecruitsHireTrade trade, int villagers, int left, int top, int width, int mouseX, int mouseY) {
        Font font = Minecraft.getInstance().font;
        int list = list(width), x = left + list + 2 * PAD, w = width - list - 3 * PAD;
        picked = trade == null ? null : trade.resourceLocation;
        RecruitsLook.box(g, left, top, width, height, RecruitsLook.PANEL, RecruitsLook.EDGE);
        g.drawString(font, noble.getDisplayName(), left + PAD, top + 8, 0xFFFFFFFF, false);
        RecruitsLook.box(g, left + PAD, top + TOP, list, height - TOP - PAD, RecruitsLook.FIELD, RecruitsLook.FIELD_EDGE);

        g.drawString(font, "Level " + noble.getTraderLevel(), x, top + 8, 0xFFFFFFFF, false);
        if (ClientManager.configValueNobleNeedsVillagers) {
            String near = "Villagers: " + villagers;
            g.drawString(font, near, x + w - font.width(near), top + 8, RecruitsLook.DIM, false);
        }
        g.fill(x, top + TOP, x + w, top + TOP + 4, RecruitsLook.FIELD);
        g.fill(x, top + TOP, x + w * Mth.clamp(noble.getTraderProgress(), 0, 100) / 100, top + TOP + 4, RecruitsLook.CORAL);

        int box = w < 130 ? 40 : 60;
        RecruitsLook.box(g, x, top + 34, box, 66, RecruitsLook.FIELD, RecruitsLook.FIELD_EDGE);
        g.renderOutline(x, top + BUTTONS - 1, (w - 6) / 2, 22, RecruitsLook.EDGE);
        if (trade == null) {
            g.drawString(font, "No offers", x + box + 8, top + 38, RecruitsLook.DIM, false);
            return;
        }
        LivingEntity recruit = model(trade.resourceLocation);
        if (recruit != null) InventoryScreen.renderEntityInInventoryFollowsMouse(g, x + 1, top + 35, x + box - 1, top + 99, 27, 0.0625F, mouseX, mouseY, recruit);
        int tx = x + box + 8, room = w - box - 8;
        g.drawString(font, font.plainSubstrByWidth(trade.title.getString(), room), tx, top + 38, 0xFFFFFFFF, false);
        String worth = RecruitPrices.worth(trade.cost);
        if (worth != null) g.drawString(font, worth, tx, top + 54, RecruitsLook.CORAL, false);
        g.drawString(font, left(trade), tx, top + 70, RecruitsLook.DIM, false);
    }

    /** One offer. */
    public static void row(GuiGraphics g, RecruitsHireTrade trade, int x, int y, int w, int h, int mouseX, int mouseY, boolean hovered) {
        Font font = Minecraft.getInstance().font;
        boolean soldOut = trade.uses <= 0, on = trade.resourceLocation.equals(picked), wide = w >= 180;
        RecruitsLook.box(g, x, y, w, h, on ? 0x40FF8559 : hovered ? 0x2EFFFFFF : 0x66000000, on ? RecruitsLook.CORAL : hovered ? 0xDDFFFFFF : 0x44FFFFFF);
        int tx = x + 8, ty = y + (h - 16) / 2;
        RecruitPrices.trade(g, font, trade.cost, wide, RecruitPrices.icon(trade.resourceLocation), soldOut, tx, ty);
        int nx = tx + RecruitPrices.width(font, trade.cost, wide) + 7;
        g.drawString(font, font.plainSubstrByWidth(trade.title.getString(), x + w - 2 - nx), nx, y + h / 2 - 10, soldOut ? RecruitsLook.DIM : 0xFFFFFFFF, false);
        g.drawString(font, left(trade), nx, y + h / 2 + 2, RecruitsLook.DIM, false);
        // The list clips what it draws, so the coin's tooltip is left to the screen.
        if (hovered && RecruitPrices.over(tx, ty, mouseX, mouseY)) RecruitPrices.tooltipLater(trade.cost);
    }

    private static String left(RecruitsHireTrade trade) { return trade.uses <= 0 ? "Sold Out" : trade.uses + " Left"; }

    /** A recruit of this kind to look at, made on this side only. */
    private static LivingEntity model(ResourceLocation kind) {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        if (!kind.equals(modelOf) || model != null && model.level() != level) {
            modelOf = kind;
            model = BuiltInRegistries.ENTITY_TYPE.get(kind).create(level) instanceof LivingEntity e ? e : null;
            if (model != null) switch (kind.getPath()) {
                case "recruit", "recruit_shieldman", "bowman", "crossbowman" -> model.setItemSlot(EquipmentSlot.MAINHAND, RecruitPrices.icon(kind));
                default -> {}
            }
        }
        return model;
    }

    /** Lets go of the recruit, which holds on to the world it was made in. */
    public static void close() {
        model = null;
        modelOf = null;
    }
}
