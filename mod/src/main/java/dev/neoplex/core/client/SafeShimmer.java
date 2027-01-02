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
 * A line of light around nearby claimed land, green for a player's Safe Zone and blue for government land: a soft line
 * that follows the blocks in one piece, with a faint light over it that fades out two blocks up, and fading as you walk away
 * (see {@link BorderPath}). Only where the Neoplex rules are on.
 */
@EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
public final class SafeShimmer {
    /** Green around players' Safe Zones, blue around government land. */
    static final int[][] COLORS = {{0, 0, 0}, {0x8C, 0xFF, 0xB0}, {0x8C, 0xC8, 0xFF}};
    private static Boolean opac;

    /** Claimed chunks are Safe Zones; Open Parties and Claims sends every claim to the game. */
    interface Claims { int kind(Minecraft mc, int cx, int cz); }
    private static Claims claims;

    /** The lines around you, worked out again when you move to a new spot or once a second for claim changes. */
    private static java.util.List<BorderPath.Line> lines = java.util.List.of();
    private static long linesAt = Long.MIN_VALUE;
    private static int lastPcx = Integer.MIN_VALUE, lastPcz = Integer.MIN_VALUE, lastBy = Integer.MIN_VALUE;
    private static Object linesIn;

    static void reset() {
        lines = java.util.List.of();
        linesAt = Long.MIN_VALUE;
        lastPcx = Integer.MIN_VALUE;
        lastPcz = Integer.MIN_VALUE;
        lastBy = Integer.MIN_VALUE;
        linesIn = null;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (ClientStatus.current == null || !ClientConfig.BORDERS.get() || mc.options.hideGui) return; // off by choice, or hidden with F1
        if (opac == null) {
            opac = ModList.get().isLoaded("openpartiesandclaims");
            if (opac) claims = OpacClaims::kind;
        }
        if (!opac) return;
        Vec3 cam = e.getCamera().getPosition();
        Vec3 me = mc.player.position();
        int pcx = mc.player.chunkPosition().x, pcz = mc.player.chunkPosition().z;
        float time = (mc.level.getGameTime() % 2400 + e.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20f;

        long tick = mc.level.getGameTime();
        int pby = (int) Math.floor(me.y);
        if (linesIn != mc.level || pcx != lastPcx || pcz != lastPcz || Math.abs(pby - lastBy) >= 2 || tick - linesAt >= 20 || tick < linesAt) {
            linesAt = tick;
            linesIn = mc.level;
            lastPcx = pcx;
            lastPcz = pcz;
            lastBy = pby;
            int[][] kinds = new int[9][9]; // 0 open land, 1 Safe Zone, 2 government land
            boolean any = false;
            for (int dx = -4; dx <= 4; dx++)
                for (int dz = -4; dz <= 4; dz++)
                    any |= (kinds[dx + 4][dz + 4] = claims.kind(mc, pcx + dx, pcz + dz)) != 0;
            lines = any ? BorderPath.lines(kinds, pcx - 4, pcz - 4, me.x, me.y, me.z, (x, z, near) -> ground(mc, x, z, near)) : java.util.List.of();
        }
        if (lines.isEmpty()) return;

        Matrix4f m = new Matrix4f(); // vertices are relative to the camera; the view goes on the shader's stack
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean drew = false;
        for (BorderPath.Line l : lines) {
            int[] rgb = COLORS[l.kind()];
            drew |= BorderPath.draw(l, cam.x, cam.y, cam.z, me.x, me.z, time, (x, y, z, alpha) -> bb.addVertex(m, x, y, z).setColor(rgb[0], rgb[1], rgb[2], alpha));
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

    /** The floor nearest a height, so the line sits on the ground above and in caves or tunnels; NONE if there is none close by. */
    static int ground(Minecraft mc, int x, int z, int near) {
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int away = 0; away <= 40; away++) // near, near+1, near-1, near+2, ...; farther down than up, for cliffs and ravines
            for (int side = 1; side >= -1; side -= 2) {
                if (away == 0 && side < 0 || side > 0 && away > 12) continue;
                int y = near + side * away;
                var st = mc.level.getBlockState(pos.set(x, y - 1, z));
                if (!st.blocksMotion() || skip(st)) continue;
                var up = mc.level.getBlockState(pos.set(x, y, z));
                if (!up.blocksMotion() || skip(up)) return y; // a fence or tree trunk on the floor counts as open space
            }
        return BorderPath.NONE;
    }

    /** Not ground for the line: trees, and posts that stand on an edge (fences, walls, gates), so it stays on the floor. */
    static boolean skip(net.minecraft.world.level.block.state.BlockState st) {
        var b = st.getBlock();
        if (st.is(net.minecraft.tags.BlockTags.LOGS)) // an upright log is a trunk or a pillar; a lying one can be a floor
            return st.getOptionalValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS).orElse(null) == net.minecraft.core.Direction.Axis.Y;
        return b instanceof net.minecraft.world.level.block.LeavesBlock || b instanceof net.minecraft.world.level.block.FenceBlock
                || b instanceof net.minecraft.world.level.block.WallBlock || b instanceof net.minecraft.world.level.block.FenceGateBlock;
    }

    private SafeShimmer() {}
}
