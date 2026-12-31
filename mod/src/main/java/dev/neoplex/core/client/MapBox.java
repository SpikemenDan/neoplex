package dev.neoplex.core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;

/** Where Xaero's minimap and the lines under it were just drawn, in GUI pixels, so the corner display can stay clear of them. Filled in by the Xaero mixins. */
public final class MapBox {
    private static HudSpot.Box box;
    private static long at;

    public static void map(int x, int y, int w, int h) { box = new HudSpot.Box(x, y, x + w, y + h); at = Util.getMillis(); }

    public static void line(PoseStack pose, float x, float y, int w) {
        if (box == null) return;
        var m = pose.last().pose();
        var a = m.transformPosition(x, y, 0, new org.joml.Vector3f());
        var b = m.transformPosition(x + w, y + 9, 0, new org.joml.Vector3f());
        box = new HudSpot.Box(Math.min(box.x0(), a.x), Math.min(box.y0(), a.y), Math.max(box.x1(), b.x), Math.max(box.y1(), b.y));
    }

    /** Null when the map isn't on the screen. */
    static HudSpot.Box now() { return Util.getMillis() - at < 250 ? box : null; }

    private MapBox() {}
}
