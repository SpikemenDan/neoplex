package dev.neoplex.core.rules;

/** Pure maths for land prices, kept free of Minecraft classes so it can be unit-tested. */
public final class LandMath {
    /**
     * base * (1 + percentPerOwned% * owned) * (1 - teamDiscount) * lootMultiplier + warrantFee.
     * teamDiscount = min(perMember% * otherMembers, max%).
     */
    public static long price(long base, double percentPerOwned, int ownedChunks,
                             int otherTeamMembers, double discountPerMember, double discountMax,
                             boolean unlooted, double lootMultiplier, long warrantFee) {
        return price(base, percentPerOwned, ownedChunks, otherTeamMembers, discountPerMember, discountMax, unlooted, lootMultiplier, warrantFee, false);
    }

    /** compound: price grows by percentPerOwned on top of the last chunk's price (exponential), else linearly. */
    public static long price(long base, double percentPerOwned, int ownedChunks,
                             int otherTeamMembers, double discountPerMember, double discountMax,
                             boolean unlooted, double lootMultiplier, long warrantFee, boolean compound) {
        int n = Math.max(0, ownedChunks);
        double p = compound ? base * Math.pow(1.0 + percentPerOwned / 100.0, n)
                : base * (1.0 + percentPerOwned / 100.0 * n);
        if (!Double.isFinite(p) || p > 1e15) p = 1e15;
        double discount = Math.min(discountPerMember * Math.max(0, otherTeamMembers), discountMax) / 100.0;
        p *= (1.0 - discount);
        if (unlooted) p *= lootMultiplier;
        return Math.max(0, Math.round(p)) + Math.max(0, warrantFee);
    }

    public static long refund(long paid, double share) {
        return Math.max(0, Math.round(paid * share));
    }

    private LandMath() {}
}
