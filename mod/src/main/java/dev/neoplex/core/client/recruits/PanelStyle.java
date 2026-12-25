package dev.neoplex.core.client.recruits;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/** Paper: a cream page in a stitched coral frame, with the title on a ribbon. Plain white buttons, coral for what counts. */
public final class PanelStyle {
    // White and ink are one step off grey, so the colour swap in RecruitsLook leaves what we draw alone.
    static final int PAPER = 0xFFF7F3EC, WHITE = 0xFFFFFFFE, INK = 0xFF1A1A1B, MUTED = 0xFF807A72, HINT = 0xFFAAA399, LINE = 0xFFE4DDD2, SLOT = 0xFFA89C8A, SLOT_EDGE = 0xFF8F8371;
    static final int LIGHT = 0xFFFFB092, DARK = 0xFFB9502C;
    private static final int UNDER = 0xFFE0754E, FOLD = 0xFF81381E, ARROW = 0xFFBDB6AA;
    private static final int SLIDE = 160; // milliseconds a hovered button's line takes to grow

    /** True only while one of the screens we lay out ourselves is being drawn. */
    static boolean on;
    private static int left, top, right, bottom;
    private static int hoverX, hoverY;
    private static long hoverStart, hoverSeen;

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
        g.fill(x + 3, y + h, x + w + 3, y + h + 3, 0x50000000);
        g.fill(x + w, y + 3, x + w + 3, y + h, 0x50000000);
        g.fill(x, y, x + w, y + h, RecruitsLook.CORAL);
        g.fill(x, y + h - 2, x + w, y + h, DARK);
        for (int i = x + 4; i + 3 <= x + w - 3; i += 6) {
            g.fill(i, y + 2, i + 3, y + 3, LIGHT);
            g.fill(i, y + h - 3, i + 3, y + h - 2, LIGHT);
        }
        for (int i = y + 5; i + 3 <= y + h - 4; i += 6) {
            g.fill(x + 2, i, x + 3, i + 3, LIGHT);
            g.fill(x + w - 3, i, x + w - 2, i + 3, LIGHT);
        }
        g.fill(x + 5, y + 5, x + w - 5, y + h - 5, PAPER);
    }

    /** The title on a ribbon with folded, notched ends, centred on x. It's 24 high if big, else 16. */
    static void ribbon(GuiGraphics g, Font font, String text, int middle, int y, int room, boolean big) {
        int size = big ? 2 : 1, h = big ? 24 : 16, end = big ? 14 : 9, fold = big ? 7 : 3, drop = big ? 6 : 3, notch = big ? 6 : 4;
        text = font.plainSubstrByWidth(text, (room - 2 * end - 20) / size);
        int w = font.width(text) * size + (big ? 38 : 22), x = middle - w / 2, tail = h + fold - drop;
        for (int i = 0; i < tail; i++) {
            int cut = Math.round(notch * (1 - Math.abs(2F * i + 1 - tail) / tail)), row = y + drop + i;
            g.fill(x - end + cut, row, x + fold, row + 1, DARK);
            g.fill(x + w - fold, row, x + w + end - cut, row + 1, DARK);
        }
        for (int i = 0; i < fold; i++) {
            g.fill(x + i, y + h + i, x + fold, y + h + i + 1, FOLD);
            g.fill(x + w - fold, y + h + i, x + w - i, y + h + i + 1, FOLD);
        }
        g.fill(x, y, x + w, y + h, RecruitsLook.CORAL);
        g.fill(x, y + h - size, x + w, y + h, UNDER);
        if (big) g.fill(x + 4, y + 3, x + w - 4, y + 4, LIGHT);
        g.pose().pushPose();
        g.pose().translate(middle - font.width(text) * size / 2F, y + (big ? 6 : 4), 0);
        g.pose().scale(size, size, 1);
        g.drawString(font, text, 1, 1, DARK, false);
        g.drawString(font, text, 0, 0, WHITE, false);
        g.pose().popPose();
    }

    /** The edge joins the slots into one block, so an item count that hangs over its slot stays readable. */
    static void slot(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, SLOT_EDGE);
        g.fill(x, y, x + 16, y + 16, SLOT);
    }

    static void across(GuiGraphics g, int x, int y, int w) { g.fill(x, y, x + w, y + 1, LINE); }

    static void down(GuiGraphics g, int x, int y, int h) { g.fill(x, y, x + 1, y + h, LINE); }

    /** 13 wide, 10 high. */
    static void arrow(GuiGraphics g, int x, int y, boolean lit) {
        int color = lit ? RecruitsLook.CORAL : ARROW;
        g.fill(x, y + 4, x + 9, y + 6, color);
        for (int i = 0; i < 5; i++) g.fill(x + 8 + i, y + i, x + 9 + i, y + 10 - i, color);
    }

    /** The one thing a screen is for, such as Hire. */
    static void mainButton(GuiGraphics g, int x, int y, int w, int h, boolean enabled, boolean hovered) {
        g.fill(x, y, x + w, y + h, !enabled ? LINE : hovered ? 0xFFFF9B77 : RecruitsLook.CORAL);
        if (!enabled) return;
        g.fill(x, y + 1, x + w, y + 2, LIGHT);
        g.fill(x, y + h - 2, x + w, y + h, DARK);
    }

    /** Any other button: coral if it's picked or happening now. A line grows under it while the mouse is on it. */
    static void button(GuiGraphics g, int x, int y, int w, int h, boolean enabled, boolean hovered, boolean picked) {
        if (picked && h > 30) { // a group, whose tiny letters are hard to read on coral
            g.fill(x, y, x + w, y + h, WHITE);
            g.renderOutline(x, y, w, h, RecruitsLook.CORAL);
            g.fill(x, y + h - 2, x + w, y + h, RecruitsLook.CORAL);
            return;
        }
        if (picked) {
            g.fill(x, y, x + w, y + h, hovered ? 0xFFFF9B77 : RecruitsLook.CORAL);
            g.fill(x, y + h - 1, x + w, y + h, DARK);
            return;
        }
        if (!enabled) return;
        g.fill(x, y, x + w, y + h, WHITE);
        g.renderOutline(x, y, w, h, LINE);
        g.fill(x, y + h - 2, x + w, y + h, LINE);
        if (!hovered) return;
        long now = Util.getMillis();
        if (hoverX != x || hoverY != y || now - hoverSeen > 100) {
            hoverX = x;
            hoverY = y;
            hoverStart = now;
        }
        hoverSeen = now;
        int line = (int) (w * Math.min(SLIDE, now - hoverStart) / SLIDE / 2);
        g.fill(x + w / 2 - line, y + h - 2, x + w / 2 + line, y + h, RecruitsLook.CORAL);
    }

    static void stat(GuiGraphics g, Font font, String name, String value, int x, int y, int w) {
        g.drawString(font, name, x, y, MUTED, false);
        g.drawString(font, value, x + w - font.width(value), y, INK, false);
    }
}
