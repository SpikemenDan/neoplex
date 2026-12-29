package dev.neoplex.core.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.net.ClientStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * A faint glow along the edge of nearby claimed land, green for a player's Safe Zone and blue for government land when you walk near it: a low glow on the ground that
 * fades in within about 20 blocks and out as you walk away. No text, no sound. Only where the Neoplex rules are on.
 */
@EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
public final class SafeShimmer {
    static final double RANGE = 20.0, FULL = 8.0; // full strength within FULL blocks, gone at RANGE
    static final float MAX_ALPHA = 0.7f, HEIGHT = 2.2f;
    /** Green around players' Safe Zones, blue around government land. */
    static final int[][] COLORS = {{0, 0, 0}, {0x8C, 0xFF, 0xB0}, {0x8C, 0xC8, 0xFF}, {0xFF, 0xE0, 0x30}};
    /** The Outskirts line is much lighter: you can still be attacked there. */
    static final float[] STRENGTH = {0, 1, 1, 0.5f};
    private static Boolean opac;
    /** A soft pixel pattern with a bright line and a darker outline at the ground, so it shows in every biome. */
    static final net.minecraft.resources.ResourceLocation TEXTURE = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(NeoplexCore.MOD_ID, "textures/misc/border.png");

    /** Claimed chunks are Safe Zones; Open Parties and Claims sends every claim to the game. */
    interface Claims { int kind(Minecraft mc, int cx, int cz); }
    private static Claims claims;

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (ClientStatus.current == null) return;
        if (opac == null) {
            opac = ModList.get().isLoaded("openpartiesandclaims");
            if (opac) claims = OpacClaims::kind;
        }
        if (!opac) return;
        Vec3 cam = e.getCamera().getPosition();
        Vec3 me = mc.player.position();
        int pcx = mc.player.chunkPosition().x, pcz = mc.player.chunkPosition().z;
        float time = (mc.level.getGameTime() % 2400 + e.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20f;

        // What each chunk around you is: claims out to 5 chunks, so the Outskirts of land 2 chunks away are known
        int[][] own = new int[11][11];
        boolean any = false;
        for (int dx = -5; dx <= 5; dx++)
            for (int dz = -5; dz <= 5; dz++)
                any |= (own[dx + 5][dz + 5] = claims.kind(mc, pcx + dx, pcz + dz)) != 0;
        if (!any) return;
        int[][] c = new int[7][7]; // 0 open land, 1 Safe Zone, 2 government land, 3 Outskirts
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) {
                int k = own[dx + 5][dz + 5];
                if (k == 0 && OUTSKIRTS && outskirts(own, dx + 5, dz + 5)) k = 3;
                c[dx + 3][dz + 3] = k;
            }

        Matrix4f m = new Matrix4f(); // vertices are relative to the camera; the view goes on the shader's stack
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        boolean drew = false;
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                int k = c[dx + 3][dz + 3];
                if (k == 0) continue;
                int x0 = (pcx + dx) << 4, z0 = (pcz + dz) << 4;
                // Safe Zones and government land glow where they meet anything else; the Outskirts only on their outer edge
                if (line(k, c[dx + 3][dz + 2])) drew |= edge(bb, m, k, mc, cam, me, time, x0, z0, 1, 0);        // north
                if (line(k, c[dx + 3][dz + 4])) drew |= edge(bb, m, k, mc, cam, me, time, x0, z0 + 16, 1, 0);   // south
                if (line(k, c[dx + 2][dz + 3])) drew |= edge(bb, m, k, mc, cam, me, time, x0, z0, 0, 1);        // west
                if (line(k, c[dx + 4][dz + 3])) drew |= edge(bb, m, k, mc, cam, me, time, x0 + 16, z0, 0, 1);   // east
            }
        MeshData mesh = bb.build();
        if (!drew || mesh == null) { if (mesh != null) mesh.close(); return; }
        var stack = RenderSystem.getModelViewStack();
        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        var oldSort = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(e.getProjectionMatrix(), com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        stack.pushMatrix();
        stack.identity();
        stack.mul(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, TEXTURE);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        BufferUploader.drawWithShader(mesh);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(oldProj, oldSort);
    }

    /** The Outskirts line waits for the Outskirts rules themselves. */
    static final boolean OUTSKIRTS = false;

    static boolean line(int k, int other) { return k == 3 ? other == 0 : other != k; }

    /** Open land within 1 chunk of a player's Safe Zone or 2 of government land. */
    static boolean outskirts(int[][] own, int x, int z) {
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                int nx = x + dx, nz = z + dz;
                if (nx < 0 || nz < 0 || nx >= own.length || nz >= own.length) continue;
                int k = own[nx][nz];
                boolean near = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
                if (k == 2 || (k == 1 && near)) return true;
            }
        return false;
    }

    /** One chunk edge, 16 blocks long, each block a short glowing curtain that follows the ground. */
    private static boolean edge(BufferBuilder bb, Matrix4f m, int kind, Minecraft mc, Vec3 cam, Vec3 me, float time, int x, int z, int sx, int sz) {
        boolean drew = false;
        int[] rgb = COLORS[kind];
        for (int i = 0; i < 16; i++) {
            int bx = x + sx * i, bz = z + sz * i;
            double mx = bx + sx * 0.5, mz = bz + sz * 0.5;
            double d = Math.sqrt((mx - me.x) * (mx - me.x) + (mz - me.z) * (mz - me.z));
            if (d > RANGE) continue;
            float near = (float) Math.min(1, (RANGE - d) / (RANGE - FULL));
            float shimmer = 0.75f + 0.25f * (float) Math.sin(time * 1.6 + (bx + bz) * 0.45);
            float a = MAX_ALPHA * STRENGTH[kind] * near * near * shimmer;
            if (a < 0.01f) continue;
            // Ground height on both sides of the edge, so the glow sits on the surface
            int py = (int) Math.floor(me.y);
            int y = Math.max(ground(mc, bx, bz, py), ground(mc, bx - sz, bz - sx, py)); // both sides of the edge
            float x1 = (float) (bx - cam.x), z1 = (float) (bz - cam.z);
            float x2 = x1 + sx, z2 = z1 + sz;
            float y0 = (float) (y + 0.01 - cam.y), y1 = y0 + HEIGHT;
            int ab = Math.round(a * 255);
            int at = Math.round(a * 0.5f * 255); // the pattern carries most of the glow; the top still fades out
            bb.addVertex(m, x1, y0, z1).setUv(0, 1).setColor(rgb[0], rgb[1], rgb[2], ab);
            bb.addVertex(m, x2, y0, z2).setUv(1, 1).setColor(rgb[0], rgb[1], rgb[2], ab);
            bb.addVertex(m, x2, y1, z2).setUv(1, 0).setColor(rgb[0], rgb[1], rgb[2], at);
            bb.addVertex(m, x1, y1, z1).setUv(0, 0).setColor(rgb[0], rgb[1], rgb[2], at);
            drew = true;
        }
        return drew;
    }

    /** The floor nearest your own height, so the glow sits on the ground above and in caves or tunnels. */
    static int ground(Minecraft mc, int x, int z, int near) {
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int step = 0; step <= 24; step++) { // near, near+1, near-1, near+2, ...
            int y = near + (step % 2 == 1 ? (step + 1) / 2 : -step / 2);
            if (y > near + 8) continue;
            var st = mc.level.getBlockState(pos.set(x, y - 1, z));
            if (!st.blocksMotion() || st.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock) continue;
            if (!mc.level.getBlockState(pos.set(x, y, z)).blocksMotion()) return y;
        }
        return near;
    }

    private SafeShimmer() {}
}
