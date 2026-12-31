package dev.neoplex.core;

import dev.neoplex.core.rules.PickList;
import dev.neoplex.core.rules.PickList.Entry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PickListTest {
    private static Entry<String> on(String n) { return new Entry<>(n, n, true); }
    private static Entry<String> off(String n) { return new Entry<>(n, n, false); }

    @Test
    void onlineFirstThenByName() {
        assertEquals(List.of("alex", "Zoe", "bob", "Maya"), PickList.find(List.of(off("Maya"), on("Zoe"), off("bob"), on("alex")), "").shown());
    }

    @Test
    void similarNamesAllShowWithTheExactOneOnTop() {
        var all = List.of(on("Bobby"), on("xBob"), off("Bob"), on("B0b"), on("Bob_"));
        assertEquals(List.of("Bob", "Bob_", "Bobby", "xBob"), PickList.find(all, " bob ").shown());
    }

    @Test
    void longListsAreCutAndCounted() {
        List<Entry<String>> all = new ArrayList<>();
        for (int i = 0; i < 300; i++) all.add(off(String.format("Player%03d", i)));
        var f = PickList.find(all, "");
        assertEquals(PickList.SHOWN, f.shown().size());
        assertEquals(300 - PickList.SHOWN, f.more());
        assertEquals(List.of("Player277"), PickList.find(all, "277").shown());
    }

    @Test
    void nobodyMatches() { assertEquals(0, PickList.find(List.of(on("Bob")), ".*").shown().size()); }
}
