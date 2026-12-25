package dev.neoplex.core.client.recruits;

import com.talhanation.recruits.client.ClientManager;
import com.talhanation.recruits.client.gui.component.RecruitsMultiLineEditBox;
import com.talhanation.recruits.entities.VillagerNobleEntity;
import com.talhanation.recruits.world.RecruitsHireTrade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/** The noble's screen: its offers as a list of trades on the left, the picked recruit on the right. */
public final class NobleLayout {
    public static final int ROW = 38; // a row is 4 lower than this, the rest is the gap between rows
    private static final int PAD = 10, TOP = 27, BUTTONS = 108, TEXT = 138;

    /** The offer shown on the right. The mod forgets which row is picked every tick, so this marks it instead. */
    private static ResourceLocation picked;
    private static LivingEntity model;
    private static ResourceLocation modelOf;

    private static int height;

    private NobleLayout() {}

    /** Taller where there's room, so the text about a recruit fits without scrolling. */
    public static int height(int screenHeight) { return height = Mth.clamp(screenHeight - 28, 212, 242); }

    public static int width(int screenWidth) { return Math.min(screenWidth - 10, 426); }

    private static int list(int width) { return Math.max(168, Math.min(216, width / 2 + 8)); }

    /** The group list and the hire button share a line; on small windows the list needs more of it. */
    private static int groupWidth(int w) { return w < 130 ? w * 6 / 10 : (w - 6) / 2; }

    /** Runs after the mod has made its widgets. The message box is a new one, because its text can't be rewrapped. */
    public static void apply(int left, int top, int width, AbstractWidget offers, AbstractWidget hire, AbstractWidget group, AbstractWidget inventory) {
        int list = list(width), x = left + list + 2 * PAD, w = width - list - 3 * PAD, groupWidth = groupWidth(w);
        place(offers, left + PAD, top + TOP, list, height - TOP - PAD);
        place(group, x + 1, top + BUTTONS, groupWidth - 2, 20);
        place(hire, x + groupWidth + 6, top + BUTTONS - 1, w - groupWidth - 6, 22);
        hire.setMessage(Component.literal("Hire"));
        if (inventory != null) place(inventory, left + PAD + list - 60, top + 3, 60, 14);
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
        OpenField.panel(g, left, top, width, height);
        g.drawString(font, noble.getDisplayName(), left + PAD, top + 7, 0xFFFFFFFF, false);
        OpenField.field(g, left + PAD, top + TOP, list, height - TOP - PAD);

        g.drawString(font, "Level " + noble.getTraderLevel(), x, top + 7, 0xFFFFFFFF, false);
        if (ClientManager.configValueNobleNeedsVillagers) {
            String near = "Villagers: " + villagers;
            g.drawString(font, near, x + w - font.width(near), top + 7, OpenField.ON_CORAL, false);
        }
        g.fill(x, top + TOP, x + w, top + TOP + 3, RecruitsLook.FIELD);
        g.fill(x, top + TOP, x + w * Mth.clamp(noble.getTraderProgress(), 0, 100) / 100, top + TOP + 3, RecruitsLook.CORAL);

        int box = w < 130 ? 40 : 60;
        OpenField.field(g, x, top + 36, box, 64);
        g.renderOutline(x, top + BUTTONS - 1, groupWidth(w), 22, RecruitsLook.EDGE);
        if (trade == null) {
            g.drawString(font, "No offers", x + box + 8, top + 38, RecruitsLook.DIM, false);
            return;
        }
        LivingEntity recruit = model(trade.resourceLocation);
        if (recruit != null) RecruitsLook.portrait(g, x + 1, top + 37, x + box - 1, top + 99, 27, mouseX, mouseY, recruit);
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
        OpenField.row(g, trade.resourceLocation, x, y, w, h, on, hovered);
        int tx = x + 8, ty = y + (h - 16) / 2;
        RecruitPrices.trade(g, font, trade.cost, wide, RecruitPrices.icon(trade.resourceLocation), soldOut, tx, ty);
        int nx = tx + RecruitPrices.width(font, trade.cost, wide) + 7;
        g.drawString(font, font.plainSubstrByWidth(trade.title.getString(), x + w - 2 - nx), nx, y + h / 2 - 10, soldOut ? RecruitsLook.DIM : 0xFFFFFFFF, false);
        g.drawString(font, left(trade), nx, y + h / 2 + 2, OpenField.SOFT, false);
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
