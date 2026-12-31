package dev.neoplex.core.client;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class HudSpotTest {
    private static final int[][] ROWS = {{130, 11}, {70, 11}, {95, 11}};

    private static int[] place(int sw, int sh, boolean left, boolean top, HudSpot.Box... taken) { return HudSpot.place(sw, sh, left, top, 4, 4, ROWS, List.of(taken)); }

    private static HudSpot.Box hotbar(int sw, int sh) { return new HudSpot.Box(sw / 2f - 91, sh - 76, sw / 2f + 91, sh); }

    @Test
    void staysInAFreeCorner() {
        for (boolean l : new boolean[] {true, false}) for (boolean t : new boolean[] {true, false}) assertArrayEquals(new int[] {0, 0}, place(640, 360, l, t, hotbar(640, 360)));
    }

    @Test
    void goesUnderEffectIconsAndTheMap() {
        assertArrayEquals(new int[] {0, 26}, place(640, 360, false, true, new HudSpot.Box(615, 0, 640, 26)));
        assertArrayEquals(new int[] {0, 120}, place(640, 360, true, true, new HudSpot.Box(5, 5, 98, 120), hotbar(640, 360)));
    }

    @Test
    void goesBesideTheMapWhenThereIsNoRoomUnderIt() {
        assertArrayEquals(new int[] {98, 0}, place(320, 180, true, true, new HudSpot.Box(5, 5, 98, 125), hotbar(320, 180)));
    }

    @Test
    void goesOverTheHotbarInANarrowWindow() { assertArrayEquals(new int[] {0, 76}, place(320, 180, false, false, hotbar(320, 180))); }

    @Test
    void onlyTheRowInTheWayCounts() { assertArrayEquals(new int[] {0, 0}, place(640, 360, true, true, new HudSpot.Box(110, 24, 300, 50))); }

    @Test
    void staysPutWhenNothingIsFree() { assertArrayEquals(new int[] {0, 0}, place(320, 180, true, true, new HudSpot.Box(0, 0, 320, 180))); }

    @Test
    void tallRowsCountInFull() {
        int[][] big = {{160, 18}, {80, 17}, {90, 13}, {95, 12}};
        assertArrayEquals(new int[] {0, 0}, HudSpot.place(640, 360, true, true, 4, 4, big, List.of(new HudSpot.Box(0, 68, 200, 90))));
        assertArrayEquals(new int[] {0, 86}, HudSpot.place(640, 360, true, true, 4, 4, big, List.of(new HudSpot.Box(0, 60, 200, 86))));
    }
}
