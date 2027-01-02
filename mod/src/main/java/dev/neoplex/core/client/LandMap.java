package dev.neoplex.core.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * The map on the Land tab: the land you've seen with everyone's claims over it. Scroll to zoom, drag to look around,
 * left-click to pick chunks with a brush of 1×1 to 4×4, right-click to take them off. The server sends the claims for the area around the view's centre.
 */
final class LandMap {
    static final int[] ZOOMS = {1, 2, 4, 6, 8, 12, 16, 24, 32};
    static final int VIEW_H = 420, MAX_PICKED = 150;
    private static int zoom = 6;
    private static double viewX = Double.NaN, viewZ;
    private static String viewDim;
    private static int brush = 2;
    private static final LinkedHashSet<Long> PICKED = new LinkedHashSet<>();

    private static int ox, oz, gw, gh;
    private static String[] rows = new String[0];

    private static int vx, vy, vw, vh, clipTop, clipBottom;
    private static boolean pressed, dragged;
    private static double pressX, pressY, lastX, lastY;
    private static long wantAt;

    private record Btn(int x0, int y0, int x1, int y1, Runnable run) {}
    private static final List<Btn> BUTTONS = new ArrayList<>();
    private static char hoverLand;
    /** Which colour picker is open under the legend: 0 none, 1 your land, 2 your team. */
    private static int picker, myX, teamX;
    private static String pending;
    static final String[] COLOR_NAMES = {"Red", "Orange", "Yellow", "Lime", "Green", "Cyan", "Blue", "Purple", "Magenta", "Pink", "Brown", "Gray", "Light Gray", "Black"};
    static final int[] COLORS = {0xB02E26, 0xF9801D, 0xFED83D, 0x80C71F, 0x5E7C16, 0x169C9C, 0x3C44AA, 0x8932B8, 0xC74EBD, 0xF38BAA, 0x835432, 0x474F52, 0x9D9D97, 0x1D1D21};

    /** A command the map wants run (a colour picked), taken by the screen after a click. */
    static String takeCommand() { String c = pending; pending = null; return c; }

    static void reset() {
        PICKED.clear();
        LANDS.clear();
        OUTSKIRTS.clear();
        outskirts = "";
        lastValue = "";
        rows = new String[0];
        gw = 0;
        gh = 0;
        BUTTONS.clear();
        hoverLand = 0;
        picker = 0;
        pending = null;
    }

    private static int hex(String s, int dflt) {
        try { return s.isEmpty() ? dflt : Integer.parseInt(s, 16); } catch (NumberFormatException e) { return dflt; }
    }

    /** One legend entry: a square in the colour and its name. Clickable squares get a coral edge on hover. */
    private static int legendItem(GuiGraphics g, Font font, int x, int y, int rgb, String name, int mx, int my, Runnable click) {
        boolean hov = click != null && mx >= x - 2 && mx < x + 12 + font.width(name) && my >= y - 2 && my < y + 10;
        if (hov) NeoplexScreen.rounded(g, x - 2, y - 2, 14, 14, NeoplexScreen.CORAL);
        NeoplexScreen.rounded(g, x, y, 10, 10, rgb < 0 ? NeoplexScreen.PAPER : 0xFF000000 | rgb);
        g.drawString(font, name, x + 16, y + 1, click != null ? NeoplexScreen.INK : NeoplexScreen.GREY, false);
        if (click != null) {
            if (name.equals("Your Land")) myX = x; else teamX = x;
            if (hov) { NeoplexScreen.tip = List.of("Click to Change the Color"); NeoplexScreen.tipColor = 0; }
            if (y >= clipTop && y + 10 <= clipBottom) BUTTONS.add(new Btn(x - 2, y - 2, x + 12 + font.width(name), y + 10, click));
        }
        return x + 13 + font.width(name) + 14;
    }

    /** One land on the map: kind (m yours, g government, o someone else's), colour, name, owner, chunks in this dimension. */
    private record Land(char kind, int rgb, String name, String owner, int chunks) {}
    private static final java.util.Map<Character, Land> LANDS = new java.util.HashMap<>();
    private static String lastValue = "";

