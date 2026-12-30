package dev.neoplex.core.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Works out the land border as lines that run around the land: joined at the corners, rounded there, and rising and
 * falling with the ground instead of jumping from block to block. No Minecraft classes, so it can be unit-tested.
 */
public final class BorderPath {
    /** Points per block along a line. */
    static final int PER_BLOCK = 4;
    static final double RANGE = 36.0, FULL = 8.0, LIGHT_RANGE = 26.0; // full strength within FULL blocks of you; the light fades out before the line does
    static final float FADE = 0.75f, HEIGHT = 3.2f, LINE_H = 0.08f, LINE_W = 0.05f, UNDER = 1.5f; // a soft tall light over a crisp line
    /** Rows of the border texture: clear at the top, strongest near the bottom, solid in the last row. */
    private static final float CLEAR = 0f, STRONG = 0.97f, SOLID = 0.992f;
    /** How far a corner is rounded and a step in the ground is smoothed, in points on each side. */
    static final int CORNER = 6, SLOPE = 4;
    /** The line sits just inside the land, so two neighbours' lines run side by side. */
    static final float INSET = 0.06f;
    /** Returned by Ground where there is no floor to stand on. */
    public static final int NONE = Integer.MIN_VALUE;

    /** The floor nearest a height in one block column, or NONE (then the line keeps the height it had). */
    public interface Ground { int floor(int x, int z, int near); }

    /** One line: where it runs (x, y, z), the ground under it, and what it goes around. A closed line ends where it starts. */
    public record Line(int kind, float[] x, float[] y, float[] z, float[] ground) {
        public int size() { return x.length; }
    }

    /** Takes the corners of each quad, four at a time, relative to the camera. */
    public interface Sink { void vertex(float x, float y, float z, float u, float v, int alpha); }

    private record Edge(int cell, int x, int z, int dx, int dz) {} // in chunks; the land is on the right-hand side

    /**
     * kinds[i][j] is what chunk (cx + i, cz + j) is: 0 for none, and a line runs wherever a kind meets anything else. The
     * outermost chunks are only looked at, never outlined. Only what's in range of the player is worked out.
     */
    public static List<Line> lines(int[][] kinds, int cx, int cz, double px, double py, double pz, Ground ground) {
        List<Line> out = new ArrayList<>();
        int n = kinds.length;
        for (int kind = 1; kind <= 2; kind++) {
            Map<Long, List<Edge>> from = new HashMap<>();
            List<Edge> all = new ArrayList<>();
            Map<Long, Integer> into = new HashMap<>();
            for (int i = 1; i < n - 1; i++)
                for (int j = 1; j < n - 1; j++) {
                    if (kinds[i][j] != kind) continue;
                    int cell = i * n + j;
                    if (kinds[i][j - 1] != kind) all.add(new Edge(cell, i, j, 1, 0));
                    if (kinds[i + 1][j] != kind) all.add(new Edge(cell, i + 1, j, 0, 1));
                    if (kinds[i][j + 1] != kind) all.add(new Edge(cell, i + 1, j + 1, -1, 0));
                    if (kinds[i - 1][j] != kind) all.add(new Edge(cell, i, j + 1, 0, -1));
                }
            for (Edge e : all) {
                from.computeIfAbsent(key(e.x, e.z), k -> new ArrayList<>()).add(e);
                into.merge(key(e.x + e.dx, e.z + e.dz), 1, Integer::sum);
            }
            // lines cut off by the edge of what we look at first, then the ones that go all the way around
            for (Edge e : all) if (!into.containsKey(key(e.x, e.z)) && from.get(key(e.x, e.z)).contains(e)) trace(out, kind, chain(e, from), cx, cz, px, py, pz, ground);
            for (Edge e : all) if (from.getOrDefault(key(e.x, e.z), List.of()).contains(e)) trace(out, kind, chain(e, from), cx, cz, px, py, pz, ground);
        }
        return out;
    }

    private static long key(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }

    /** Follows the border from one edge to the next. Where two chunks only touch at a corner, it stays with its own chunk. */
    private static List<Edge> chain(Edge start, Map<Long, List<Edge>> from) {
        List<Edge> out = new ArrayList<>();
        for (Edge e = start; e != null; ) {
            from.get(key(e.x, e.z)).remove(e);
            out.add(e);
            Edge next = null;
            for (Edge o : from.getOrDefault(key(e.x + e.dx, e.z + e.dz), List.of())) if (next == null || o.cell == e.cell) next = o;
            e = next;
        }
        return out;
    }

