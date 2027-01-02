package dev.neoplex.core;

import dev.neoplex.core.rules.MarketGroups;
import dev.neoplex.core.rules.OeiReplacements;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MarketGroupsTest {

    @Test
    void parsesAndResolvesCanonicalGroups() {
        var table = MarketGroups.parse(List.of(
                "Eggs=minecraft:egg,naturalist:duck_egg",
                "Mushrooms=minecraft:brown_mushroom,minecraft:red_mushroom",
                "InvalidOnlyOne=minecraft:dirt",
                "BadNoColon=foo,bar"
        ));

        assertEquals(2, table.groups().size());
        assertEquals("minecraft:egg", table.canonical("minecraft:egg"));
        assertEquals("minecraft:egg", table.canonical("naturalist:duck_egg"));
        assertTrue(table.sameGroup("minecraft:egg", "naturalist:duck_egg"));
        assertFalse(table.sameGroup("minecraft:egg", "minecraft:brown_mushroom"));
        assertEquals("Eggs", table.nameOf("naturalist:duck_egg"));
        assertNull(table.nameOf("minecraft:dirt"));
        assertTrue(table.isCanonical("minecraft:egg"));
        assertFalse(table.isCanonical("naturalist:duck_egg"));
        assertEquals(List.of("minecraft:egg", "naturalist:duck_egg"), table.membersOf("naturalist:duck_egg"));
        assertEquals(List.of("minecraft:dirt"), table.membersOf("minecraft:dirt"));
    }

    @Test
    void filterDropsSingletonsAndReanchorsCanonical() {
        var table = MarketGroups.parse(List.of(
                "Eggs=minecraft:egg,naturalist:duck_egg",
                "Red Grapes=vinery:red_grape,vinery:taiga_grapes_red,vinery:savanna_grapes_red"
        ));
        var active = Set.of("minecraft:egg", "vinery:taiga_grapes_red", "vinery:savanna_grapes_red");
        var filtered = table.filter(active::contains);

        // Eggs only has 1 active member -> drops out and behaves as an ordinary ungrouped item
        assertNull(filtered.groupOf("minecraft:egg"));
        // Red Grapes keeps its 2 active members and re-anchors canonical to the first active member
        assertEquals("vinery:taiga_grapes_red", filtered.canonical("vinery:savanna_grapes_red"));
        assertEquals(List.of("vinery:taiga_grapes_red", "vinery:savanna_grapes_red"), filtered.membersOf("vinery:savanna_grapes_red"));
    }

    @Test
    void slotKeyRoundTripAndCycleIndex() {
        String encoded = MarketGroups.encodeSlotKey("minecraft:egg", "Eggs", List.of("minecraft:egg", "naturalist:duck_egg"));
        assertEquals("minecraft:egg|naturalist:duck_egg~Eggs", encoded);

        var decoded = MarketGroups.decodeSlotKey(encoded);
        assertTrue(decoded.isGroup());
        assertEquals("minecraft:egg", decoded.canonical());
        assertEquals("Eggs", decoded.groupName());
        assertEquals(List.of("minecraft:egg", "naturalist:duck_egg"), decoded.members());

        var plain = MarketGroups.decodeSlotKey("minecraft:diamond");
        assertFalse(plain.isGroup());
        assertEquals("minecraft:diamond", plain.canonical());
        assertEquals(List.of("minecraft:diamond"), plain.members());

        assertEquals(0, MarketGroups.cycleIndex(0, 3));
        assertEquals(1, MarketGroups.cycleIndex(MarketGroups.CYCLE_MS, 3));
        assertEquals(2, MarketGroups.cycleIndex(MarketGroups.CYCLE_MS * 2, 3));
        assertEquals(0, MarketGroups.cycleIndex(MarketGroups.CYCLE_MS * 3, 3));
    }

    @Test
    void validatesConfigLines() {
        assertTrue(MarketGroups.valid("Eggs=minecraft:egg,naturalist:duck_egg"));
        assertFalse(MarketGroups.valid("Eggs=minecraft:egg"));
        assertFalse(MarketGroups.valid("=minecraft:egg,naturalist:duck_egg"));
        assertFalse(MarketGroups.valid("Eggs=egg,duck_egg"));
        assertFalse(MarketGroups.valid("noequals"));
    }

    @Test
    void parsesOeiReplacementRules() {
        String json = """
                [
                  { "matchItems": ["farm_and_charm:tomato", "create:dough"], "resultItems": "farmersdelight:tomato" },
                  { "matchItems": ["farmersdelight:onion"], "resultItems": "farmersdelight:onion" },
                  { "matchItems": ["#c:ignored_tag", "naturalist:piranha"], "resultItems": "aquaculture:piranha" }
                ]
                """;
        Set<String> excluded = OeiReplacements.parse(json);
        assertEquals(Set.of("farm_and_charm:tomato", "create:dough", "naturalist:piranha"), excluded);
        assertFalse(excluded.contains("farmersdelight:onion"));

        // Single object rule with a single string matchItems and extra metadata fields
        Set<String> single = OeiReplacements.parse("""
                { "matchItems": "mod_a:duplicate_item", "resultItems": "mod_b:canonical_item", "priority": 10, "enabled": true }
                """);
        assertEquals(Set.of("mod_a:duplicate_item"), single);
    }
}
