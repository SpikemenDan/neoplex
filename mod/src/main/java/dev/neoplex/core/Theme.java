package dev.neoplex.core;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Neoplex look: orange accent on white text, gray for detail. Green and red are kept only where they mean
 * something (safe vs Rogue, good vs bad).
 */
public final class Theme {
    public static final int ORANGE_RGB = 0xF26B1D;
    public static final TextColor ORANGE = TextColor.fromRgb(ORANGE_RGB);
    public static final Style ACCENT = Style.EMPTY.withColor(ORANGE);

    /** A chat line with the Neoplex marker. Styling applied to the result colors the text, not the marker. */
    public static MutableComponent msg(String text) {
        return Component.empty()
                .append(Component.literal("▍ ").withStyle(ACCENT))
                .append(Component.literal(text));
    }

    public static MutableComponent accent(String text) {
        return Component.literal(text).withStyle(ACCENT);
    }

    /** Maps the old gold/yellow/aqua highlight colors to the Neoplex orange; keeps the rest. */
    public static Style style(ChatFormatting f) {
        return switch (f) {
            case GOLD, YELLOW, AQUA -> ACCENT;
            default -> Style.EMPTY.applyFormat(f);
        };
    }

    private Theme() {}
}
