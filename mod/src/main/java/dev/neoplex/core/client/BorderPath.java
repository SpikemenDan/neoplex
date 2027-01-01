package dev.neoplex.core.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Works out the land border as one connected line around the land that keeps to the blocks: square corners, and straight up
 * or down wherever the ground steps. Over it stands a soft light, drawn in pixels, that fades out two blocks up. No Minecraft
 * classes, so it can be unit-tested.
 */
public final class BorderPath {
    static final double RANGE = 36.0, FULL = 8.0, LIGHT_RANGE = 26.0; // full strength within FULL blocks of you; the light fades out before the line does
    /** How strong the line is, and the light where it is strongest. */
    static final float LINE = 0.44f, LIGHT = 0.245f, DOT = 0.2f; // every other row has a few pixels this much brighter
    /** The light reaches this far above the line, and this far sideways from a step. */
    static final float UP = 2f, SIDE = 1f;
    /** Pixels of light per block, and the thickness of the line. */
    static final int PIXELS = 8;
    static final float THICK = 1 / 16f;
    /** The line sits just inside the land, so two neighbours' lines run side by side. */
    static final float INSET = 0.06f, LIFT = 0.02f;
    /** Returned by Ground where there is no floor to stand on. */
    public static final int NONE = Integer.MIN_VALUE;

    /** The floor nearest a height in one block column, or NONE (then the line keeps the height it had). */
    public interface Ground { int floor(int x, int z, int near); }

    /**
     * One line of blocks: the points between them (one more than there are blocks), the ground each block of it runs on, and
     * the light over it. On a closed line the last point is the first one again.
     */
    public record Line(int kind, float[] x, float[] z, int[] y, boolean closed, List<Pixel> light) {
        public int size() { return y.length; }
        /** The block before or after another along the line, or -1 past an open end. */
        int next(int b, int step) { return closed ? Math.floorMod(b + step, y.length) : b + step < y.length ? b + step : -1; }
    }

    /** A piece of light over block b of a line, from t1 to t2 along it: one pixel, or a whole row where the ground is level. */
    record Pixel(int b, float t1, float t2, float bottom, float alpha) {}

    /** Takes the corners of each quad, four at a time, relative to the camera. */
    public interface Sink { void vertex(float x, float y, float z, int alpha); }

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

    /** Turns a chain of chunk edges into lines, one for each stretch in range. */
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

