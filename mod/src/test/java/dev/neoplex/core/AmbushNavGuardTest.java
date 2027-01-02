package dev.neoplex.core;

import dev.neoplex.core.ambush.AmbushNavGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AmbushNavGuardTest {
    @AfterEach
    void tearDown() {
        AmbushNavGuard.clear();
    }

    @Test
    void breaksRecursiveConversionAfterSinglePass() {
        Object mob = new Object();
        int[] conversions = {0};

        // Mirrors AirshipCrewNavigationMixin.ambush$pathToWorldPoint calling moveTo recursively
        // when pointNeedsConversion keeps returning true after worldPointInCrewFrame.
        double[] finalPoint = simulateMoveTo(mob, -486.2, 107.1, -445.8, conversions);

        assertEquals(1, conversions[0], "must convert at most once instead of recursing forever");
        assertArrayEquals(new double[]{-1486.2, 107.1, -1445.8}, finalPoint, 1e-9);
    }

    @Test
    void skipsOnlyExactMobAndCoordinatesOnce() {
        Object mobA = new Object();
        Object mobB = new Object();

        AmbushNavGuard.markCrewFrame(mobA, 12.5, 64.0, -30.25);

        assertFalse(AmbushNavGuard.shouldSkipConversion(mobB, 12.5, 64.0, -30.25));
        assertFalse(AmbushNavGuard.shouldSkipConversion(mobA, 12.5, 65.0, -30.25));
        assertTrue(AmbushNavGuard.shouldSkipConversion(mobA, 12.5, 64.0, -30.25));
        // Consumed on match — a fresh independent call with the same coordinates runs normally.
        assertFalse(AmbushNavGuard.shouldSkipConversion(mobA, 12.5, 64.0, -30.25));
    }

    @Test
    void skipsNonFiniteCoordinates() {
        Object mob = new Object();
        assertTrue(AmbushNavGuard.shouldSkipConversion(mob, Double.NaN, 64.0, 0.0));
        assertTrue(AmbushNavGuard.shouldSkipConversion(mob, 0.0, Double.POSITIVE_INFINITY, 0.0));
        assertTrue(AmbushNavGuard.shouldSkipConversion(mob, 0.0, 64.0, Double.NEGATIVE_INFINITY));
    }

    private static double[] simulateMoveTo(Object mob, double x, double y, double z, int[] conversions) {
        if (conversions[0] > 10) fail("infinite recursion was not stopped");
        boolean needsConversion = !AmbushNavGuard.shouldSkipConversion(mob, x, y, z);
        if (needsConversion) {
            conversions[0]++;
            double cx = x - 1000.0;
            double cy = y;
            double cz = z - 1000.0;
            AmbushNavGuard.markCrewFrame(mob, cx, cy, cz);
            return simulateMoveTo(mob, cx, cy, cz, conversions);
        }
        return new double[]{x, y, z};
    }
}
