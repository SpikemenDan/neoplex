package dev.neoplex.core.rules;

/** Pure maths for land prices, kept free of Minecraft classes so it can be unit-tested. */
public final class LandMath {
    /**
     * base * (1 + percentPerOwned% * owned) * lootMultiplier + warrantFee.
     * Only the buyer's own land counts: teams get no discount (user rule, 2026-12-22).
     */
    public static long price(long base, double percentPerOwned, int ownedChunks,
                             boolean unlooted, double lootMultiplier, long warrantFee) {
        return price(base, percentPerOwned, ownedChunks, unlooted, lootMultiplier, warrantFee, false);
    }

    /** compound: price grows by percentPerOwned on top of the last chunk's price (exponential), else linearly. */
    public static long price(long base, double percentPerOwned, int ownedChunks,
                             boolean unlooted, double lootMultiplier, long warrantFee, boolean compound) {
        int n = Math.max(0, ownedChunks);
        double p = compound ? base * Math.pow(1.0 + percentPerOwned / 100.0, n)
                : base * (1.0 + percentPerOwned / 100.0 * n);
        if (!Double.isFinite(p) || p > 1e15) p = 1e15;
        if (unlooted) p *= lootMultiplier;
        return Math.max(0, Math.round(p)) + Math.max(0, warrantFee);
    }

    public static long refund(long paid, double share) {
        return Math.max(0, Math.round(paid * share));
    }

    private LandMath() {}
}
