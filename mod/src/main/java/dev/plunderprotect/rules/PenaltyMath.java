package dev.plunderprotect.rules;

/** Pure maths for death penalties, kept free of Minecraft classes so it can be unit-tested. */
public final class PenaltyMath {
    /** flat + percent of net worth, capped (cap 0 = none). Never negative. */
    public static long penalty(long netWorth, long flat, double percent, long cap) {
        long p = flat + Math.round(Math.max(0, netWorth) * percent / 100.0);
        if (cap > 0) p = Math.min(p, cap);
        return Math.max(0, p);
    }

    private PenaltyMath() {}
}
