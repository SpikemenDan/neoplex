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
 * click to pick chunks with a brush of 1×1 to 4×4. The server sends the claims for the area around the view's centre.
 */
final class LandMap {
    static final int[] ZOOMS = {4, 6, 8, 12, 16, 24, 32};
    static final int VIEW_H = 210, MAX_PICKED = 150;
    private static int zoom = 4;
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

    static void setGrid(String value) {
        int semi = value.indexOf(';');
        if (semi < 0) return;
        String[] o = value.substring(0, semi).split(",");
        try { ox = Integer.parseInt(o[0]); oz = Integer.parseInt(o[1]); } catch (Exception e) { return; }
        rows = value.substring(semi + 1).split("/");
        gh = rows.length;
        gw = gh == 0 ? 0 : rows[0].length();
    }

    private static char code(int cx, int cz) {
        int x = cx - ox, z = cz - oz;
        if (z < 0 || z >= gh || x < 0 || x >= gw) return '?';
        return rows[z].charAt(x);
    }

    private static int cell() { return ZOOMS[zoom]; }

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

    /** Draws the map and its controls; returns the height used. */
    static int render(GuiGraphics g, Font font, int left, int y, int w, int mx, int my, String value, String legend, int areaTop, int areaBottom) {
        setGrid(value);
        ensureView();
        var me = Minecraft.getInstance().player;
        if (me != null) { // the server sends claims up to 256 chunks from you
            viewX = Math.max(me.getX() / 16 - 250, Math.min(me.getX() / 16 + 250, viewX));
            viewZ = Math.max(me.getZ() / 16 - 250, Math.min(me.getZ() / 16 + 250, viewZ));
        }
        if (wantAt == 0) maybeRecentre();
        BUTTONS.clear();
        int cell = cell();
        vx = left; vy = y; vw = w; vh = compact(areaTop, areaBottom) ? Math.max(56, areaBottom - areaTop - 28 - 70) : Math.max(80, Math.min(VIEW_H, areaBottom - areaTop - 28 - 46 - 80)); clipTop = areaTop; clipBottom = areaBottom; // fits with the heading, controls, and the price and Buy button below
        double cxs = vx + vw / 2.0, cys = vy + vh / 2.0; // screen point of (viewX, viewZ)

        g.enableScissor(vx, Math.max(vy, areaTop), vx + vw, Math.min(vy + vh, areaBottom));
        g.fill(vx, vy, vx + vw, vy + vh, 0xFF141414);
        if (gw > 0 && TerrainMap.update(ox, oz, gw, gh)) {
            g.pose().pushPose();
            g.pose().translate(cxs + (ox - viewX) * cell, cys + (oz - viewZ) * cell, 0);
            g.blit(TerrainMap.ID, 0, 0, gw * cell, gh * cell, 0, 0, gw * 16, gh * 16, gw * 16, gh * 16);
            g.pose().popPose();
        }
        int x0 = (int) Math.floor(viewX - vw / 2.0 / cell) - 1, x1 = (int) Math.ceil(viewX + vw / 2.0 / cell) + 1;
        int z0 = (int) Math.floor(viewZ - vh / 2.0 / cell) - 1, z1 = (int) Math.ceil(viewZ + vh / 2.0 / cell) + 1;
        for (int cz = z0; cz <= z1; cz++)
            for (int cx = x0; cx <= x1; cx++) {
                char c = code(cx, cz);
                if (c == '?' || c == 'r') continue;
                int sx = (int) Math.round(cxs + (cx - viewX) * cell), sy = (int) Math.round(cys + (cz - viewZ) * cell);
                int ex = (int) Math.round(cxs + (cx + 1 - viewX) * cell), ey = (int) Math.round(cys + (cz + 1 - viewZ) * cell);
                int tint = NeoplexScreen.claimColor(c);
                g.fill(sx, sy, ex, ey, (tint & 0xFFFFFF) | 0x55000000);
                int edge = tint | 0xFF000000;
                if (code(cx, cz - 1) != c) g.fill(sx, sy, ex, sy + 1, edge);
                if (code(cx, cz + 1) != c) g.fill(sx, ey - 1, ex, ey, edge);
                if (code(cx - 1, cz) != c) g.fill(sx, sy, sx + 1, ey, edge);
                if (code(cx + 1, cz) != c) g.fill(ex - 1, sy, ex, ey, edge);
            }
        if (cell >= 12) { // chunk lines, faint
            for (int cx = x0; cx <= x1; cx++) { int sx = (int) Math.round(cxs + (cx - viewX) * cell); g.fill(sx, vy, sx + 1, vy + vh, 0x14FFFFFF); }
            for (int cz = z0; cz <= z1; cz++) { int sy = (int) Math.round(cys + (cz - viewZ) * cell); g.fill(vx, sy, vx + vw, sy + 1, 0x14FFFFFF); }
        }
        // picked chunks: white wash, coral edge to buy, red edge to give up
        for (long k : PICKED) {
            int cx = ChunkPos.getX(k), cz = ChunkPos.getZ(k);
            int sx = (int) Math.round(cxs + (cx - viewX) * cell), sy = (int) Math.round(cys + (cz - viewZ) * cell);
            int ex = (int) Math.round(cxs + (cx + 1 - viewX) * cell), ey = (int) Math.round(cys + (cz + 1 - viewZ) * cell);
            boolean mine = code(cx, cz) == 'm';
            g.fill(sx, sy, ex, ey, 0x50FFFFFF);
            int edge = mine ? 0xFFFF5555 : NeoplexScreen.CORAL;
            if (!PICKED.contains(ChunkPos.asLong(cx, cz - 1))) g.fill(sx, sy, ex, sy + 1, edge);
            if (!PICKED.contains(ChunkPos.asLong(cx, cz + 1))) g.fill(sx, ey - 1, ex, ey, edge);
            if (!PICKED.contains(ChunkPos.asLong(cx - 1, cz))) g.fill(sx, sy, sx + 1, ey, edge);
            if (!PICKED.contains(ChunkPos.asLong(cx + 1, cz))) g.fill(ex - 1, sy, ex, ey, edge);
        }
        // the brush under the mouse
        boolean over = mx >= vx && mx < vx + vw && my >= Math.max(vy, areaTop) && my < Math.min(vy + vh, areaBottom);
        if (over && !(pressed && dragged)) {
            int[] b = brushAt(mx, my);
            int sx = (int) Math.round(cxs + (b[0] - viewX) * cell), sy = (int) Math.round(cys + (b[1] - viewZ) * cell);
            g.renderOutline(sx, sy, brush * cell, brush * cell, 0xCCFFFFFF);
        }
        // you
        var pl = Minecraft.getInstance().player;
        if (pl != null) {
            float px = (float) (cxs + (pl.getX() / 16.0 - viewX) * cell), pz = (float) (cys + (pl.getZ() / 16.0 - viewZ) * cell);
            g.pose().pushPose();
            g.pose().translate(px, pz, 0);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(pl.getYRot() + 180f));
            g.fill(-1, -4, 1, 4, 0xFF000000); g.fill(-3, -2, 3, 0, 0xFF000000);
            g.fill(-1, -3, 1, 3, NeoplexScreen.WHITE); g.fill(-2, -2, 2, -1, NeoplexScreen.WHITE); g.fill(-3, -1, 3, 0, NeoplexScreen.WHITE);
            g.pose().popPose();
        }
        g.disableScissor();
        g.renderOutline(vx - 1, vy - 1, vw + 2, vh + 2, NeoplexScreen.INK);
        if (over) {
            int[] b = brushAt(mx, my);
            String at = "Chunk " + b[0] + ", " + b[1];
            g.drawString(font, at, vx + vw - font.width(at) - 4, vy + vh - 11, 0xCCFFFFFF, true);
        }

