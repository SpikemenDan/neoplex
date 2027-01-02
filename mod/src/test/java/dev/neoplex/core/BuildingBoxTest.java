package dev.neoplex.core;

import dev.neoplex.core.building.BuildingBox;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BuildingBoxTest {
    @Test
    void normalizesAnyOppositeCorners() {
        int[] box = BuildingBox.normalize(10, 70, -5, -2, 62, 12);
        assertArrayEquals(new int[] {-2, 62, -5, 10, 70, 12}, box);
        assertEquals(13L * 9L * 18L, BuildingBox.volume(box));
        assertEquals("13×9×18", BuildingBox.size(box));
    }

    @Test
    void containsIsInclusiveOnAllSides() {
        int[] box = BuildingBox.normalize(0, 64, 0, 5, 68, 4);
        assertTrue(BuildingBox.contains(box, 0, 64, 0));
        assertTrue(BuildingBox.contains(box, 5, 68, 4));
        assertTrue(BuildingBox.contains(box, 3, 66, 2));
        assertFalse(BuildingBox.contains(box, 6, 66, 2));
        assertFalse(BuildingBox.contains(box, 3, 63, 2));
        assertFalse(BuildingBox.contains(box, 3, 69, 2));
        assertFalse(BuildingBox.contains(box, 3, 66, -1));
    }

    @Test
    void allowsStackedOrSideBySideBuildingsInSameChunk() {
        int[] ground = BuildingBox.normalize(2, 64, 2, 10, 67, 10);
        int[] upper = BuildingBox.normalize(2, 68, 2, 10, 71, 10);
        int[] nextRoom = BuildingBox.normalize(11, 64, 2, 14, 67, 10);
        int[] overlapping = BuildingBox.normalize(5, 67, 5, 8, 70, 8);

        assertFalse(BuildingBox.overlaps(ground, upper));
        assertFalse(BuildingBox.overlaps(ground, nextRoom));
        assertTrue(BuildingBox.overlaps(ground, overlapping));
        assertTrue(BuildingBox.overlaps(upper, overlapping));
    }

    @Test
    void detectsOverlappedChunksAndHandlesNegatives() {
        int[] box = BuildingBox.normalize(-2, 60, -17, 17, 65, 1);
        assertArrayEquals(new int[] {-1, -2, 1, 0}, BuildingBox.chunksBounds(box));
        assertTrue(BuildingBox.overlapsChunk(box, -1, -2));
        assertTrue(BuildingBox.overlapsChunk(box, 0, 0));
        assertTrue(BuildingBox.overlapsChunk(box, 1, 0));
        assertFalse(BuildingBox.overlapsChunk(box, 2, 0));
        assertFalse(BuildingBox.overlapsChunk(box, 0, 1));
        assertFalse(BuildingBox.overlapsChunk(box, -2, -1));
    }
}
