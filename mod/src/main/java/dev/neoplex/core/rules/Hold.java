package dev.neoplex.core.rules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * What players sold into a counter's Stock lately and can't be bought back yet, so staff have time to move it to Storage.
 * It only counts: held and free goods lie in the same chests. Counts are compared with the chests each time, and
 * whatever staff took out is taken off the held goods first, so a hold is never bigger than what's there.
 */
public final class Hold {
    /** Some goods sold together, on hold until a real time (milliseconds). */
    public record Lot(int n, long until) {}

    /** An item's lots, oldest first, and how many of it the chests held at the last look. */
    public static final class Goods {
        public final List<Lot> lots = new ArrayList<>();
        public int seen;
    }

    public final Map<String, Goods> goods = new HashMap<>();

    public boolean isEmpty() { return goods.isEmpty(); }

    /** A player sold n, and the chests now hold count. */
    public void sold(String id, int n, int count, long until) {
        if (n <= 0) return;
        Goods g = goods.computeIfAbsent(id, k -> new Goods());
        g.lots.add(new Lot(n, until));
        g.seen = count;
    }

    /** Free goods came (n above 0) or were bought (below 0) through a counter, so it isn't staff's doing. */
    public void traded(String id, int n) {
        Goods g = goods.get(id);
        if (g != null) g.seen = Math.max(0, g.seen + n);
    }

    /** Compares with the chests: count now lie there, and longest is how far away a hold may end (a clock set back can't stretch it). True when something changed. */
    public boolean look(String id, int count, long now, long longest) {
        Goods g = goods.get(id);
        if (g == null) return false;
        boolean changed = g.lots.removeIf(l -> l.until <= now || l.until > now + longest);
        int gone = g.seen - count;
        for (Iterator<Lot> it = g.lots.iterator(); gone > 0 && it.hasNext(); ) {
            Lot l = it.next();
            it.remove();
            changed = true;
            if (l.n > gone) { g.lots.add(0, new Lot(l.n - gone, l.until)); break; }
            gone -= l.n;
        }
        if (g.seen != count) { g.seen = count; changed = true; }
        if (g.lots.isEmpty()) { goods.remove(id); changed = true; }
        return changed;
    }

    /** How many of an item are on hold. */
    public int held(String id) {
        Goods g = goods.get(id);
        if (g == null) return 0;
        int n = 0;
        for (Lot l : g.lots) n += l.n;
        return Math.min(n, g.seen);
    }
}