        // controls: brush sizes on the left, zoom and centre on the right
        int cy = vy + vh + 6;
        int x = vx;
        g.drawString(font, "Brush", x, cy + 4, NeoplexScreen.GREY, false);
        x += font.width("Brush") + 8;
        for (int b = 1; b <= 4; b++) {
            final int size = b;
            x = chip(g, font, b + "×" + b, x, cy, brush == b, mx, my, () -> brush = size) + 4;
        }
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

        if (compact(areaTop, areaBottom)) return vh + 6 + 22; // short windows: no legend, so Buy stays in view
        // legend
        int ly = cy + 22, lx = vx;
        String[] names = legend.split("\\|");
        char[] codes = {'m', 'g', 'o', 'r'};
        for (int k = 0; k < names.length && k < codes.length; k++) {
            int col = NeoplexScreen.claimColor(codes[k]);
            if (codes[k] == 'r') g.renderOutline(lx, ly, 8, 8, NeoplexScreen.GREY);
            else { g.fill(lx, ly, lx + 8, ly + 8, (col & 0xFFFFFF) | 0x88000000); g.renderOutline(lx, ly, 8, 8, col | 0xFF000000); }
            g.drawString(font, names[k], lx + 12, ly, NeoplexScreen.GREY, false);
            lx += 12 + font.width(names[k]) + 12;
        }
        return vh + 6 + 22 + 16;
    }

    private static int chip(GuiGraphics g, Font font, String label, int x, int y, boolean on, int mx, int my, Runnable run) {
        int w = font.width(label) + 12, h = 16;
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        if (on) g.fill(x, y, x + w, y + h, NeoplexScreen.CORAL);
        else { g.fill(x, y, x + w, y + h, hover ? NeoplexScreen.CORAL : NeoplexScreen.LINE); g.fill(x + 1, y + 1, x + w - 1, y + h - 1, NeoplexScreen.WHITE); }
        g.drawString(font, label, x + 6, y + 4, on ? NeoplexScreen.WHITE : NeoplexScreen.INK, false);
        if (y >= clipTop && y + h <= clipBottom) BUTTONS.add(new Btn(x, y, x + w, y + h, run));
        return x + w;
    }

    private static int chipRight(GuiGraphics g, Font font, String label, int right, int y, boolean on, int mx, int my, Runnable run) {
        int w = font.width(label) + 12;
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

    static boolean mousePressed(double mx, double my, int button) {
        if (button != 0) return false;
        for (Btn b : BUTTONS) if (mx >= b.x0() && mx < b.x1() && my >= b.y0() && my < b.y1()) { b.run().run(); return true; }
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
        if (!dragged && inView(mx, my)) toggle(brushAt(mx, my));
        return true;
    }

    static boolean mouseScrolled(double mx, double my, double dy) {
        if (!inView(mx, my)) return false;
        zoomBy(dy > 0 ? 1 : -1, mx, my);
        return true;
    }

    /** Short windows (Minecraft's default 854x480) drop the heading and legend and shrink the map. */
    static boolean compact(int areaTop, int areaBottom) { return areaBottom - areaTop < 250; }

    private static void toggle(int[] at) {
        long clicked = ChunkPos.asLong(at[0] + (brush - 1) / 2, at[1] + (brush - 1) / 2);
        boolean remove = PICKED.contains(clicked);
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
        double gcx = ox + gw / 2.0, gcz = oz + gh / 2.0;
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
