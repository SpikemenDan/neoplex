package dev.neoplex.core.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;

import java.util.Map;

/**
 * The land name under Xaero's minimap: one small centered line (green for player land, government blue for
 * government land, yellow for someone's Outskirts) that shrinks to fit the map's width instead of wrapping. Used by the Xaero mixins.
 */
public final class MapClaimLabel {
    static final int GREEN = 0xFF7ED69B, BLUE = 0xFF8CC8FF, YELLOW = 0xFFFFE27A;
    static final float SIZE = 0.75f, SMALLEST = 0.6f;
    /** Lines we made, with the map width they must fit. By identity: Xaero keeps the same line object while it caches it. */
    private static final Map<Component, Integer> OURS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private MapClaimLabel() {}

    /** Xaero's claim line ("□ Name") becomes our one line. */
    public static Component make(FormattedText xaeroLine, int width) {
        String s = xaeroLine.getString();
        if (s.length() > 2 && (s.charAt(0) == '\u25A1' || s.charAt(0) == '\u2693') && s.charAt(1) == ' ') s = s.substring(2);
        s = s.trim();
        boolean gov = s.contains("Government Land");
        // A named piece of land reads "Name - Owner's Claim": show only its own name
        int named = s.lastIndexOf(" - ");
        if (named > 0) s = s.substring(0, named).trim();
        MutableComponent line = Component.literal(s).withStyle(st -> st.withColor((gov ? BLUE : GREEN) & 0xFFFFFF));
        OURS.put(line, width);
        return line;
    }

    private static Component outskirtsLine;
    private static String outskirtsName = "";
    private static int outskirtsWidth;

    /** "Alex's Outskirts" in yellow while you stand in them, or null. The same line object until something changes. */
    public static Component outskirts(int width) {
        String name = dev.neoplex.core.net.ClientStatus.outskirts;
        if (name == null || name.isEmpty()) return null;
        if (outskirtsLine == null || !name.equals(outskirtsName) || width != outskirtsWidth) {
            outskirtsLine = Component.literal(name).withStyle(st -> st.withColor(YELLOW & 0xFFFFFF));
            outskirtsName = name;
            outskirtsWidth = width;
            OURS.put(outskirtsLine, width);
        }
        return outskirtsLine;
    }

    public static boolean ours(Component c) { return OURS.containsKey(c); }

    /** Scale for this line: SIZE, smaller if it doesn't fit, never below SMALLEST. */
    public static float scale(Component c) {
        int w = Minecraft.getInstance().font.width(c);
        int fit = Math.max(20, OURS.getOrDefault(c, 128) - 4);
        return Math.max(SMALLEST, Math.min(SIZE, fit / (float) Math.max(1, w)));
    }

    /** Cut with "..." when even the smallest size doesn't fit. */
    public static Component fitted(Component c, float scale) {
        var font = Minecraft.getInstance().font;
        int fit = (int) ((Math.max(20, OURS.getOrDefault(c, 128) - 4)) / scale);
        if (font.width(c) <= fit) return c;
        String s = c.getString();
        while (s.length() > 1 && font.width(s + "...") > fit) s = s.substring(0, s.length() - 1);
        return Component.literal(s.trim() + "...").withStyle(c.getStyle());
    }
}