    static void setGrid(String value) {
        if (value.equals(lastValue)) return;
        lastValue = value;
        String[] lines = value.split("\n");
        LANDS.clear();
        outskirts = "";
        OUTSKIRTS.clear();
        for (int i = 1; i < lines.length; i++) {
            String[] f = lines[i].split("\t", -1);
            if (f.length == 3 && f[0].equals("~outskirts")) {
                outskirts = f[1];
                char ch = 0x100;
                for (String o : f[2].split("\u001F", -1)) OUTSKIRTS.put(ch++, o);
                continue;
            }
            if (f.length < 6 || f[0].isEmpty()) continue;
            int rgb, n;
            try { rgb = Integer.parseInt(f[2], 16); n = Integer.parseInt(f[5]); } catch (NumberFormatException e) { continue; }
            LANDS.put(f[0].charAt(0), new Land(f[1].isEmpty() ? 'o' : f[1].charAt(0), rgb, f[3], f[4], n));
        }
        value = lines[0];
        int semi = value.indexOf(';');
        if (semi < 0) return;
        String[] o = value.substring(0, semi).split(",");
        try { ox = Integer.parseInt(o[0]); oz = Integer.parseInt(o[1]); } catch (Exception e) { return; }
        rows = value.substring(semi + 1).split("/");
        gh = rows.length;
        gw = gh == 0 ? 0 : rows[0].length();
    }

    /** The land's own character, or 'r' (unclaimed) and '?' (not sent). */
    private static char raw(int cx, int cz) {
        int x = cx - ox, z = cz - oz;
        if (z < 0 || z >= gh || x < 0 || x >= gw || x >= rows[z].length()) return far(cx, cz);
        return rows[z].charAt(x);
    }

    /** The Outskirts over unclaimed land: a character per chunk ('.' for none), and each one's "name|what it means". */
    private static String outskirts = "";
    private static final java.util.Map<Character, String> OUTSKIRTS = new java.util.HashMap<>();
    static final int OUTSKIRTS_TINT = 0xFFE27A;

    /** Whose Outskirts an unclaimed chunk is, or 0. */
    private static char outskirtsAt(int cx, int cz) {
        int x = cx - ox, z = cz - oz, i = z * gw + x;
        if (x < 0 || z < 0 || x >= gw || z >= gh || i >= outskirts.length()) return 0;
        char c = outskirts.charAt(i);
        return c == '.' ? 0 : c;
    }

    /** What kind of land a chunk is: m yours, g government, o someone else's, r unclaimed, ? not sent. */
    private static char code(int cx, int cz) {
        char c = raw(cx, cz);
        if (c == 'r' || c == '?') return c;
        Land l = LANDS.get(c);
        return l == null ? c : l.kind();
    }

    private static int cell() { return ZOOMS[zoom]; }

    /** The chunks the picture covers: a little more than the view, so dragging doesn't redraw it every frame. */
    private static int px0, pz0, pw, ph, pcell;
    /** Whose land it is past the part the server described, from the claims the game already knows: a character per chunk of the picture. */
    private static char[] far = new char[0];
    private static long farAt;
    private static final char FAR_MINE = 1, FAR_GOVERNMENT = 2, FAR_OTHER = 3;

    private static char far(int cx, int cz) {
        int x = cx - px0, z = cz - pz0;
        return x < 0 || z < 0 || x >= pw || z >= ph || far.length != pw * ph ? '?' : far[z * pw + x];
    }

    /** Whether two chunks are the same land; past the server's part only the owner's kind is known. */
    private static boolean same(char a, char b) {
        if (a == b) return true;
        if (a > FAR_OTHER && b > FAR_OTHER) return false;
        Land la = LANDS.get(a), lb = LANDS.get(b);
        return la != null && lb != null && la.kind() == lb.kind();
    }

