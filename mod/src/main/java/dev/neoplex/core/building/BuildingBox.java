package dev.neoplex.core.building;

/** Pure 3D box geometry helpers for corner-based government building plots (no Minecraft/mod dependencies). */
public final class BuildingBox {
    public static int[] normalize(int x0, int y0, int z0, int x1, int y1, int z1) {
        return new int[] {Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1), Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1)};
    }

    public static boolean contains(int[] box, int x, int y, int z) {
        return x >= box[0] && x <= box[3] && y >= box[1] && y <= box[4] && z >= box[2] && z <= box[5];
    }

    public static boolean overlaps(int[] a, int[] b) {
        return a[0] <= b[3] && a[3] >= b[0] && a[1] <= b[4] && a[4] >= b[1] && a[2] <= b[5] && a[5] >= b[2];
    }

    public static boolean overlapsChunk(int[] box, int cx, int cz) {
        int x0 = cx << 4, z0 = cz << 4;
        return box[0] <= x0 + 15 && box[3] >= x0 && box[2] <= z0 + 15 && box[5] >= z0;
    }

    public static long volume(int[] box) {
        return (long) (box[3] - box[0] + 1) * (box[4] - box[1] + 1) * (box[5] - box[2] + 1);
    }

    public static String size(int[] box) {
        return (box[3] - box[0] + 1) + "×" + (box[4] - box[1] + 1) + "×" + (box[5] - box[2] + 1);
    }

    /** Inclusive chunk bounds {cx0, cz0, cx1, cz1} touched by a box. */
    public static int[] chunksBounds(int[] box) {
        return new int[] {box[0] >> 4, box[2] >> 4, box[3] >> 4, box[5] >> 4};
    }

    private BuildingBox() {}
}
