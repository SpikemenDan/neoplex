package dev.neoplex.core.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

/**
 * The menu's text: Minecraft's letter shapes with smooth edges and the same widths. The game doesn't smooth font
 * textures when it resizes them, so there's one font file for each size on screen (made by tools/menu_font.py) and
 * each text uses the one that needs no resizing.
 */
final class MenuFont {
    /** Screen pixels per font pixel, in hundredths. Every GUI scale from 1 to 8, at the menu's text sizes (0.75, 1 and 1.5). */
    static final int[] SIZES = {75, 100, 150, 200, 225, 300, 375, 400, 450, 500, 525, 600, 700, 750, 800, 900, 1050, 1200};
    private static final Font[] FONTS = new Font[SIZES.length];

    /** The font for text drawn at this scale. */
    static Font at(float scale) {
        double want = Minecraft.getInstance().getWindow().getGuiScale() * scale * 100;
        int best = 0;
        for (int i = 1; i < SIZES.length; i++) if (Math.abs(SIZES[i] - want) < Math.abs(SIZES[best] - want)) best = i;
        if (FONTS[best] == null) {
            ResourceLocation text = id("menu/text_" + SIZES[best]), title = id("menu/bungee_" + SIZES[best]);
            FONTS[best] = new Font(f -> Minecraft.getInstance().font.getFontSet(f.equals(Style.DEFAULT_FONT) ? text : f.equals(NeoplexScreen.BUNGEE) ? title : f), false);
        }
        return FONTS[best];
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("neoplexcore", path); }

    private MenuFont() {}
}
