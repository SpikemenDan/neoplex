package dev.neoplex.core.data;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * One player's money log: the newest entries, what each kind came to per day, and everything that ever went to debt.
 * Both lists are capped, so the world file stays small. PlayerRecord saves it.
 */
public final class MoneyLog {
    public static final int KEEP = 200, DAYS = 30;
    static final long TOGETHER = 10 * 60_000L;

    /** amount is signed (what the player gained or lost); debt is how much of it brought a bank below zero back up; count is how many of an item. */
    public record Entry(long at, String kind, long amount, long debt, int count, String note) {
        public String write() { return at + "|" + kind + "|" + amount + "|" + debt + "|" + count + "|" + note; }

        public static Entry read(String s) {
            String[] f = s.split("\\|", 6);
            try { return new Entry(Long.parseLong(f[0]), f[1], Long.parseLong(f[2]), Long.parseLong(f[3]), Integer.parseInt(f[4]), f[5]); }
            catch (RuntimeException e) { return null; }
        }
    }

    public final List<Entry> entries = new ArrayList<>(); // oldest first
    public final TreeMap<Long, TreeMap<String, Long>> days = new TreeMap<>(); // epoch day -> kind -> total, "debt" for what went to debt
    public long debtPaid; // since the log began

    /** Adds one. The same goods again within ten minutes (join is true) add to the last line instead of making a new one. */
    public void add(long now, long day, String kind, long amount, long debt, int count, String note, boolean join) {
        note = note == null ? "" : note;
        Entry last = entries.isEmpty() ? null : entries.get(entries.size() - 1);
        if (join && last != null && last.kind.equals(kind) && last.note.equals(note) && now - last.at < TOGETHER)
            entries.set(entries.size() - 1, new Entry(now, kind, last.amount + amount, last.debt + debt, last.count + count, note));
        else entries.add(new Entry(now, kind, amount, debt, count, note));
        while (entries.size() > KEEP) entries.remove(0);
        var today = days.computeIfAbsent(day, k -> new TreeMap<>());
        today.merge(kind, amount, Long::sum);
        if (debt > 0) today.merge("debt", debt, Long::sum);
        debtPaid += debt;
        while (days.size() > DAYS) days.pollFirstEntry();
    }

    /** What each kind came to over the last n days, today included. */
    public TreeMap<String, Long> totals(long today, int n) {
        TreeMap<String, Long> out = new TreeMap<>();
        days.tailMap(today - n, false).values().forEach(d -> d.forEach((k, v) -> out.merge(k, v, Long::sum)));
        return out;
    }
}
