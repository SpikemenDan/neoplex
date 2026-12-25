package dev.neoplex.core.client.recruits;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

/** Black, white and coral, after the painted quest book: a coral frame, a stitched ribbon for the title, and little else. */
public final class PanelStyle {
    static final int BLACK = 0xFF121212, SOFT_BLACK = 0xFF1F1F1F, HOVER = 0xFF2B2B2B, FOLD = 0xFFB9502C, STITCH = 0xB0FFFFFF;
    static final int RIBBON = 16;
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

    static boolean inPanel(int x, int y) { return x >= left && y >= top && x < right && y < bottom; }

    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        left = x;
        top = y;
        right = x + w;
        bottom = y + h;
        g.fill(x + 3, y + h, x + w + 2, y + h + 3, 0x70000000);
        g.fill(x + w, y + 3, x + w + 2, y + h, 0x70000000);
        g.fill(x + 1, y, x + w - 1, y + h, RecruitsLook.CORAL);
        g.fill(x, y + 1, x + w, y + h - 1, RecruitsLook.CORAL);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, FOLD);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, BLACK);
    }

    /** A stitched ribbon with folded ends. */
    public static void ribbon(GuiGraphics g, int x, int y, int w) {
        for (int i = 0; i < 2; i++) { // the ends hang a little lower, behind the ribbon, with a notch cut out
            int out = i == 0 ? x - 4 : x + w - 2;
            g.fill(out, y + 3, out + 6, y + RIBBON + 3, FOLD);
            int notch = i == 0 ? out : out + 4;
            g.fill(notch, y + 9, notch + 2, y + 13, BLACK);
        }
        g.fill(x, y, x + w, y + RIBBON, RecruitsLook.CORAL);
        stitches(g, x, y, w, RIBBON);
    }

    private static void stitches(GuiGraphics g, int x, int y, int w, int h) {
        for (int i = x + 3; i + 3 <= x + w - 2; i += 6) {
            g.fill(i, y + 1, i + 3, y + 2, STITCH);
            g.fill(i, y + h - 2, i + 3, y + h - 1, STITCH);
        }
    }

    static void title(GuiGraphics g, Font font, String text, int x, int y, int room) {
        String shown = font.plainSubstrByWidth(text, room - 14);
        ribbon(g, x, y, font.width(shown) + 14);
        g.drawString(font, shown, x + 7, y + 4, 0xFFFFFFFF, true);
    }

    static void slot(GuiGraphics g, int x, int y) { g.fill(x, y, x + 16, y + 16, SOFT_BLACK); }

    /** An item in a ring, like a quest in the quest book, 24 wide and high. */
    static void ringed(GuiGraphics g, ItemStack item, int x, int y, boolean lit) {
        disc(g, x + 12, y + 12, 12, lit ? RecruitsLook.CORAL : 0xFF4A4A4A);
        disc(g, x + 12, y + 12, 10, SOFT_BLACK);
        g.renderFakeItem(item, x + 4, y + 4);
    }

    private static void disc(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int i = -r; i < r; i++) {
            int half = (int) Math.round(Math.sqrt(r * r - (i + 0.5) * (i + 0.5)));
            g.fill(cx - half, cy + i, cx + half, cy + i + 1, color);
        }
    }

    /** The one thing a screen is for, such as Hire. */
    static void mainButton(GuiGraphics g, int x, int y, int w, int h, boolean enabled, boolean hovered) {
        if (!enabled) {
            g.fill(x, y, x + w, y + h, SOFT_BLACK);
            return;
        }
        g.fill(x, y, x + w, y + h, hovered ? 0xFFFF9B77 : RecruitsLook.CORAL);
        stitches(g, x, y, w, h);
    }

    /** Any other button: coral if it's picked or happening now. A line grows under it while the mouse is on it. */
    static void button(GuiGraphics g, int x, int y, int w, int h, boolean enabled, boolean hovered, boolean picked) {
        if (picked && h > 30) { // a group, whose tiny letters are hard to read on coral
            g.fill(x, y, x + w, y + h, RecruitsLook.CORAL);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hovered ? HOVER : SOFT_BLACK);
            return;
        }
        if (picked) {
            g.fill(x, y, x + w, y + h, hovered ? 0xFFFF9B77 : RecruitsLook.CORAL);
            return;
        }
        if (!enabled) return;
        g.fill(x, y, x + w, y + h, hovered ? HOVER : SOFT_BLACK);
        if (!hovered) return;
        long now = Util.getMillis();
        if (hoverX != x || hoverY != y || now - hoverSeen > 100) {
            hoverX = x;
            hoverY = y;
            hoverStart = now;
        }
        hoverSeen = now;
        int line = (int) (w * Math.min(SLIDE, now - hoverStart) / SLIDE / 2);
        g.fill(x + w / 2 - line, y + h - 1, x + w / 2 + line, y + h, RecruitsLook.CORAL);
    }

    static void stat(GuiGraphics g, Font font, String name, String value, int x, int y, int w) {
        g.drawString(font, name, x, y, RecruitsLook.DIM, false);
        g.drawString(font, value, x + w - font.width(value), y, 0xFFFFFFFF, false);
    }
}
