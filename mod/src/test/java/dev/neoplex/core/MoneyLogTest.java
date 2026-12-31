package dev.neoplex.core;

import dev.neoplex.core.data.MoneyLog;
import dev.neoplex.core.rules.StockMath;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MoneyLogTest {
    private static final long MIN = 60_000L;

    @Test
    void sameGoodsWithinTenMinutesShareALine() {
        MoneyLog l = new MoneyLog();
        l.add(0, 1, "sale", 5, 0, 64, "Bread", true);
        l.add(9 * MIN, 1, "sale", 4, 0, 64, "Bread", true);
        l.add(18 * MIN, 1, "sale", 4, 0, 64, "Bread", true); // ten minutes after the newest, not the first
        assertEquals(1, l.entries.size());
        assertEquals(13, l.entries.get(0).amount());
        assertEquals(192, l.entries.get(0).count());
        l.add(19 * MIN, 1, "sale", 3, 0, 8, "Coal", true);
        l.add(40 * MIN, 1, "sale", 3, 0, 8, "Coal", true);
        l.add(41 * MIN, 1, "death", -3, 0, 0, "", false);
        l.add(42 * MIN, 1, "death", -3, 0, 0, "", false); // two deaths are two lines
        assertEquals(5, l.entries.size());
    }

    @Test
    void keepsTheNewestAndTheDailyTotals() {
        MoneyLog l = new MoneyLog();
        for (int i = 0; i < 1000; i++) l.add(i * 60 * MIN, i / 10, "fine", -2, 0, 0, "", false);
        assertEquals(MoneyLog.KEEP, l.entries.size());
        assertEquals(999 * 60 * MIN, l.entries.get(MoneyLog.KEEP - 1).at());
        assertEquals(MoneyLog.DAYS, l.days.size());
        assertEquals(-140, l.totals(99, 7).get("fine"));
        assertEquals(-20, l.totals(99, 1).get("fine"));
        assertTrue(l.totals(500, 7).isEmpty());
    }

    @Test
    void addsUpWhatWentToDebt() {
        MoneyLog l = new MoneyLog();
        l.add(0, 1, "deposit", 30, 30, 0, "", true);
        l.add(MIN, 1, "deposit", 50, 17, 0, "", true);
        l.add(2 * MIN, 1, "quest", 50, 0, 0, "", false);
        assertEquals(47, l.debtPaid);
        assertEquals(47, l.totals(1, 7).get("debt"));
        assertEquals(47, l.entries.get(0).debt());
    }

    @Test
    void oddTextSurvivesASave() {
        MoneyLog.Entry e = new MoneyLog.Entry(5, "fine", -100, 0, 0, "stole | then ran");
        assertEquals(e, MoneyLog.Entry.read(e.write()));
        assertNull(MoneyLog.Entry.read("nonsense"));
    }

    @Test
    void balancesBelowZeroShowCents() {
        assertEquals("-47.00 Plex", StockMath.cents("-47 Plex"));
        assertEquals("1,204.00 Plex", StockMath.cents("1,204 Plex"));
        assertEquals(1204, StockMath.whole("1,204"));
    }
}
