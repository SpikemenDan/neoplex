package dev.neoplex.core.ambush;

import java.util.ArrayList;
import java.util.List;

/** The sums behind {@link ShipBounties}, free of Minecraft classes so they can be unit tested. */
final class BountyMath {
    /** What each Numismatics coin is worth, biggest first: sun, crown, cog, sprocket, bevel, spur. */
    private static final int[] WORTH = {4096, 512, 64, 16, 8, 1};

    static long reward(int points, double perPoint) {
        return Math.max(0, Math.round(points * perPoint));
    }

    /** {coin index, count} pairs, biggest coin first, at most two; what doesn't fit in two kinds is dropped. */
    static List<int[]> split(long price) {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < WORTH.length && out.size() < 2; i++) {
            int n = (int) Math.min(64, price / WORTH[i]);
            if (n > 0) {
                out.add(new int[]{i, n});
                price -= (long) n * WORTH[i];
            }
        }
        return out;
    }

    private BountyMath() {}
}
