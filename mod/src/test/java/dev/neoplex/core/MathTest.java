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
    void valuesReadShort() {
        assertEquals("40", PenaltyMath.shortNumber(40));
        assertEquals("1.5", PenaltyMath.shortNumber(1.5));
        assertEquals("0.25", PenaltyMath.shortNumber(0.25));
        assertEquals("0.01", PenaltyMath.shortNumber(0.002));
        assertEquals("0", PenaltyMath.shortNumber(0));
        assertEquals("1", PenaltyMath.shortNumber(0.9999));
        assertEquals("4,096", PenaltyMath.shortNumber(4096.2));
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
    void bundlesArePowersOfTwoWorthAboutTwo() {
        double[][] t = {
                {64, 64, 1}, {4, 64, 1}, {2, 64, 1}, {1.5, 64, 2}, {1, 64, 2},
                {0.5, 64, 4}, {0.3, 64, 8}, {0.25, 64, 8}, {0.15, 64, 16}, {0.1, 64, 32},
                {0.05, 64, 64}, {0.05, 16, 16}, {0.5, 16, 4}, {1, 16, 2}, {2, 16, 1}
        };
        for (double[] r : t) org.junit.jupiter.api.Assertions.assertEquals((int) r[2], dev.neoplex.core.rules.StockMath.bundle(r[0], (int) r[1]), "price " + r[0] + " stack " + r[1]);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {1, 8, 64}, dev.neoplex.core.rules.StockMath.amounts(1, 64));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {1, 8, 16}, dev.neoplex.core.rules.StockMath.amounts(1, 16));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {2, 16, 64}, dev.neoplex.core.rules.StockMath.amounts(2, 64));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {2, 8, 16}, dev.neoplex.core.rules.StockMath.amounts(2, 16));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {4, 16, 64}, dev.neoplex.core.rules.StockMath.amounts(4, 64));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {4, 8, 16}, dev.neoplex.core.rules.StockMath.amounts(4, 16));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {8, 32, 64}, dev.neoplex.core.rules.StockMath.amounts(8, 64));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {8, 16}, dev.neoplex.core.rules.StockMath.amounts(8, 16));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {16, 32, 64}, dev.neoplex.core.rules.StockMath.amounts(16, 64));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {16}, dev.neoplex.core.rules.StockMath.amounts(16, 16));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {32, 64}, dev.neoplex.core.rules.StockMath.amounts(32, 64));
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
    void listsShowTheBundlesPrice() {
        assertEquals(6.69, dev.neoplex.core.rules.StockMath.shown(6.69, 1));
        assertEquals(16, dev.neoplex.core.rules.StockMath.shown(0.25, 64));
        assertEquals(22, dev.neoplex.core.rules.StockMath.shown(2.7499, 8));
        assertEquals(1, dev.neoplex.core.rules.StockMath.shown(0.001, 64)); // never looks free
        assertEquals(0, dev.neoplex.core.rules.StockMath.shown(0, 64));
    }

    @Test
    void stockReadsAsStacksAndUnits() {
        String[][] t = {{"5", "64", "5 Units"}, {"320", "64", "5 Stacks"}, {"325", "64", "5 Stacks and 5 Units"}, {"1", "64", "1 Unit"}, {"64", "64", "1 Stack"}, {"65", "64", "1 Stack and 1 Unit"},
                {"20", "16", "1 Stack and 4 Units"}, {"3", "1", "3 Units"}, {"0", "64", "0"}, {"80000", "64", "1,250 Stacks"}};
        for (String[] r : t) assertEquals(r[2], dev.neoplex.core.rules.StockMath.amount(Long.parseLong(r[0]), Integer.parseInt(r[1])));
    }

    @Test
    void thingsThatDontStackTradeOneAtATime() {
        assertEquals(1, dev.neoplex.core.rules.StockMath.bundle(0.5, 1));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {1}, dev.neoplex.core.rules.StockMath.amounts(1, 1));
    }
}
