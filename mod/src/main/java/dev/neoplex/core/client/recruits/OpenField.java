package dev.neoplex.core.client.recruits;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/** The brighter look of the two hiring screens: a coral header, offers coloured by kind, bold buttons, bars and icons. */
final class OpenField {
    static final int HEADER = 20, SOFT = 0xFFCFC6BE, ON_CORAL = 0xFFFFE3D2;
    private static final int EDGE = 0xFF0C0D12, FIELD = 0x900A0C14, FIELD_EDGE = 0xFF3A4258;

    /** True only while one of the hiring screens is being drawn. */
    static boolean on;
    private static int left, top, right, bottom;

    private OpenField() {}

    static boolean uses(Screen s) {
        String n = s.getClass().getName();
        return n.equals("com.talhanation.recruits.client.gui.NobleTradeScreen") || n.equals("com.talhanation.recruits.client.gui.RecruitHireScreen");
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
            case "recruit", "recruit_shieldman" -> 0xFFE05A47;
            case "bowman", "crossbowman" -> 0xFF6DBB5A;
            case "horseman", "nomad" -> 0xFFE8B649;
            default -> 0xFF5BA4DE;
        };
    }

    /** One offer's background: its kind's colour, fading to the right. */
    static void row(GuiGraphics g, ResourceLocation recruit, int x, int y, int w, int h, boolean picked, boolean hovered) {
        int color = kind(recruit), strength = picked ? 150 : hovered ? 110 : 70;
        for (int i = 0; i < w; i++) {
            int alpha = 14 + strength * (w - i) / w;
            g.fill(x + i, y, x + i + 1, y + h, alpha << 24 | color & 0xFFFFFF);
        }
        g.fill(x, y, x + 3, y + h, color);
        if (picked) g.renderOutline(x, y, w, h, RecruitsLook.CORAL);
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
        g.pose().pushPose();
        g.pose().translate(x, y - 1, 0);
        g.pose().scale(0.625f, 0.625f, 1);
        g.renderFakeItem(new ItemStack(icon), 0, 0);
        g.pose().popPose();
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
