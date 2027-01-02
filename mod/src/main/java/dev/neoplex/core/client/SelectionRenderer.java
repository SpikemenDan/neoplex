package dev.neoplex.core.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.neoplex.core.NeoplexCore;
import dev.neoplex.core.net.ClientStatus;
import dev.neoplex.core.net.SelectionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

/**
 * Renders building-plot and storage-area corner selections like Create's Super Glue overlay in Government Blue:
 * translucent glowing faces plus crisp solid 3D edge beams, with a live rubber-band preview from the first corner
 * to the block under the crosshair.
 */
@EventBusSubscriber(modid = NeoplexCore.MOD_ID, value = Dist.CLIENT)
public final class SelectionRenderer {
    /** Neoplex Government Blue palette: matches map government fill (#5FA8E8) and border shimmer (#8CC8FF). */
    private static final int FACE_R = 0x5F, FACE_G = 0xA8, FACE_B = 0xE8;
    private static final int EDGE_R = 0x8C, EDGE_G = 0xC8, EDGE_B = 0xFF;

    private static final float PAD = 0.004f;
    private static final float BEAM_HALF = 0.018f;
    /** Held until the attack key is released so continueAttack() on the same tick can't break the block in Creative/Survival. */
    private static boolean suppressLeftClick;

    public static void reset() { suppressLeftClick = false; }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (!suppressLeftClick) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.options.keyAttack.isDown()) suppressLeftClick = false;
    }

    /** Prevents Creative block-break flicker (including same-tick continueAttack) while left-clicking to cancel active selection. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock e) {
        if (!e.getLevel().isClientSide()) return;
        if (ClientStatus.selectionMarking) {
            e.setCanceled(true);
            ClientStatus.selectionMarking = false;
            suppressLeftClick = true;
            PacketDistributor.sendToServer(SelectionPayload.Cancel.INSTANCE);
        } else if (suppressLeftClick) {
            e.setCanceled(true);
        }
    }

    /** Lets left-clicking air also cancel active building-plot or storage-area corner selection. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLeftClickEmpty(PlayerInteractEvent.LeftClickEmpty e) {
        if (!e.getLevel().isClientSide() || !ClientStatus.selectionMarking) return;
        ClientStatus.selectionMarking = false;
        suppressLeftClick = true;
        PacketDistributor.sendToServer(SelectionPayload.Cancel.INSTANCE);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        SelectionPayload sel = ClientStatus.selection;
        if (sel == null || sel.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui) return;
        if (!sel.dim().isEmpty() && !mc.level.dimension().location().toString().equals(sel.dim())) return;

        Vec3 cam = e.getCamera().getPosition();
        float time = (mc.level.getGameTime() % 2400 + e.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(time * 3.0f);

        int faceAlpha = Math.round(32 + pulse * 16);        // soft glowing fill (~13% - 19%)
        int previewFaceAlpha = Math.round(44 + pulse * 20); // slightly brighter live drag (~17% - 25%)
        int edgeAlpha = Math.round(225 + pulse * 30);       // crisp beams (~88% - 100%)

        Matrix4f m = new Matrix4f();
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean drew = false;

        for (SelectionPayload.Box b : sel.boxes()) {
            drew |= drawBox(bb, m, cam, b.lo(), b.hi(), faceAlpha, edgeAlpha, BEAM_HALF);
        }

        if (sel.hasPreview()) {
            BlockPos first = sel.previewFirst();
            BlockPos end = first;
            if (mc.hitResult instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK) {
                end = bh.getBlockPos();
            }
            BlockPos lo = new BlockPos(Math.min(first.getX(), end.getX()), Math.min(first.getY(), end.getY()), Math.min(first.getZ(), end.getZ()));
            BlockPos hi = new BlockPos(Math.max(first.getX(), end.getX()), Math.max(first.getY(), end.getY()), Math.max(first.getZ(), end.getZ()));
            drew |= drawBox(bb, m, cam, lo, hi, previewFaceAlpha, 255, BEAM_HALF * 1.15f);
        }

        MeshData mesh = bb.build();
        if (!drew || mesh == null) {
            if (mesh != null) mesh.close();
            return;
        }

        var stack = RenderSystem.getModelViewStack();
        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        var oldSort = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(e.getProjectionMatrix(), VertexSorting.DISTANCE_TO_ORIGIN);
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

    private static boolean drawBox(BufferBuilder bb, Matrix4f m, Vec3 cam, BlockPos lo, BlockPos hi, int faceA, int edgeA, float r) {
        float x0 = (float) (lo.getX() - PAD - cam.x);
        float y0 = (float) (lo.getY() - PAD - cam.y);
        float z0 = (float) (lo.getZ() - PAD - cam.z);
        float x1 = (float) (hi.getX() + 1 + PAD - cam.x);
        float y1 = (float) (hi.getY() + 1 + PAD - cam.y);
        float z1 = (float) (hi.getZ() + 1 + PAD - cam.z);

        // Skip boxes far outside render range
        float cx = (x0 + x1) * 0.5f, cy = (y0 + y1) * 0.5f, cz = (z0 + z1) * 0.5f;
        float halfSpan = Math.max(Math.max(x1 - x0, y1 - y0), z1 - z0) * 0.5f;
        float maxDist = 160f + halfSpan;
        if (cx * cx + cy * cy + cz * cz > maxDist * maxDist) return false;

        // 6 translucent Government Blue faces
        quad(bb, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, FACE_R, FACE_G, FACE_B, faceA); // bottom
        quad(bb, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, FACE_R, FACE_G, FACE_B, faceA); // top
        quad(bb, m, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, FACE_R, FACE_G, FACE_B, faceA); // north
        quad(bb, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, FACE_R, FACE_G, FACE_B, faceA); // south
        quad(bb, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, FACE_R, FACE_G, FACE_B, faceA); // west
        quad(bb, m, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, FACE_R, FACE_G, FACE_B, faceA); // east

        // 12 solid 3D edge beams extending by r at corners so joints meet cleanly
        beamX(bb, m, x0 - r, x1 + r, y0, z0, r, EDGE_R, EDGE_G, EDGE_B, edgeA);
        beamX(bb, m, x0 - r, x1 + r, y1, z0, r, EDGE_R, EDGE_G, EDGE_B, edgeA);
        beamX(bb, m, x0 - r, x1 + r, y0, z1, r, EDGE_R, EDGE_G, EDGE_B, edgeA);
        beamX(bb, m, x0 - r, x1 + r, y1, z1, r, EDGE_R, EDGE_G, EDGE_B, edgeA);

        beamY(bb, m, y0 - r, y1 + r, x0, z0, r, EDGE_R, EDGE_G, EDGE_B, edgeA);
        beamY(bb, m, y0 - r, y1 + r, x1, z0, r, EDGE_R, EDGE_G, EDGE_B, edgeA);
        beamY(bb, m, y0 - r, y1 + r, x0, z1, r, EDGE_R, EDGE_G, EDGE_B, edgeA);
        beamY(bb, m, y0 - r, y1 + r, x1, z1, r, EDGE_R, EDGE_G, EDGE_B, edgeA);

        beamZ(bb, m, z0 - r, z1 + r, x0, y0, r, EDGE_R, EDGE_G, EDGE_B, edgeA);
        beamZ(bb, m, z0 - r, z1 + r, x1, y0, r, EDGE_R, EDGE_G, EDGE_B, edgeA);
        beamZ(bb, m, z0 - r, z1 + r, x0, y1, r, EDGE_R, EDGE_G, EDGE_B, edgeA);
        beamZ(bb, m, z0 - r, z1 + r, x1, y1, r, EDGE_R, EDGE_G, EDGE_B, edgeA);
        return true;
    }

    private static void beamX(BufferBuilder bb, Matrix4f m, float x0, float x1, float y, float z, float r, int cr, int cg, int cb, int ca) {
        quad(bb, m, x0, y - r, z - r, x1, y - r, z - r, x1, y + r, z - r, x0, y + r, z - r, cr, cg, cb, ca);
        quad(bb, m, x0, y - r, z + r, x0, y + r, z + r, x1, y + r, z + r, x1, y - r, z + r, cr, cg, cb, ca);
        quad(bb, m, x0, y - r, z - r, x0, y - r, z + r, x1, y - r, z + r, x1, y - r, z - r, cr, cg, cb, ca);
        quad(bb, m, x0, y + r, z - r, x1, y + r, z - r, x1, y + r, z + r, x0, y + r, z + r, cr, cg, cb, ca);
    }

    private static void beamY(BufferBuilder bb, Matrix4f m, float y0, float y1, float x, float z, float r, int cr, int cg, int cb, int ca) {
        quad(bb, m, x - r, y0, z - r, x - r, y1, z - r, x + r, y1, z - r, x + r, y0, z - r, cr, cg, cb, ca);
        quad(bb, m, x - r, y0, z + r, x + r, y0, z + r, x + r, y1, z + r, x - r, y1, z + r, cr, cg, cb, ca);
        quad(bb, m, x - r, y0, z - r, x - r, y0, z + r, x - r, y1, z + r, x - r, y1, z - r, cr, cg, cb, ca);
        quad(bb, m, x + r, y0, z - r, x + r, y1, z - r, x + r, y1, z + r, x + r, y0, z + r, cr, cg, cb, ca);
    }

    private static void beamZ(BufferBuilder bb, Matrix4f m, float z0, float z1, float x, float y, float r, int cr, int cg, int cb, int ca) {
        quad(bb, m, x - r, y - r, z0, x - r, y + r, z0, x - r, y + r, z1, x - r, y - r, z1, cr, cg, cb, ca);
        quad(bb, m, x + r, y - r, z0, x + r, y - r, z1, x + r, y + r, z1, x + r, y + r, z0, cr, cg, cb, ca);
        quad(bb, m, x - r, y - r, z0, x + r, y - r, z0, x + r, y - r, z1, x - r, y - r, z1, cr, cg, cb, ca);
        quad(bb, m, x - r, y + r, z0, x - r, y + r, z1, x + r, y + r, z1, x + r, y + r, z0, cr, cg, cb, ca);
    }

    private static void quad(BufferBuilder bb, Matrix4f m,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             int r, int g, int b, int a) {
        bb.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        bb.addVertex(m, x2, y2, z2).setColor(r, g, b, a);
        bb.addVertex(m, x3, y3, z3).setColor(r, g, b, a);
    }

    private SelectionRenderer() {}
}
