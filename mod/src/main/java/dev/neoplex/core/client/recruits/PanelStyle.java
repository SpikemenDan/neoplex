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

    /** A big title with a coral line under all of it. 19 high at full size; it shrinks if there's no room for it. */
    static void title(GuiGraphics g, Font font, String text, int x, int y, int room, float size) {
        Component title = Component.literal(text.toUpperCase(Locale.ROOT)).withStyle(s -> s.withFont(TITLE));
        int w = Math.max(1, font.width(title));
        float scale = Math.min(1.6F * size, room / (float) w);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, title, 0, 0, INK, false);
        g.pose().popPose();
        int line = y + Math.round(10.6F * scale);
        g.fill(x, line, x + Math.round(w * scale), line + (scale < 1.2F ? 1 : 2), RecruitsLook.CORAL);
    }

    /** A folder tab standing on the panel's top edge, 16 high from y. The open one is taller and runs into the page. */
    static void tab(GuiGraphics g, Font font, Component name, int x, int y, int w, boolean open, boolean hovered) {
        int top = open ? y - 3 : y, bottom = y + (open ? 20 : 16);
        g.fill(x + 1, top, x + w - 1, bottom, INK);
        g.fill(x, top + 1, x + w, bottom, INK);
        g.fill(x + 1, top + 1, x + w - 1, bottom, open ? PAPER : hovered ? HOVER : 0xFFE9E1D4);
        if (open) g.fill(x + 1, top + 1, x + w - 1, top + 4, RecruitsLook.CORAL);
        else g.fill(x + 1, bottom - 1, x + w - 1, bottom, 0xFFD6CCBC);
        g.drawString(font, name, x + (w - font.width(name)) / 2, top + (open ? 7 : 5), open ? INK : MUTED, false);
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
