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
}