    /** Lays out the picture for the view and works out the claims around it, a few times a second at most. */
    private static void picture(int myRgb) {
        int cell = cell(), w = (int) Math.ceil((double) vw / cell) + 1, h = (int) Math.ceil((double) vh / cell) + 1;
        int x = (int) Math.floor(viewX - vw / 2.0 / cell), z = (int) Math.floor(viewZ - vh / 2.0 / cell);
        long now = net.minecraft.Util.getMillis();
        boolean moved = pcell != cell || x < px0 || z < pz0 || x + w > px0 + pw || z + h > pz0 + ph || pw > 2 * w + 20;
        if (moved) {
            int mw = w / 4 + 2, mh = h / 4 + 2;
            px0 = x - mw; pz0 = z - mh; pw = w + 2 * mw; ph = h + 2 * mh; pcell = cell;
        }
        LANDS.put(FAR_MINE, new Land('m', myRgb, "Your Land", "You", 0));
        LANDS.put(FAR_GOVERNMENT, new Land('g', dev.neoplex.core.land.MapColors.GOVERNMENT, "Government Land", "The Government", 0));
        LANDS.put(FAR_OTHER, new Land('o', 0xFFFFFF, "Someone Else's Land", "", 0));
        if (!moved && now - farAt < 2000 && far.length == pw * ph) return;
        farAt = now;
        if (far.length != pw * ph) far = new char[pw * ph];
        var mc = Minecraft.getInstance();
        boolean opac = net.neoforged.fml.ModList.get().isLoaded("openpartiesandclaims");
        for (int i = 0; i < far.length; i++) {
            int whose = opac ? OpacClaims.whose(mc, px0 + i % pw, pz0 + i / pw) : 0;
            far[i] = whose == 0 ? 'r' : (char) whose;
        }
    }

