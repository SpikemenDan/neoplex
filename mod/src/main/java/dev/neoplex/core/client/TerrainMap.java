package dev.neoplex.core.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/**
 * A top-down picture of the chunks around the player, drawn like a Minecraft map from the chunks the game already has
 * loaded, one pixel per block. Rebuilt every couple of seconds while the menu is open.
 */
final class TerrainMap {
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("neoplexcore", "menu_terrain");
    private static DynamicTexture texture;
    private static int texW, texH;
    private static long builtAt;
    private static ChunkPos builtFor;

    /** Make sure the texture shows the w×h chunks centred on the player's chunk; returns false if there's no level. */
    static boolean update(int chunksW, int chunksH) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return false;
        ChunkPos cp = mc.player.chunkPosition();
        long now = net.minecraft.Util.getMillis();
        int w = chunksW * 16, h = chunksH * 16;
        if (texture != null && w == texW && h == texH && cp.equals(builtFor) && now - builtAt < 2000) return true;
        if (texture == null || w != texW || h != texH) {
            if (texture != null) texture.close();
            texture = new DynamicTexture(w, h, false);
            mc.getTextureManager().register(ID, texture);
            texW = w; texH = h;
        }
        NativeImage img = texture.getPixels();
        if (img == null) return false;
        int x0 = (cp.x - chunksW / 2) * 16, z0 = (cp.z - chunksH / 2) * 16;
        var level = mc.level;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int px = 0; px < w; px++) {
            int prevY = Integer.MIN_VALUE;
            for (int pz = -1; pz < h; pz++) {
                int bx = x0 + px, bz = z0 + pz;
                if (!level.hasChunk(bx >> 4, bz >> 4)) { if (pz >= 0) img.setPixelRGBA(px, pz, 0xFF101010); prevY = Integer.MIN_VALUE; continue; }
                int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
                pos.set(bx, y, bz);
                var state = level.getBlockState(pos);
                // look through glass panes, leaves stay (they're what a map shows)
                MapColor mcol = state.getMapColor(level, pos);
                int depthWater = 0;
                while (mcol == MapColor.WATER && depthWater < 12 && y > level.getMinBuildHeight()) {
                    depthWater++;
                    pos.setY(--y);
                    if (level.getBlockState(pos).getFluidState().isEmpty()) break;
                }
                if (depthWater > 0) { y += depthWater; mcol = MapColor.WATER; }
                if (mcol == MapColor.NONE) mcol = MapColor.STONE;
                MapColor.Brightness br;
                if (mcol == MapColor.WATER) br = depthWater < 3 ? MapColor.Brightness.HIGH : depthWater < 7 ? MapColor.Brightness.NORMAL : MapColor.Brightness.LOW;
                else br = prevY == Integer.MIN_VALUE || y == prevY ? MapColor.Brightness.NORMAL : y > prevY ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW;
                prevY = y;
                if (pz < 0) continue;
                int abgr = mcol.calculateRGBColor(br); // already ABGR for NativeImage
                img.setPixelRGBA(px, pz, abgr | 0xFF000000);
            }
        }
        texture.upload();
        builtAt = now;
        builtFor = cp;
        return true;
    }

    static int textureWidth() { return texW; }
    static int textureHeight() { return texH; }

    private TerrainMap() {}
}
