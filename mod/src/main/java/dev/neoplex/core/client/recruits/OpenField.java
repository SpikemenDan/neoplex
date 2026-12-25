package dev.neoplex.core.client.recruits;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import java.util.HashMap;
import java.util.Map;

/** The brighter look of the hiring, orders and recruit screens: a coral header, rows coloured by kind, bars and icons. */
final class OpenField {
    static final int HEADER = 20, SOFT = 0xFFCFC6BE, ON_CORAL = 0xFFFFE3D2;
    static final int RED = 0xFFE05A47, GREEN = 0xFF6DBB5A, GOLD = 0xFFE8B649, BLUE = 0xFF5BA4DE;
    private static final int EDGE = 0xFF0C0D12, FIELD = 0x900A0C14, FIELD_EDGE = 0xFF3A4258;

    /** True only while one of these screens is being drawn. */
    static boolean on;
    /** True if that screen is full of orders, so only the ones being followed are coral. */
    static boolean orders;
    private static final Map<AbstractWidget, Integer> tints = new HashMap<>();
    private static int left, top, right, bottom;

    private OpenField() {}

    static void start(Screen s) {
        String n = s.getClass().getName();
        orders = n.equals("com.talhanation.recruits.client.gui.CommandScreen") || n.equals("com.talhanation.recruits.client.gui.RecruitInventoryScreen");
        on = orders || n.equals("com.talhanation.recruits.client.gui.NobleTradeScreen") || n.equals("com.talhanation.recruits.client.gui.RecruitHireScreen");
    }