    private static void ensureView() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        String dim = mc.level.dimension().location().toString();
        if (Double.isNaN(viewX) || !dim.equals(viewDim)) {
            viewDim = dim;
            center();
            PICKED.clear();
        }
    }

    private static void center() {
        var pl = Minecraft.getInstance().player;
        if (pl == null) return;
        viewX = pl.getX() / 16.0;
        viewZ = pl.getZ() / 16.0;
    }

    /** You: your own face in a white frame, with a coral arrow for where you look. Kept at the map's edge when you're off it. */
    private static void you(GuiGraphics g, net.minecraft.client.player.LocalPlayer me, double cxs, double cys, int cell) {
        double x = cxs + (me.getX() / 16.0 - viewX) * cell, y = cys + (me.getZ() / 16.0 - viewZ) * cell;
        double kx = Math.max(vx + 15, Math.min(vx + vw - 15, x)), ky = Math.max(vy + 15, Math.min(vy + vh - 15, y));
        boolean off = Math.abs(kx - x) > 15 || Math.abs(ky - y) > 15; // then the arrow points to where you are
        float turn = off ? (float) Math.toDegrees(Math.atan2(y - ky, x - kx)) + 90f : me.getYRot() + 180f;
        g.pose().pushPose();
        g.pose().translate(kx, ky, 0);
        g.pose().pushPose();
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(turn));
        for (int i = 0; i < 6; i++) g.fill(-i - 2, -15 + i, i + 2, -14 + i, NeoplexScreen.INK);
        for (int i = 0; i < 5; i++) g.fill(-i - 1, -14 + i, i + 1, -13 + i, NeoplexScreen.CORAL);
        g.pose().popPose();
        NeoplexScreen.rounded(g, -8, -8, 16, 16, NeoplexScreen.INK);
        NeoplexScreen.rounded(g, -7, -7, 14, 14, NeoplexScreen.WHITE);
        net.minecraft.client.gui.components.PlayerFaceRenderer.draw(g, me.getSkin(), -5, -5, 10);
        g.pose().popPose();
    }

    /** How far from you the map goes, in chunks. */
    private static final int FAR = 2000;
    /** How far the server describes claims, in chunks from you. */
    private static final int REACH = 250;

    /** Draws the map and its controls; returns the height used. */
    static int render(GuiGraphics g, Font font, int left, int y, int w, int mx, int my, String value, String legend, int areaTop, int areaBottom) {
        setGrid(value);
        ensureView();
        var me = Minecraft.getInstance().player;
        if (me != null) {
            viewX = Math.max(me.getX() / 16 - FAR, Math.min(me.getX() / 16 + FAR, viewX));
            viewZ = Math.max(me.getZ() / 16 - FAR, Math.min(me.getZ() / 16 + FAR, viewZ));
        }
        if (wantAt == 0) maybeRecentre();
        BUTTONS.clear();
        int cell = cell();
        vx = left; vy = y; vw = w; vh = Math.max(compact(areaTop, areaBottom) ? 40 : 80, Math.min(VIEW_H, areaBottom - areaTop - above - 28 - Math.max(reserve, 26))); clipTop = areaTop; clipBottom = areaBottom; // room for the Buy button below; sized from the area, not the scrolled position, so it never grows while scrolling
        double cxs = vx + vw / 2.0, cys = vy + vh / 2.0; // screen point of (viewX, viewZ)

        g.enableScissor(vx, Math.max(vy, areaTop), vx + vw, Math.min(vy + vh, areaBottom));
        g.fill(vx, vy, vx + vw, vy + vh, 0xFFDCCFBC);
        picture(hex((legend + "|").split("\\|", -1)[0], 0xFF8559));
        int tpx = 16; // pixels a chunk: only as fine as the screen shows
        while (tpx > 1 && tpx / 2 >= cell * Minecraft.getInstance().getWindow().getGuiScale()) tpx /= 2;
        if (TerrainMap.update(px0, pz0, pw, ph, tpx)) {
            g.pose().pushPose();
            g.pose().translate(cxs + (px0 - viewX) * cell, cys + (pz0 - viewZ) * cell, 0);
            g.blit(TerrainMap.ID, 0, 0, pw * cell, ph * cell, 0, 0, pw * tpx, ph * tpx, pw * tpx, ph * tpx);
            g.pose().popPose();
        }
        boolean overMap = mx >= vx && mx < vx + vw && my >= Math.max(vy, areaTop) && my < Math.min(vy + vh, areaBottom) && !(pressed && dragged);
        char hc = overMap ? raw((int) Math.floor(viewX + (mx - cxs) / cell), (int) Math.floor(viewZ + (my - cys) / cell)) : '?';
        hoverLand = LANDS.containsKey(hc) ? hc : 0;
        char hoverOutskirts = overMap && hc == 'r' ? outskirtsAt((int) Math.floor(viewX + (mx - cxs) / cell), (int) Math.floor(viewZ + (my - cys) / cell)) : 0;
        int x0 = (int) Math.floor(viewX - vw / 2.0 / cell) - 1, x1 = (int) Math.ceil(viewX + vw / 2.0 / cell) + 1;
        int z0 = (int) Math.floor(viewZ - vh / 2.0 / cell) - 1, z1 = (int) Math.ceil(viewZ + vh / 2.0 / cell) + 1;
        for (int cz = z0; cz <= z1; cz++)
            for (int cx = x0; cx <= x1; cx++) {
                char c = raw(cx, cz);
                char out = c == 'r' ? outskirtsAt(cx, cz) : 0;
                if (out != 0) { // a light tint and no line; the ones under the mouse stand out a little
                    g.fill((int) Math.round(cxs + (cx - viewX) * cell), (int) Math.round(cys + (cz - viewZ) * cell),
                            (int) Math.round(cxs + (cx + 1 - viewX) * cell), (int) Math.round(cys + (cz + 1 - viewZ) * cell), (out == hoverOutskirts ? 0x80000000 : 0x50000000) | OUTSKIRTS_TINT);
                }
                if (c == '?' || c == 'r') continue;
                int sx = (int) Math.round(cxs + (cx - viewX) * cell), sy = (int) Math.round(cys + (cz - viewZ) * cell);
                int ex = (int) Math.round(cxs + (cx + 1 - viewX) * cell), ey = (int) Math.round(cys + (cz + 1 - viewZ) * cell);
                Land l = LANDS.get(c);
                boolean lit = hoverLand == c; // the land under the mouse stands out, in its owner's colour
                int tint = l == null ? NeoplexScreen.claimColor(c) : l.kind() == 'o' && !lit ? 0xFFFFFF : l.rgb(); // other players' land is white until hovered
                g.fill(sx, sy, ex, ey, (tint & 0xFFFFFF) | (lit ? 0x99000000 : 0x60000000));
                int edge = tint | 0xFF000000;
                int t = cell >= 12 ? 2 : 1;
                if (!same(c, raw(cx, cz - 1))) g.fill(sx, sy, ex, sy + t, edge);
                if (!same(c, raw(cx, cz + 1))) g.fill(sx, ey - t, ex, ey, edge);
                if (!same(c, raw(cx - 1, cz))) g.fill(sx, sy, sx + t, ey, edge);
                if (!same(c, raw(cx + 1, cz))) g.fill(ex - t, sy, ex, ey, edge);
            }
        if (cell >= 12) { // chunk lines, faint
            for (int cx = x0; cx <= x1; cx++) { int sx = (int) Math.round(cxs + (cx - viewX) * cell); g.fill(sx, vy, sx + 1, vy + vh, 0x14FFFFFF); }
            for (int cz = z0; cz <= z1; cz++) { int sy = (int) Math.round(cys + (cz - viewZ) * cell); g.fill(vx, sy, vx + vw, sy + 1, 0x14FFFFFF); }
        }
        // picked chunks: a light coral wash (red to give up) with a thick line around them and a dark edge outside that,
        // drawn just outside the chunks so what's in them stays visible
        int t = cell >= 12 ? 3 : cell >= 6 ? 2 : 1;
        for (int pass = 0; pass < 3; pass++)
            for (long k : PICKED) {
                int cx = ChunkPos.getX(k), cz = ChunkPos.getZ(k);
                int sx = (int) Math.round(cxs + (cx - viewX) * cell), sy = (int) Math.round(cys + (cz - viewZ) * cell);
                int ex = (int) Math.round(cxs + (cx + 1 - viewX) * cell), ey = (int) Math.round(cys + (cz + 1 - viewZ) * cell);
                boolean mine = code(cx, cz) == 'm';
                if (pass == 2) { g.fill(sx, sy, ex, ey, mine ? 0x66FF4A3D : 0x66FFC2A3); continue; }
                int edge = pass == 0 ? NeoplexScreen.INK : mine ? 0xFFFF4A3D : 0xFFFF7A45, d = pass == 0 ? t + 1 : t;
                if (!PICKED.contains(ChunkPos.asLong(cx, cz - 1))) g.fill(sx - d, sy - d, ex + d, sy, edge);
                if (!PICKED.contains(ChunkPos.asLong(cx, cz + 1))) g.fill(sx - d, ey, ex + d, ey + d, edge);
                if (!PICKED.contains(ChunkPos.asLong(cx - 1, cz))) g.fill(sx - d, sy - d, sx, ey + d, edge);
                if (!PICKED.contains(ChunkPos.asLong(cx + 1, cz))) g.fill(ex, sy - d, ex + d, ey + d, edge);
            }
        // the brush under the mouse
        boolean over = mx >= vx && mx < vx + vw && my >= Math.max(vy, areaTop) && my < Math.min(vy + vh, areaBottom);
        if (over && !(pressed && dragged)) {
            int[] b = brushAt(mx, my);
            int sx = (int) Math.round(cxs + (b[0] - viewX) * cell), sy = (int) Math.round(cys + (b[1] - viewZ) * cell);
            g.renderOutline(sx, sy, brush * cell, brush * cell, 0xCCFFFFFF);
        }
        if (me != null) you(g, me, cxs, cys, cell);
        g.disableScissor();
        int pc = 0xFFF9F4EB; // keeps the page clean around the map
        int t0 = Math.max(vy - 5, clipTop), t1 = Math.min(vy + vh + 5, clipBottom);
        if (t1 > t0) {
            if (vy > clipTop) g.fill(vx - 5, t0, vx + vw + 5, Math.min(vy, t1), pc);
            if (vy + vh < clipBottom) g.fill(vx - 5, Math.max(vy + vh, t0), vx + vw + 5, t1, pc);
            g.fill(vx - 5, t0, vx, t1, pc); g.fill(vx + vw, t0, vx + vw + 5, t1, pc);
        }
        NeoplexScreen.sunken(g, vx, vy, vw, vh);
        if (over) {
            Land l = LANDS.get(hoverLand);
            if (l != null) { // whose land this is, by the mouse, instead of a long list
                NeoplexScreen.tip = java.util.stream.Stream.of(l.name(), l.owner().equals("You") ? "Yours" : l.owner(), l.chunks() == 0 ? "" : l.chunks() + (l.chunks() == 1 ? " Chunk" : " Chunks")).filter(t2 -> !t2.isEmpty()).toList();
                NeoplexScreen.tipColor = 0xFF000000 | l.rgb();
            } else if (hoverOutskirts != 0 && OUTSKIRTS.containsKey(hoverOutskirts)) {
                NeoplexScreen.tip = List.of(OUTSKIRTS.get(hoverOutskirts).split("\\|", 2));
                NeoplexScreen.tipColor = 0xFF000000 | OUTSKIRTS_TINT;
            } else {
                int[] b = brushAt(mx, my);
                String at = (code(b[0], b[1]) == 'r' ? "Rogue Lands · " : "") + "Chunk " + b[0] + ", " + b[1];
                g.drawString(font, at, vx + vw - font.width(at) - 5, vy + vh - 13, 0xCCFFFFFF, true);
            }
        }

        // controls: the brush's size on the left, zoom and centre on the right
        int cy = vy + vh + 6;
        int x = vx;
        g.drawString(font, "Brush", x, cy + 4, NeoplexScreen.GREY, false);
        x += font.width("Brush") + 8;
        x = chip(g, font, brush + "×" + brush, x, cy, false, mx, my, () -> brush = brush % 4 + 1) + 4; // each click takes the next size
        int rx = vx + vw;
        rx = chipRight(g, font, "Center", rx, cy, false, mx, my, () -> { center(); maybeRecentre(); });
        rx = chipRight(g, font, "+", rx - 4, cy, false, mx, my, () -> zoomBy(1, vx + vw / 2.0, vy + vh / 2.0));
        rx = chipRight(g, font, "−", rx - 4, cy, false, mx, my, () -> zoomBy(-1, vx + vw / 2.0, vy + vh / 2.0));
        // how many are picked, even ones scrolled out of view, and a quick way to drop them
        if (!PICKED.isEmpty()) {
            rx = chipRight(g, font, "Clear", rx - 10, cy, false, mx, my, () -> { PICKED.clear(); wantAt = net.minecraft.Util.getMillis(); });
            String n = PICKED.size() + " Picked";
            if (rx - 6 - font.width(n) > x + 4) g.drawString(font, n, rx - 6 - font.width(n), cy + 4, NeoplexScreen.CORAL_TEXT, false);
        }

        // legend: a three-line button in the map's top-right corner opens your colours (click a square to change it)
        String[] lg = (legend + "||||").split("\\|", -1);
        int myRgb = hex(lg[0], 0xFF8559), teamRgb = hex(lg[1], -1);
        boolean canTeam = lg[3].equals("1");
        int mbx = vx + vw - 22, mby = vy + 5;
        boolean mHover = mx >= mbx && mx < mbx + 17 && my >= mby && my < mby + 15;
        NeoplexScreen.rounded(g, mbx, mby, 17, 15, NeoplexScreen.TAN_DARK);
        NeoplexScreen.rounded(g, mbx + 1, mby + 1, 15, 13, mHover || legendOpen ? 0xFFFFECE2 : NeoplexScreen.CREAM);
        for (int k = 0; k < 3; k++) g.fill(mbx + 4, mby + 4 + k * 3, mbx + 13, mby + 5 + k * 3, NeoplexScreen.INK);
        if (mby >= clipTop && mby + 15 <= clipBottom) BUTTONS.add(new Btn(mbx, mby, mbx + 17, mby + 15, () -> { legendOpen = !legendOpen; picker = 0; }));
        if (legendOpen) {
            String team = lg[4].isEmpty() ? "Your Team" : lg[4];
            int lw = Math.max(font.width("Your Land"), teamRgb >= 0 ? font.width(team) : 0) + 44, lh = teamRgb >= 0 ? 52 : 32;
            int lx = vx + vw - 5 - lw, ly = mby + 20;
            g.pose().pushPose();
            g.pose().translate(0, 0, 240);
            NeoplexScreen.note(g, lx, ly, lw, lh, NeoplexScreen.CORAL);
            legendItem(g, font, lx + 12, ly + 11, myRgb, "Your Land", mx, my, () -> picker = picker == 1 ? 0 : 1);
            if (teamRgb >= 0) legendItem(g, font, lx + 12, ly + 31, teamRgb, team, mx, my, canTeam ? () -> picker = picker == 2 ? 0 : 2 : null);
            g.pose().popPose();
            if (picker != 0) { // the dye colours, under the legend
                int px = lx + lw - (COLORS.length * 14 + 4), py = ly + lh + 4, pw = COLORS.length * 14 + 4;
                if (px < vx) px = vx;
                g.pose().pushPose();
                g.pose().translate(0, 0, 250);
                NeoplexScreen.note(g, px - 3, py - 3, pw + 6, 24, NeoplexScreen.CORAL);
                int cur = picker == 1 ? myRgb : teamRgb;
                for (int k = 0; k < COLORS.length; k++) {
                    int sx = px + 3 + k * 14, sy = py + 3;
                    boolean hov = mx >= sx && mx < sx + 12 && my >= sy && my < sy + 12;
                    if (COLORS[k] == cur) NeoplexScreen.rounded(g, sx - 2, sy - 2, 16, 16, NeoplexScreen.CORAL);
                    NeoplexScreen.rounded(g, sx, sy, 12, 12, 0xFF000000 | COLORS[k]);
                    if (hov) { NeoplexScreen.tip = List.of(COLOR_NAMES[k]); NeoplexScreen.tipColor = 0xFF000000 | COLORS[k]; }
                    String cmd = (picker == 1 ? "land color " : "land teamcolor ") + COLOR_NAMES[k];
                    BUTTONS.add(0, new Btn(sx, sy, sx + 12, sy + 12, () -> { pending = cmd; picker = 0; }));
                }
                g.pose().popPose();
            }
        }
        return vh + 6 + 22;
    }

    private static boolean legendOpen;
    /** Room the page needs above the map and below it, so the notes and Buy always fit. */
    static int above, reserve = 46;

    private static int chip(GuiGraphics g, Font font, String label, int x, int y, boolean on, int mx, int my, Runnable run) {
        int w = font.width(label) + 14, h = 16;
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        if (NeoplexScreen.current != null) NeoplexScreen.current.pill(g, x, y, w, h, label, on, hover);
        if (y >= clipTop && y + h <= clipBottom) BUTTONS.add(new Btn(x, y, x + w, y + h, run));
        return x + w;
    }

    private static int chipRight(GuiGraphics g, Font font, String label, int right, int y, boolean on, int mx, int my, Runnable run) {
        int w = font.width(label) + 14;
        chip(g, font, label, right - w, y, on, mx, my, run);
        return right - w;
    }

    private static int[] brushAt(double mx, double my) {
        int cell = cell();
        int cx = (int) Math.floor(viewX + (mx - (vx + vw / 2.0)) / cell), cz = (int) Math.floor(viewZ + (my - (vy + vh / 2.0)) / cell);
        int half = (brush - 1) / 2;
        return new int[] {cx - half, cz - half};
    }

    private static void zoomBy(int step, double fx, double fy) {
        int nz = Math.max(0, Math.min(ZOOMS.length - 1, zoom + step));
        if (nz == zoom) return;
        // keep the point under (fx, fy) still
        double wx = viewX + (fx - (vx + vw / 2.0)) / cell(), wz = viewZ + (fy - (vy + vh / 2.0)) / cell();
        zoom = nz;
        viewX = wx - (fx - (vx + vw / 2.0)) / cell();
        viewZ = wz - (fy - (vy + vh / 2.0)) / cell();
        maybeRecentre();
    }

    private static boolean inView(double mx, double my) {
        return mx >= vx && mx < vx + vw && my >= Math.max(vy, clipTop) && my < Math.min(vy + vh, clipBottom);
    }

    private static int pressButton;

    /** Left click picks chunks (drag to move the map), right click takes them off the pick. */
    static boolean mousePressed(double mx, double my, int button) {
        if (button == 1) {
            if (picker != 0 || !inView(mx, my)) return false;
            pressed = true; dragged = false; pressButton = 1;
            pressX = lastX = mx; pressY = lastY = my;
            return true;
        }
        if (button != 0) return false;
        pressButton = 0;
        for (Btn b : BUTTONS) if (mx >= b.x0() && mx < b.x1() && my >= b.y0() && my < b.y1()) { b.run().run(); return true; }
        if (picker != 0) { picker = 0; return true; }
        if (!inView(mx, my)) return false;
        pressed = true; dragged = false;
        pressX = lastX = mx; pressY = lastY = my;
        return true;
    }

    static boolean mouseDragged(double mx, double my) {
        if (!pressed) return false;
        if (!dragged && Math.abs(mx - pressX) + Math.abs(my - pressY) > 4) dragged = true;
        if (dragged) {
            viewX -= (mx - lastX) / cell();
            viewZ -= (my - lastY) / cell();
            maybeRecentre();
        }
        lastX = mx; lastY = my;
        return true;
    }

    static boolean mouseReleased(double mx, double my) {
        if (!pressed) return false;
        pressed = false;
        if (!dragged && inView(mx, my)) toggle(brushAt(mx, my), pressButton == 0);
        return true;
    }

    static boolean mouseScrolled(double mx, double my, double dy) {
        if (!inView(mx, my)) return false;
        zoomBy(dy > 0 ? 1 : -1, mx, my);
        return true;
    }

    /** Short windows (Minecraft's default 854x480) drop the heading and legend and shrink the map. */
    static boolean compact(int areaTop, int areaBottom) { return areaBottom - areaTop < 250; }

    private static void toggle(int[] at, boolean add) {
        long clicked = ChunkPos.asLong(at[0] + (brush - 1) / 2, at[1] + (brush - 1) / 2);
        boolean remove = !add;
        boolean govBrush = code(ChunkPos.getX(clicked), ChunkPos.getZ(clicked)) == 'g'; // the clicked chunk decides the kind
        for (int dz = 0; dz < brush; dz++)
            for (int dx = 0; dx < brush; dx++) {
                long k = ChunkPos.asLong(at[0] + dx, at[1] + dz);
                if (remove) PICKED.remove(k);
                else {
                    char code = code(at[0] + dx, at[1] + dz);
                    if (code != 'r' && code != 'm' && code != 'g') continue;
                    if ((code == 'g') != govBrush) continue;
                    // government chunks are picked on their own, to make or extend a building
                    if (!PICKED.isEmpty()) {
                        long first = PICKED.iterator().next();
                        boolean firstGov = code(ChunkPos.getX(first), ChunkPos.getZ(first)) == 'g';
                        if (firstGov != (code == 'g')) PICKED.clear();
                    }
                    if (PICKED.size() < MAX_PICKED) PICKED.add(k);
                }
            }
        wantAt = net.minecraft.Util.getMillis() + 300;
        if (Minecraft.getInstance() != null)
            Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, remove ? 0.8f : 1.1f));
    }

    /** Ask for claims around the new centre once the view nears the edge of what we have. */
    private static void maybeRecentre() {
        if (gw == 0) return;
        var pl = Minecraft.getInstance().player;
        if (pl == null) return;
        double gcx = ox + gw / 2.0, gcz = oz + gh / 2.0;
        double viewX = Math.max(pl.getX() / 16 - REACH, Math.min(pl.getX() / 16 + REACH, LandMap.viewX)), viewZ = Math.max(pl.getZ() / 16 - REACH, Math.min(pl.getZ() / 16 + REACH, LandMap.viewZ));
        double reachX = gw / 2.0 - vw / 2.0 / cell() - 2, reachZ = gh / 2.0 - vh / 2.0 / cell() - 2;
        if (Math.abs(viewX - gcx) > Math.max(4, reachX) || Math.abs(viewZ - gcz) > Math.max(4, reachZ))
            wantAt = net.minecraft.Util.getMillis() + 300;
    }

    /** True once, when the screen should ask the server for this map's page again. */
    static boolean due() {
        if (wantAt == 0 || net.minecraft.Util.getMillis() < wantAt) return false;
        wantAt = 0;
        return true;
    }

    static String page() {
        StringBuilder sb = new StringBuilder();
        if (!Double.isNaN(viewX)) sb.append("c=").append((int) Math.floor(viewX)).append(',').append((int) Math.floor(viewZ));
        if (!PICKED.isEmpty()) {
            sb.append(";s=");
            boolean first = true;
            for (long k : PICKED) {
                if (!first) sb.append(',');
                first = false;
                sb.append(ChunkPos.getX(k)).append(',').append(ChunkPos.getZ(k));
            }
        }
        return sb.toString();
    }

    /** A page chosen by a button (such as Clear): the picked chunks become what it says. */
    static void adoptPage(String page) {
        PICKED.clear();
        for (String part : page.split(";")) {
            if (!part.startsWith("s=")) continue;
            String[] v = part.substring(2).split(",");
            for (int i = 0; i + 1 < v.length; i += 2)
                try { PICKED.add(ChunkPos.asLong(Integer.parseInt(v[i]), Integer.parseInt(v[i + 1]))); } catch (NumberFormatException ignored) {}
        }
    }

    static void clearPicked() { PICKED.clear(); }

    /** When the menu opens far from where the map was left, start over around the player. */
    static void onOpen() {
        var pl = Minecraft.getInstance().player;
        if (pl == null || Double.isNaN(viewX)) return;
        if (Math.abs(pl.getX() / 16.0 - viewX) > 32 || Math.abs(pl.getZ() / 16.0 - viewZ) > 32) {
            center();
            PICKED.clear();
        }
    }

    private LandMap() {}
}
