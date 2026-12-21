package dev.neoplex.core;

import dev.neoplex.core.rules.StockMath;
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
    void splittingASaleChangesNothing() {
        double once = StockMath.sellValue(4, 1024, 2, 100, 50);
        double parts = StockMath.sellValue(4, 1024, 2, 100, 20) + StockMath.sellValue(4, 1024, 2, 120, 30);
        assertEquals(once, parts, 1e-9);
    }
}
