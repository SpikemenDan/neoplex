package dev.neoplex.core;

import dev.neoplex.core.rules.Hold;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HoldTest {
    static final long HOUR = 3_600_000L;

    @Test
    void soldGoodsWaitAnHour() {
        Hold h = new Hold();
        h.sold("iron", 8, 20, HOUR); // 12 were already there
        h.look("iron", 20, 1, HOUR);
        assertEquals(8, h.held("iron"));
        h.look("iron", 20, HOUR - 1, HOUR);
        assertEquals(8, h.held("iron"));
        h.look("iron", 20, HOUR, HOUR);
        assertEquals(0, h.held("iron"));
        assertTrue(h.isEmpty());
    }

    @Test
    void lotsEndOneByOne() {
        Hold h = new Hold();
        h.sold("iron", 8, 8, HOUR);
        h.sold("iron", 4, 12, HOUR + 1000);
        h.look("iron", 12, HOUR, HOUR);
        assertEquals(4, h.held("iron"));
    }

    @Test
    void whatStaffTakeComesOffTheHoldFirst() {
        Hold h = new Hold();
        h.sold("iron", 16, 20, HOUR);
        h.look("iron", 4, 1, HOUR); // 16 moved to Storage: the 4 left are for sale
        assertEquals(0, h.held("iron"));
        h.sold("iron", 10, 14, HOUR);
        h.look("iron", 11, 1, HOUR);
        assertEquals(7, h.held("iron"));
        h.look("iron", 0, 1, HOUR);
        assertEquals(0, h.held("iron"));
    }

    @Test
    void whatStaffAddIsForSaleAtOnce() {
        Hold h = new Hold();
        h.sold("iron", 8, 8, HOUR);
        h.look("iron", 72, 1, HOUR);
        assertEquals(8, h.held("iron"));
    }

    @Test
    void buyingFreeGoodsLeavesTheHold() {
        Hold h = new Hold();
        h.sold("iron", 8, 20, HOUR);
        h.traded("iron", -12);
        h.look("iron", 8, 1, HOUR);
        assertEquals(8, h.held("iron"));
    }

    @Test
    void aClockSetBackOrAShorterSettingEndsIt() {
        Hold h = new Hold();
        h.sold("iron", 8, 8, 10 * HOUR);
        h.look("iron", 8, HOUR, HOUR);
        assertEquals(0, h.held("iron"));
    }
}
