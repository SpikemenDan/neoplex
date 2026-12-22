package dev.neoplex.core.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The itemTargets config list: "item_id=price/supply", where either side may be "auto". Pure Java so it can be
 * unit tested.
 */
public final class ItemTargets {
    /** One item's overrides; null means "auto" (use the worked-out value). */
    public record Target(Double price, Double supply) {
        static final Target AUTO = new Target(null, null);
    }

    public static boolean valid(String line) {
        try {
            parse(line);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static Target parse(String line) {
        int eq = line.indexOf('='), slash = line.indexOf('/', eq + 1);
        if (eq <= 0 || slash < 0) throw new IllegalArgumentException(line);
        return new Target(number(line.substring(eq + 1, slash)), number(line.substring(slash + 1)));
    }

    /** A positive number, or null for "auto". */
    public static Double number(String s) {
        s = s.trim();
        if (s.equalsIgnoreCase("auto")) return null;
        double v = Double.parseDouble(s);
        if (!(v > 0) || v > 1e9) throw new IllegalArgumentException("Use a number above 0 (at most 1,000,000,000), or auto.");
        return v;
    }

    public static Target get(List<? extends String> lines, String id) {
        for (String l : lines)
            if (l.startsWith(id) && l.length() > id.length() && l.charAt(id.length()) == '=' && valid(l)) return parse(l);
        return Target.AUTO;
    }

    /** The list with one side of one item's targets changed. An item left with both sides on auto drops out. */
    public static List<String> with(List<? extends String> lines, String id, boolean price, Double value) {
        Target t = get(lines, id);
        t = price ? new Target(value, t.supply()) : new Target(t.price(), value);
        List<String> out = new ArrayList<>();
        for (String l : lines) if (!l.startsWith(id + "=")) out.add(l);
        if (t.price() != null || t.supply() != null) out.add(id + "=" + text(t.price()) + "/" + text(t.supply()));
        return out;
    }

    public static String text(Double v) {
        if (v == null) return "auto";
        return v == Math.rint(v) ? String.format(Locale.ROOT, "%.0f", v) : v.toString();
    }

    private ItemTargets() {}
}