    static boolean inPanel(int x, int y) { return x >= left && y >= top && x < right && y < bottom; }

    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        left = x;
        top = y;
        right = x + w;
        bottom = y + h;
        g.fillGradient(x, y, x + w, y + h, 0xFF23293A, 0xFF14161F);
        g.fillGradient(x, y, x + w, y + HEADER, 0xFFE46F45, 0xFFB44A29);
        g.fill(x, y, x + w, y + 1, 0xFFFFB391);
        g.fill(x, y + HEADER, x + w, y + HEADER + 1, 0xFF6E2A15);
        g.renderOutline(x - 1, y - 1, w + 2, h + 2, EDGE);
    }

    static void field(GuiGraphics g, int x, int y, int w, int h) {
        RecruitsLook.box(g, x, y, w, h, FIELD, FIELD_EDGE);
    }

    /** Foot soldiers are red, archers green, riders gold and the rest blue. */
    private static int kind(ResourceLocation recruit) {
        return switch (recruit.getPath()) {
            case "recruit", "recruit_shieldman" -> RED;
            case "bowman", "crossbowman" -> GREEN;
            case "horseman", "nomad" -> GOLD;
            default -> BLUE;
        };
    }

    /** One offer's background: its kind's colour, fading to the right. */
    static void row(GuiGraphics g, ResourceLocation recruit, int x, int y, int w, int h, boolean picked, boolean hovered) {
        fade(g, x, y, w, h, kind(recruit), picked ? 150 : hovered ? 110 : 70);
        if (picked) g.renderOutline(x, y, w, h, RecruitsLook.CORAL);
    }

    private static void fade(GuiGraphics g, int x, int y, int w, int h, int color, int strength) {
        for (int i = 0; i < w; i++) {
            int alpha = 14 + strength * (w - i) / w;
            g.fill(x + i, y, x + i + 1, y + h, alpha << 24 | color & 0xFFFFFF);
        }
        g.fill(x, y, x + 3, y + h, color);
    }

    /** Forgets the buttons of the screen before, which may stand in the same places. */
    static void clearTints() { tints.clear(); }

    /** Gives an order button the colour of the column it stands in. */
    static void tint(AbstractWidget w, int color) { tints.put(w, color); }

    /** A button of the orders and recruit screens: coral if it's what the recruits do now, else in its column's colour, or plain blue. */
    static void order(GuiGraphics g, int x, int y, int w, int h, boolean enabled, boolean hovered, boolean picked) {
        Integer color = null;
        for (Map.Entry<AbstractWidget, Integer> e : tints.entrySet())
            if (e.getKey().getX() == x && e.getKey().getY() == y) color = e.getValue();
        boolean plain = color == null;
        if (picked) {
            g.fillGradient(x, y, x + w, y + h, hovered ? 0xFFFFA47F : 0xFFF57B50, hovered ? 0xFFEB6A3F : 0xFFC54F2A);
            g.fill(x, y, x + w, y + 1, 0x90FFE2C8);
        } else {
            g.fillGradient(x, y, x + w, y + h, plain && enabled ? hovered ? 0xFF3D5075 : 0xFF2C3A58 : 0xFF1B2133, plain && enabled ? hovered ? 0xFF2F3F60 : 0xFF202B44 : 0xFF1B2133);
            if (enabled && !plain) fade(g, x, y, w, h, color, hovered ? 130 : 64);
            g.fill(x, y, x + w, y + 1, enabled ? 0x30FFFFFF : 0x14FFFFFF);
        }
        g.renderOutline(x - 1, y - 1, w + 2, h + 2, EDGE);
    }

    /** A column's name with a small picture. */
    static void heading(GuiGraphics g, Font font, ItemLike icon, String text, int x, int y) {
        icon(g, icon, x, y - 1);
        g.drawString(font, text, x + 13, y, 0xFFFFFFFF, false);
    }

    private static void icon(GuiGraphics g, ItemLike icon, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.625f, 0.625f, 1);
        g.renderFakeItem(new ItemStack(icon), 0, 0);
        g.pose().popPose();
    }

    static void button(GuiGraphics g, int x, int y, int w, int h, boolean enabled, boolean hovered) {
        int top = !enabled ? 0xFF3A3640 : hovered ? 0xFFFFA47F : 0xFFFF8559, bottom = !enabled ? 0xFF2A2730 : hovered ? 0xFFEB6A3F : 0xFFD0552D;
        int light = enabled ? 0x90FFE2C8 : 0x30FFFFFF, dark = 0x90000000;
        g.fillGradient(x, y, x + w, y + h, top, bottom);
        g.fill(x, y, x + w, y + 1, light);
        g.fill(x, y + 1, x + 1, y + h, light);
        g.fill(x, y + h - 1, x + w, y + h, dark);
        g.fill(x + w - 1, y, x + w, y + h - 1, dark);
        g.renderOutline(x - 1, y - 1, w + 2, h + 2, EDGE);
        if (!enabled) return;
        int glint = (int) (Util.getMillis() / 6 % 700); // a glint passes over it every few seconds
        for (int i = 0; i < h - 2; i++) {
            int gx = x + glint - i / 2;
            if (gx > x && gx + 6 < x + w) g.fill(gx, y + 1 + i, gx + 6, y + 2 + i, 0x38FFFFFF);
        }
    }

    /** The mod's greys for the group list and the message box, as shades of the panel's blue. White stays white. */
    static int shade(int grey) {
        if (grey > 200) return 0xFFFFFFFF;
        return grey < 30 || grey == 160 ? 0xFF0D1019 : grey < 90 ? 0xFF1B2133 : grey < 120 ? 0xFF38456B : grey < 145 ? 0xFF242C44 : 0xFF4A5A88;
    }

    /** A name with a small picture and its value on the right. */
    static void stat(GuiGraphics g, Font font, ItemLike icon, String name, String value, int x, int y, int w) {
        icon(g, icon, x, y - 1);
        g.drawString(font, name, x + 12, y, SOFT, false);
        g.drawString(font, value, x + w - font.width(value), y, 0xFFFFFFFF, false);
    }

    /** A stat with a bar under it. */
    static void meter(GuiGraphics g, Font font, ItemLike icon, String name, String value, float part, int color, int x, int y, int w) {
        stat(g, font, icon, name, value, x, y, w);
        int full = (int) (w * Mth.clamp(part, 0, 1));
        g.fill(x, y + 11, x + w, y + 14, 0xB0000004);
        g.fill(x, y + 11, x + full, y + 14, color);
        g.fill(x, y + 11, x + full, y + 12, 0x60FFFFFF);
    }
}
