package dev.neoplex.core;

import dev.neoplex.core.rules.MarketMath;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketMathTest {
    @Test
    void priceHalvesAtElasticityAndRespectsFloor() {
        assertEquals(4.0, MarketMath.unitPrice(4, 0, 512, 0.25), 1e-9);
        assertEquals(2.0, MarketMath.unitPrice(4, 512, 512, 0.25), 1e-9);
        assertEquals(1.0, MarketMath.unitPrice(4, 1_000_000, 512, 0.25), 1e-9);
    }

    @Test
    void sellingInOneGoPaysNoMoreThanSellingInParts() {
        long once = MarketMath.payout(4, 0, 1000, 512, 0.25);
        long parts = 0;
        double pressure = 0;
        for (int i = 0; i < 10; i++) { parts += MarketMath.payout(4, pressure, 100, 512, 0.25); pressure += 100; }
        assertTrue(Math.abs(once - parts) <= 10, once + " vs " + parts);
        assertEquals(39, MarketMath.payout(4, 0, 10, 1_000_000, 0.25)); // tiny sale barely slides (39.998)
        assertEquals(1000, MarketMath.payout(4, 1_000_000, 1000, 512, 0.25)); // at the floor: 1 each
    }

    @Test
    void pressureDecaysByHalfLife() {
        assertEquals(50.0, MarketMath.decay(100, 24, 24), 1e-9);
        assertEquals(100.0, MarketMath.decay(100, 0, 24), 1e-9);
    }

    @Test
    void emaFollowsNewPrices() {
        assertEquals(10.0, MarketMath.ema(0, 10, 0.25, true), 1e-9);
        assertEquals(12.5, MarketMath.ema(10, 20, 0.25, false), 1e-9);
    }
}
