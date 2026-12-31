package dev.neoplex.core.rules;

import java.util.ArrayList;
import java.util.List;

/** The opening of a portal of any shape, found by filling outward from one block inside it. Plain maths on a flat grid: y is up. */
public final class PortalFill {
    /** An opening is at most this wide and this tall, the same as a rectangle's. */
    public static final int MAX = 21;

    public enum Cell { OPEN, FRAME, OTHER }

    /** What stands at a place, counted from the block the search starts in. */
    public interface Grid { Cell at(int x, int y); }

    public record Spot(int x, int y) {}

    /** A block of the opening with its size, seen from its lowest corner. */
    public record Area(int x, int y, int width, int height) {}

    private static final int[][] WAYS = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};

    private PortalFill() {}

    /** Every open spot connected to the start, or null if frame doesn't close it off on all sides or it's too big. */
    public static List<Spot> closed(Grid grid) {
        if (grid.at(0, 0) != Cell.OPEN) return null;
        // Looking straight out first ends nearly every search within a few blocks: any fire placed anywhere asks this.
        for (int[] way : WAYS) if (!meetsFrame(grid, way)) return null;
        var seen = new boolean[2 * MAX + 1][2 * MAX + 1];
        var found = new ArrayList<Spot>();
        found.add(new Spot(0, 0));
        seen[MAX][MAX] = true;
        int left = 0, right = 0, low = 0, high = 0;
        for (int i = 0; i < found.size(); i++) {
            var spot = found.get(i);
            for (int[] way : WAYS) {
                int x = spot.x + way[0], y = spot.y + way[1];
                if (seen[x + MAX][y + MAX]) continue;
                seen[x + MAX][y + MAX] = true;
                var cell = grid.at(x, y);
                if (cell == Cell.FRAME) continue;
                if (cell == Cell.OTHER) return null;
                left = Math.min(left, x); right = Math.max(right, x);
                low = Math.min(low, y); high = Math.max(high, y);
                if (right - left >= MAX || high - low >= MAX) return null;
                found.add(new Spot(x, y));
            }
        }
        return found;
    }

    private static boolean meetsFrame(Grid grid, int[] way) {
        for (int i = 1; i <= MAX; i++) {
            var cell = grid.at(way[0] * i, way[1] * i);
            if (cell != Cell.OPEN) return cell == Cell.FRAME;
        }
        return false;
    }

    /** The best place to come out: the most room along a floor, at least this tall. The lowest wins a tie. Null if nothing is that tall. */
    public static Area landing(List<Spot> opening, int tall) {
        var open = new java.util.HashSet<>(opening);
        Area best = null;
        for (var start : opening) {
            if (open.contains(new Spot(start.x, start.y - 1))) continue;
            int height = MAX;
            for (int width = 1; ; width++) {
                int x = start.x + width - 1;
                if (open.contains(new Spot(x, start.y - 1))) break;
                int up = 0;
                while (up < height && open.contains(new Spot(x, start.y + up))) up++;
                if (up < tall) break;
                height = up;
                var here = new Area(start.x, start.y, width, height);
                if (best == null || room(here, tall) > room(best, tall) || room(here, tall) == room(best, tall) && here.y < best.y) best = here;
            }
        }
        return best;
    }

    /** Height past one block over what's needed doesn't make a better place to stand. */
    private static int room(Area a, int tall) { return a.width * Math.min(a.height, tall + 1); }
}
