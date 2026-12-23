package dev.neoplex.core;

import dev.neoplex.core.rules.EconMath;
import dev.neoplex.core.rules.StockMath;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EconMathTest {
    @Test
    void dailyMovesAreCappedAndClamped() {
        assertEquals(1.03, EconMath.step(1, 2, 0.03, 0.25, 2), 1e-9);
        assertEquals(0.97, EconMath.step(1, 0.1, 0.03, 0.25, 2), 1e-9);
        assertEquals(2, EconMath.step(1.99, 5, 0.03, 0.25, 2), 1e-9);
        assertEquals(1, EconMath.clamp(EconMath.mainlandTarget(8000, 20000), 1, 3), 1e-9);
    }

    @Test
    void buyingAndSellingBackNeverProfits() {
        for (double level : new double[]{0.25, 1, 2}) { // base values
            for (long stock : new long[]{0, 10, 1000, 100000}) {
                for (long n : new long[]{1, 16, 64}) {
                    long paid = StockMath.charge(StockMath.buyValue(4 * level, 1024, 2, stock + n, n));
                    long back = StockMath.payout(StockMath.sellValue(4 * level, 1024, 2, stock, n));
                    assertTrue(back <= paid, level + " " + stock + " " + n);
                }
            }
        }
    }
}
