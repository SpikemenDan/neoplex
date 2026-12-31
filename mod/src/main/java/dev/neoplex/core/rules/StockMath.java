package dev.neoplex.core.rules;

/**
 * Government prices come only from warehouse stock. With base value b, target stock T and empty-warehouse
 * multiplier m, the price of one unit when the warehouse holds s is
 *
 *     price(s) = b * m * T / (T * (m - 1) + s)
 *
 * so it is m*b when empty, exactly b at the target and heads toward zero (no floor) as stock grows.
 * Batches are priced one unit at a time: selling a unit moves the stock from s to s+1 and pays price(s+1);
 * buying that unit back charges the same price(s+1). Selling and buying the same units comes out even, and
 * splitting a sale into parts pays the same as one sale. Pure Java so it can be unit tested.
 */
public final class StockMath {

    public static double price(double base, double target, double mult, double stock) {
        if (base <= 0) return 0;
        double t = Math.max(1e-9, target);
        return base * mult * t / (t * (mult - 1) + Math.max(0, stock));
    }

    /** Target stock: a fixed money amount's worth of the item, within limits. */
    public static double target(double base, double targetValue, double min, double max) {
        if (base <= 0) return max;
        return Math.max(min, Math.min(max, targetValue / base));
    }

    /** Exact payout for selling n units into a warehouse holding {@code stock}: price(s+1) + ... + price(s+n). */
    public static double sellValue(double base, double target, double mult, long stock, long n) {
        double sum = 0;
        for (long j = 1; j <= n; j++) sum += price(base, target, mult, stock + j);
        return sum;
    }

    /** Exact cost for buying n units from a warehouse holding {@code stock}: price(s) + price(s-1) + ... + price(s-n+1). */
    public static double buyValue(double base, double target, double mult, long stock, long n) {
        double sum = 0;
        for (long j = 0; j < n; j++) sum += price(base, target, mult, stock - j);
        return sum;
    }

    /** Spurs paid to a seller: rounded down, so no rounding profit is possible. */
    public static long payout(double exact) { return (long) Math.floor(exact + 1e-9); }

    /** Spurs charged to a buyer: rounded up. */
    public static long charge(double exact) { return (long) Math.ceil(exact - 1e-9); }

    /** The sizes goods trade in. */
    private static final int[] BUNDLES = {1, 8, 16, 64};
    public static final double BUNDLE_WORTH = 4;

    /** How many of an item trade at once: the smallest bundle worth 4 or more at its normal price, so no sale rounds to nothing. */
    public static int bundle(double normalPrice, int maxStack) {
        int n = 1;
        for (int b : BUNDLES) {
            if (b > maxStack) break;
            n = b;
            if (b * normalPrice >= BUNDLE_WORTH - 1e-9) break;
        }
        return n;
    }

    /** The amounts on a shop's buttons: one bundle, a few, and a full stack. */
    public static int[] amounts(int bundle, int maxStack) {
        int mid = bundle == 1 ? 8 : 32, most = Math.max(bundle, maxStack / bundle * bundle);
        return mid > bundle && mid < most ? new int[] {bundle, mid, most} : most > bundle ? new int[] {bundle, most} : new int[] {bundle};
    }

    /**
     * The price of one item as every screen shows it: 2 decimals at most, "6.69", "0.1", "1,024". Money itself is whole;
     * a sale's total is rounded by payout and charge.
     */
    public static String each(double price) {
        double v = price > 0 ? Math.max(0.01, price) : 0;
        java.text.DecimalFormat f = new java.text.DecimalFormat("#,##0.##", java.text.DecimalFormatSymbols.getInstance(java.util.Locale.ROOT));
        f.setRoundingMode(java.math.RoundingMode.HALF_UP);
        return f.format(v);
    }

    /** "1,234 Plex" as "1,234.00 Plex", for the corner display. Only looks: money is whole. Anything else stays as it is. */
    public static String cents(String amount) { return amount.replaceFirst("^(-?[\\d,]*\\d)(?= ?$| \\D)", "$1.00"); }

    /** "1,047" as a number. */
    public static long whole(String digits) { try { return Long.parseLong(digits.replace(",", "")); } catch (NumberFormatException e) { return 0; } }

    /** What a list shows beside an item: the price of one, or of a whole bundle, which is whole like all money and never looks free. */
    public static double shown(double price, int bundle) { return bundle <= 1 || price <= 0 ? price : Math.max(1, Math.round(price * bundle)); }

    /** How every screen writes a stock: "5 Units", "5 Stacks", "5 Stacks and 5 Units", or "0". A stack is the item's own size; what doesn't stack counts in units. */
    public static String amount(long n, int stack) {
        if (n <= 0) return "0";
        long s = stack > 1 ? n / stack : 0, u = n - s * stack;
        String a = s == 0 ? "" : String.format(java.util.Locale.ROOT, "%,d %s", s, s == 1 ? "Stack" : "Stacks"), b = u == 0 ? "" : String.format(java.util.Locale.ROOT, "%,d %s", u, u == 1 ? "Unit" : "Units");
        return a.isEmpty() ? b : b.isEmpty() ? a : a + " and " + b;
    }

    /** An age bonus on a sale, rounded down, so selling one at a time never earns more than selling a stack. */
    public static long agedBonus(long payout, double bonus) { return (long) Math.floor(payout * bonus + 1e-9); }

    /** The first Vintage with the biggest age bonus, or 0 when age pays nothing. */
    public static int topVintage(double perVintage, double mostBonus) {
        return perVintage <= 0 || mostBonus <= 0 ? 0 : (int) Math.max(1, Math.ceil(mostBonus / perVintage - 1e-9));
    }

    /** "50 Minutes", "1 Hour", "1 Hour 40 Minutes". */
    public static String span(long minutes) {
        long h = minutes / 60, m = minutes % 60;
        String a = h == 0 ? "" : h + (h == 1 ? " Hour" : " Hours"), b = m == 0 && h > 0 ? "" : m + (m == 1 ? " Minute" : " Minutes");
        return a.isEmpty() ? b : b.isEmpty() ? a : a + " " + b;
    }

    /**
     * The Vintages a price list shows: 0 (fresh) up to the one where the age bonus stops growing. When that's more than fit
     * in {@code columns}, evenly spread ones, both ends included. Empty when age pays nothing.
     */
    public static int[] vintages(double perVintage, double mostBonus, int columns) {
        double top = topVintage(perVintage, mostBonus);
        if (top == 0) return new int[0];
        int n = (int) Math.min(top, columns - 1);
        int[] v = new int[n + 1];
        for (int k = 0; k <= n; k++) v[k] = (int) Math.round(top * k / n);
        return v;
    }

    private StockMath() {}
}
