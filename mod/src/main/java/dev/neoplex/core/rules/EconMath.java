package dev.neoplex.core.rules;

/** Small pure maths helpers, kept apart so they can be unit-tested. */
public final class EconMath {

    /** Moves {@code current} toward {@code target} by at most {@code maxChange} (a share, e.g. 0.03), then keeps it in [min, max]. */
    public static double step(double current, double target, double maxChange, double min, double max) {
        double t = Math.max(min, Math.min(max, target));
        double lo = current * (1 - maxChange), hi = current * (1 + maxChange);
        double next = Math.max(lo, Math.min(hi, t));
        return Math.max(min, Math.min(max, next));
    }

    public static double clamp(double v, double min, double max) { return Math.max(min, Math.min(max, v)); }

    private EconMath() {}
}
