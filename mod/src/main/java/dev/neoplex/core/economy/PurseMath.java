package dev.neoplex.core.economy;

import java.util.LinkedHashMap;
import java.util.Map;

/** Pure math helpers for top-down purse coin consolidation and compact slot count labels. */
public final class PurseMath {
    private PurseMath() {}

    /** Breaks a total spur value into the fewest coins starting from the highest denomination downward (no 64 cap). */
    public static Map<String, Long> consolidate(long total, Map<String, Integer> denominations) {
        Map<String, Long> out = new LinkedHashMap<>();
        long left = Math.max(0, total);
        for (var e : denominations.entrySet()) {
            int unit = e.getValue();
            if (unit <= 0) continue;
            long count = left / unit;
            if (count > 0) {
                out.put(e.getKey(), count);
                left -= count * unit;
            }
        }
        return out;
    }

    /** Formats a slot count for an 18x18 inventory square without overflowing at large values. */
    public static String formatCount(long n) {
        if (n <= 0) return "";
        if (n < 1_000) return Long.toString(n);
        if (n < 10_000) return compact(n, 1_000, "k");
        if (n < 1_000_000) return (n / 1_000) + "k";
        if (n < 10_000_000) return compact(n, 1_000_000, "M");
        if (n < 1_000_000_000) return (n / 1_000_000) + "M";
        return (n / 1_000_000_000) + "B";
    }

    private static String compact(long n, long unit, String suffix) {
        long whole = n / unit;
        long tenths = (n % unit) / (unit / 10);
        return tenths == 0 ? whole + suffix : whole + "." + tenths + suffix;
    }
}
