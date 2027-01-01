package dev.neoplex.core;

import dev.neoplex.core.building.Buildings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BuildingBoxTest {
    @Test
    void normalizesAnyOppositeCorners() {
        int[] box = Buildings.normalizeBox(10, 70, -5, -2, 62, 12);
        assertArrayEquals(new int[] {-2, 62, -5, 10, 70, 12}, box);
        assertEquals(13L * 9L * 18L, Buildings.boxVolume(box));
        assertEquals("13×9×18", Buildings.boxSize(box));
    }

    @Test
    void containsIsInclusiveOnAllSides() {
        int[] box = Buildings.normalizeBox(0, 64, 0, 5, 68, 4);
        assertTrue(Buildings.boxContains(box, 0, 64, 0));
        assertTrue(Buildings.boxContains(box, 5, 68, 4));
        assertTrue(Buildings.boxContains(box, 3, 66, 2));
        assertFalse(Buildings.boxContains(box, 6, 66, 2));
        assertFalse(Buildings.boxContains(box, 3, 63, 2));
        assertFalse(Buildings.boxContains(box, 3, 69, 2));
        assertFalse(Buildings.boxContains(box, 3, 66, -1));
    }

    @Test
    void allowsStackedOrSideBySideBuildingsInSameChunk() {
        int[] ground = Buildings.normalizeBox(2, 64, 2, 10, 67, 10);
        int[] upper = Buildings.normalizeBox(2, 68, 2, 10, 71, 10);
        int[] nextRoom = Buildings.normalizeBox(11, 64, 2, 14, 67, 10);
        int[] overlapping = Buildings.normalizeBox(5, 67, 5, 8, 70, 8);

        assertFalse(Buildings.boxesOverlap(ground, upper));
        assertFalse(Buildings.boxesOverlap(ground, nextRoom));
        assertTrue(Buildings.boxesOverlap(ground, overlapping));
        assertTrue(Buildings.boxesOverlap(upper, overlapping));
    }

    @Test
    void detectsOverlappedChunksAndHandlesNegatives() {
        int[] box = Buildings.normalizeBox(-2, 60, -17, 17, 65, 1);
        assertArrayEquals(new int[] {-1, -2, 1, 0}, Buildings.boxChunksBounds(box));
        assertTrue(Buildings.boxOverlapsChunk(box, -1, -2));
        assertTrue(Buildings.boxOverlapsChunk(box, 0, 0));
        assertTrue(Buildings.boxOverlapsChunk(box, 1, 0));
        assertFalse(Buildings.boxOverlapsChunk(box, 2, 0));
        assertFalse(Buildings.boxOverlapsChunk(box, 0, 1));
        assertFalse(Buildings.boxOverlapsChunk(box, -2, -1));
    }
}
