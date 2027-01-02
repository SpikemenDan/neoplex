package dev.neoplex.core.rules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pooled market groups for truly interchangeable item variations (e.g. Eggs = egg + duck_egg).
 * Members share one warehouse stock, one market price, and one JEI-style cycling slot in price lists,
 * while counter shelves still list every in-stock variation individually so buyers can pick the exact item.
 * Pure Java so it can be unit tested.
 */
public final class MarketGroups {

    /** One configured group: display name, canonical anchor id (first active member), and ordered member ids. */
    public record Group(String name, String canonical, List<String> members) {}

    /** Parsed group table supporting fast canonical lookup and filtering to active/installed items. */
    public static final class Table {
        public static final Table EMPTY = new Table(List.of());

        private final List<Group> groups;
        private final Map<String, Group> byMember;

        public Table(List<Group> groups) {
            this.groups = List.copyOf(groups);
            Map<String, Group> m = new HashMap<>();
            for (Group g : groups) {
                for (String id : g.members()) m.putIfAbsent(id, g);
            }
            this.byMember = Collections.unmodifiableMap(m);
        }

        public List<Group> groups() { return groups; }

        public Group groupOf(String id) { return id == null ? null : byMember.get(id); }

        /** Canonical pool key for stock, pricing, history and shipping; returns {@code id} when ungrouped. */
        public String canonical(String id) {
            Group g = groupOf(id);
            return g == null ? id : g.canonical();
        }

        public boolean sameGroup(String a, String b) {
            if (a == null || b == null) return false;
            return canonical(a).equals(canonical(b));
        }

        public String nameOf(String id) {
            Group g = groupOf(id);
            return g == null ? null : g.name();
        }

        public List<String> membersOf(String id) {
            Group g = groupOf(id);
            return g == null ? List.of(id) : g.members();
        }

        public boolean isCanonical(String id) {
            Group g = groupOf(id);
            return g == null || g.canonical().equals(id);
        }

        /**
         * Returns a filtered table containing only members matching {@code active}.
         * Groups with fewer than 2 active members are dropped so singletons behave like normal items.
         */
        public Table filter(java.util.function.Predicate<String> active) {
            List<Group> out = new ArrayList<>();
            for (Group g : groups) {
                List<String> kept = new ArrayList<>();
                for (String id : g.members()) if (active.test(id)) kept.add(id);
                if (kept.size() >= 2) out.add(new Group(g.name(), kept.get(0), List.copyOf(kept)));
            }
            return out.isEmpty() ? EMPTY : new Table(out);
        }
    }

    /** Duration (ms) each variant displays before advancing to the next, matching JEI's cadence. */
    public static final long CYCLE_MS = 1200L;

    /** Index of the currently shown variant for a cycling group icon. */
    public static int cycleIndex(long nowMs, int count) {
        return count <= 1 ? 0 : (int) Math.floorMod(nowMs / CYCLE_MS, count);
    }

    /** Validates a config line: {@code "Group Name=namespace:item1,namespace:item2,..."}. */
    public static boolean valid(String line) {
        if (line == null) return false;
        int eq = line.indexOf('=');
        if (eq <= 0 || eq == line.length() - 1) return false;
        String name = line.substring(0, eq).trim();
        if (name.isEmpty()) return false;
        int count = 0;
        for (String raw : line.substring(eq + 1).split(",")) {
            String id = raw.trim();
            if (id.isEmpty()) continue;
            if (!id.contains(":")) return false;
            count++;
        }
        return count >= 2;
    }

    /** Parses config lines into a {@link Table}. Earlier lines win if an item appears twice. */
    public static Table parse(List<? extends String> lines) {
        if (lines == null || lines.isEmpty()) return Table.EMPTY;
        List<Group> groups = new ArrayList<>();
        Set<String> claimed = new LinkedHashSet<>();
        Map<String, Boolean> names = new LinkedHashMap<>();
        for (String line : lines) {
            if (!valid(line)) continue;
            int eq = line.indexOf('=');
            String name = line.substring(0, eq).trim();
            if (names.containsKey(name)) continue;
            List<String> members = new ArrayList<>();
            for (String raw : line.substring(eq + 1).split(",")) {
                String id = raw.trim();
                if (!id.isEmpty() && id.contains(":") && !claimed.contains(id) && !members.contains(id)) members.add(id);
            }
            if (members.size() >= 2) {
                names.put(name, Boolean.TRUE);
                claimed.addAll(members);
                groups.add(new Group(name, members.get(0), List.copyOf(members)));
            }
        }
        return groups.isEmpty() ? Table.EMPTY : new Table(groups);
    }

    /** Encodes a slot key for {@code MenuPayload.SLOTS}: {@code "id1|id2~Group Name"} for groups, plain {@code id} otherwise. */
    public static String encodeSlotKey(String id, String groupName, List<String> members) {
        if (groupName == null || members == null || members.size() < 2) return id;
        return String.join("|", members) + "~" + groupName;
    }

    /** Decoded slot key from {@code MenuPayload.SLOTS}. */
    public record SlotKey(String canonical, String groupName, List<String> members) {
        public boolean isGroup() { return groupName != null && members.size() >= 2; }
    }

    /** Decodes a slot key produced by {@link #encodeSlotKey}. Plain item IDs decode cleanly for backward compatibility. */
    public static SlotKey decodeSlotKey(String encoded) {
        if (encoded == null || encoded.isEmpty()) return new SlotKey("", null, List.of());
        int tilde = encoded.indexOf('~');
        String idsPart = tilde >= 0 ? encoded.substring(0, tilde) : encoded;
        String name = tilde >= 0 && tilde + 1 < encoded.length() ? encoded.substring(tilde + 1) : null;
        if (!idsPart.contains("|")) return new SlotKey(idsPart, null, List.of(idsPart));
        String[] parts = idsPart.split("\\|");
        List<String> list = new ArrayList<>(parts.length);
        for (String p : parts) if (!p.isEmpty()) list.add(p);
        if (list.isEmpty()) return new SlotKey("", null, List.of());
        return new SlotKey(list.get(0), name, List.copyOf(list));
    }

    private MarketGroups() {}
}
