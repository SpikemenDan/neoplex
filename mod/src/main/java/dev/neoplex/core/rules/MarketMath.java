package dev.neoplex.core.rules;

/** Pure maths for the dynamic economy, kept free of Minecraft classes so it can be unit-tested. */
public final class MarketMath {
    /** Supply pressure halves every halfLifeHours. */
    public static double decay(double pressure, double hoursElapsed, double halfLifeHours) {
        if (pressure <= 0 || hoursElapsed <= 0) return Math.max(0, pressure);
        return pressure * Math.pow(0.5, hoursElapsed / halfLifeHours);
    }

    /** Government unit price: the listed price, halved once `elasticity` units are pressing on it, never below floor. */
    public static double unitPrice(double base, double pressure, double elasticity, double floor) {
        return base * Math.max(floor, 1.0 / (1.0 + Math.max(0, pressure) / elasticity));
    }

    /**
     * Payout for selling n units in one go: the exact area under the sliding price curve, so selling in one
     * batch or in many small ones pays the same.
     */
    public static long payout(double base, double pressure, int n, double elasticity, double floor) {
        if (n <= 0) return 0;
        double a = Math.max(0, pressure), b = a + n;
        // The curve base/(1+p/E) reaches the floor at p* = E(1/floor - 1).
        double knee = floor > 0 ? elasticity * (1.0 / floor - 1.0) : Double.POSITIVE_INFINITY;
        double total = 0;
        double curveEnd = Math.min(b, knee);
        if (a < curveEnd) total += base * elasticity * Math.log((1 + curveEnd / elasticity) / (1 + a / elasticity));
        double flatStart = Math.max(a, knee);
        if (b > flatStart) total += base * floor * (b - flatStart);
        return (long) Math.floor(total + 1e-9);
    }

    /** Exponential moving average for player prices. */
    public static double ema(double old, double sample, double alpha, boolean first) {
        return first ? sample : old + alpha * (sample - old);
    }

    private MarketMath() {}
}
