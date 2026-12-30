package dev.neoplex.core;

import dev.neoplex.core.rules.LandMath;
import dev.neoplex.core.rules.PenaltyMath;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MathTest {
    @Test
    void penaltyIsFlatPlusPercentCapped() {
        assertEquals(64, PenaltyMath.penalty(0, 64, 5, 4096));
        assertEquals(64 + 50, PenaltyMath.penalty(1000, 64, 5, 4096));
        assertEquals(4096, PenaltyMath.penalty(1_000_000, 64, 5, 4096));
        assertEquals(64 + 50_000, PenaltyMath.penalty(1_000_000, 64, 5, 0)); // cap 0 = none
        assertEquals(64, PenaltyMath.penalty(-5, 64, 5, 0));
    }

    @Test
    void landPriceGrowsWithOwnedChunks() {
        assertEquals(128, LandMath.price(128, 5, 0, false, 3, 0));
        assertEquals(192, LandMath.price(128, 5, 10, false, 3, 0));
    }

    @Test
    void compoundLandPriceIsExponential() {
        assertEquals(128, LandMath.price(128, 5, 0, false, 3, 0, true));
        assertEquals(Math.round(128 * Math.pow(1.05, 10)), LandMath.price(128, 5, 10, false, 3, 0, true));
        assertEquals(Math.round(128 * Math.pow(1.05, 50)), LandMath.price(128, 5, 50, false, 3, 0, true));
    }


    @Test
    void unlootedAndWarrantAddUp() {
        assertEquals(128 * 3 + 1024, LandMath.price(128, 5, 0, true, 3, 1024));
    }

    @Test
    void refundIsShareOfPaid() {
        assertEquals(64, LandMath.refund(128, 0.5));
        assertEquals(0, LandMath.refund(128, 0));
    }

    @org.junit.jupiter.api.Test
    void bundlesAreWorthAboutFour() {
        double[][] t = {{64, 64, 1}, {4, 64, 1}, {1.5, 64, 8}, {0.5, 64, 8}, {0.25, 64, 16}, {0.1, 64, 64}, {0.05, 64, 64}, {0.05, 16, 16}, {1, 16, 8}};
        for (double[] r : t) org.junit.jupiter.api.Assertions.assertEquals((int) r[2], dev.neoplex.core.rules.StockMath.bundle(r[0], (int) r[1]), "price " + r[0] + " stack " + r[1]);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {1, 8, 64}, dev.neoplex.core.rules.StockMath.amounts(1, 64));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {8, 32, 64}, dev.neoplex.core.rules.StockMath.amounts(8, 64));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {8, 16}, dev.neoplex.core.rules.StockMath.amounts(8, 16));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {64}, dev.neoplex.core.rules.StockMath.amounts(64, 64));
    }

    @Test
    void onePriceFormat() {
        assertEquals("6.69", dev.neoplex.core.rules.StockMath.each(6.688));
        assertEquals("0.1", dev.neoplex.core.rules.StockMath.each(0.1));
        assertEquals("119", dev.neoplex.core.rules.StockMath.each(118.999));
        assertEquals("118.72", dev.neoplex.core.rules.StockMath.each(118.72));
        assertEquals("1,024.5", dev.neoplex.core.rules.StockMath.each(1024.5));
        assertEquals("0.01", dev.neoplex.core.rules.StockMath.each(0.0004)); // never looks free
        assertEquals("0", dev.neoplex.core.rules.StockMath.each(0));
    }

    @Test
    void thingsThatDontStackTradeOneAtATime() {
        assertEquals(1, dev.neoplex.core.rules.StockMath.bundle(0.5, 1));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {1}, dev.neoplex.core.rules.StockMath.amounts(1, 1));
    }
}
