package dev.neoplex.core.client.recruits;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/**
 * Built like Minecraft's own menus, in our colours: a paper panel in a bevelled coral frame, raised buttons and sunken
 * slots, all with a one pixel dark outline. Coral buttons are for what counts. The Neoplex menu uses the same values.
 */
public final class PanelStyle {
    // White and ink are one step off grey, so the colour swap in RecruitsLook leaves what we draw alone.
    static final int PAPER = 0xFFF7F3EC, WHITE = 0xFFFFFFFE, INK = 0xFF1A1A1B, MUTED = 0xFF807A72, HINT = 0xFFAAA399, LINE = 0xFFE4DDD2, SLOT = 0xFFA89C8A, SLOT_EDGE = 0xFF6F6455, HOVER = 0xFFFFE0D3;
    static final int LIGHT = 0xFFFFB092, DARK = 0xFFB9502C;
    private static final int UNDER = 0xFFE0754E, FOLD = 0xFF81381E, ARROW = 0xFFBDB6AA;

    /** True only while one of the screens we lay out ourselves is being drawn. */
    static boolean on;
    private static int left, top, right, bottom;

    private PanelStyle() {}

    static void start(Screen s) {
        on = switch (s.getClass().getName()) {
            case "com.talhanation.recruits.client.gui.CommandScreen", "com.talhanation.recruits.client.gui.RecruitInventoryScreen",
                 "com.talhanation.recruits.client.gui.NobleTradeScreen", "com.talhanation.recruits.client.gui.RecruitHireScreen" -> true;
            default -> false;
        };
    }

    /** Whether there's room above the panel for the big ribbon. */
    static boolean roomy(int screenHeight) { return screenHeight >= 284; }

    static boolean inPanel(float x, float y) { return x >= left && y >= top && x < right && y < bottom; }

    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        left = x;
        top = y;
        right = x + w;
        bottom = y + h;
        g.fill(x + 1, y, x + w - 1, y + h, INK);
        g.fill(x, y + 1, x + w, y + h - 1, INK);
        bevel(g, x + 1, y + 1, w - 2, h - 2, RecruitsLook.CORAL, LIGHT, DARK);
        g.fill(x + 4, y + 4, x + w - 4, y + h - 4, PAPER);
    }

    /** A filled box with a lighter top and left edge and a darker bottom and right edge, or the other way round to sink it. */
    private static void bevel(GuiGraphics g, int x, int y, int w, int h, int face, int topLeft, int bottomRight) {
        g.fill(x, y, x + w, y + h, bottomRight);
        g.fill(x, y, x + w - 1, y + h - 1, topLeft);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, face);
    }

    /** The title on a ribbon with folded, notched ends, centred on x. It's 24 high if big, else 16. */
    static void ribbon(GuiGraphics g, Font font, String text, int middle, int y, int room, boolean big) {
        int size = big ? 2 : 1, h = big ? 24 : 16, end = big ? 14 : 9, fold = big ? 7 : 3, drop = big ? 6 : 3, notch = big ? 6 : 4;
        text = font.plainSubstrByWidth(text, (room - 2 * end - 20) / size);
        int w = font.width(text) * size + (big ? 38 : 22), x = middle - w / 2, tail = h + fold - drop;
        for (int i = -1; i <= tail; i++) { // the outline of the ends
            int cut = Math.round(notch * (1 - Math.abs(2F * Math.clamp(i, 0, tail - 1) + 1 - tail) / tail)), row = y + drop + i;
            g.fill(x - end + cut - 1, row, x + fold + 1, row + 1, INK);
            g.fill(x + w - fold - 1, row, x + w + end - cut + 1, row + 1, INK);
        }
        for (int i = 0; i < tail; i++) {
            int cut = Math.round(notch * (1 - Math.abs(2F * i + 1 - tail) / tail)), row = y + drop + i;
            g.fill(x - end + cut, row, x + fold, row + 1, DARK);
            g.fill(x + w - fold, row, x + w + end - cut, row + 1, DARK);
        }
        for (int i = 0; i < fold; i++) {
            g.fill(x + i, y + h + i, x + fold, y + h + i + 1, FOLD);
            g.fill(x + w - fold, y + h + i, x + w - i, y + h + i + 1, FOLD);
        }
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, INK);
        g.fill(x, y, x + w, y + h, RecruitsLook.CORAL);
        g.fill(x, y + h - size, x + w, y + h, UNDER);
        g.pose().pushPose();
        g.pose().translate(middle - font.width(text) * size / 2F, y + (big ? 6 : 4), 0);
        g.pose().scale(size, size, 1);
        g.drawString(font, text, 1, 1, DARK, false);
        g.drawString(font, text, 0, 0, WHITE, false);
        g.pose().popPose();
    }

    /** Sunken, and dark enough for the white item counts. */
    static void slot(GuiGraphics g, int x, int y) { bevel(g, x - 1, y - 1, 18, 18, SLOT, SLOT_EDGE, WHITE); }

    static void field(GuiGraphics g, int x, int y, int w, int h, boolean focused) {
        g.fill(x, y, x + w, y + h, focused ? RecruitsLook.CORAL : INK);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, WHITE);
    }

    /** 13 wide, 10 high. */
    static void arrow(GuiGraphics g, int x, int y, boolean lit) {
        int color = lit ? RecruitsLook.CORAL : ARROW;
        g.fill(x, y + 4, x + 9, y + 6, color);
        for (int i = 0; i < 5; i++) g.fill(x + 8 + i, y + i, x + 9 + i, y + 10 - i, color);
    }

    /** Coral for the one thing a screen is for, and for what's picked or happening now. */
    static void button(GuiGraphics g, int x, int y, int w, int h, boolean enabled, boolean hovered, boolean lit) {
        if (!enabled) {
            g.fill(x, y, x + w, y + h, LINE);
            return;
        }
        boolean group = lit && h > 30; // its tiny letters are hard to read on coral
        g.fill(x, y, x + w, y + h, group ? RecruitsLook.CORAL : INK);
        if (group) g.fill(x + 1, y + 1, x + w - 1, y + h - 1, RecruitsLook.CORAL);
        int in = group ? 2 : 1;
        int face = lit && !group ? hovered ? 0xFFFF9B77 : RecruitsLook.CORAL : hovered ? HOVER : WHITE;
        g.fill(x + in, y + in, x + w - in, y + h - in, face);
        if (group) return;
        g.fill(x + 1, y + 1, x + w - 1, y + 2, lit ? LIGHT : WHITE);
        g.fill(x + 1, y + h - 3, x + w - 1, y + h - 1, lit ? DARK : hovered ? LIGHT : LINE);
    }

    static void stat(GuiGraphics g, Font font, String name, String value, int x, int y, int w) {
        g.drawString(font, name, x, y, MUTED, false);
        g.drawString(font, value, x + w - font.width(value), y, INK, false);
    }
}
