package dev.plunderprotect;

import dev.plunderprotect.rules.LandMath;
import dev.plunderprotect.rules.PenaltyMath;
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
        assertEquals(128, LandMath.price(128, 5, 0, 0, 2, 30, false, 3, 0));
        assertEquals(192, LandMath.price(128, 5, 10, 0, 2, 30, false, 3, 0));
    }

    @Test
    void teamDiscountIsCapped() {
        assertEquals(Math.round(128 * 0.9), LandMath.price(128, 5, 0, 5, 2, 30, false, 3, 0));
        assertEquals(Math.round(128 * 0.7), LandMath.price(128, 5, 0, 100, 2, 30, false, 3, 0));
    }

    @Test
    void unlootedAndWarrantAddUp() {
        assertEquals(128 * 3 + 1024, LandMath.price(128, 5, 0, 0, 2, 30, true, 3, 1024));
    }

    @Test
    void refundIsShareOfPaid() {
        assertEquals(64, LandMath.refund(128, 0.5));
        assertEquals(0, LandMath.refund(128, 0));
    }
}
