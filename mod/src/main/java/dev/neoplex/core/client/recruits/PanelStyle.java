package dev.neoplex.core.client.recruits;

import dev.neoplex.core.NeoplexCore;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

/**
 * Built like Minecraft's own menus, in our colours: a paper panel in a bevelled coral frame, raised buttons and sunken
 * slots, all with a one pixel dark outline. Coral buttons are for what counts. The Neoplex menu uses the same values.
 */
public final class PanelStyle {
    // White and ink are one step off grey, so the colour swap in RecruitsLook leaves what we draw alone.
    static final int PAPER = 0xFFF7F3EC, WHITE = 0xFFFFFFFE, INK = 0xFF1A1A1B, MUTED = 0xFF807A72, HINT = 0xFFAAA399, LINE = 0xFFE4DDD2, SLOT = 0xFF968A78, SLOT_EDGE = 0xFF62584A, SLOT_LIGHT = 0xFFCDC3B4, HOVER = 0xFFFFE0D3;
    static final int LIGHT = 0xFFFFB092, DARK = 0xFFB9502C;
    private static final int ARROW = 0xFFBDB6AA;
    private static final ResourceLocation TITLE = ResourceLocation.fromNamespaceAndPath(NeoplexCore.MOD_ID, "bungee");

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

    /** Whether there's room above the mod's own panel for a big title. */
    static boolean roomy(int screenHeight) { return screenHeight >= 292; }

    static boolean inPanel(float x, float y) { return x >= left && y >= top && x < right && y < bottom; }

    static final int CREAM = 0xFFFBF6EE, TAN = 0xFFD9C7B0, TAN_DARK = 0xFFC4B096, RULE = 0xFFEEE5D7, MARGIN = 0xFFFFCAB8, BEHIND = 0xFFECE2D2;

