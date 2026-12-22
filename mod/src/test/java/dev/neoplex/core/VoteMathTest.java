package dev.neoplex.core;

import dev.neoplex.core.rules.VoteMath;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VoteMathTest {
    @Test
    void quorumNeverBelowMinimum() {
        assertEquals(3, VoteMath.quorum(4, 0.25, 3));
        assertEquals(5, VoteMath.quorum(20, 0.25, 3));
        assertEquals(6, VoteMath.quorum(21, 0.25, 3));
    }

    @Test
    void results() {
        assertEquals(-1, VoteMath.result(2, 0, 3, -1));
        assertEquals(1, VoteMath.result(2, 1, 3, -1));
        assertEquals(0, VoteMath.result(1, 2, 3, -1));
        assertEquals(1, VoteMath.result(2, 2, 3, 1));
        assertEquals(0, VoteMath.result(2, 2, 3, 0));
        assertEquals(0, VoteMath.result(2, 2, 3, -1));
    }

    @Test
    void payFactorMovesAtMostFivePercent() {
        assertEquals(1.05, VoteMath.nextPayFactor(1.0, 200, 0.05), 1e-9);
        assertEquals(0.95, VoteMath.nextPayFactor(1.0, 50, 0.05), 1e-9);
        assertEquals(1.02, VoteMath.nextPayFactor(1.0, 102, 0.05), 1e-9);
    }

    @org.junit.jupiter.api.Test
    void configurableMajority() {
        assertEquals(1, VoteMath.result(3, 2, 1, -1, 0.5));   // 60% beats a simple majority
        assertEquals(0, VoteMath.result(3, 2, 1, -1, 0.66));  // but not two thirds
        assertEquals(1, VoteMath.result(2, 1, 1, -1, 0.66));  // 66.7% does
        assertEquals(1, VoteMath.result(1, 1, 1, 1, 0.5));    // tie: the President decides
        assertEquals(-1, VoteMath.result(0, 0, 0, -1, 0.5));  // nobody voted
    }
}
