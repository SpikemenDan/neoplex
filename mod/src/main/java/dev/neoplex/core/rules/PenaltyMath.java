package dev.neoplex.core.rules;

/** Pure maths for death penalties, kept free of Minecraft classes so it can be unit-tested. */
public final class PenaltyMath {
    /** flat + percent of net worth, capped (cap 0 = none). Never negative. */
    public static long penalty(long netWorth, long flat, double percent, long cap) {
        long p = flat + Math.round(Math.max(0, netWorth) * percent / 100.0);
        if (cap > 0) p = Math.min(p, cap);
        return Math.max(0, p);
    }

    private PenaltyMath() {}

    /** A value as short text: whole from 100 up, otherwise at most two decimals, and never 0 for something worth a little. */
    public static String shortNumber(double v) {
        if (v > 0 && v < 0.01) v = 0.01;
        return new java.text.DecimalFormat(Math.abs(v) >= 100 ? "#,##0" : "0.##", java.text.DecimalFormatSymbols.getInstance(java.util.Locale.ROOT)).format(v);
    }
}
