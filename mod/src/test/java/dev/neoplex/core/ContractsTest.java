package dev.neoplex.core;

import dev.neoplex.core.rules.ContractMath;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ContractsTest {
    @Test
    void orderRemainingAndComplete() {
        var o = new ContractMath.Order("C1", "create:brass_ingot", 128, 64, 6, 999999L);
        assertEquals(64, o.remaining());
        assertFalse(o.complete());

        var done = new ContractMath.Order("C2", "create:precision_mechanism", 32, 32, 28, 999999L);
        assertEquals(0, done.remaining());
        assertTrue(done.complete());
    }

    @Test
    void payoutGuardsNonPositive() {
        assertEquals(0, ContractMath.payout(0, 10));
        assertEquals(0, ContractMath.payout(10, 0));
        assertEquals(0, ContractMath.payout(-5, 10));
        assertEquals(320, ContractMath.payout(16, 20));
    }
}
