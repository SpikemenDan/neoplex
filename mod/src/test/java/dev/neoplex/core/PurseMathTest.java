package dev.neoplex.core;

import dev.neoplex.core.economy.PurseMath;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PurseMathTest {
    private static Map<String, Integer> coins() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("numismatics:sun", 4096);
        m.put("numismatics:crown", 512);
        m.put("numismatics:cog", 64);
        m.put("numismatics:sprocket", 16);
        m.put("numismatics:bevel", 8);
        m.put("numismatics:spur", 1);
        return m;
    }

    @Test
    void consolidatesTopDownBeyond64() {
        long total = 100L * 4096 + 3 * 512 + 5 * 64 + 2 * 16 + 1 * 8 + 7;
        Map<String, Long> got = PurseMath.consolidate(total, coins());
        assertEquals(100L, got.get("numismatics:sun"));
        assertEquals(3L, got.get("numismatics:crown"));
        assertEquals(5L, got.get("numismatics:cog"));
        assertEquals(2L, got.get("numismatics:sprocket"));
        assertEquals(1L, got.get("numismatics:bevel"));
        assertEquals(7L, got.get("numismatics:spur"));
    }

    @Test
    void upgradesExactMultiplesToHigherCoins() {
        assertEquals(Map.of("numismatics:cog", 1L), PurseMath.consolidate(64, coins()));
        assertEquals(Map.of("numismatics:crown", 1L), PurseMath.consolidate(512, coins()));
        assertEquals(Map.of("numismatics:sun", 1L), PurseMath.consolidate(4096, coins()));
        assertEquals(Map.of(), PurseMath.consolidate(0, coins()));
        assertEquals(Map.of(), PurseMath.consolidate(-50, coins()));
    }

    @Test
    void formatsSlotCountsCleanly() {
        assertEquals("", PurseMath.formatCount(0));
        assertEquals("1", PurseMath.formatCount(1));
        assertEquals("128", PurseMath.formatCount(128));
        assertEquals("999", PurseMath.formatCount(999));
        assertEquals("1k", PurseMath.formatCount(1_000));
        assertEquals("1.2k", PurseMath.formatCount(1_250));
        assertEquals("12k", PurseMath.formatCount(12_900));
        assertEquals("1.5M", PurseMath.formatCount(1_550_000));
        assertEquals("25M", PurseMath.formatCount(25_000_000));
        assertEquals("2B", PurseMath.formatCount(2_300_000_000L));
    }
}
