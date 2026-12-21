package dev.neoplex.core.rules;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Draws a 128x128 line chart into a grid of palette indices, so it can be shown on a vanilla map item.
 * Pure Java (no Minecraft classes) so the layout can be unit tested.
 */
public final class ChartRaster {
    public static final int SIZE = 128;
    public static final byte BG = 0, GRID = 1, INK = 2, UP = 3, DOWN = 4, FLAT = 5;

    private static final int LEFT = 24, RIGHT = 124, TOP = 14, BOTTOM = 106;

    /**
     * @param title   top line (upper-cased, cut to fit)
     * @param times   x positions of the points, any unit, ascending
     * @param values  y values
     * @param tStart  left edge of the time axis
     * @param tEnd    right edge of the time axis
     * @param leftLabel  label under the left end of the time axis, e.g. "24H AGO"
     * @param footer  bottom line, e.g. "NOW 6.4  +12%"
     */
    public static byte[] draw(String title, double[] times, double[] values, double tStart, double tEnd,
                              String leftLabel, String footer) {
        byte[] px = new byte[SIZE * SIZE];
        text(px, 2, 2, title, INK, 31);

        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (double v : values) { lo = Math.min(lo, v); hi = Math.max(hi, v); }
        if (values.length == 0) { lo = 0; hi = 1; }
        if (hi - lo < 1e-9) { double pad = Math.max(Math.abs(hi) * 0.1, 0.5); lo -= pad; hi += pad; }
        else { double pad = (hi - lo) * 0.08; hi += pad; lo = Math.max(0, lo - pad); }

        // Grid: 4 horizontal lines with labels on the left, frame around the plot.
        for (int g = 0; g <= 4; g++) {
            int y = BOTTOM - (BOTTOM - TOP) * g / 4;
            for (int x = LEFT; x <= RIGHT; x++) if (g == 0 || x % 2 == 0) px[y * SIZE + x] = g == 0 ? INK : GRID;
            if (g % 2 == 0) text(px, 1, y - 2, compact(lo + (hi - lo) * g / 4), INK, 5);
        }
        for (int y = TOP; y <= BOTTOM; y++) px[y * SIZE + LEFT] = INK;

        if (values.length > 0) {
            byte color = values[values.length - 1] > values[0] + 1e-9 ? UP : values[values.length - 1] < values[0] - 1e-9 ? DOWN : FLAT;
            double span = Math.max(1e-9, tEnd - tStart);
            int px0 = -1, py0 = -1;
            for (int i = 0; i < values.length; i++) {
                int x = LEFT + 1 + (int) Math.round((RIGHT - LEFT - 1) * Math.min(1, Math.max(0, (times[i] - tStart) / span)));
                int y = BOTTOM - 1 - (int) Math.round((BOTTOM - TOP - 2) * (values[i] - lo) / (hi - lo));
                if (px0 >= 0) line(px, px0, py0, x, y, color);
                else dot(px, x, y, color);
                px0 = x; py0 = y;
            }
            // A one-point series becomes a flat line to "now".
            if (values.length == 1) line(px, px0, py0, RIGHT, py0, color);
        }

        text(px, LEFT, BOTTOM + 3, leftLabel, INK, 14);
        text(px, RIGHT - 11, BOTTOM + 3, "NOW", INK, 3);
        text(px, 2, BOTTOM + 13, footer, INK, 31);
        return px;
    }

    /** 1234 -> "1.2K", 6.4 -> "6.4", 0.25 -> ".25". At most 5 characters. */
    public static String compact(double v) {
        if (v >= 999_500_000) return String.format(Locale.ROOT, "%.0fB", v / 1e9);
        if (v >= 999_500) return trim(v / 1e6) + "M";
        if (v >= 9_995) return String.format(Locale.ROOT, "%.0fK", v / 1e3);
        if (v >= 999.5) return trim(v / 1e3) + "K";
        if (v >= 99.5) return String.format(Locale.ROOT, "%.0f", v);
        if (v >= 9.95) return String.format(Locale.ROOT, "%.0f", v);
        if (v >= 1) return String.format(Locale.ROOT, "%.1f", v);
        String s = String.format(Locale.ROOT, "%.2f", v);
        return s.startsWith("0") ? s.substring(1) : s;
    }

    private static String trim(double v) {
        String s = String.format(Locale.ROOT, "%.1f", v);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    private static void dot(byte[] px, int x, int y, byte c) {
        for (int dx = 0; dx <= 1; dx++) for (int dy = 0; dy <= 1; dy++) set(px, x + dx, y + dy, c);
    }

    private static void line(byte[] px, int x0, int y0, int x1, int y1, byte c) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx + dy;
        while (true) {
            dot(px, x0, y0, c);
            if (x0 == x1 && y0 == y1) break;
            int e2 = 2 * err;
            if (e2 >= dy) { err += dy; x0 += sx; }
            if (e2 <= dx) { err += dx; y0 += sy; }
        }
    }

    private static void set(byte[] px, int x, int y, byte c) {
        if (x >= 0 && y >= 0 && x < SIZE && y < SIZE) px[y * SIZE + x] = c;
    }

    // ---- 3x5 pixel font ----

    private static final Map<Character, String> FONT = new HashMap<>();
    static {
        String[] rows = {
                "A:010101111101101", "B:110101110101110", "C:011100100100011", "D:110101101101110", "E:111100110100111",
                "F:111100110100100", "G:011100101101011", "H:101101111101101", "I:111010010010111", "J:001001001101010",
                "K:101101110101101", "L:100100100100111", "M:101111111101101", "N:110101101101101", "O:010101101101010",
                "P:110101110100100", "Q:010101101110011", "R:110101110101101", "S:011100010001110", "T:111010010010010",
                "U:101101101101111", "V:101101101101010", "W:101101111111101", "X:101101010101101", "Y:101101010010010",
                "Z:111001010100111", "0:111101101101111", "1:010110010010111", "2:110001010100111", "3:110001010001110",
                "4:101101111001001", "5:111100110001110", "6:011100111101111", "7:111001010010010", "8:111101111101111",
                "9:111101111001110", ".:000000000000010", ",:000000000010100", "-:000000111000000", "+:000010111010000",
                "%:101001010100101", "/:001001010100100", "::000010000010000", "(:010100100100010", "):010001001001010",
                "~:000011110000000", "?:110001010000010", "':010010000000000", "&:010101010101011",
        };
        for (String r : rows) FONT.put(r.charAt(0), r.substring(2));
    }

    /** Writes text at (x, y), 4 pixels per character, cut to {@code maxChars}. */
    public static void text(byte[] px, int x, int y, String s, byte c, int maxChars) {
        s = s.toUpperCase(Locale.ROOT);
        if (s.length() > maxChars) s = s.substring(0, maxChars);
        for (int i = 0; i < s.length(); i++) {
            String glyph = FONT.get(s.charAt(i));
            if (glyph == null) continue;
            for (int b = 0; b < 15; b++) if (glyph.charAt(b) == '1') set(px, x + i * 4 + b % 3, y + b / 3, c);
        }
    }

    private ChartRaster() {}
}