        float[] x = new float[len + 1], z = new float[len + 1];
        for (int i = 0; i <= len; i++) { // moved in from both blocks it joins, so corners stay square and closed
            Edge before = chain.get(((i > 0 || closed ? from + i - 1 + blocks : from) % blocks) / 16);
            Edge after = chain.get(((i < len || closed ? from + i : from + len - 1) % blocks) / 16);
            boolean straight = before.dx == after.dx && before.dz == after.dz;
            int c = (from + i) % blocks;
            boolean end = i == len && c == 0 && !closed; // the far end of a chain that doesn't come back around
            x[i] = (end ? at(chain, blocks - 1, cx, true) + before.dx : at(chain, c, cx, true)) - (straight ? after.dz : before.dz + after.dz) * INSET;
            z[i] = (end ? at(chain, blocks - 1, cz, false) + before.dz : at(chain, c, cz, false)) + (straight ? after.dx : before.dx + after.dx) * INSET;
        }
        Line line = new Line(kind, x, z, h, closed, new ArrayList<>());
        light(line);
        out.add(line);
    }

    /**
     * The light, strongest at the line and gone two blocks above it. Next to a step it also comes off the line going up the
     * step, so the light on the low side meets the light on the high side with no edge between them.
     */
    private static void light(Line l) {
        for (int b = 0; b < l.size(); b++) {
            int floor = l.y[b], p = l.next(b, -1), n = l.next(b, 1);
            int left = p >= 0 ? Math.max(floor, l.y[p]) : floor, right = n >= 0 ? Math.max(floor, l.y[n]) : floor;
            boolean level = left == floor && right == floor;
            int rows = (int) ((Math.max(left, right) - floor + UP) * PIXELS);
            for (int c = 0; c < (level ? 1 : PIXELS); c++) {
                float t = (c + 0.5f) / PIXELS;
                for (int r = 0; r < rows; r++) {
                    float up = (r + 0.5f) / PIXELS;
                    double d = up / UP;
                    if (left > floor) d = Math.min(d, Math.hypot(t / SIDE, Math.max(0, up - (left - floor)) / UP));
                    if (right > floor) d = Math.min(d, Math.hypot((1 - t) / SIDE, Math.max(0, up - (right - floor)) / UP));
                    if (d >= 1) continue;
                    float a = LIGHT * (float) Math.pow(1 - d, 1.4);
                    if (a < 0.004f) continue;
                    float bottom = floor + r / (float) PIXELS;
                    l.light.add(new Pixel(b, level ? 0 : c / (float) PIXELS, level ? 1 : (c + 1) / (float) PIXELS, bottom, a));
                    if (r % 2 == 0) continue;
                    for (int k = 0; k < PIXELS; k++) // counted from the world's own heights, so the pattern runs on across a step
                        if ((level || k == c) && (k + (Math.floorMod(floor * PIXELS + r, 4) == 1 ? 0 : 2)) % 4 == 0)
                            l.light.add(new Pixel(b, k / (float) PIXELS, (k + 1) / (float) PIXELS, bottom, a * DOT));
                }
            }
        }
    }

    private static int floor(List<Edge> chain, int c, int cx, int cz, int near, Ground ground) {
        Edge e = chain.get(c / 16);
        double mx = at(chain, c, cx, true) + e.dx * 0.5, mz = at(chain, c, cz, false) + e.dz * 0.5;
        int ix = (int) Math.floor(mx - e.dz * 0.5), iz = (int) Math.floor(mz + e.dx * 0.5); // the block inside the land
        int ox = (int) Math.floor(mx + e.dz * 0.5), oz = (int) Math.floor(mz - e.dx * 0.5); // and the one outside
        int y = Math.max(ground.floor(ix, iz, near), ground.floor(ox, oz, near));
        return y == NONE ? near : y;
    }

    /** The line itself, drawn standing and lying so it reads from every side, and the light over it. */
    public static boolean draw(Line l, double camX, double camY, double camZ, double px, double pz, float time, Sink to) {
        int n = l.size();
        float[] near = new float[n + 1], glow = new float[n + 1];
        boolean drew = false;
        for (int i = 0; i <= n; i++) {
            near[i] = strength(px, pz, time, l.x[i], l.z[i], RANGE) * LINE * 255;
            glow[i] = strength(px, pz, time, l.x[i], l.z[i], LIGHT_RANGE) * 255;
            drew |= near[i] >= 1;
        }
        if (!drew) return false;
        for (Pixel p : l.light) {
            int b = p.b;
            float a1 = glow[b] + (glow[b + 1] - glow[b]) * p.t1, a2 = glow[b] + (glow[b + 1] - glow[b]) * p.t2;
            if (a1 * p.alpha < 0.5f && a2 * p.alpha < 0.5f) continue;
            float y = (float) (p.bottom + LIFT + THICK - camY);
            float x1 = (float) (l.x[b] + (l.x[b + 1] - l.x[b]) * p.t1 - camX), z1 = (float) (l.z[b] + (l.z[b + 1] - l.z[b]) * p.t1 - camZ);
            float x2 = (float) (l.x[b] + (l.x[b + 1] - l.x[b]) * p.t2 - camX), z2 = (float) (l.z[b] + (l.z[b + 1] - l.z[b]) * p.t2 - camZ);
            quad(to, x1, z1, x2, z2, y, y + 1f / PIXELS, Math.round(a1 * p.alpha), Math.round(a2 * p.alpha));
        }
        for (int b = 0; b < n; b++) {
            int a1 = Math.round(near[b]), a2 = Math.round(near[b + 1]);
            if (a1 < 1 && a2 < 1) continue;
            float x1 = (float) (l.x[b] - camX), z1 = (float) (l.z[b] - camZ), x2 = (float) (l.x[b + 1] - camX), z2 = (float) (l.z[b + 1] - camZ);
            float y = (float) (l.y[b] + LIFT - camY), len = (float) Math.hypot(x2 - x1, z2 - z1);
            if (len < 1e-4f) continue;
            float dx = (x2 - x1) / len, dz = (z2 - z1) / len, w = THICK / 2;
            quad(to, x1, z1, x2, z2, y, y + THICK, a1, a2);
            to.vertex(x1 + dz * w, y, z1 - dx * w, a1); // the same line lying on the ground
            to.vertex(x2 + dz * w, y, z2 - dx * w, a2);
            to.vertex(x2 - dz * w, y, z2 + dx * w, a2);
            to.vertex(x1 - dz * w, y, z1 + dx * w, a1);
            // up the side of a step, drawn from its low side
            int p = l.next(b, -1), q = l.next(b, 1);
            if (p >= 0 && l.y[p] > l.y[b]) riser(to, x1, z1, dx, dz, y, y + l.y[p] - l.y[b], a1);
            if (q >= 0 && l.y[q] > l.y[b]) riser(to, x2, z2, -dx, -dz, y, y + l.y[q] - l.y[b], a2);
        }
        return true;
    }

    /** The line going straight up a step at one point; dx, dz point to the low side. */
    private static void riser(Sink to, float x, float z, float dx, float dz, float low, float high, int a) {
        float w = THICK / 2, off = 0.01f;
        quad(to, x, z, x + dx * THICK, z + dz * THICK, low + THICK, high + THICK, a, a);
        quad(to, x + dx * off + dz * w, z + dz * off - dx * w, x + dx * off - dz * w, z + dz * off + dx * w, low, high, a, a);
    }

    /** How strong the border is at one point: full up close, easing out to nothing at its range, with a slow wave along the edge. */
    static float strength(double px, double pz, float time, float x, float z, double range) {
        double d = Math.hypot(x - px, z - pz);
        if (d >= range) return 0;
        float near = (float) Math.min(1, (range - d) / (range - FULL));
        float wave = 0.9f + 0.1f * (float) Math.sin(time * 1.1 + (x + z) * 0.2);
        return near * near * (3 - 2 * near) * wave;
    }

    /** A standing piece between two points. */
    private static void quad(Sink to, float x1, float z1, float x2, float z2, float bottom, float top, int a1, int a2) {
        to.vertex(x1, bottom, z1, a1);
        to.vertex(x2, bottom, z2, a2);
        to.vertex(x2, top, z2, a2);
        to.vertex(x1, top, z1, a1);
    }

    private BorderPath() {}
}
