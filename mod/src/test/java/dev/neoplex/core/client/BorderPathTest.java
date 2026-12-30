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

    /** Every block of the line starts where the one before ends, and runs straight along x or z. */
    private static void assertBlocky(BorderPath.Line l) {
        assertEquals(l.size() + 1, l.x().length);
        for (int i = 0; i < l.size(); i++) {
            float dx = Math.abs(l.x()[i + 1] - l.x()[i]), dz = Math.abs(l.z()[i + 1] - l.z()[i]);
            assertTrue(Math.min(dx, dz) < 1e-4, "slanted at " + i);
            assertEquals(1, Math.max(dx, dz), 0.13, "gap at " + i);
        }
    }

    @Test
    void oneChunkIsOneClosedLineWithSquareCorners() {
        var all = lines(land(0, 0, 1), (x, z, near) -> 64);
        assertEquals(1, all.size());
        var l = all.get(0);
        assertEquals(64, l.size());
        assertTrue(l.closed());
        assertEquals(l.x()[0], l.x()[64], 1e-4);
        assertEquals(l.z()[0], l.z()[64], 1e-4);
        assertBlocky(l);
        for (int i = 0; i < 64; i++) { // just inside the land, all the way around
            float x = l.x()[i], z = l.z()[i];
            assertEquals(BorderPath.INSET, Math.min(Math.min(x, 16 - x), Math.min(z, 16 - z)), 1e-4);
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
        assertTrue(all.stream().anyMatch(l -> Math.abs(l.x()[0] - l.x()[l.size()]) < 1e-4 && l.size() == 64));
    }

    @Test
    void touchingCornersStaySeparate() {
        var all = lines(land(0, 0, 1, 1, 1, 1), (x, z, near) -> 64);
        for (var l : all) assertBlocky(l);
        assertTrue(all.size() >= 2);
    }

    @Test
    void neighboursEachKeepTheirOwnColour() {
        var all = lines(land(0, 0, 1, 1, 0, 2), (x, z, near) -> 64);
        assertTrue(all.stream().anyMatch(l -> l.kind() == 1));
        assertTrue(all.stream().anyMatch(l -> l.kind() == 2));
    }

    @Test
    void stepsStayBlockyAndAreJoinedByALineGoingUp() {
        BorderPath.Ground step = (x, z, near) -> x < 8 ? 64 : 67;
        var l = lines(land(0, 0, 1), step).get(0);
        assertBlocky(l);
        for (int y : l.y()) assertTrue(y == 64 || y == 67);
        // the line is there at the bottom and at the top of the step
        boolean[] at = new boolean[2];
        BorderPath.draw(l, 0, 0, 0, 8, 8, 0, (x, y, z, a) -> { if (a > 255 * BorderPath.LIGHT * 1.3 && Math.abs(x - 8) < 0.2) { if (y < 64.2) at[0] = true; if (y > 67) at[1] = true; } });
        assertTrue(at[0] && at[1]);
    }

    @Test
    void theLightFadesOutTwoBlocksUpAndMeetsAcrossAStep() {
        var flat = lines(land(0, 0, 1), (x, z, near) -> 64).get(0).light();
        float last = 1;
        for (var p : flat) {
            assertTrue(p.bottom() < 66);
            if (p.b() != 0 || p.t2() - p.t1() < 1) continue; // whole rows only, not the brighter pixels in them
            assertTrue(p.alpha() < last);
            last = p.alpha();
        }
        assertTrue(last < 0.03);
        var l = lines(land(0, 0, 1), (x, z, near) -> x < 8 ? 64 : 65).get(0);
        for (var low : l.light()) { // the last pixel before the step is about as bright as the first one past it
            int next = l.next(low.b(), 1);
            if (l.y()[low.b()] != 64 || l.y()[next] != 65 || low.t2() < 1 || low.bottom() < 65) continue;
            for (var high : l.light()) if (high.b() == next && high.t1() == 0 && high.t2() == 1 && high.bottom() == low.bottom() && low.alpha() > 0.05) assertEquals(high.alpha(), low.alpha(), 0.06);
        }
    }

    @Test
    void missingGroundKeepsTheLastHeight() {
        for (var l : lines(land(0, 0, 1), (x, z, near) -> x > 5 && x < 9 ? BorderPath.NONE : 64)) for (int y : l.y()) assertEquals(64, y);
    }

    @Test
    void farAwayLandDrawsNothing() {
        assertEquals(0, BorderPath.lines(land(0, 0, 1), -3, -3, 90, 64, 8, (x, z, near) -> 64).size());
    }

    @Test
    void theLightIsStrongUpCloseAndGoneAtItsRange() {
        var l = lines(land(0, 0, 1), (x, z, near) -> 64).get(0);
        int[] most = {0};
        assertTrue(BorderPath.draw(l, 8, 66, 8, 8, 8, 0, (x, y, z, a) -> { assertTrue(a >= 0 && a <= 255); most[0] = Math.max(most[0], a); }));
        assertTrue(most[0] > 255 * BorderPath.LINE * 0.7 && most[0] <= 255 * BorderPath.LINE);
        assertEquals(0, BorderPath.strength(0, 0, 0, (float) BorderPath.RANGE, 0, BorderPath.RANGE));
    }
}
