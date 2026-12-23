package dev.neoplex.core.rules;

/** Pure maths for shipping, kept apart so it can be unit-tested. */
public final class ShipMath {

    /** Pay share for a port at {@code dist} from the centre: min at the launch border, rising in step, capped at max. */
    public static double payRate(double dist, double launchBorder, double min, double max) {
        if (launchBorder <= 0) return min;
        double r = min * (dist / launchBorder);
        return Math.max(min, Math.min(max, r));
    }

    /** Hauling pay for cargo worth {@code value}, rounded down. */
    public static long pay(long value, double rate) {
        return (long) Math.floor(Math.max(0, value) * rate + 1e-9);
    }

    private ShipMath() {}
}
