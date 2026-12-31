package dev.neoplex.core.client;

import java.util.List;

/** Finds the spot nearest a corner of the screen where the corner display covers nothing else. Plain numbers, so it can be unit tested. */
final class HudSpot {
    static final int GAP = 4;

    /** Something else on the screen: left, top, right, bottom in GUI pixels. */
    record Box(float x0, float y0, float x1, float y1) {
        boolean near(float ax0, float ay0, float ax1, float ay1) { return ax0 < x1 + GAP && ax1 > x0 - GAP && ay0 < y1 + GAP && ay1 > y0 - GAP; }
    }

    /**
     * How far to move in from the corner, sideways and up or down. The rows are {width, height} from top to bottom and lie against the
     * corner's side. Up or down comes first, since the rows then still touch the side. {0, 0} when there's no free spot at all.
     */
    static int[] place(int sw, int sh, boolean left, boolean top, int ox, int oy, int[][] rows, List<Box> taken) {
        java.util.TreeSet<Integer> xs = new java.util.TreeSet<>(List.of(0)), ys = new java.util.TreeSet<>(List.of(0));
        for (Box b : taken) {
            xs.add((int) Math.ceil(left ? b.x1 + GAP - ox : sw - ox - (b.x0 - GAP)));
            for (int i = 0; i < rows.length; i++) // each row can be the one that has to get past it
                ys.add((int) Math.ceil(top ? b.y1 + GAP - oy - height(rows, 0, i) : sh - oy - height(rows, i + 1, rows.length) - (b.y0 - GAP)));
        }
        int[] best = {0, 0};
        int cost = Integer.MAX_VALUE;
        for (int dx : xs) for (int dy : ys) {
            if (dx < 0 || dy < 0 || dy + 2 * dx >= cost || !free(sw, sh, left, top, ox + dx, oy + dy, rows, taken)) continue;
            best = new int[] {dx, dy};
            cost = dy + 2 * dx;
        }
        return best;
    }

    static int height(int[][] rows, int from, int to) {
        int h = 0;
        for (int i = from; i < to; i++) h += rows[i][1];
        return h;
    }

    /** Whether the rows cover nothing when they start x and y in from the corner. */
    static boolean free(int sw, int sh, boolean left, boolean top, int x, int y, int[][] rows, List<Box> taken) {
        int h = height(rows, 0, rows.length);
        if (y + h > sh) return false;
        for (int i = 0; i < rows.length; i++) {
            float x0 = left ? x : sw - x - rows[i][0], y0 = (top ? y : sh - y - h) + height(rows, 0, i);
            if (x0 < 0 || x0 + rows[i][0] > sw) return false;
            for (Box b : taken) if (b.near(x0, y0, x0 + rows[i][0], y0 + rows[i][1])) return false;
        }
        return true;
    }

    private HudSpot() {}
}
