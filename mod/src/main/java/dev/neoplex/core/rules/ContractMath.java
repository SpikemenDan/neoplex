package dev.neoplex.core.rules;

/** Pure Java contract math (kept apart from Minecraft classes so unit tests run directly). */
public final class ContractMath {
    public record Order(String id, String itemId, long needed, long delivered, long payPerUnit, long expiresAt) {
        public long remaining() { return Math.max(0, needed - delivered); }
        public boolean complete() { return remaining() == 0; }
    }

    public static long payout(long qty, long payPerUnit) {
        return qty <= 0 || payPerUnit <= 0 ? 0 : qty * payPerUnit;
    }

    private ContractMath() {}
}
