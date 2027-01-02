package dev.neoplex.core;

import dev.neoplex.core.rules.UpdateCountdown;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UpdateCountdownTest {

    @Test
    void countdownWarnsAtMilestonesAndExecutesAtZero() {
        UpdateCountdown c = new UpdateCountdown();
        assertFalse(c.active());
        assertEquals(UpdateCountdown.Tick.NONE, c.tick());

        assertEquals(12, c.schedule(12, "SpikemenDan"));
        assertTrue(c.active());
        assertEquals("SpikemenDan", c.scheduledBy());

        assertEquals(UpdateCountdown.Action.NONE, c.tick().action()); // 11
        var t10 = c.tick(); // 10
        assertEquals(UpdateCountdown.Action.WARN, t10.action());
        assertEquals(10, t10.remaining());

        for (int s = 9; s >= 6; s--) assertEquals(UpdateCountdown.Action.NONE, c.tick().action());
        for (int s = 5; s >= 1; s--) {
            var tw = c.tick();
            assertEquals(UpdateCountdown.Action.WARN, tw.action());
            assertEquals(s, tw.remaining());
        }
        var done = c.tick(); // 0
        assertEquals(UpdateCountdown.Action.EXECUTE, done.action());
        assertFalse(c.active());
        assertEquals(UpdateCountdown.Tick.NONE, c.tick());
    }

    @Test
    void cancelAndClampingWork() {
        UpdateCountdown c = new UpdateCountdown();
        assertEquals(0, c.schedule(-5, "op"));
        assertEquals(UpdateCountdown.Action.EXECUTE, c.tick().action());

        assertEquals(UpdateCountdown.MAX_SECONDS, c.schedule(99999, "op"));
        assertTrue(c.cancel());
        assertFalse(c.cancel());
        assertFalse(c.active());
        assertEquals(0, c.remaining());
    }

    @Test
    void formatsSpansCleanly() {
        assertEquals("1 second", UpdateCountdown.formatSeconds(1));
        assertEquals("45 seconds", UpdateCountdown.formatSeconds(45));
        assertEquals("1 minute", UpdateCountdown.formatSeconds(60));
        assertEquals("2 minutes", UpdateCountdown.formatSeconds(120));
        assertEquals("90 seconds", UpdateCountdown.formatSeconds(90));
    }
}
