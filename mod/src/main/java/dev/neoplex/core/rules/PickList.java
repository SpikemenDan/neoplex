package dev.neoplex.core.rules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Which players a list shows, and in what order. Similar names all stay, next to each other. */
public final class PickList {
    /** Most rows on a page (a page can carry 200), and how long a list gets before it has a search box. */
    public static final int SHOWN = 40, SEARCH_FROM = 9;

    /** {@code first} puts someone above the rest: they're online, or the only ones who can be picked. */
    public record Entry<T>(T who, String name, boolean first) {}

    /** The rows to show, and how many more matched. */
    public record Found<T>(List<T> shown, int more) {}

    public static <T> Found<T> find(List<Entry<T>> all, String typed) {
        String q = typed.trim().toLowerCase(Locale.ROOT);
        List<Entry<T>> hits = new ArrayList<>(all.stream().filter(e -> e.name.toLowerCase(Locale.ROOT).contains(q)).toList());
        hits.sort(Comparator.comparingInt((Entry<T> e) -> q.isEmpty() ? 0 : rank(e.name.toLowerCase(Locale.ROOT), q))
                .thenComparing(e -> !e.first).thenComparing(e -> e.name.toLowerCase(Locale.ROOT)).thenComparing(Entry::name));
        return new Found<>(hits.stream().limit(SHOWN).map(Entry::who).toList(), Math.max(0, hits.size() - SHOWN));
    }

    /** The whole name, then names that start with it, then the rest. */
    private static int rank(String name, String q) { return name.equals(q) ? 0 : name.startsWith(q) ? 1 : 2; }

    private PickList() {}
}