    /** A trade sheet: lined paper with a sheet peeking out behind it, a margin line and a folded corner. */
    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        left = x;
        top = y;
        right = x + w;
        bottom = y + h;
        for (int k = 1; k <= 5; k++) g.fill(x + 2 + k, y + 3 + k, x + w + k, y + h + k, (0x14 - k * 2) << 24); // soft shadow
        g.fill(x + 3, y + 3, x + w + 3, y + h + 3, 0xFFCEBCA4);
        g.fill(x + 2, y + 2, x + w + 2, y + h + 2, BEHIND);
        g.fillGradient(x, y, x + w, y + h, 0xFFFCF8F1, 0xFFF5EEE2);
        for (int ly = y + 46; ly < y + h - 6; ly += 12) g.fill(x + 5, ly, x + w - 5, ly + 1, RULE);
        g.fill(x + 7, y + 34, x + 8, y + h - 3, MARGIN);
        int c = 10; // folded corner, bottom right
        for (int i = 0; i < c; i++) {
            g.fill(x + w - c + i, y + h - i - 1, x + w, y + h - i, BEHIND);
            g.fill(x + w - c, y + h - i - 1, x + w - c + i, y + h - i, 0xFFE8DDCB);
            g.fill(x + w - c + i, y + h - i - 1, x + w - c + i + 1, y + h - i, TAN_DARK);
        }
    }

    /** A rectangle with its corner pixels cut, so it reads rounded at Minecraft's scale. */
    static void rounded(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 2, y, x + w - 2, y + h, color);
        g.fill(x, y + 2, x + w, y + h - 2, color);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, color);
    }

    /** A filled box with a lighter top and left edge and a darker bottom and right edge, or the other way round to sink it. */
    private static void bevel(GuiGraphics g, int x, int y, int w, int h, int face, int topLeft, int bottomRight) {
        g.fill(x, y, x + w, y + h, bottomRight);
        g.fill(x, y, x + w - 1, y + h - 1, topLeft);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, face);
    }

    /** A big title with a coral line under all of it. 19 high at full size; it shrinks if there's no room for it. */
    static void title(GuiGraphics g, Font font, String text, int x, int y, int room, float size) {
        Component title = Component.literal(text.toUpperCase(Locale.ROOT)).withStyle(s -> s.withFont(TITLE));
        int w = Math.max(1, font.width(title));
        if (y - top < 20 && x - left < 40) { // at the top of the sheet: a coral header with a seal
            float scale = Math.min(1.6F * size, (room - 22) / (float) w);
            int line = y + Math.round(10.6F * scale), band = line + 5;
            g.fill(left + 2, top, right - 2, band, RecruitsLook.CORAL);
            g.fill(left, top + 2, right, band, RecruitsLook.CORAL);
            g.fill(left + 1, top + 1, right - 1, band, RecruitsLook.CORAL);
            g.fill(left + 2, top + 1, right - 2, top + 2, LIGHT);
            g.fill(left, band - 1, right, band, DARK);
            int sc = Math.round(9 * Math.min(1F, scale / 1.6F + 0.3F)), sx = x + sc, sy = (top + band) / 2;
            seal(g, sx, sy, sc);
            g.pose().pushPose();
            g.pose().translate(x + 2 * sc + 6, sy - Math.round(5.5F * scale), 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(font, title, 1, 1, DARK, false);
            g.drawString(font, title, 0, 0, WHITE, false);
            g.pose().popPose();
            RecruitsLook.coralArea(left, top, right, band); // after our own title, so only the mod's text on it turns white
            return;
        }
        float scale = Math.min(1.6F * size, room / (float) w);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, title, 0, 0, INK, false);
        g.pose().popPose();
        int line = y + Math.round(10.6F * scale);
        g.fill(x, line, x + Math.round(w * scale), line + (scale < 1.2F ? 1 : 2), RecruitsLook.CORAL);
    }

    /** A wax seal: a ring of points around a cream disc with an emerald in it. */
    private static void seal(GuiGraphics g, int cx, int cy, int r) {
        for (int a = 0; a < 16; a++) {
            double t = a * Math.PI / 8;
            int px = cx + (int) Math.round(Math.cos(t) * (r + 1)), py = cy + (int) Math.round(Math.sin(t) * (r + 1));
            g.fill(px - 1, py - 1, px + 1, py + 1, DARK);
        }
        rounded(g, cx - r, cy - r, 2 * r, 2 * r, DARK);
        rounded(g, cx - r + 1, cy - r + 1, 2 * r - 2, 2 * r - 2, CREAM);
        g.pose().pushPose();
        float s = (2 * r - 4) / 16F;
        g.pose().translate(cx - 8 * s, cy - 8 * s, 0);
        g.pose().scale(s, s, 1);
        g.renderItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD), 0, 0);
        g.pose().popPose();
    }

    /** A folder tab standing on the panel's top edge, 16 high from y. The open one is taller and runs into the page. */
    static void tab(GuiGraphics g, Font font, Component name, int x, int y, int w, boolean open, boolean hovered) {
        int top = open ? y - 3 : y, bottom = y + (open ? 20 : 16);
        g.fill(x + 2, top, x + w - 2, bottom, DARK);
        g.fill(x, top + 2, x + w, bottom, DARK);
        g.fill(x + 1, top + 1, x + w - 1, bottom, DARK);
        int face = open ? RecruitsLook.CORAL : hovered ? 0xFFF3A888 : 0xFFEC9676;
        g.fill(x + 2, top + 1, x + w - 2, bottom, face);
        g.fill(x + 1, top + 2, x + w - 1, bottom, face);
        g.fill(x + 3, top + 1, x + w - 3, top + 3, open ? LIGHT : 0xFFF4B096);
        g.drawString(font, name, x + (w - font.width(name)) / 2, top + (open ? 7 : 5), open ? WHITE : 0xFF78321C, false);
    }

    /** Sunken, and dark enough for the white item counts. */
    static void slot(GuiGraphics g, int x, int y) { bevel(g, x - 1, y - 1, 18, 18, SLOT, SLOT_EDGE, SLOT_LIGHT); }

    /** A slot on its own, outlined, with room for the count that hangs over an item's corner. */
    static void framedSlot(GuiGraphics g, int x, int y) {
        g.fill(x - 2, y - 2, x + 18, y + 18, INK);
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF7D7263);
    }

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
            rounded(g, x, y, w, h, LINE);
            return;
        }
        boolean group = lit && h > 30; // its tiny letters are hard to read on coral
        if (group) {
            rounded(g, x, y, w, h, RecruitsLook.CORAL);
            rounded(g, x + 2, y + 2, w - 4, h - 4, hovered ? 0xFFFFECE2 : CREAM);
            return;
        }
        rounded(g, x, y, w, h, lit ? DARK : TAN_DARK);
        rounded(g, x + 1, y + 1, w - 2, h - 2, lit ? 0xFFD6643E : TAN);
        rounded(g, x + 1, y + 1, w - 2, h - 3, lit ? hovered ? 0xFFFF9B77 : RecruitsLook.CORAL : hovered ? 0xFFFFECE2 : CREAM);
        if (lit) g.fill(x + 3, y + 2, x + w - 3, y + 3, LIGHT);
    }

    static void stat(GuiGraphics g, Font font, String name, String value, int x, int y, int w) {
        g.drawString(font, name, x, y, MUTED, false);
        g.drawString(font, value, x + w - font.width(value), y, INK, false);
    }
}
