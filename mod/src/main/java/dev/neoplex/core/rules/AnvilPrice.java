package dev.neoplex.core.rules;

/**
 * Flat anvil pricing: each use pays only for what this one use does, never more because the item was used before.
 * Pure Java so it can be unit tested.
 */
public final class AnvilPrice {
    public static final int MATERIAL = 2, MERGE = 2, RENAME = 2;

    private AnvilPrice() {}

    /** Raising an enchantment to this level. {@code anvilCost} is the enchantment's rarity number (1 Sharpness, 2 Fortune/Looting, 4 Mending/Silk Touch). */
    public static int enchant(int anvilCost, int level) {
        return 2 * Math.max(1, anvilCost / 2) * level;
    }

    /** Mending the item: per repair material used, or a flat price when combining two worn items of the same kind. */
    public static int repair(boolean lessDamaged, int materials) {
        return materials > 0 ? MATERIAL * materials : lessDamaged ? MERGE : 0;
    }
}