    /** Turns a chain of chunk edges into smooth lines, one for each stretch in range. */
    private static void trace(List<Line> out, int kind, List<Edge> chain, int cx, int cz, double px, double py, double pz, Ground ground) {
        int blocks = chain.size() * 16;
        Edge last = chain.get(chain.size() - 1), first = chain.get(0);
        boolean loop = last.x + last.dx == first.x && last.z + last.dz == first.z;
        boolean[] near = new boolean[blocks];
        int closest = -1;
        double best = Double.MAX_VALUE;
        for (int b = 0; b < blocks; b++) {
            double d = Math.hypot(at(chain, b, cx, true) + 0.5 * chain.get(b / 16).dx - px, at(chain, b, cz, false) + 0.5 * chain.get(b / 16).dz - pz);
            near[b] = d < RANGE + 2;
            if (d < best) { best = d; closest = b; }
        }
        if (!near[closest]) return;
        boolean whole = loop;
        for (boolean v : near) whole &= v;
        if (whole) { stretch(out, kind, chain, cx, cz, closest, blocks, closest, py, true, ground); return; }
        // start right after a stretch that is out of range, so no line is split where the chain happens to begin
        int start = 0;
        if (loop) while (near[start]) start++;
        for (int i = 0; i < blocks; ) {
            int b = start + i;
            if (!near[b % blocks]) { i++; continue; }
            int len = 0;
            int seed = b;
            double d0 = Double.MAX_VALUE;
            while (i + len < blocks && near[(b + len) % blocks]) {
                int c = (b + len) % blocks;
                double d = Math.hypot(at(chain, c, cx, true) - px, at(chain, c, cz, false) - pz);
                if (d < d0) { d0 = d; seed = b + len; }
                len++;
            }
            stretch(out, kind, chain, cx, cz, b, len, seed, py, false, ground);
            i += len;
        }
    }

    /** Where block step b of the chain starts: its x, or its z. */
    private static int at(List<Edge> chain, int b, int chunk, boolean x) {
        Edge e = chain.get(b / 16);
        return x ? ((chunk + e.x) << 4) + e.dx * (b % 16) : ((chunk + e.z) << 4) + e.dz * (b % 16);
    }

    private static void stretch(List<Line> out, int kind, List<Edge> chain, int cx, int cz, int from, int len, int seed, double py, boolean closed, Ground ground) {
        int blocks = chain.size() * 16;
        // the ground under each block of the line, followed outward from the spot nearest the player
        int[] h = new int[len];
        int s0 = seed - from, here = (int) Math.floor(py);
        for (int i = s0; i < len; i++) h[i] = here = floor(chain, (from + i) % blocks, cx, cz, here, ground);
        here = h[s0];
        for (int i = s0 - 1; i >= 0; i--) h[i] = here = floor(chain, (from + i) % blocks, cx, cz, here, ground);

        int n = len * PER_BLOCK + 1;
        float[] x = new float[n], z = new float[n], g = new float[n];
        for (int i = 0; i < n; i++) {
            int b = Math.min(i / PER_BLOCK, len - 1);
            float t = (i - b * PER_BLOCK) / (float) PER_BLOCK;
            int c = (from + b) % blocks;
            Edge e = chain.get(c / 16);
            x[i] = at(chain, c, cx, true) + e.dx * t - e.dz * INSET;
            z[i] = at(chain, c, cz, false) + e.dz * t + e.dx * INSET;
            int before = i % PER_BLOCK != 0 ? b : b > 0 ? b - 1 : closed ? len - 1 : b;
            g[i] = Math.max(h[b], h[before]);
        }
        if (closed) g[n - 1] = g[0] = Math.max(h[0], h[len - 1]);
        // take the highest ground nearby first, so the smoothed line never dips into a block
        float[] top = new float[n];
        for (int i = 0; i < n; i++) {
            float m = g[i];
            for (int k = -SLOPE; k <= SLOPE; k++) m = Math.max(m, g[wrap(i + k, n, closed)]);
            top[i] = m;
        }
        out.add(new Line(kind, smooth(x, CORNER, closed), smooth(top, SLOPE, closed), smooth(z, CORNER, closed), g));
    }

    private static int floor(List<Edge> chain, int c, int cx, int cz, int near, Ground ground) {
        Edge e = chain.get(c / 16);
        double mx = at(chain, c, cx, true) + e.dx * 0.5, mz = at(chain, c, cz, false) + e.dz * 0.5;
        int ix = (int) Math.floor(mx - e.dz * 0.5), iz = (int) Math.floor(mz + e.dx * 0.5); // the block inside the land
        int ox = (int) Math.floor(mx + e.dz * 0.5), oz = (int) Math.floor(mz - e.dx * 0.5); // and the one outside
        int y = Math.max(ground.floor(ix, iz, near), ground.floor(ox, oz, near));
        return y == NONE ? near : y;
    }

    /** On a closed line the last point is the first one again. */
    private static int wrap(int i, int n, boolean closed) {
        return closed ? Math.floorMod(i, n - 1) : Math.max(0, Math.min(n - 1, i));
    }

