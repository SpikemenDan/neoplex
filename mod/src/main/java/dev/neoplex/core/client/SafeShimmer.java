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
 * A very faint green shimmer along the edge of a Safe Zone when you walk near it: a low glow on the ground that
 * fades in within about 16 blocks and out as you walk away. No text, no sound. Only where the Neoplex rules are on.
 */
@EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
public final class SafeShimmer {
    static final double RANGE = 16.0;
    static final float MAX_ALPHA = 0.4f, HEIGHT = 0.9f;
    static final int R = 0x8C, G = 0xFF, B = 0xB0;
    private static Boolean opac;

    /** Claimed chunks are Safe Zones; Open Parties and Claims sends every claim to the game. */
    interface Claims { boolean claimed(Minecraft mc, int cx, int cz); }
    private static Claims claims;

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (ClientStatus.current == null) return;
        if (opac == null) {
            opac = ModList.get().isLoaded("openpartiesandclaims");
            if (opac) claims = OpacClaims::claimed;
        }
        if (!opac) return;
        Vec3 cam = e.getCamera().getPosition();
        Vec3 me = mc.player.position();
        int pcx = mc.player.chunkPosition().x, pcz = mc.player.chunkPosition().z;
        float time = (mc.level.getGameTime() % 2400 + e.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20f;

        // Which chunks around you are claimed: 5 x 5 plus a ring, so edges can be found
        boolean[][] c = new boolean[7][7];
        boolean any = false;
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++)
                any |= c[dx + 3][dz + 3] = claims.claimed(mc, pcx + dx, pcz + dz);
        if (!any) return;

        Matrix4f m = new Matrix4f(); // vertices are relative to the camera; the view goes on the shader's stack
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean drew = false;
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                if (!c[dx + 3][dz + 3]) continue;
                int x0 = (pcx + dx) << 4, z0 = (pcz + dz) << 4;
                // An edge is where the claim meets land that isn't claimed
                if (!c[dx + 3][dz + 2]) drew |= edge(bb, m, mc, cam, me, time, x0, z0, 1, 0);        // north
                if (!c[dx + 3][dz + 4]) drew |= edge(bb, m, mc, cam, me, time, x0, z0 + 16, 1, 0);   // south
                if (!c[dx + 2][dz + 3]) drew |= edge(bb, m, mc, cam, me, time, x0, z0, 0, 1);        // west
                if (!c[dx + 4][dz + 3]) drew |= edge(bb, m, mc, cam, me, time, x0 + 16, z0, 0, 1);   // east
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
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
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

    /** One chunk edge, 16 blocks long, each block a short glowing curtain that follows the ground. */
    private static boolean edge(BufferBuilder bb, Matrix4f m, Minecraft mc, Vec3 cam, Vec3 me, float time, int x, int z, int sx, int sz) {
        boolean drew = false;
        for (int i = 0; i < 16; i++) {
            int bx = x + sx * i, bz = z + sz * i;
            double mx = bx + sx * 0.5, mz = bz + sz * 0.5;
            double d = Math.sqrt((mx - me.x) * (mx - me.x) + (mz - me.z) * (mz - me.z));
            if (d > RANGE) continue;
            float near = (float) (1 - d / RANGE);
            float shimmer = 0.75f + 0.25f * (float) Math.sin(time * 1.6 + (bx + bz) * 0.45);
            float a = MAX_ALPHA * (float) Math.pow(near, 1.5) * shimmer;
            if (a < 0.01f) continue;
            // Ground height on both sides of the edge, so the glow sits on the surface
            int py = (int) Math.floor(me.y);
            int y = Math.max(ground(mc, bx, bz, py), ground(mc, bx - sz, bz - sx, py)); // both sides of the edge
            float x1 = (float) (bx - cam.x), z1 = (float) (bz - cam.z);
            float x2 = x1 + sx, z2 = z1 + sz;
            float y0 = (float) (y + 0.02 - cam.y), y1 = y0 + HEIGHT;
            int ab = Math.round(a * 255);
            bb.addVertex(m, x1, y0, z1).setColor(R, G, B, ab);
            bb.addVertex(m, x2, y0, z2).setColor(R, G, B, ab);
            bb.addVertex(m, x2, y1, z2).setColor(R, G, B, 0);
            bb.addVertex(m, x1, y1, z1).setColor(R, G, B, 0);
            drew = true;
        }
        return drew;
    }

    /** The top of the ground near your height: the first solid block going down that isn't leaves. */
    static int ground(Minecraft mc, int x, int z, int near) {
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int y = near + 8; y > near - 16; y--) {
            var st = mc.level.getBlockState(pos.set(x, y - 1, z));
            if (st.blocksMotion() && !(st.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock)) return y;
        }
        return near;
    }

    private SafeShimmer() {}
}
