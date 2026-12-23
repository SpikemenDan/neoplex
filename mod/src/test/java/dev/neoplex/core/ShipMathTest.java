package dev.neoplex.core;

import dev.neoplex.core.rules.ShipMath;
import dev.neoplex.core.rules.StockMath;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShipMathTest {
    @Test
    void payRiseswithDistanceBetweenTheLimits() {
        assertEquals(0.10, ShipMath.payRate(8000, 8000, 0.10, 0.20), 1e-9);
        assertEquals(0.10, ShipMath.payRate(2000, 8000, 0.10, 0.20), 1e-9); // closer ports never pay less than the minimum
        assertEquals(0.15, ShipMath.payRate(12000, 8000, 0.10, 0.20), 1e-9);
        assertEquals(0.20, ShipMath.payRate(40000, 8000, 0.10, 0.20), 1e-9);
        assertEquals(100, ShipMath.pay(1000, 0.10));
        assertEquals(0, ShipMath.pay(9, 0.10));
    }

    @Test
    void pickingUpCargoAndSellingItBackNeverProfits() {
        // The deposit is the buy price from the current stock; selling the same units back returns the stock to
        // where it was, so the most it can pay is the deposit (the daily sales limit can only lower it).
        double base = 4, target = 1024, mult = 2;
        for (long stock : new long[]{50, 1024, 5000}) {
            for (long n : new long[]{1, 7, 64, 50}) {
                if (n > stock) continue;
                long deposit = StockMath.charge(StockMath.buyValue(base, target, mult, stock, n));
                long back = StockMath.payout(StockMath.sellValue(base, target, mult, stock - n, n));
                assertTrue(back <= deposit, "stock " + stock + " n " + n);
            }
        }
    }
}
