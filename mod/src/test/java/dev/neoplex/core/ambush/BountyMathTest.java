package dev.neoplex.core.ambush;

import org.junit.jupiter.api.Test;

import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BountyMathTest {
    private static String split(long price) {
        return BountyMath.split(price).stream().map(c -> c[0] + "x" + c[1]).collect(Collectors.joining(" "));
    }

    @Test
    void noticePriceUsesTheBiggestCoins() {
        assertEquals("3x1", split(16)); // one sprocket
        assertEquals("3x2", split(32));
        assertEquals("3x1 4x1", split(24));
        assertEquals("2x1 3x2", split(96));
        assertEquals("", split(0));
    }

    @Test
    void rewardFollowsDifficulty() {
        assertEquals(56, BountyMath.reward(14, 4));
        assertEquals(256, BountyMath.reward(64, 4));
        assertEquals(35, BountyMath.reward(14, 2.5));
    }
}
