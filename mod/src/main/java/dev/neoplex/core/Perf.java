package dev.neoplex.core;

import java.util.Map;
import java.util.TreeMap;

/**
 * Cheap timing of Neoplex Core's own work on the server thread, shown by /ppadmin perf.
 * Two nanoTime calls per measured call; nothing is allocated on the hot path.
 */
public final class Perf {
    private static final class Stat { long calls, nanos, worst; }
    private static final Map<String, Stat> STATS = new TreeMap<>();
    private static long sinceMillis = System.currentTimeMillis();

    public static synchronized void add(String name, long startNanos) {
        long dt = System.nanoTime() - startNanos;
        Stat s = STATS.get(name);
        if (s == null) STATS.put(name, s = new Stat());
        s.calls++;
        s.nanos += dt;
        if (dt > s.worst) s.worst = dt;
    }

    public static void run(String name, Runnable r) {
        long t = System.nanoTime();
        try { r.run(); } finally { add(name, t); }
    }

    /** One line per measured part: share of a 50 ms tick it costs on average, calls, average and worst call. */
    public static synchronized String report() {
        double secs = Math.max(1, (System.currentTimeMillis() - sinceMillis) / 1000.0);
        long total = 0;
        for (Stat s : STATS.values()) total += s.nanos;
        StringBuilder b = new StringBuilder(String.format("Neoplex Core over %.0f s: %.3f ms per tick on average (%.2f%% of a 50 ms tick)",
                secs, total / 1e6 / (secs * 20), total / 1e6 / (secs * 20) / 50 * 100));
        STATS.entrySet().stream().sorted((x, y) -> Long.compare(y.getValue().nanos, x.getValue().nanos)).forEach(e -> {
            Stat s = e.getValue();
            b.append(String.format("%n  %s: %d calls, avg %.3f ms, worst %.2f ms", e.getKey(), s.calls, s.nanos / 1e6 / s.calls, s.worst / 1e6));
        });
        return b.toString();
    }

    public static synchronized void reset() {
        STATS.clear();
        sinceMillis = System.currentTimeMillis();
    }

    private Perf() {}
}