    /** Each point becomes the average of its neighbours, the nearest counting most. */
    static float[] smooth(float[] v, int reach, boolean closed) {
        int n = v.length;
        float[] out = new float[n];
        for (int i = 0; i < n; i++) {
            int r = closed ? reach : Math.min(reach, Math.min(i, n - 1 - i)); // an open end stays where it is
            double sum = 0, weight = 0;
            for (int k = -r; k <= r; k++) {
                double w = r + 1 - Math.abs(k);
                sum += w * v[wrap(i + k, n, closed)];
                weight += w;
            }
            out[i] = (float) (sum / weight);
        }
        return out;
    }

    /**
     * One line: a soft light above it, a little below it where it slopes over a step, and the line itself, drawn
     * standing and lying so it reads from every side. Strength changes a little at each point, so nothing shows a seam.
     */
    public static boolean draw(Line l, double camX, double camY, double camZ, double px, double pz, float time, Sink to) {
        boolean drew = false;
        for (int i = 0; i + 1 < l.size(); i++) {
            int j = i + 1;
            float a1 = strength(px, pz, time, l.x[i], l.z[i], RANGE), a2 = strength(px, pz, time, l.x[j], l.z[j], RANGE);
            if (a1 < 0.01f && a2 < 0.01f) continue;
            float b1 = strength(px, pz, time, l.x[i], l.z[i], LIGHT_RANGE), b2 = strength(px, pz, time, l.x[j], l.z[j], LIGHT_RANGE);
            float x1 = (float) (l.x[i] - camX), z1 = (float) (l.z[i] - camZ), x2 = (float) (l.x[j] - camX), z2 = (float) (l.z[j] - camZ);
            float y1 = (float) (l.y[i] + 0.02 - camY), y2 = (float) (l.y[j] + 0.02 - camY);
            float d1 = Math.min(UNDER, l.y[i] - l.ground[i]), d2 = Math.min(UNDER, l.y[j] - l.ground[j]);
            int f1 = Math.round(b1 * FADE * 255), f2 = Math.round(b2 * FADE * 255), l1 = Math.round(a1 * 255), l2 = Math.round(a2 * 255);
            if (f1 > 0 || f2 > 0) quad(to, x1, z1, x2, z2, y1 + LINE_H, y2 + LINE_H, y1 + HEIGHT, y2 + HEIGHT, f1, f2, STRONG, CLEAR);
            if (d1 > 0.01f || d2 > 0.01f) { // below the line where it slopes over a step: soft, and gone a little way down
                to.vertex(x1, y1 - d1, z1, 0, STRONG, Math.round(f1 * (1 - d1 / UNDER)));
                to.vertex(x2, y2 - d2, z2, 1, STRONG, Math.round(f2 * (1 - d2 / UNDER)));
                to.vertex(x2, y2, z2, 1, STRONG, f2);
                to.vertex(x1, y1, z1, 0, STRONG, f1);
            }
            quad(to, x1, z1, x2, z2, y1, y2, y1 + LINE_H, y2 + LINE_H, l1, l2, SOLID, SOLID);
            float len = (float) Math.hypot(x2 - x1, z2 - z1);
            if (len > 1e-4f) { // the same line lying on the ground
                float nx = -(z2 - z1) / len * LINE_W, nz = (x2 - x1) / len * LINE_W;
                to.vertex(x1 - nx, y1, z1 - nz, 0, SOLID, l1);
                to.vertex(x2 - nx, y2, z2 - nz, 1, SOLID, l2);
                to.vertex(x2 + nx, y2, z2 + nz, 1, SOLID, l2);
                to.vertex(x1 + nx, y1, z1 + nz, 0, SOLID, l1);
            }
            drew = true;
        }
        return drew;
    }

    /** How strong the border is at one point: full up close, easing out to nothing at its range, with a slow wave along the edge. */
    static float strength(double px, double pz, float time, float x, float z, double range) {
        double d = Math.hypot(x - px, z - pz);
        if (d >= range) return 0;
        float near = (float) Math.min(1, (range - d) / (range - FULL));
        float wave = 0.9f + 0.1f * (float) Math.sin(time * 1.1 + (x + z) * 0.2);
        return near * near * (3 - 2 * near) * wave;
    }

    /** A standing piece between two points, from its bottom to its top at each of them. */
    private static void quad(Sink to, float x1, float z1, float x2, float z2, float b1, float b2, float t1, float t2, int a1, int a2, float vb, float vt) {
        to.vertex(x1, b1, z1, 0, vb, a1);
        to.vertex(x2, b2, z2, 1, vb, a2);
        to.vertex(x2, t2, z2, 1, vt, a2);
        to.vertex(x1, t1, z1, 0, vt, a1);
    }

    private BorderPath() {}
}
