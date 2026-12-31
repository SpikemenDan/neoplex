package dev.neoplex.core;

import dev.neoplex.core.rules.ItemTargets;
import dev.neoplex.core.rules.StockMath;
import dev.neoplex.core.rules.ValueSolver;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StockMathTest {
    @Test
    void curveMatchesTheDesignTable() {
        // Diamond: base 64, target 4096/64 = 64
        double t = StockMath.target(64, 4096, 1, 16384);
        assertEquals(64, t, 1e-9);
        assertEquals(128, StockMath.price(64, t, 2, 0), 1e-9);
        assertEquals(64, StockMath.price(64, t, 2, 64), 1e-9);
        assertEquals(25.6, StockMath.price(64, t, 2, 256), 1e-9);
        // Iron: base 4, target 1024
        assertEquals(1024, StockMath.target(4, 4096, 1, 16384), 1e-9);
        assertEquals(1.6, StockMath.price(4, 1024, 2, 4096), 1e-9);
        // Wheat: base 0.5, target 8192
        assertEquals(0.2, StockMath.price(0.5, 8192, 2, 4 * 8192), 1e-9);
        // Cheap goods are capped
        assertEquals(16384, StockMath.target(0.1, 4096, 1, 16384), 1e-9);
    }

    @Test
    void noFloor() {
        assertTrue(StockMath.price(64, 64, 2, 1_000_000) < 0.01);
    }

    @Test
    void flippingStockNeverProfits() {
        for (long stock : new long[]{0, 5, 64, 1000}) {
            double sell = StockMath.sellValue(64, 64, 2, stock, 10);
            double buy = StockMath.buyValue(64, 64, 2, stock + 10, 10);
            assertEquals(sell, buy, 1e-6);                                  // even, exactly
            assertTrue(StockMath.payout(sell) <= StockMath.charge(buy));     // and rounding never favours the player
        }
    }

    @Test
    void biggerTargetSupplySlowsTheFall() {
        assertEquals(StockMath.price(2, 2048, 2, 0), StockMath.price(2, 20000, 2, 0), 1e-9);
        assertEquals(0.68, StockMath.price(2, 2048, 2, 10000), 0.01);
        assertEquals(2.67, StockMath.price(2, 20000, 2, 10000), 0.01);
    }

    @Test
    void itemTargetsParseAndChange() {
        var l = java.util.List.of("minecraft:gunpowder=auto/20000");
        assertNull(ItemTargets.get(l, "minecraft:gunpowder").price());
        assertEquals(20000, ItemTargets.get(l, "minecraft:gunpowder").supply());
        assertNull(ItemTargets.get(l, "minecraft:gun").supply());
        var l2 = ItemTargets.with(l, "minecraft:gunpowder", true, 3.5);
        assertEquals(java.util.List.of("minecraft:gunpowder=3.5/20000"), l2);
        assertEquals(java.util.List.of("minecraft:gunpowder=3.5/auto"), ItemTargets.with(l2, "minecraft:gunpowder", false, null));
        assertEquals(java.util.List.of(), ItemTargets.with(l, "minecraft:gunpowder", false, null));
        for (String bad : new String[]{"a:b=1", "a:b=0/5", "a:b=x/5", "a:b=-1/auto", "a:b=NaN/auto"}) assertFalse(ItemTargets.valid(bad), bad);
    }

    @Test
    void rawGoodsPatterns() {
        var l = java.util.List.of("*:*_log", "-*:stripped_*", "minecraft:iron_ingot");
        assertTrue(ValueSolver.listed(l, "minecraft:oak_log"));
        assertFalse(ValueSolver.listed(l, "minecraft:stripped_oak_log"));
        assertTrue(ValueSolver.listed(l, "minecraft:iron_ingot"));
        assertFalse(ValueSolver.listed(l, "minecraft:iron_block"));
    }

    @Test
    void splittingASaleChangesNothing() {
        double once = StockMath.sellValue(4, 1024, 2, 100, 50);
        double parts = StockMath.sellValue(4, 1024, 2, 100, 20) + StockMath.sellValue(4, 1024, 2, 120, 30);
        assertEquals(once, parts, 1e-9);
    }

    @Test
    void bucketsGivenBackDontCount() {
        var seeds = java.util.Map.of("m:bucket", 12.0, "m:milk_bucket", 12.5, "m:berry", 0.25);
        var tea = new ValueSolver.Recipe("tea", "m:tea", 1, java.util.List.of(java.util.List.of("m:berry"), java.util.List.of("m:milk_bucket")), 0);
        var v = ValueSolver.solve(seeds, java.util.List.of(tea), 0.05, 10, 1e9, null, java.util.Map.of("m:milk_bucket", "m:bucket"));
        assertEquals((0.25 + 0.5) * 1.05, v.get("m:tea"), 1e-9);
    }

    @Test
    void cuttingMeatDoesNotDoubleItsValue() {
        var start = java.util.Map.of("m:beef", 1.0, "m:minced_beef", 1.0); // both from a tag
        var cut = new ValueSolver.Recipe("cut", "m:minced_beef", 2, java.util.List.of(java.util.List.of("m:beef")), 0);
        var v = ValueSolver.solve(java.util.Map.of(), start, java.util.List.of(cut), 0.05, 10, 1e9, null, java.util.Map.of());
        assertEquals(0.525, v.get("m:minced_beef"), 1e-9);
        assertEquals(1.0, v.get("m:beef"), 1e-9);
    }

    @Test
    void agingBoughtGoodsAndSellingOneByOneNeverPays() {
        for (double base : new double[]{0.4, 1.0, 1.1, 2.625, 7.3, 40}) {
            double t = StockMath.target(base, 4096 * 0.05, 1, 16384);
            for (long stock : new long[]{0, (long) t, (long) (3 * t), (long) (20 * t), 5000}) {
                long cost = StockMath.charge(StockMath.buyValue(base, t, 2, stock, 64) * 1.6);
                long s = stock - Math.min(stock, 64), got = 0;
                for (int i = 0; i < 64; i++) {
                    long p = StockMath.payout(StockMath.sellValue(base, t, 2, s, 1));
                    got += p + StockMath.agedBonus(p, 0.5);
                    s++;
                }
                if (stock >= 64) assertTrue(got <= cost, "base " + base + " stock " + stock + ": paid " + cost + ", got " + got);
            }
        }
    }

    @Test
    void vintagesAreListedUpToWhereTheBonusStops() {
        assertArrayEquals(new int[] {0, 1, 2, 3, 4, 5}, StockMath.vintages(0.10, 0.50, 8));
        assertArrayEquals(new int[] {0, 1, 2, 3}, StockMath.vintages(0.10, 0.30, 8));
        assertArrayEquals(new int[] {0, 1, 2, 3, 4}, StockMath.vintages(0.15, 0.50, 8)); // the fourth reaches the most
        assertArrayEquals(new int[] {0, 1}, StockMath.vintages(10, 0.5, 8));
        assertArrayEquals(new int[] {0, 14, 29, 43, 57, 71, 86, 100}, StockMath.vintages(0.01, 1, 8)); // too many to list: spread out
        assertEquals(0, StockMath.vintages(0, 0.5, 8).length);
        assertEquals(0, StockMath.vintages(0.1, 0, 8).length);
    }

    @Test
    void timeLeftReadsInHoursAndMinutes() {
        assertEquals("1 Minute", StockMath.span(1));
        assertEquals("50 Minutes", StockMath.span(50));
        assertEquals("1 Hour", StockMath.span(60));
        assertEquals("1 Hour 40 Minutes", StockMath.span(100));
        assertEquals("2 Hours", StockMath.span(120));
    }

    @Test
    void centsAreOnlyAddedToWholeAmounts() {
        assertEquals("1,234.00 Plex", StockMath.cents("1,234 Plex"));
        assertEquals("0.00 Plex", StockMath.cents("0 Plex"));
        assertEquals("1.00", StockMath.cents("1"));
        for (String same : new String[] {"1.50 Plex", "1.234 Plex", "1 234 Plex", "Plex", ""}) assertEquals(same, StockMath.cents(same));
    }
}
