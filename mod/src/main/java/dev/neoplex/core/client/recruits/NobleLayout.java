package dev.neoplex.core.client.recruits;

import com.talhanation.recruits.client.ClientManager;
import com.talhanation.recruits.entities.VillagerNobleEntity;
import com.talhanation.recruits.world.RecruitsHireTrade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/** The noble's screen: its offers as a list of trades on the left, the picked recruit on the right. */
public final class NobleLayout {
    public static final int ROW = 30; // a row is 4 lower than this, the rest is the gap between rows
    private static final int HEIGHT = 216, TOP = 44, BUTTONS = 178, LABEL = 38;

    /** The offer shown on the right. The mod forgets which row is picked every tick, so this marks it instead. */
    private static ResourceLocation picked;
    private static LivingEntity model;
    private static ResourceLocation modelOf;

    private NobleLayout() {}

    public static int height() { return HEIGHT; }

    public static int width(int screenWidth) { return Math.min(screenWidth - 14, 460); }

    private static int margin(int width) { return width < 380 ? 12 : 20; }

    private static int list(int width) { return width < 380 ? 140 : 190; }

    private static int detail(int width) { return margin(width) + list(width) + (width < 380 ? 12 : 24); }

    /** Runs after the mod has made its widgets. */
    public static void apply(int left, int top, int width, AbstractWidget offers, AbstractWidget hire, AbstractWidget group, AbstractWidget inventory) {
        int x = left + detail(width), w = width - detail(width) - margin(width);
        place(offers, left + margin(width), top + TOP, list(width), HEIGHT - TOP - 12);
        place(group, x + LABEL + 1, top + TOP + 1, w - LABEL - 2, 18); // near the top, so its list fits on small windows
        place(hire, x, top + BUTTONS, w, 20);
        hire.setMessage(Component.literal("Hire"));
        if (inventory != null) place(inventory, x, top + BUTTONS - 26, w, 18);
    }

    private static void place(AbstractWidget w, int x, int y, int width, int height) {
        w.setX(x);
        w.setY(y);
        w.setWidth(width);
        w.setHeight(height);
    }

    public static void draw(GuiGraphics g, VillagerNobleEntity noble, RecruitsHireTrade trade, int villagers, AbstractWidget hire, int left, int top, int width, int screenHeight, int mouseX, int mouseY) {
        Font font = Minecraft.getInstance().font;
        int m = margin(width), x = left + detail(width), w = width - detail(width) - m;
        boolean big = PanelStyle.roomy(screenHeight);
        RecruitsLook.main = hire;
        picked = trade == null ? null : trade.resourceLocation;
        PanelStyle.panel(g, left, top, width, HEIGHT);
        PanelStyle.ribbon(g, font, noble.getDisplayName().getString(), left + width / 2, top - (big ? 9 : 5), width - 40, big);

        String level = "Level " + noble.getTraderLevel();
        g.drawString(font, level, left + m, top + 25, PanelStyle.MUTED, false);
        int bar = left + m + font.width(level) + 8;
        g.fill(bar - 1, top + 26, bar + 51, top + 31, PanelStyle.INK);
        g.fill(bar, top + 27, bar + 50, top + 30, PanelStyle.LINE);
        g.fill(bar, top + 27, bar + Mth.clamp(noble.getTraderProgress(), 0, 100) / 2, top + 30, RecruitsLook.CORAL);
        if (ClientManager.configValueNobleNeedsVillagers) {
            boolean enough = villagers > 2; // what the mod's hire button asks for
            String near = enough ? villagers + " Villagers Nearby" : "Needs 3 Villagers Nearby";
            g.drawString(font, near, left + width - m - font.width(near), top + 25, enough ? PanelStyle.MUTED : PanelStyle.DARK, false);
        }
        g.drawString(font, "Group", x, top + TOP + 6, PanelStyle.MUTED, false);
        g.renderOutline(x + LABEL, top + TOP, w - LABEL, 20, PanelStyle.INK);
        if (trade == null) {
            g.drawString(font, "No Offers", x, top + 80, PanelStyle.MUTED, false);
            return;
        }

        int box = w < 150 ? 40 : 64, tx = x + box + 8, room = w - box - 8, ty = top + 92;
        LivingEntity recruit = model(trade.resourceLocation);
        if (recruit != null) RecruitsLook.portrait(g, x, top + 70, x + box, top + 150, w < 150 ? 30 : 40, mouseX, mouseY, recruit);
        String name = trade.title.getString();
        boolean large = font.width(name) * 3 / 2 <= room;
        g.pose().pushPose();
        g.pose().translate(tx, ty, 0);
        if (large) g.pose().scale(1.5F, 1.5F, 1);
        g.drawString(font, font.plainSubstrByWidth(name, room), 0, 0, PanelStyle.INK, false);
        g.pose().popPose();
        String about = RecruitPrices.about(trade.resourceLocation);
        List<FormattedCharSequence> lines = font.split(about == null ? trade.description : Component.literal(about), room);
        for (int i = 0; i < Math.min(5, lines.size()); i++) g.drawString(font, lines.get(i), tx, ty + 18 + i * 11, PanelStyle.MUTED, false);
    }

    /** One offer. */
    public static void row(GuiGraphics g, RecruitsHireTrade trade, int x, int y, int w, int h, int mouseX, int mouseY, boolean hovered) {
        Font font = Minecraft.getInstance().font;
        boolean soldOut = trade.uses <= 0, on = trade.resourceLocation.equals(picked), tight = w < 160;
        if (on) g.fill(x, y, x + w, y + h, PanelStyle.WHITE);
        else if (hovered) g.fill(x, y, x + w, y + h, 0x90FFFFFF);
        if (on) g.renderOutline(x, y, w, h, RecruitsLook.CORAL);
        int coin = x + (tight ? 5 : 8), middle = y + h / 2, arrow = coin + (tight ? 62 : 70), icon = arrow + (tight ? 0 : 20), name = icon + 22;
        RecruitPrices.price(g, font, trade.cost, coin, middle - 9, soldOut);
        if (!tight) PanelStyle.arrow(g, arrow, middle - 5, on);
        g.renderFakeItem(RecruitPrices.icon(trade.resourceLocation), icon, middle - 8);
        String title = trade.title.getString();
        float scale = Math.min(1, (x + w - 1 - name) / (float) font.width(title));
        g.pose().pushPose();
        g.pose().translate(name, middle - 9 + 4 * (1 - scale), 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, title, 0, 0, soldOut ? PanelStyle.HINT : PanelStyle.INK, false);
        g.pose().popPose();
        g.drawString(font, soldOut ? "Sold Out" : trade.uses + " Left", name, middle + 1, soldOut ? PanelStyle.HINT : PanelStyle.MUTED, false);
        // The list clips what it draws, so the coin's tooltip is left to the screen.
        if (hovered && RecruitPrices.over(coin, middle - 8, mouseX, mouseY)) RecruitPrices.tooltipLater(trade.cost);
    }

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
