package dev.neoplex.core.client;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BorderPathTest {
    /** A 7 by 7 field of chunks around (0, 0), with the listed ones (x, z, kind) claimed. */
    private static int[][] land(int... claims) {
        int[][] k = new int[7][7];
        for (int i = 0; i < claims.length; i += 3) k[claims[i] + 3][claims[i + 1] + 3] = claims[i + 2];
        return k;
    }

    private static List<BorderPath.Line> lines(int[][] kinds, BorderPath.Ground ground) {
        return BorderPath.lines(kinds, -3, -3, 8, 64, 8, ground);
    }

    /** No gaps, and no jump up or down anywhere along a line. */
    private static void assertSmooth(BorderPath.Line l, float steepest) {
        for (int i = 0; i + 1 < l.size(); i++) {
            assertTrue(Math.hypot(l.x()[i + 1] - l.x()[i], l.z()[i + 1] - l.z()[i]) < 0.3, "gap at " + i);
            assertTrue(Math.abs(l.y()[i + 1] - l.y()[i]) <= steepest, "step at " + i);
        }
    }

    @Test
    void oneChunkIsOneClosedLine() {
        var all = lines(land(0, 0, 1), (x, z, near) -> 64);
        assertEquals(1, all.size());
        var l = all.get(0);
        int n = l.size();
        assertEquals(l.x()[0], l.x()[n - 1], 1e-4);
        assertEquals(l.z()[0], l.z()[n - 1], 1e-4);
        assertSmooth(l, 0);
        for (int i = 0; i < n; i++) { // it stays inside the land, within half a block of its edge
            float x = l.x()[i], z = l.z()[i];
            assertTrue(x > 0 && x < 16 && z > 0 && z < 16);
            assertTrue(Math.min(Math.min(x, 16 - x), Math.min(z, 16 - z)) < 0.5);
        }
    }

    @Test
    void chunksNextToEachOtherShareOneLine() {
        assertEquals(1, BorderPath.lines(land(0, 0, 1, 1, 0, 1), -3, -3, 8, 64, 8, (x, z, near) -> 64).size());
    }

    @Test
    void aHoleInTheMiddleGetsItsOwnLine() {
        int[][] ring = land(-1, -1, 1, 0, -1, 1, 1, -1, 1, -1, 0, 1, 1, 0, 1, -1, 1, 1, 0, 1, 1, 1, 1, 1);
        var all = lines(ring, (x, z, near) -> 64);
        assertTrue(all.stream().anyMatch(l -> Math.abs(l.x()[0] - l.x()[l.size() - 1]) < 1e-4 && l.size() == 64 * BorderPath.PER_BLOCK + 1));
    }

    @Test
    void touchingCornersStaySeparate() {
        var all = lines(land(0, 0, 1, 1, 1, 1), (x, z, near) -> 64);
        for (var l : all) assertSmooth(l, 0);
        assertTrue(all.size() >= 2);
    }

    @Test
    void neighboursEachKeepTheirOwnColour() {
        var all = lines(land(0, 0, 1, 1, 0, 2), (x, z, near) -> 64);
        assertTrue(all.stream().anyMatch(l -> l.kind() == 1));
        assertTrue(all.stream().anyMatch(l -> l.kind() == 2));
    }

    @Test
    void stepsBecomeSlopesAndTheLineNeverGoesUnderground() {
        BorderPath.Ground stairs = (x, z, near) -> 60 + Math.floorDiv(x, 3);
        for (var l : lines(land(0, 0, 1), stairs)) {
            assertSmooth(l, 0.34f);
            for (int i = 0; i < l.size(); i++) assertTrue(l.y()[i] >= l.ground()[i] - 1e-3, "underground at " + i);
        }
    }

    @Test
    void missingGroundKeepsTheLastHeight() {
        for (var l : lines(land(0, 0, 1), (x, z, near) -> x > 5 && x < 9 ? BorderPath.NONE : 64)) assertSmooth(l, 0);
    }

    @Test
    void farAwayLandDrawsNothing() {
        assertEquals(0, BorderPath.lines(land(0, 0, 1), -3, -3, 90, 64, 8, (x, z, near) -> 64).size());
    }

    @Test
    void theLightIsStrongUpCloseAndGoneAtItsRange() {
        var l = lines(land(0, 0, 1), (x, z, near) -> 64).get(0);
        int[] most = {0};
        assertTrue(BorderPath.draw(l, 8, 66, 8, 8, 8, 0, (x, y, z, u, v, a) -> { assertTrue(a >= 0 && a <= 255); most[0] = Math.max(most[0], a); }));
        assertTrue(most[0] > 100);
        assertEquals(0, BorderPath.strength(0, 0, 0, (float) BorderPath.RANGE, 0, BorderPath.RANGE));
    }
}
