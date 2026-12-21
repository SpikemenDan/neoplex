package dev.neoplex.core;

import dev.neoplex.core.rules.ChartRaster;
import dev.neoplex.core.rules.Series;
import dev.neoplex.core.rules.ValueSolver;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EconomyChartTest {

    @Test
    void recipesGiveCraftedItemsAValue() {
        Map<String, Double> seeds = Map.of("raw_iron", 3.0, "log", 0.5);
        List<ValueSolver.Recipe> r = List.of(
                new ValueSolver.Recipe("iron_ingot", 1, List.of(List.of("raw_iron")), 0.125),
                new ValueSolver.Recipe("iron_block", 1, List.of(
                        List.of("iron_ingot"), List.of("iron_ingot"), List.of("iron_ingot"), List.of("iron_ingot"), List.of("iron_ingot"),
                        List.of("iron_ingot"), List.of("iron_ingot"), List.of("iron_ingot"), List.of("iron_ingot")), 0),
                new ValueSolver.Recipe("iron_ingot", 9, List.of(List.of("iron_block")), 0),      // cycle must not lower it
                new ValueSolver.Recipe("planks", 4, List.of(List.of("log")), 0),
                new ValueSolver.Recipe("stick", 4, List.of(List.of("planks", "bamboo_planks"), List.of("planks")), 0),
                new ValueSolver.Recipe("mystery", 1, List.of(List.of("unknown")), 0));
        Map<String, Double> v = ValueSolver.solve(seeds, r, 0.05, 40, 1e9);
        assertEquals(3.125 * 1.05, v.get("iron_ingot"), 1e-9);
        assertEquals(9 * 3.125 * 1.05 * 1.05, v.get("iron_block"), 1e-9);
        assertEquals(0.5 * 1.05 / 4, v.get("planks"), 1e-9);
        assertEquals(2 * (0.5 * 1.05 / 4) * 1.05 / 4, v.get("stick"), 1e-9);
        assertNull(v.get("mystery"));
        assertEquals(3.0, v.get("raw_iron"));
    }

    @Test
    void seedPatterns() {
        assertTrue(ValueSolver.glob("*:*_log", "minecraft:oak_log"));
        assertFalse(ValueSolver.glob("*:*_log", "minecraft:oak_log_slab"));
        assertTrue(ValueSolver.glob("*:stripped_*", "minecraft:stripped_oak_log"));
        Map<String, Double> s = ValueSolver.seeds(List.of("*:*_log=0.5", "minecraft:crimson_log=2", "bad line"),
                List.of("minecraft:oak_log", "minecraft:crimson_log", "minecraft:stone"));
        assertEquals(0.5, s.get("minecraft:oak_log"));
        assertEquals(2.0, s.get("minecraft:crimson_log"));
        assertNull(s.get("minecraft:stone"));
    }

    @Test
    void seriesKeepsOnePointPerBucket() {
        Series s = new Series();
        s.set(10, 1); s.set(10, 2); s.set(12, 5); s.set(11, 9); // going back in time is ignored
        assertEquals(2, s.size());
        assertEquals(2, s.at(11), 1e-9);
        assertEquals(5, s.at(100), 1e-9);
        assertEquals(2, s.at(0), 1e-9);    // before the first point: the first point
        s.add(12, 3);
        assertEquals(8, s.value(1), 1e-9);
        s.prune(11);
        assertEquals(1, s.size());
        assertTrue(Double.isNaN(new Series().at(5)));
    }

    @Test
    void chartDrawsLineInTheRightColour() {
        byte[] up = ChartRaster.draw("IRON 24H", new double[]{0, 12, 24}, new double[]{4, 5, 6}, 0, 24, "24H AGO", "NOW 6  +50.0%");
        byte[] down = ChartRaster.draw("IRON 24H", new double[]{0, 24}, new double[]{6, 4}, 0, 24, "24H AGO", "NOW 4");
        byte[] flat = ChartRaster.draw("IRON", new double[]{0}, new double[]{4}, 0, 24, "24H AGO", "NOW 4");
        assertTrue(count(up, ChartRaster.UP) > 100);
        assertEquals(0, count(up, ChartRaster.DOWN));
        assertTrue(count(down, ChartRaster.DOWN) > 100);
        assertTrue(count(flat, ChartRaster.FLAT) > 100);
        assertTrue(count(up, ChartRaster.INK) > 200); // axes and text
        assertEquals(128 * 128, up.length);
    }

    @Test
    void compactNumbers() {
        assertEquals("6.4", ChartRaster.compact(6.4));
        assertEquals("39", ChartRaster.compact(39.2));
        assertEquals("1.2K", ChartRaster.compact(1234));
        assertEquals("12K", ChartRaster.compact(12_345));
        assertEquals("2M", ChartRaster.compact(2_000_000));
        assertEquals(".25", ChartRaster.compact(0.25));
        for (double v : new double[]{0.01, 7, 99, 999, 9999, 99_999, 999_999, 5e8}) assertTrue(ChartRaster.compact(v).length() <= 5, v + "");
    }

    private static int count(byte[] px, byte c) {
        int n = 0;
        for (byte b : px) if (b == c) n++;
        return n;
    }
}
