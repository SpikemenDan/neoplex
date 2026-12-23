package dev.neoplex.core.rules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Works out a base value for every item from a few hand-set raw material values and the game's recipes.
 * A crafted item is worth the cheapest way to make it: its ingredients (cheapest option for each slot),
 * plus any extra cost such as furnace fuel, plus a small crafting markup, divided by how many it makes.
 * Hand-set values always win. Pure Java so it can be unit tested.
 */
public final class ValueSolver {

    /** One recipe: makes {@code count} of {@code output}; each slot lists the items that can fill it. */
    public record Recipe(String id, String output, int count, List<List<String>> slots, double extraCost, double extraMarkup) {
        public Recipe(String id, String output, int count, List<List<String>> slots, double extraCost) {
            this(id, output, count, slots, extraCost, 0);
        }
        public Recipe(String output, int count, List<List<String>> slots, double extraCost) {
            this("", output, count, slots, extraCost, 0);
        }
    }

    public static Map<String, Double> solve(Map<String, Double> seeds, List<Recipe> recipes, double markup, int maxPasses, double cap) {
        return solve(seeds, recipes, markup, maxPasses, cap, null);
    }

    /** As above; {@code via} (if not null) is filled with the recipe id each derived value came from. */
    public static Map<String, Double> solve(Map<String, Double> seeds, List<Recipe> recipes, double markup, int maxPasses, double cap,
                                            Map<String, String> via) {
        return solve(seeds, recipes, markup, maxPasses, cap, via, Map.of());
    }

    /** As above; {@code remainders} maps an ingredient to what the recipe gives back (a bucket for a milk bucket), which doesn't count toward the cost. */
    public static Map<String, Double> solve(Map<String, Double> seeds, List<Recipe> recipes, double markup, int maxPasses, double cap,
                                            Map<String, String> via, Map<String, String> remainders) {
        return solve(seeds, Map.of(), recipes, markup, maxPasses, cap, via, remainders);
    }

    /** As above; {@code starting} values (from tags) are used until a recipe gives a lower one (meat cut into two pieces). */
    public static Map<String, Double> solve(Map<String, Double> seeds, Map<String, Double> starting, List<Recipe> recipes, double markup, int maxPasses, double cap,
                                            Map<String, String> via, Map<String, String> remainders) {
        Map<String, Double> v = new HashMap<>(starting);
        v.putAll(seeds);
        for (int pass = 0; pass < maxPasses; pass++) {
            boolean changed = false;
            for (Recipe r : recipes) {
                if (r.count() <= 0 || r.slots().isEmpty() || seeds.containsKey(r.output())) continue;
                double cost = r.extraCost();
                boolean known = true;
                for (List<String> slot : r.slots()) {
                    double best = Double.MAX_VALUE;
                    for (String id : slot) {
                        Double x = v.get(id);
                        if (x == null) continue;
                        String back = remainders.get(id);
                        if (back != null) {
                            Double b = v.get(back);
                            if (b == null) continue; // can't tell what it's worth yet
                            x = Math.max(0, x - b);
                        }
                        if (x < best) best = x;
                    }
                    if (best == Double.MAX_VALUE) { known = false; break; }
                    cost += best;
                }
                if (!known) continue;
                double unit = Math.min(cap, cost * (1 + markup + r.extraMarkup()) / r.count());
                Double old = v.get(r.output());
                if (old == null || unit < old - 1e-9) {
                    v.put(r.output(), unit);
                    if (via != null) via.put(r.output(), r.id());
                    changed = true;
                }
            }
            if (!changed) break;
        }
        return v;
    }

    /** Whether a list of patterns includes an item. Later lines win; a leading '-' takes items back out. */
    public static boolean listed(List<? extends String> patterns, String id) {
        boolean in = false;
        for (String p : patterns) {
            boolean out = p.startsWith("-");
            if (glob(out ? p.substring(1) : p, id)) in = !out;
        }
        return in;
    }

    /** Matches "namespace:path" against a pattern where '*' stands for any run of characters. */
    public static boolean glob(String pattern, String id) {
        if (!pattern.contains("*")) return pattern.equals(id);
        String[] parts = pattern.split("\\*", -1);
        int pos = 0;
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i];
            if (i == 0) {
                if (!id.startsWith(p)) return false;
                pos = p.length();
            } else if (i == parts.length - 1) {
                return id.length() - p.length() >= pos && id.endsWith(p);
            } else {
                int at = id.indexOf(p, pos);
                if (at < 0) return false;
                pos = at + p.length();
            }
        }
        return true;
    }

    /** Applies "pattern=value" lines to the given item ids; later lines win; exact ids beat patterns. */
    public static Map<String, Double> seeds(List<? extends String> lines, Iterable<String> allIds) {
        Map<String, Double> out = new HashMap<>();
        List<String[]> globs = new ArrayList<>();
        Map<String, Double> exact = new HashMap<>();
        for (String line : lines) {
            int eq = line.lastIndexOf('=');
            if (eq <= 0) continue;
            String pat = line.substring(0, eq).trim();
            try {
                double val = Double.parseDouble(line.substring(eq + 1).trim());
                if (pat.contains("*")) globs.add(new String[]{pat, Double.toString(val)});
                else exact.put(pat, val);
            } catch (NumberFormatException ignored) {
            }
        }
        for (String id : allIds) {
            for (String[] g : globs) if (glob(g[0], id)) out.put(id, Double.parseDouble(g[1]));
            Double e = exact.get(id);
            if (e != null) out.put(id, e);
        }
        return out;
    }

    private ValueSolver() {}
}
