package dev.neoplex.core.rules;

import java.util.ArrayList;
import java.util.List;

/**
 * A price history: one point per time bucket (an hour or a day), kept in time order.
 * Setting a value for the current bucket overwrites it, so the last point is always the latest price.
 */
public final class Series {
    public final List<Long> keys = new ArrayList<>();
    public final List<Double> values = new ArrayList<>();

    public void set(long bucket, double value) {
        int n = keys.size();
        if (n > 0 && keys.get(n - 1) == bucket) { values.set(n - 1, value); return; }
        if (n > 0 && keys.get(n - 1) > bucket) return; // clock went backwards: ignore
        keys.add(bucket);
        values.add(value);
    }

    public void add(long bucket, double amount) {
        int n = keys.size();
        if (n > 0 && keys.get(n - 1) == bucket) { values.set(n - 1, values.get(n - 1) + amount); return; }
        set(bucket, amount);
    }

    /** Drops points older than {@code oldest}. */
    public void prune(long oldest) {
        while (!keys.isEmpty() && keys.get(0) < oldest) { keys.remove(0); values.remove(0); }
    }

    /** The value in force at {@code bucket}: the latest point at or before it, else the first point, else NaN. */
    public double at(long bucket) {
        double v = Double.NaN;
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i) <= bucket) v = values.get(i);
            else { if (Double.isNaN(v)) v = values.get(i); break; }
        }
        return v;
    }

    public int size() { return keys.size(); }
    public long bucket(int i) { return keys.get(i); }
    public double value(int i) { return values.get(i); }
}
